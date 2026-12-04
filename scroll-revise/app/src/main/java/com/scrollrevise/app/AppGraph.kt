package com.scrollrevise.app

import com.scrollrevise.app.data.withProgress

import com.scrollrevise.app.detect.WatcherCounters

import android.annotation.SuppressLint
import android.content.Context
import com.scrollrevise.app.data.Card
import com.scrollrevise.app.data.CardFrequency
import com.scrollrevise.app.data.CardProgress
import com.scrollrevise.app.data.ContentRepository
import com.scrollrevise.app.data.InfoCard
import com.scrollrevise.app.data.Knowledge
import com.scrollrevise.app.data.Spacing
import com.scrollrevise.app.data.Tier
import com.scrollrevise.app.data.Pack
import com.scrollrevise.app.data.ProgressStore
import com.scrollrevise.app.data.PrefsStore
import com.scrollrevise.app.data.QuestionCard
import com.scrollrevise.app.data.QuestionGrade
import com.scrollrevise.app.data.RevisionClock
import com.scrollrevise.app.data.RevisionLog
import com.scrollrevise.app.data.Scheduler
import com.scrollrevise.app.data.Settings
import com.scrollrevise.app.data.WrittenLog
import com.scrollrevise.app.ai.AiMarker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow

/** Holds the app's shared objects. Everything runs on the main thread, so no locking needed. */
class AppGraph private constructor(context: Context) {
    val settings = Settings(context.getSharedPreferences("settings", Context.MODE_PRIVATE))
    /** Shorts counted and when the next card is due (kept by the Shorts counter, in its own process). */
    val counters = WatcherCounters(context)
    val progress = ProgressStore(context)
    val content = ContentRepository(context)
    private val scheduler = Scheduler()

    /** The card clock (cards shown so far): revision gaps are counted in cards, not time. See [com.scrollrevise.app.data.Spacing]. */
    val cardClock: Long get() = settings.cardClock

    /** How much revision you've done each day, and the clock that times it. */
    val revision = RevisionLog(PrefsStore(context.getSharedPreferences("revision_log", Context.MODE_PRIVATE)))
    val clock = RevisionClock(revision)

    /** Every written answer you give, for exporting (per subject) as a Word document. */
    val written = WrittenLog(java.io.File(context.filesDir, "written_answers.json"))

    /** Record a written answer and its marks (again, with the new marks, if they change). */
    fun recordWritten(card: QuestionCard, answer: String, marks: Int, now: Long = System.currentTimeMillis()) {
        val pack = packFor(card) ?: return
        val order = content.allPacks().filter { it.subject == pack.subject }.indexOfFirst { it.id == pack.id }
        written.record(WrittenLog.Entry(card.id, card.variant, pack.subject.ifEmpty { "Other" }, pack.name, order, card.prompt,
            answer.trim(), marks, card.marks, now))
    }

    /** The on-device AI: marks written answers and answers Ask AI (once its model has been downloaded). */
    val ai = AiMarker(context.applicationContext)

    /** For background work that outlives a screen, like freeing the AI model. */
    val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    init {
        // Progress saved when revision gaps were counted in time moves onto the card clock (once).
        progress.moveToCardClock()?.let { settings.cardClock = it }
        // Earlier versions' AI models (Gemma 4 E2B, Bonsai 2 27B) aren't used any more: free their space.
        background.launch(kotlinx.coroutines.Dispatchers.IO) { com.scrollrevise.app.ai.ModelStore.forgetOldModels(context.applicationContext, settings) }
    }

    fun activePacks(): List<Pack> {
        val disabled = settings.disabledPacks
        return content.allPacks().filter { it.id !in disabled }
    }

    fun hasActiveCards(): Boolean = activePacks().any { it.cards.isNotEmpty() }

    fun packFor(card: Card): Pack? = content.allPacks().firstOrNull { it.id == card.packId }

    /** Chooses the next card and remembers it (questions stay "pending" until answered). */
    fun pickCard(now: Long = cardClock, subject: String? = null): Card? {
        val packs = activePacks().filter { subject == null || it.subject == subject }
        val card = scheduler.pick(packs, progress.all(), now, settings.lastShownId, settings.pendingId)
            ?: return null
        settings.lastShownId = card.id
        // Both wait until you've dealt with them: a question until it's answered, a fact until you've moved on from it
        // (so a fact picked but never read, because you switched subject or left straight away, isn't counted as seen
        // and its questions don't come up before it).
        settings.pendingId = card.id
        // A question shows its next version (the same one again if it was left unanswered).
        return if (card is QuestionCard) card.withProgress(progress[card.id]) else card
    }

    /**
     * Up to [n] quick questions (multiple choice or typed) on [subject], for mining an asteroid: from the topics ticked on
     * the home screen, or all of the subject's if none are ticked. They aren't left pending: an unanswered one just
     * comes up again some other time.
     */
    fun quickQuestions(subject: String, n: Int = 3, now: Long = cardClock): List<QuestionCard> {
        val packs = activePacks().filter { it.subject == subject }.ifEmpty { content.allPacks().filter { it.subject == subject } }
        return Scheduler.quickQuestions(packs, progress.all(), now, n)
    }

    /** Every subject there are cards for. */
    fun subjects(): List<String> = content.allPacks().map { it.subject }.distinct()

    /**
     * You've passed a card up without dealing with it (switched subject, or left the game's Study panel): it isn't left
     * waiting to come back first.
     */
    fun letGo(card: Card) {
        if (settings.pendingId == card.id) settings.pendingId = null
    }

    /** You've read a fact and moved on from it: now its questions can come up. */
    fun factRead(card: InfoCard, now: Long = cardClock) {
        progress.update(card.id) { Spacing.infoSeen(it, now) }
        settings.cardClock = now + 1
        if (settings.pendingId == card.id) settings.pendingId = null
    }

    fun findCard(id: String): Card? = content.allPacks().asSequence().flatMap { it.cards }.firstOrNull { it.id == id }

    /** What things looked like just before the last answer, so it can be re-marked. [at] is the card clock then, [atMs] the time. */
    private class Undo(
        val cardId: String, val progress: CardProgress, val stats: IntArray, val pendingId: String?, val at: Long,
        val correct: Boolean, val atMs: Long,
    )
    private var lastUndo: Undo? = null

    fun recordAnswer(card: QuestionCard, correct: Boolean, nowMs: Long = System.currentTimeMillis()) {
        val at = cardClock
        // Check the grades' memory estimate for this subject against what really happened (see [Knowledge]).
        val before = progress[card.id]
        if (Knowledge.predictable(before)) {
            val subject = subjectOf(card)
            val scale = settings.recallScale(subject)
            settings.setRecallScale(subject, Knowledge.calibrated(scale, Knowledge.recall(before, at, scale), correct))
        }
        apply(card, correct, at, nowMs)
        settings.cardClock = at + 1
        revision.addAnswer(nowMs, correct)
    }

    private fun apply(card: QuestionCard, correct: Boolean, now: Long, nowMs: Long) {
        lastUndo = Undo(card.id, progress[card.id], settings.statsSnapshot(), settings.pendingId, now, correct, nowMs)
        // After every answer the card moves on to its next version.
        progress.update(card.id) { Spacing.answered(it, correct, now).copy(variant = it.variant + 1) }
        settings.recordAnswer(correct)
        if (settings.pendingId == card.id) settings.pendingId = null
    }

    /** Change the result of the answer just given (e.g. you gave yourself a mark the auto-marker missed). */
    fun regrade(card: QuestionCard, correct: Boolean) {
        val undo = lastUndo?.takeIf { it.cardId == card.id } ?: return
        progress.update(card.id) { undo.progress }
        settings.restoreStats(undo.stats)
        settings.pendingId = undo.pendingId
        apply(card, correct, undo.at, undo.atMs)
        revision.changeAnswer(undo.atMs, undo.correct, correct)
    }

    /** The subject a card belongs to, for timing revision. */
    fun subjectOf(card: Card): String = packFor(card)?.subject ?: "Other"

    /** The grade of the section a question is in, now, and how many times you've answered the question (see [Knowledge]). */
    fun gradeOf(card: QuestionCard): QuestionGrade {
        val p = progress[card.id]
        val pack = packFor(card)
        val section = pack?.let { standingOf(listOf(it)).first } ?: Knowledge.Standing(0.0, 0.0)
        return QuestionGrade(pack?.name.orEmpty(), section.grade, section.knowledge, p.correct + p.wrong, p.correct)
    }

    /** How well [packs]' questions are known, all together and by tier (see [Knowledge.standings]). */
    fun standingOf(packs: List<Pack>): Pair<Knowledge.Standing, Map<Tier, Knowledge.Standing>> {
        val scales = HashMap<String, Double>()
        val subjectOfPack = packs.associate { it.id to it.subject.ifEmpty { "Other" } }
        return Knowledge.standings(packs, progress.all(), cardClock) { q ->
            val subject = subjectOfPack[q.packId] ?: "Other"
            scales.getOrPut(subject) { settings.recallScale(subject) }
        }
    }

    /** Called by the watcher for each new Short. Returns true when it's time for a card. */
    fun onShortWatched(): Boolean {
        LiveState.shortsThisSession.value++
        return counters.countShort(settings.every, settings.spread, hasActiveCards())
    }

    fun resetProgress() {
        progress.clear()
        settings.resetStats()
        counters.reset()
    }

    companion object {
        @SuppressLint("StaticFieldLeak") // application context only
        @Volatile private var instance: AppGraph? = null

        fun get(context: Context): AppGraph =
            instance ?: synchronized(this) {
                instance ?: AppGraph(context.applicationContext).also { instance = it }
            }
    }
}

/** Live, in-memory status shared between the watcher service and the home screen. */
object LiveState {
    val serviceConnected = MutableStateFlow(false)
    val shortsThisSession = MutableStateFlow(0)
    /** Human-readable note about the most recent swipe the watcher saw (for troubleshooting). */
    val lastScroll = MutableStateFlow<String?>(null)
    /** Anything at all received from YouTube this session (proves the service is hearing it). */
    val youtubeEvents = MutableStateFlow(0)
    val scrollEvents = MutableStateFlow(0)
}
