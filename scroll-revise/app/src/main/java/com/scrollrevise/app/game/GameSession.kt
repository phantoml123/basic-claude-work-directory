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

    /** The balancing log, which always records (see [BalanceLog]). */
    val balanceLog = BalanceLog(context, runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: "?")

    /** All the revision you've ever done, in milliseconds. */
    fun revisionMillis(): Long = graph.revision.history().sumOf { it.millis }
    val toasts = mutableStateListOf<Toast>()
    private var toastId = 0L

    init {
        resume()
    }

    /**
     * Pick up where you left off. Time only passes on your bases while the game is open (nothing happens while you're
     * away), so there's nothing to catch up on.
     */
    fun resume() {
        val now = System.currentTimeMillis()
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
        val asteroids = game.asteroids.map { it.id }.toSet()
        val runStates = game.asteroidRuns.associate { it.id to it.state }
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
            for (a in game.asteroids) if (a.id !in asteroids) out += "Asteroid Tracker: asteroid ${a.name}" +
                (if (engine.kindKnown(a)) " (a ${a.kind.label})" else "") + " is passing through. Send a rocket from the map."
            for (r in game.asteroidRuns) if (r.state == RunState.WAITING && runStates[r.id] == RunState.OUT) out +=
                "Your rocket reached asteroid ${r.name}: it's a ${r.kind.label}! Mine it with three right ${r.kind.research.subjectName} answers."
            val warn = engine.warnSeconds()
            for (f in engine.forecasts()) {
                val was = warnings[f.world + f.what] ?: continue
                if (was > warn && f.inSeconds <= warn && f.inSeconds > 0) out +=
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
        before.news().forEach {
            toast(it)
            balanceLog.news(this, it)
        }
        balanceLog.update(this, dt)
        pruneWishes()
        if (game.worlds.size != before.worlds.size || game.stagesBuilt.size != before.stages.size || game.asteroidRuns.size != before.runStates.size) save()
        version++
    }

    fun changed() {
        balanceLog.update(this, 0.0)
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

    /** Spend the Olympus AI's full charge on a load of [r] at the base on [worldId]. */
    fun fabricate(worldId: String, r: Res) {
        val amount = engine.fabricateLoad(r)
        val w = engine.world(worldId)
        val fits = minOf(amount, (w.storageCap() - w.state.resources.getValue(r)).coerceAtLeast(0.0))
        val why = engine.fabricate(worldId, r)
        if (why == null) toast("The Olympus AI fabricated ${fits.roundToInt()} ${r.label.lowercase()} on ${w.def.name}.")
        act(why)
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
        balanceLog.earned(r, n.toDouble())
        toast("+$n ${r.label}" + (why?.let { " · $it" } ?: ""), r)
        changed()
    }

    /** A fact read for the first time, paid as you move on from it. */
    fun rewardFact(card: InfoCard) {
        val r = research(graph.subjectOf(card)) ?: return
        if (!game.rewardedFacts.add(card.id)) return
        balanceLog.factRead()
        give(r, Rewards.FIRST_FACT, "new fact")
    }

    private fun answeredRight() {
        val now = System.currentTimeMillis()
        engine.addOverclock(now)
        engine.countCorrect()?.let { crate ->
            val text = "Supply crate on ${world.def.name}! " + crate.entries.joinToString(", ") { "+${it.value.roundToInt()} ${it.key.label}" }
            toast(text)
            balanceLog.news(this, text)
        }
    }

    fun rewardAnswer(card: QuestionCard, before: CardProgress, correct: Boolean) {
        val r = research(graph.subjectOf(card)) ?: return
        balanceLog.answered(r, correct)
        var guessing = false
        if (card.isMultipleChoice) {
            val was = Rewards.guessing(game.recentChoices)
            game.recentChoices += correct
            while (game.recentChoices.size > Rewards.GUESS_WINDOW) game.recentChoices.removeAt(0)
            guessing = Rewards.guessing(game.recentChoices)
            if (guessing && !was) toast("Multiple choice is paused: guesses don't earn research. Take your time and it comes back.")
            if (!guessing && was) toast("Multiple choice is earning research again.")
        }
        // (Before the answer is recorded, so the card clock is where it was when the question came up.)
        give(r, Rewards.forAnswer(card, before, graph.cardClock, correct, guessing),
            if (!correct) "keep going" else if (Rewards.isPractice(before, graph.cardClock)) "practice" else null)
        if (correct) answeredRight()
    }

    /** Written answers pay per mark; [paid] is what this answer has already earned. Returns the new total. */
    fun rewardMarks(card: QuestionCard, before: CardProgress, marks: Int, paid: Int): Int {
        val r = research(graph.subjectOf(card)) ?: return paid
        val total = Rewards.forMarks(card, before, graph.cardClock, marks)
        if (paid == 0) balanceLog.answered(r, marks >= card.marks)
        if (total > paid) {
            give(r, total - paid, "$marks/${card.marks} marks")
            if (marks >= card.marks && paid < total) answeredRight()
        }
        return maxOf(total, paid)
    }

    /**
     * Mine the asteroid a rocket is waiting at: [allRight] when all three answers were right. Returns what was inside
     * (null if it escaped).
     */
    fun mineAsteroid(runId: Int, allRight: Boolean): Map<Res, Double>? {
        val loot = engine.mine(runId, allRight)
        changed()
        return loot
    }
}
