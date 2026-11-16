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
 * Your bases while the game is open: loads and saves them, runs them, and turns answers into
 * research. Compose reads [version] so the screen redraws as things change.
 */
class GameSession(context: Context, private val graph: AppGraph) {
    private val file = File(context.filesDir, "game/moon.json")
    val game: GameState = load()
    val engine = GameEngine(game)

    /** The world on screen. */
    val world: WorldEngine get() = engine.active

    var version by mutableIntStateOf(0)
        private set
    val toasts = mutableStateListOf<Toast>()
    /** What happened while you were away, shown once when the game opens. */
    var welcome by mutableStateOf<String?>(null)
    private var toastId = 0L

    init {
        catchUp()
    }

    /** Run every base for the time since it was last saved (at half speed), and say what happened. */
    fun catchUp() {
        val now = System.currentTimeMillis()
        val away = if (game.savedAt > 0) (now - game.savedAt) / 1000.0 else 0.0
        val before = Snapshot()
        val sheltered = engine.aiShelters
        val gained = if (away > 30) engine.catchUp(away, now) else emptyMap()
        val lines = mutableListOf<String>()
        val storms = engine.aiShelters - sheltered
        if (storms > 0) lines += "The Weather Relay saw ${if (storms > 1) "$storms dust storms" else "a dust storm"} coming, and the Mars AI " +
            "folded the arrays and brought the drones home in time."
        if (gained.isNotEmpty()) {
            val capped = away > GameEngine.OFFLINE_MAX_SECONDS
            lines += "While you were away, your bases kept working at half speed" + (if (capped) " (for up to 2 hours)" else "") + "."
            for ((id, g) in gained) {
                lines += Worlds.get(id).name + ": " + g.entries.joinToString(", ") { "+${it.value.roundToInt()} ${it.key.label}" } + "."
            }
        }
        lines += before.news()
        // The AI only looks after things while you're away: anything it's still sheltering is yours to undo now.
        for (w in engine.worlds) if (w.state.aiSheltered) lines += "${w.def.name} is still sheltered from a dust storm: open the " +
            "arrays and send the drones back out once it's passed (or leave it to the Mars AI next time you're away)."
        if (lines.isNotEmpty()) welcome = lines.joinToString("\n\n")
        engine.tick(0.01, now)
        game.savedAt = now
    }

    private fun load(): GameState = runCatching { GameState.fromJson(file.readText()) }.getOrNull() ?: GameState.newGame()

    fun save() {
        game.savedAt = System.currentTimeMillis()
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "moon.json.tmp")
        tmp.writeText(game.toJson())
        tmp.renameTo(file)
    }

    /** What to compare after time passes, to tell you what happened. */
    private inner class Snapshot {
        val worlds = game.worlds.keys.toSet()
        val hits = game.worlds.mapValues { it.value.hits }
        val stopped = game.worlds.mapValues { it.value.stopped }
        val lost = game.worlds.mapValues { it.value.lost }
        val stages = game.stagesBuilt.toSet()
        val complete = game.systemComplete
        val capstones = game.worlds.filterValues { it.capstoneDone }.keys
        val comets = game.comets.map { it.id }.toSet()
        val runs = game.cometRuns.associate { it.id to it }
        val warnings = engine.forecasts().associate { it.world + it.what to it.inSeconds }
        val fronts = game.worlds.keys.associateWith { engine.world(it).stormNews?.n ?: 0 }

        fun news(): List<String> {
            val out = mutableListOf<String>()
            for (id in game.worlds.keys - worlds) out += "Your rocket landed on ${Worlds.get(id).name}: a new base!"
            for ((id, w) in game.worlds) {
                val newHits = w.hits - (hits[id] ?: w.hits)
                val newStops = w.stopped - (stopped[id] ?: w.stopped)
                if (newHits > 0) out += "Meteor! " + (if (newHits > 1) "$newHits buildings" else "A building") +
                    " on ${Worlds.get(id).name} knocked out."
                if (newStops > 0) out += "Point Defence shot down ${if (newStops > 1) "$newStops rocks" else "a rock"}."
                val newLost = w.lost - (lost[id] ?: w.lost)
                if (newLost > 0) out += (if (newLost > 1) "$newLost buildings" else "A building") +
                    " on ${Worlds.get(id).name} wore right down and collapsed."
                if (w.capstoneDone && id !in capstones) out += "${MoonData.building(w.def.capstone).name} finished!"
            }
            for (p in MoonData.systemProjects) for (st in p.stages) {
                if (st.id in game.stagesBuilt && st.id !in stages) out += "${st.name} is up and working."
            }
            for (c in game.comets) if (c.id !in comets) out += "Comet Watch: ${c.name} is swinging in past the Sun. Catch it from the map."
            for ((id, r) in runs) if (game.cometRuns.none { it.id == id }) out += "Comet caught! ${fmtHaul(r.ice)} ice and " +
                "${fmtHaul(r.carbon)} carbon landed on ${Worlds.get(r.from).name}."
            for (f in engine.forecasts()) {
                val was = warnings[f.world + f.what] ?: continue
                if (was > WARN_SECONDS && f.inSeconds <= WARN_SECONDS && f.inSeconds > 0) out +=
                    "Weather Relay: ${f.what.lowercase()} on ${Worlds.get(f.world).name} in ${GameEngine.clockText(f.inSeconds)}."
            }
            for (id in game.worlds.keys) {
                val news = engine.world(id).stormNews ?: continue
                if (news.n == (fronts[id] ?: 0)) continue
                val hit = listOfNotNull(
                    news.drones.takeIf { it > 0 }?.let { "$it drone${if (it > 1) "s" else ""} caught out and damaged" },
                    news.arrays.takeIf { it > 0 }?.let { "$it solar array${if (it > 1) "s" else ""} scoured" },
                )
                out += "Dust storm on ${Worlds.get(id).name}!" + if (hit.isNotEmpty()) " " + hit.joinToString(", ") + "." else ""
            }
            if (game.systemComplete && !complete) out += "The Relay Network is complete: every world is linked. " +
                "Keep building as you like; more worlds are coming soon."
            return out
        }
    }

    fun tick(dt: Double) {
        val before = Snapshot()
        engine.tick(dt, System.currentTimeMillis())
        before.news().forEach { toast(it) }
        pruneWishes()
        if (game.worlds.size != before.worlds.size || game.stagesBuilt.size != before.stages.size || game.cometRuns.size != before.runs.size) save()
        version++
    }

    fun changed() {
        version++
        save()
    }

    /** Look at another of your worlds. */
    fun switchTo(id: String) {
        if (id !in game.worlds || id == game.active) return
        game.active = id
        changed()
    }

    fun toast(text: String, research: Research? = null) {
        toasts += Toast(toastId++, text, research)
        if (toasts.size > 4) toasts.removeAt(0)
    }

    /** Do something; say why not if it can't be done. */
    fun act(result: String?) {
        if (result != null) toast(result) else {
            pruneWishes()
            changed()
        }
    }

    /** Take what's been done off your saving list. */
    private fun pruneWishes() {
        if (game.wishes.isEmpty()) return
        val done = Wishlist.prune(engine)
        if (done.isNotEmpty()) save()
    }

    /** Put something on your saving list, or take it off. */
    fun toggleWish(wish: Wish) {
        toast(if (Wishlist.toggle(game, wish)) "Added to your saving list (shown in Study)" else "Taken off your saving list")
        changed()
    }

    // ---- research from revision ----

    private fun research(subject: String) = Research.forSubject(subject)

    private fun give(r: Research, base: Int, why: String? = null) {
        val n = engine.earn(r, base.toDouble()).roundToInt()
        if (n <= 0) return
        toast("+$n ${r.label}" + (why?.let { " · $it" } ?: ""), r)
        changed()
    }

    /** A fact read for the first time, paid as you move on from it. */
    fun rewardFact(card: InfoCard) {
        val r = research(graph.subjectOf(card)) ?: return
        if (!game.rewardedFacts.add(card.id)) return
        give(r, Rewards.FIRST_FACT, "new fact")
    }

    private fun answeredRight() {
        val now = System.currentTimeMillis()
        engine.addOverclock(now)
        engine.countCorrect()?.let { crate ->
            toast("Supply crate on ${world.def.name}! " + crate.entries.joinToString(", ") { "+${it.value.roundToInt()} ${it.key.label}" })
        }
    }

    fun rewardAnswer(card: QuestionCard, before: CardProgress, correct: Boolean) {
        val r = research(graph.subjectOf(card)) ?: return
        var guessing = false
        if (card.isMultipleChoice) {
            val was = Rewards.guessing(game.recentChoices)
            game.recentChoices += correct
            while (game.recentChoices.size > Rewards.GUESS_WINDOW) game.recentChoices.removeAt(0)
            guessing = Rewards.guessing(game.recentChoices)
            if (guessing && !was) toast("Multiple choice is paused: guesses don't earn research. Take your time and it comes back.")
            if (!guessing && was) toast("Multiple choice is earning research again.")
        }
        give(r, Rewards.forAnswer(card, before, System.currentTimeMillis(), correct, guessing),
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

    private fun fmtHaul(n: Double) = n.roundToInt().toString()

    companion object {
        /** The Weather Relay pops up a warning this long before a storm reaches a base. */
        const val WARN_SECONDS = 120.0
    }
}
