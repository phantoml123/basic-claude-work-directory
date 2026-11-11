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

    /** Load the model now, so it's ready when the answer is submitted. */
    suspend fun warmUp() {
        lock.withLock { loaded() }
    }

    /**
     * Asks the model about each mark-scheme point you haven't already been given ([earned]), one at a
     * time. Returns one verdict per point (earned points stay earned), or null if it couldn't mark.
     */
    suspend fun mark(card: QuestionCard, answer: String, earned: List<Boolean>): List<Boolean>? = lock.withLock {
        val engine = loaded() ?: return@withLock null
        withContext(Dispatchers.Default) {
            try {
                var unreadable = 0
                val verdicts = card.points.mapIndexed { i, point ->
                    if (earned.getOrElse(i) { false }) return@mapIndexed true
                    engine.createConversation(
                        ConversationConfig(
                            systemInstruction = Contents.of(MarkingPrompt.SYSTEM),
                            samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0, seed = 0),
                            thinkingConfig = ThinkingConfig(enableThinking = false),
                        )
                    ).use { conversation ->
                        val reply = conversation.sendMessage(MarkingPrompt.build(card, point, answer))
                        val text = reply.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
                        MarkingPrompt.parse(text) ?: false.also { unreadable++ }
                    }
                }
                problem = if (unreadable > 0) "Some of the AI's replies couldn't be read." else null
                verdicts
            } catch (t: Throwable) {
                problem = "Marking failed: ${t.message ?: t.javaClass.simpleName}"
                null
            }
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
                        maxNumTokens = 1024,
                        cacheDir = context.cacheDir.absolutePath,
                    )
                )
                e.initialize()
                engine = e
                backendName = backend.name
                problem = null
                return@withContext e
            } catch (t: Throwable) {
                errors += "${backend.name}: ${t.message ?: t.javaClass.simpleName}"
            }
        }
        problem = "The model couldn't be loaded (${errors.joinToString("; ")})"
        null
    }
}
