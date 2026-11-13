package com.scrollrevise.app.game

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.scrollrevise.app.AppGraph
import com.scrollrevise.app.data.CardProgress
import com.scrollrevise.app.data.InfoCard
import com.scrollrevise.app.data.QuestionCard
import java.io.File
import kotlin.math.roundToInt

/** A short message that pops up over the game (a reward, or why something can't be done). */
data class Toast(val id: Long, val text: String, val research: Research? = null)

/**
 * Your moon base while the game is open: loads and saves it, runs it, and turns answers into
 * research. Compose reads [version] so the screen redraws as things change.
 */
class GameSession(context: Context, private val graph: AppGraph) {
    private val file = File(context.filesDir, "game/moon.json")
    val state: GameState = load()
    val engine = GameEngine(state)

    var version by mutableIntStateOf(0)
        private set
    val toasts = mutableStateListOf<Toast>()
    /** What happened while you were away, shown once when the game opens. */
    var welcome by mutableStateOf<String?>(null)
    private var toastId = 0L

    init {
        catchUp()
    }

    /** Run the base for the time since it was last saved (at half speed), and say what happened. */
    fun catchUp() {
        val now = System.currentTimeMillis()
        val away = if (state.savedAt > 0) (now - state.savedAt) / 1000.0 else 0.0
        val gained = if (away > 30) engine.catchUp(away, now) else emptyMap()
        val lines = mutableListOf<String>()
        if (gained.isNotEmpty()) {
            val capped = away > GameEngine.OFFLINE_MAX_SECONDS
            lines += "While you were away, your base kept working at half speed" +
                (if (capped) " (for up to 2 hours)" else "") + ": " +
                gained.entries.joinToString(", ") { "+${it.value.roundToInt()} ${it.key.label}" } + "."
        }
        deliverInbox()?.let { lines += it }
        if (lines.isNotEmpty()) welcome = lines.joinToString("\n\n")
        engine.tick(0.01, now)
        state.savedAt = now
    }

    private fun load(): GameState = runCatching { GameState.fromJson(file.readText()) }.getOrNull() ?: GameState.newGame()

    fun save() {
        state.savedAt = System.currentTimeMillis()
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "moon.json.tmp")
        tmp.writeText(state.toJson())
        tmp.renameTo(file)
    }

    fun tick(dt: Double) {
        engine.tick(dt, System.currentTimeMillis())
        version++
    }

    fun changed() {
        version++
        save()
    }

    fun toast(text: String, research: Research? = null) {
        toasts += Toast(toastId++, text, research)
        if (toasts.size > 4) toasts.removeAt(0)
    }

    /** Do something; say why not if it can't be done. */
    fun act(result: String?) {
        if (result != null) toast(result) else changed()
    }

    // ---- research from revision ----

    val hasDish get() = state.buildings.any { it.type == "comms_dish" }

    /** Research earned in Shorts arrives once you have a Comms Dish. */
    fun deliverInbox(): String? {
        if (!hasDish || graph.gameInbox.total() == 0) return null
        val got = graph.gameInbox.take()
        val m = engine.researchMultiplier()
        got.forEach { (r, n) -> engine.addResearch(r, n * m) }
        changed()
        return "Your Comms Dish picked up the research you earned in Shorts: " +
            got.entries.joinToString(", ") { "+${(it.value * m).roundToInt()} ${it.key.label}" } + "."
    }

    private fun research(subject: String) = Research.forSubject(subject)

    private fun give(r: Research, base: Int, why: String? = null) {
        val n = (base * engine.researchMultiplier()).roundToInt()
        if (n <= 0) return
        engine.addResearch(r, n.toDouble())
        toast("+$n ${r.label}" + (why?.let { " · $it" } ?: ""), r)
        changed()
    }

    fun rewardFact(card: InfoCard) {
        val r = research(graph.subjectOf(card)) ?: return
        if (!state.rewardedFacts.add(card.id)) return
        give(r, Rewards.FIRST_FACT, "new fact")
    }

    private fun answeredRight() {
        val now = System.currentTimeMillis()
        engine.addOverclock(now)
        engine.countCorrect()?.let { crate ->
            toast("Supply crate! " + crate.entries.joinToString(", ") { "+${it.value.roundToInt()} ${it.key.label}" })
        }
    }

    fun rewardAnswer(card: QuestionCard, before: CardProgress, correct: Boolean) {
        val r = research(graph.subjectOf(card)) ?: return
        give(r, Rewards.forAnswer(card, before, System.currentTimeMillis(), correct),
            if (!correct) "keep going" else if (Rewards.isPractice(before, System.currentTimeMillis())) "practice" else null)
        if (correct) answeredRight()
    }

    /** Written answers pay per mark; [paid] is what this answer has already earned. Returns the new total. */
    fun rewardMarks(card: QuestionCard, before: CardProgress, marks: Int, paid: Int): Int {
        val r = research(graph.subjectOf(card)) ?: return paid
        val total = Rewards.forMarks(card, before, System.currentTimeMillis(), marks)
        if (total > paid) {
            give(r, total - paid, "$marks/${card.marks} marks")
            if (marks >= card.marks && paid < total) answeredRight()
        }
        return maxOf(total, paid)
    }
}
