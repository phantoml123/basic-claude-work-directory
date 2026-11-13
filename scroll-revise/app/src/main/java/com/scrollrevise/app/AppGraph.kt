package com.scrollrevise.app

import android.annotation.SuppressLint
import android.content.Context
import com.scrollrevise.app.data.Card
import com.scrollrevise.app.data.CardFrequency
import com.scrollrevise.app.data.CardProgress
import com.scrollrevise.app.data.ContentRepository
import com.scrollrevise.app.data.InfoCard
import com.scrollrevise.app.data.Leitner
import com.scrollrevise.app.data.Pack
import com.scrollrevise.app.data.ProgressStore
import com.scrollrevise.app.data.PrefsStore
import com.scrollrevise.app.data.QuestionCard
import com.scrollrevise.app.data.RevisionClock
import com.scrollrevise.app.data.RevisionLog
import com.scrollrevise.app.data.Scheduler
import com.scrollrevise.app.data.Settings
import com.scrollrevise.app.ai.AiMarker
import com.scrollrevise.app.game.GameInbox
import com.scrollrevise.app.game.Research
import com.scrollrevise.app.game.Rewards
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

/** Holds the app's shared objects. Everything runs on the main thread, so no locking needed. */
class AppGraph private constructor(context: Context) {
    val settings = Settings(context.getSharedPreferences("settings", Context.MODE_PRIVATE))
    val progress = ProgressStore(context)
    val content = ContentRepository(context)
    private val scheduler = Scheduler()

    /** How much revision you've done each day, and the clock that times it. */
    val revision = RevisionLog(PrefsStore(context.getSharedPreferences("revision_log", Context.MODE_PRIVATE)))
    val clock = RevisionClock(revision)

    /** Research earned in Shorts, waiting for the game's Comms Dish. */
    val gameInbox = GameInbox(context.getSharedPreferences("game_inbox", Context.MODE_PRIVATE))

    /** Bank the game research a Shorts answer earned (see Rewards). */
    fun bankAnswer(card: QuestionCard, before: CardProgress, correct: Boolean) {
        val r = Research.forSubject(subjectOf(card)) ?: return
        gameInbox.add(r, Rewards.forAnswer(card, before, System.currentTimeMillis(), correct))
    }

    /** As [bankAnswer], for a written answer's marks; returns the total banked for it so far. */
    fun bankMarks(card: QuestionCard, before: CardProgress, marks: Int, paid: Int): Int {
        val r = Research.forSubject(subjectOf(card)) ?: return paid
        val total = Rewards.forMarks(card, before, System.currentTimeMillis(), marks)
        if (total > paid) gameInbox.add(r, total - paid)
        return maxOf(total, paid)
    }

    /** On-device AI marking of written answers (once its model has been downloaded). */
    val ai = AiMarker(context.applicationContext)

    /** For background work that outlives a screen, like freeing the AI model. */
    val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun activePacks(): List<Pack> {
        val disabled = settings.disabledPacks
        return content.allPacks().filter { it.id !in disabled }
    }

    fun hasActiveCards(): Boolean = activePacks().any { it.cards.isNotEmpty() }

    fun packFor(card: Card): Pack? = content.allPacks().firstOrNull { it.id == card.packId }

    /** Chooses the next card and remembers it (questions stay "pending" until answered). */
    fun pickCard(now: Long = System.currentTimeMillis(), subject: String? = null): Card? {
        val packs = activePacks().filter { subject == null || it.subject == subject }
        val card = scheduler.pick(packs, progress.all(), now, settings.lastShownId, settings.pendingId)
            ?: return null
        settings.lastShownId = card.id
        settings.pendingId = if (card is QuestionCard) card.id else null
        if (card is InfoCard) progress.update(card.id) { Leitner.infoSeen(it, now) }
        return card
    }

    fun findCard(id: String): Card? = content.allPacks().asSequence().flatMap { it.cards }.firstOrNull { it.id == id }

    /** What things looked like just before the last answer, so it can be re-marked. */
    private class Undo(
        val cardId: String, val progress: CardProgress, val stats: IntArray, val pendingId: String?, val at: Long,
        val correct: Boolean,
    )
    private var lastUndo: Undo? = null

    fun recordAnswer(card: QuestionCard, correct: Boolean, now: Long = System.currentTimeMillis()) {
        apply(card, correct, now)
        revision.addAnswer(now, correct)
    }

    private fun apply(card: QuestionCard, correct: Boolean, now: Long) {
        lastUndo = Undo(card.id, progress[card.id], settings.statsSnapshot(), settings.pendingId, now, correct)
        progress.update(card.id) { Leitner.answered(it, correct, now) }
        settings.recordAnswer(correct)
        if (settings.pendingId == card.id) settings.pendingId = null
    }

    /** Change the result of the answer just given (e.g. you gave yourself a mark the auto-marker missed). */
    fun regrade(card: QuestionCard, correct: Boolean) {
        val undo = lastUndo?.takeIf { it.cardId == card.id } ?: return
        progress.update(card.id) { undo.progress }
        settings.restoreStats(undo.stats)
        settings.pendingId = undo.pendingId
        apply(card, correct, undo.at)
        revision.changeAnswer(undo.at, undo.correct, correct)
    }

    /** The subject a card belongs to, for timing revision. */
    fun subjectOf(card: Card): String = packFor(card)?.subject ?: "Other"

    /** Called by the watcher for each new Short. Returns true when it's time for a card. */
    fun onShortWatched(): Boolean {
        LiveState.shortsThisSession.value++
        settings.totalShorts = settings.totalShorts + 1
        val seen = settings.videosSinceCard + 1
        val target = settings.nextCardAfter
        return if (seen >= target && hasActiveCards()) {
            settings.videosSinceCard = 0
            settings.nextCardAfter = CardFrequency.nextGap(settings.every, settings.spread)
            true
        } else {
            settings.videosSinceCard = seen
            false
        }
    }

    fun resetProgress() {
        progress.clear()
        settings.resetStats()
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
