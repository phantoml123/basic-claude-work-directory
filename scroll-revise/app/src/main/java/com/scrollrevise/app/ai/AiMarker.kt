package com.scrollrevise.app.ai

import android.content.Context
import com.scrollrevise.app.data.Card
import com.scrollrevise.app.data.InfoCard
import com.scrollrevise.app.data.QuestionCard
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Marks written answers and answers questions about cards with the on-device model (the one chosen in [ModelStore], run
 * by [Llm]).
 * Everything runs on the phone: nothing is ever sent anywhere. The model is loaded when it's first needed on a card (a
 * written question loads it while you type) and released when the card closes, so it only uses memory while it's needed.
 */
class AiMarker(private val context: Context) {
    private val lock = Mutex()
    private var llm: Llm? = null
    /** Which model [llm] is (a model chosen since is loaded instead the next time it's needed). */
    private var loadedId: String? = null
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    /** True while the model is being loaded (the first time it's needed on a card). For the screen to say so. */
    var loading by androidx.compose.runtime.mutableStateOf(false)
        private set

    /**
     * How much of what it was given (the card, and your answer or question) the model has read, 0 to 1, before it
     * starts writing; null when it isn't reading. A big model takes a while over this on a phone, so the screen shows it.
     */
    var reading by androidx.compose.runtime.mutableStateOf<Float?>(null)
        private set

    private fun readTo(f: Float?) {
        main.post { reading = f }
    }

    /** Stop what the model is doing now (it hands back what it has so far). */
    fun stop() {
        llm?.cancel()
    }

    /** Why the AI couldn't mark, for the home screen (null when it's working). */
    @Volatile var problem: String? = null
        private set

    fun forgetProblem() {
        problem = null
    }

    /**
     * Load the model now, so it's ready when the answer is submitted, and read the question ahead (the instructions and
     * the question are the same whatever the answer), so marking only has the answer left to read.
     */
    suspend fun warmUp(card: QuestionCard) {
        lock.withLock {
            val llm = loaded() ?: return@withLock
            withContext(Dispatchers.Default) { runCatching { llm.prefill(MarkingPrompt.SYSTEM, MarkingPrompt.start(card)) } }
        }
    }

    /** Read a card ahead for Ask AI (when you open it), so only your question is left to read when you ask. */
    suspend fun prepareAsk(card: Card) {
        lock.withLock {
            val llm = loaded() ?: return@withLock
            withContext(Dispatchers.Default) { runCatching { llm.prefill(ASK_SYSTEM, about(card) + "\n\n") } }
        }
    }

    /**
     * Asks the model about the mark-scheme points you haven't already been given ([earned]), all in one go. [onPoint] is
     * called on the main thread as it works through them: with null when it starts on a point, and with the verdict as
     * soon as that point's line is written. Returns false if it couldn't mark.
     */
    suspend fun mark(
        card: QuestionCard,
        answer: String,
        earned: List<Boolean>,
        onPoint: (index: Int, given: Boolean?) -> Unit,
    ): Boolean = lock.withLock {
        val llm = loaded() ?: return@withLock false
        // The points to check, by their place in the mark scheme.
        val todo = card.points.indices.filter { !earned.getOrElse(it) { false } }
        if (todo.isEmpty() || earned.count { it } >= card.marks) return@withLock true
        try {
            // (All of this runs on a worker thread, which hands each verdict to the main thread as its line is written.)
            val unread = withContext(Dispatchers.Default) {
                val reported = HashSet<Int>()
                fun report(verdicts: Map<Int, Boolean>) {
                    val fresh = verdicts.mapNotNull { (n, given) -> todo.getOrNull(n - 1)?.takeIf { it !in reported }?.let { it to given } }
                    if (fresh.isEmpty()) return
                    fresh.forEach { reported += it.first }
                    val next = todo.firstOrNull { it !in reported }
                    runBlocking(Dispatchers.Main) {
                        fresh.forEach { (i, given) -> onPoint(i, given) }
                        next?.let { onPoint(it, null) }
                    }
                }
                runBlocking(Dispatchers.Main) { onPoint(todo.first(), null) }
                readTo(0f)
                val reply = try {
                    llm.reply(
                        MarkingPrompt.SYSTEM, MarkingPrompt.build(card, todo.map { card.points[it] }, answer),
                        Llm.STEADY, maxTokens = 40 + 40 * todo.size, onRead = { readTo(it) },
                    ) { soFar ->
                        readTo(null)
                        report(MarkingPrompt.parse(soFar, final = false))
                    }
                } finally {
                    readTo(null)
                }
                report(MarkingPrompt.parse(reply, final = true))
                // Anything it didn't give a verdict on stays as the keywords marked it.
                val missing = todo.filter { it !in reported }
                if (missing.isNotEmpty()) runBlocking(Dispatchers.Main) { missing.forEach { onPoint(it, false) } }
                missing.size
            }
            problem = if (unread > 0) "Some of the AI's replies couldn't be read." else null
            true
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            problem = "Marking failed: ${shortError(t)}"
            false
        }
    }

    /**
     * Answers a question about a card. For a question card the model is given the answer, but told not to give it
     * away: it helps with what you asked without telling you the answer. [onText] gets the reply as it's written (on
     * the main thread). Null if the model isn't there.
     */
    suspend fun ask(card: Card, question: String, onText: ((String) -> Unit)? = null): String? = lock.withLock {
        val llm = loaded() ?: return@withLock null
        val about = about(card)
        val system = ASK_SYSTEM
        try {
            withContext(Dispatchers.Default) {
                readTo(0f)
                try {
                    llm.reply(system, "$about\n\nThe student asks: $question", Llm.EXPLAIN, maxTokens = 400, onRead = { readTo(it) }) { soFar ->
                        readTo(null)
                        if (onText != null) runBlocking(Dispatchers.Main) { onText(soFar) }
                    }
                } finally {
                    readTo(null)
                }
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            "Sorry, that didn't work: ${shortError(t)}"
        }
    }

    /** What Ask AI is told about [card]: for a question, its answer too, marked secret. */
    private fun about(card: Card): String {
        return when (card) {
            is InfoCard -> "The student is reading this revision fact:\n" + listOfNotNull(card.title, card.text).joinToString("\n")
            is QuestionCard -> buildString {
                append("The student is answering this exam-style question:\n").append(card.prompt)
                if (card.choices.isNotEmpty()) append("\nOptions: ").append(card.choices.joinToString(" | "))
                append("\n\nTHE ANSWER (secret: never say it, hint at it, confirm or rule out any option or value): ")
                append(
                    when {
                        card.choices.isNotEmpty() -> card.choices.getOrNull(card.correctChoice) ?: ""
                        card.points.isNotEmpty() -> card.modelAnswer ?: card.points.joinToString("; ") { it.text }
                        else -> card.accepted.firstOrNull() ?: ""
                    }
                )
                card.explanation?.let { append("\nWhy: ").append(it) }
            }
        }
    }

    private companion object Prompts {
        const val ASK_SYSTEM = "You are a friendly A Level tutor inside a revision app. Answer the student's question clearly, in " +
            "simple, plain words, like explaining to a friend: a short paragraph, one idea at a time, no jargon unless you " +
            "explain it. Write maths as plain text (no LaTeX or $ signs). Answer exactly what they asked. If they're " +
            "answering a question, NEVER reveal, hint at, confirm or rule out its answer, even if asked directly: explain " +
            "the ideas they need so they can work it out themselves, and if they ask for the answer, kindly say you can't " +
            "give it away."

        fun shortError(t: Throwable): String = (t.message ?: t.javaClass.simpleName).lines().first().take(120)
    }

    /** Free the model's memory once any marking in progress has finished (it reloads when needed). */
    suspend fun release() {
        llm?.cancel()
        lock.withLock {
            val l = llm ?: return@withLock
            llm = null
            withContext(Dispatchers.Default) { runCatching { l.close() } }
        }
    }

    private suspend fun loaded(): Llm? = withContext(Dispatchers.Default) {
        val model = ModelStore.chosen(context)
        llm?.let { current ->
            if (loadedId == model.id) return@withContext current
            // Another model was chosen: let this one go.
            llm = null
            runCatching { current.close() }
        }
        if (!ModelStore.isReady(context, model)) return@withContext null
        Llm.unsupported(context, model)?.let { problem = it; return@withContext null }
        main.post { loading = true }
        try {
            Llm.load(context, model)?.also { llm = it; loadedId = model.id; problem = null }
                ?: null.also { problem = "The model couldn't be loaded. If this keeps happening, delete it and download it again." }
        } catch (t: Throwable) {
            problem = "The model couldn't be loaded: ${shortError(t)}"
            null
        } finally {
            main.post { loading = false }
        }
    }

}
