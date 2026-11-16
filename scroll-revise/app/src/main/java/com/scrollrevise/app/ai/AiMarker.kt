package com.scrollrevise.app.ai

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.scrollrevise.app.data.QuestionCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Marks written answers with the on-device model. Everything runs on the phone: the answer is never
 * sent anywhere. The model is loaded when a written question appears (it takes a few seconds, while
 * you type) and released when the card closes, so it only uses memory while it's needed.
 *
 * The model thinks before each verdict: it reasons about the point and the answer, then says YES or NO.
 * That's slower but fairer than answering straight away.
 */
class AiMarker(private val context: Context) {
    private val lock = Mutex()
    private var engine: Engine? = null

    /** Why the AI couldn't mark, for the home screen (null when it's working). */
    @Volatile var problem: String? = null
        private set

    /** Which processor it's running on ("GPU" or "CPU"), once loaded. */
    @Volatile var backendName: String? = null
        private set

    fun forgetProblem() {
        problem = null
    }

    /** Load the model now, so it's ready when the answer is submitted. */
    suspend fun warmUp() {
        lock.withLock { loaded() }
    }

    /**
     * Asks the model about each mark-scheme point you haven't already been given ([earned]), one at a
     * time, stopping once you'd have full marks. [onPoint] is called on the main thread before each point
     * (with null) and after it (with the verdict). Returns false if it couldn't mark.
     */
    suspend fun mark(
        card: QuestionCard,
        answer: String,
        earned: List<Boolean>,
        onPoint: (index: Int, given: Boolean?) -> Unit,
    ): Boolean = lock.withLock {
        val engine = loaded() ?: return@withLock false
        var have = earned.count { it }
        var unreadable = 0
        try {
            for ((i, point) in card.points.withIndex()) {
                if (earned.getOrElse(i) { false }) continue
                if (have >= card.marks) break
                withContext(Dispatchers.Main) { onPoint(i, null) }
                val given = withContext(Dispatchers.Default) {
                    engine.createConversation(
                        ConversationConfig(
                            systemInstruction = Contents.of(MarkingPrompt.SYSTEM),
                            samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0, seed = 0),
                            thinkingConfig = ThinkingConfig(enableThinking = true, thinkingTokenBudget = THINKING_BUDGET),
                        )
                    ).use { conversation ->
                        val reply = conversation.sendMessage(MarkingPrompt.build(card, point, answer))
                        // The thinking comes back separately (in the "thought" channel); this is just the verdict.
                        val text = reply.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
                        MarkingPrompt.parse(text) ?: false.also { unreadable++ }
                    }
                }
                if (given) have++
                withContext(Dispatchers.Main) { onPoint(i, given) }
            }
            problem = if (unreadable > 0) "Some of the AI's replies couldn't be read." else null
            true
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            problem = "Marking failed: ${shortError(t)}"
            false
        }
    }

    /** Free the model's memory once any marking in progress has finished (it reloads when needed). */
    suspend fun release() = lock.withLock {
        val e = engine ?: return@withLock
        engine = null
        withContext(Dispatchers.Default) { runCatching { e.close() } }
    }

    private suspend fun loaded(): Engine? = engine ?: withContext(Dispatchers.Default) {
        if (!ModelStore.isReady(context)) return@withContext null
        val path = ModelStore.file(context).absolutePath
        val errors = ArrayList<String>()
        // The GPU is much faster on recent phones; the CPU works everywhere.
        for (backend in listOf<Backend>(Backend.GPU(), Backend.CPU())) {
            try {
                val e = Engine(
                    EngineConfig(
                        modelPath = path,
                        backend = backend,
                        // Room for the question, the thinking and the verdict.
                        maxNumTokens = 4096,
                        cacheDir = context.cacheDir.absolutePath,
                    )
                )
                e.initialize()
                engine = e
                backendName = backend.name
                problem = null
                return@withContext e
            } catch (t: Throwable) {
                errors += "${backend.name}: ${shortError(t)}"
            }
        }
        problem = "The model couldn't be loaded (${errors.joinToString("; ")}). " +
            "If this keeps happening, delete the model and download it again."
        null
    }

    private companion object {
        /**
         * A short think before each verdict: a sentence or two. (1024 let it reason at length, which on a phone could
         * take most of a minute for each mark point.)
         */
        const val THINKING_BUDGET = 160

        /** The engine's errors are long stack-like traces: keep the first and last lines. */
        fun shortError(t: Throwable): String {
            val lines = (t.message ?: t.javaClass.simpleName).lines()
                .map { it.trim().trimStart('└', ' ').trim() }
                .filter { it.isNotEmpty() }
            val first = lines.firstOrNull()?.substringBefore(": ERROR")?.take(80) ?: t.javaClass.simpleName
            val last = lines.lastOrNull()?.take(80)
            return if (last == null || lines.size == 1) first else "$first … $last"
        }
    }
}
