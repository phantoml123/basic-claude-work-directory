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

    /** What the speed test found: the fastest number of threads, its speeds, and every count it tried. */
    data class SpeedResult(val threads: Int, val best: Llm.Speed, val tried: List<Pair<Int, Llm.Speed>>)

    /**
     * Finds how many threads run the chosen model fastest on this phone: tries a few counts around the fast cores, times
     * a short reply with each, and keeps the one with the shortest wait for a typical mark (it's used from now on).
     * [onTrying] is told each count as it's tried. Null if the model isn't there.
     */
    suspend fun speedTest(onTrying: (Int) -> Unit): SpeedResult? = lock.withLock {
        val llm = loaded() ?: return@withLock null
        val brief = ModelStore.chosen(context).briefMarking
        val cores = Runtime.getRuntime().availableProcessors()
        val fast = Llm.threads()
        val counts = listOf(fast, fast - 1, fast + 1, 4, cores - 1, 2).filter { it in 2..cores }.distinct()
        val tried = ArrayList<Pair<Int, Llm.Speed>>()
        withContext(Dispatchers.Default) {
            for (n in counts) {
                runBlocking(Dispatchers.Main) { onTrying(n) }
                llm.setThreads(n)
                tried += n to llm.speed()
            }
        }
        val (best, speed) = tried.minBy { it.second.markingSeconds(brief) }
        llm.setThreads(best)
        com.scrollrevise.app.AppGraph.get(context).settings.aiThreads = best
        SpeedResult(best, speed, tried)
    }

    /** End Ask AI's reasoning now: it answers with what it has worked out so far. */
    fun answerNow() {
        llm?.finishThinking()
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
            val brief = ModelStore.chosen(context).briefMarking
            withContext(Dispatchers.Default) { runCatching { llm.prefill(MarkingPrompt.system(brief), MarkingPrompt.start(card)) } }
        }
    }

    /** Read a card ahead for Ask AI (when you open it), so only your question is left to read when you ask. */
    suspend fun prepareAsk(card: Card, revealed: Boolean) {
        lock.withLock {
            val llm = loaded() ?: return@withLock
            withContext(Dispatchers.Default) { runCatching { llm.prefill(AskPrompt.SYSTEM, about(card, revealed) + "\n\n") } }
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
                    // (Points are numbered as in the mark scheme.)
                    val fresh = verdicts.mapNotNull { (n, given) -> (n - 1).takeIf { it in todo && it !in reported }?.let { it to given } }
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
                    val brief = ModelStore.chosen(context).briefMarking
                    llm.reply(
                        MarkingPrompt.system(brief), MarkingPrompt.build(card, todo, answer),
                        Llm.STEADY, maxTokens = MarkingPrompt.maxTokens(brief, todo.size), onRead = { readTo(it) },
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
     * Marks a maths question's working from a picture of the scratch pad ([rgb]: [width] × [height] pixels): the
     * method marks of [version]'s mark scheme, as an examiner would ([WorkingPrompt]). Returns each marked step's
     * verdict by its index in [SkillVersion.steps], or null if it couldn't (no model, or one that can't read pictures).
     */
    suspend fun markWorking(
        question: String, version: com.scrollrevise.app.data.SkillVersion, rgb: ByteArray, width: Int, height: Int,
    ): Map<Int, Boolean>? = lock.withLock {
        val model = ModelStore.chosen(context)
        val vision = model.vision?.takeIf { ModelStore.isReady(context, it) } ?: return@withLock null
        val marks = WorkingPrompt.marks(version)
        if (marks.isEmpty()) return@withLock emptyMap()
        val llm = loaded() ?: return@withLock null
        try {
            withContext(Dispatchers.Default) {
                main.post { loading = true }
                val ok = try {
                    llm.loadVision(ModelStore.file(context, vision).absolutePath, llm.threads)
                } finally {
                    main.post { loading = false }
                }
                if (!ok) {
                    problem = "The AI couldn't load its vision part. If this keeps happening, delete the model and download it again."
                    return@withContext null
                }
                readTo(0f)
                val reply = try {
                    // First copy out the handwriting, then mark the copy (see WorkingPrompt).
                    val working = llm.see(WorkingPrompt.READ_SYSTEM, WorkingPrompt.read(), rgb, width, height, WorkingPrompt.READ_TOKENS)
                    if (WorkingPrompt.empty(working)) return@withContext marks.associateWith { false }
                    llm.reply(WorkingPrompt.JUDGE_SYSTEM, WorkingPrompt.judge(question, version, working), Llm.STEADY,
                        WorkingPrompt.judgeTokens(marks.size))
                } finally {
                    readTo(null)
                }
                val verdicts = MarkingPrompt.parse(reply, final = true)
                problem = null
                marks.withIndex().mapNotNull { (i, step) -> verdicts[i + 1]?.let { step to it } }.toMap()
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            problem = "Marking the working failed: ${shortError(t)}"
            null
        }
    }

    /**
     * Ask AI: the model's reply to [question] about [card], after the conversation so far ([earlier], oldest first). It
     * reasons first (for the chosen model's [ModelStore.Model.thinkTokens], or until [answerNow]), then answers. On a
     * question the student hasn't answered yet ([revealed] false) it gives hints only, and isn't told the answer; once
     * they have, it can explain it. [onReply] gets the reply as it's written, reasoning and answer (on the main thread).
     * Null if the model isn't there.
     */
    suspend fun ask(
        card: Card, revealed: Boolean, earlier: List<AskPrompt.Exchange>, question: String,
        onReply: ((Llm.Reply) -> Unit)? = null,
    ): Llm.Reply? = lock.withLock {
        val llm = loaded() ?: return@withLock null
        val think = ModelStore.chosen(context).thinkTokens
        val turns = AskPrompt.conversation(about(card, revealed), earlier, question, AskPrompt.HINTS_ONLY.takeIf { !revealed })
        val prompt = Llm.chat(AskPrompt.SYSTEM, turns, think = think > 0, thinkStart = AskPrompt.THINK_START)
        try {
            withContext(Dispatchers.Default) {
                readTo(0f)
                try {
                    llm.converse(
                        prompt, Llm.THINK, maxTokens = think + AskPrompt.ANSWER_TOKENS, thinkBudget = think,
                        thinkStart = AskPrompt.THINK_START, onRead = { readTo(it) },
                    ) { soFar ->
                        readTo(null)
                        if (onReply != null) runBlocking(Dispatchers.Main) { onReply(soFar) }
                    }
                } finally {
                    readTo(null)
                }
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            Llm.Reply("", "Sorry, that didn't work: ${shortError(t)}", true)
        }
    }

    /** What Ask AI is told about [card] (see [AskPrompt.about]), with where it is in the course. */
    private fun about(card: Card, revealed: Boolean): String {
        val pack = com.scrollrevise.app.AppGraph.get(context).packFor(card)
        val where = pack?.let { "${it.subject.ifBlank { "A Level" }}, topic: ${it.name}" } ?: "A Level"
        return AskPrompt.about(card, where, revealed)
    }

    private companion object Prompts {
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
