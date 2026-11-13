package com.scrollrevise.app.game

import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

/**
 * Plays the moon base with a model player who revises in sessions, so the game's numbers can be
 * checked: how long things take, what you end up waiting for, and whether each subject is needed
 * equally. It uses the real [GameEngine]; only the player is simulated.
 */
class BalanceSim(val profile: Profile, seed: Int = 1) {

    /** How a player revises. */
    data class Profile(
        val name: String,
        val cardsPerMinute: Double = 1.3,
        val accuracy: Double = 0.75,
        val subjects: Map<Research, Double> = Research.entries.associateWith { 1.0 },
        val sessionMinutes: Int = 25,
        val sessionsPerDay: Int = 2,
        /** Questions answered in Shorts each day (their research waits for a Comms Dish). */
        val shortsPerDay: Int = 0,
        /** Share of cards that are new facts. */
        val factShare: Double = 0.2,
        /** Share of questions that aren't due yet (extra practice). */
        val practiceShare: Double = 0.15,
    )

    data class Event(val studyMinutes: Double, val what: String)

    private val rng = Random(seed)
    val state = GameState.newGame()
    val engine = GameEngine(state)
    var now = 1_700_000_000_000L
    var studySeconds = 0.0
        private set
    val events = mutableListOf<Event>()
    val blocked = HashMap<String, Double>() // what the next goal was waiting for -> study seconds
    val spent = Research.entries.associateWith { 0.0 }.toMutableMap()
    /** Research spent per kind of thing ("research", "build lab", "upgrade drill", ...). */
    val spentOn = HashMap<String, MutableMap<Research, Double>>()
    private var spendingOn = "other"
    var inbox = Research.entries.associateWith { 0.0 }.toMutableMap()
    var offlineGain = 0.0
    var onlineGain = 0.0
    var underpoweredSeconds = 0.0
    var cardsAnswered = 0
    val techMinute = LinkedHashMap<String, Double>()
    var completeMinute: Double? = null

    private val studyMinutes get() = studySeconds / 60

    private fun log(what: String) {
        events += Event(studyMinutes, what)
    }

    // ---- revising ----

    private fun pickSubject(): Research {
        val total = profile.subjects.values.sum()
        var x = rng.nextDouble() * total
        for ((r, w) in profile.subjects) {
            x -= w
            if (x <= 0) return r
        }
        return profile.subjects.keys.last()
    }

    private fun answerCard() {
        cardsAnswered++
        val r = pickSubject()
        val m = engine.researchMultiplier()
        if (rng.nextDouble() < profile.factShare) {
            engine.addResearch(r, Rewards.FIRST_FACT * m)
            return
        }
        val correct = rng.nextDouble() < profile.accuracy
        val practice = rng.nextDouble() < profile.practiceShare
        val base = if (!correct) Rewards.WRONG.toDouble() else Rewards.base(com.scrollrevise.app.data.Tier.CORE) *
            (if (practice) Rewards.PRACTICE_FACTOR else 1.0)
        engine.addResearch(r, Math.round(base * m).toDouble())
        if (correct) {
            engine.addOverclock(now)
            engine.countCorrect()
        }
    }

    private fun shortsDay() {
        repeat(profile.shortsPerDay) {
            val r = pickSubject()
            val correct = rng.nextDouble() < profile.accuracy
            inbox[r] = inbox.getValue(r) + if (correct) Rewards.base(com.scrollrevise.app.data.Tier.CORE) else Rewards.WRONG
        }
        if (state.buildings.any { it.type == "comms_dish" }) {
            val m = engine.researchMultiplier()
            inbox.forEach { (r, n) -> engine.addResearch(r, n * m) }
            inbox = Research.entries.associateWith { 0.0 }.toMutableMap()
        }
    }

    private fun resourceTotal() = state.resources.values.sum()

    /** Play until the region is complete or [maxStudyHours] of revision. */
    fun run(maxStudyHours: Double): BalanceSim {
        val sessionSeconds = profile.sessionMinutes * 60
        val gap = (24.0 * 3600 / profile.sessionsPerDay - sessionSeconds)
        var cardClock = 0.0
        var sessionsToday = 0
        while (studyMinutes < maxStudyHours * 60 && !state.regionComplete) {
            for (s in 0 until sessionSeconds) {
                val before = resourceTotal()
                engine.tick(1.0, now)
                now += 1000
                studySeconds += 1
                onlineGain += max(0.0, resourceTotal() - before)
                if (engine.rates.powered < 0.999) underpoweredSeconds++
                cardClock += profile.cardsPerMinute / 60
                while (cardClock >= 1) {
                    cardClock -= 1
                    answerCard()
                }
                if (s % 10 == 0) decide()
                if (state.regionComplete) {
                    completeMinute = studyMinutes
                    log("REGION COMPLETE")
                    break
                }
            }
            if (state.regionComplete) break
            // Away until the next session: the base runs at half speed for up to 2 hours.
            val before = resourceTotal()
            engine.catchUp(gap, now)
            offlineGain += max(0.0, resourceTotal() - before)
            now += (gap * 1000).toLong()
            sessionsToday++
            if (sessionsToday >= profile.sessionsPerDay) {
                sessionsToday = 0
                shortsDay()
            }
            decide()
        }
        if (state.regionComplete && completeMinute == null) completeMinute = studyMinutes
        return this
    }

    // ---- choosing what to do (a sensible player, not a perfect one) ----

    private fun payTracked(cost: Cost) {
        cost.research?.let {
            spent[it] = spent.getValue(it) + cost.amount
            val m = spentOn.getOrPut(spendingOn) { Research.entries.associateWith { 0.0 }.toMutableMap() }
            m[it] = m.getValue(it) + cost.amount
        }
    }

    private fun tryResearch(t: Tech): Boolean {
        if (!engine.techAvailable(t) || !engine.canAfford(t.cost)) return false
        spendingOn = "research"
        payTracked(t.cost)
        engine.research(t)
        techMinute[t.id] = studyMinutes
        log("research ${t.name}")
        return true
    }

    private fun freeSpot(type: BuildingType): Triple<Int, Int, Boolean>? {
        val k = state.gridSize / 2
        val spots = (-k..k).flatMap { x -> (-k..k).map { y -> x to y } }.sortedBy { (x, y) -> abs(x) + abs(y) }
        for ((x, y) in spots) for (rot in listOf(false, true)) {
            if (rot && type.w == type.h) continue
            if (engine.placementProblem(type, x, y, rot) == null) return Triple(x, y, rot)
        }
        return null
    }

    private fun tryBuild(id: String): Boolean {
        val type = MoonData.building(id)
        val cost = engine.buildCost(type)
        if (!engine.isUnlocked(type) || !engine.canAfford(cost)) return false
        if (type.unique && state.buildings.any { it.type == id }) return false
        val spot = freeSpot(type) ?: return false
        spendingOn = "build ${type.id}"
        payTracked(cost)
        engine.build(id, spot.first, spot.second, spot.third)
        log("build ${type.name}")
        return true
    }

    private fun tryUpgrade(p: Placed): Boolean {
        val cost = engine.upgradeCost(p) ?: return false
        if (!engine.canAfford(cost)) return false
        spendingOn = if (MoonData.building(p.type).isProject) "mass driver stages" else "upgrade ${p.type}"
        payTracked(cost)
        engine.upgrade(p)
        log("upgrade ${MoonData.building(p.type).name} to ${p.level}")
        return true
    }

    private fun count(id: String) = state.buildings.count { it.type == id }
    private fun cheapestUpgrade(id: String) = state.buildings.filter { it.type == id && engine.upgradeCost(it) != null }
        .minByOrNull { it.level }

    /**
     * More of a building's output: build another or upgrade the lowest-level one, whichever gives more
     * per research spent (waiting for it if it isn't affordable yet, as a careful player would).
     */
    private fun growth(id: String): Boolean {
        val type = MoonData.building(id)
        if (!engine.isUnlocked(type)) return false
        val canBuild = freeSpot(type) != null && !(type.unique && count(id) > 0)
        val up = cheapestUpgrade(id)
        val newValue = if (canBuild) 1.0 / max(1.0, engine.buildCost(type).amount) else 0.0
        val upValue = up?.let { p ->
            val gain = BuildingType.levelFactor(p.level + 1) - BuildingType.levelFactor(p.level)
            gain / max(1.0, engine.upgradeCost(p)!!.amount)
        } ?: 0.0
        return when {
            newValue == 0.0 && upValue == 0.0 -> false
            newValue >= upValue -> tryBuild(id)
            else -> tryUpgrade(up!!)
        }
    }

    private fun dayPowerSpare(): Double {
        var made = 0.0
        var used = 0.0
        for (p in state.buildings) {
            val t = MoonData.building(p.type)
            val f = BuildingType.levelFactor(p.level) * (1 + engine.typeBonus(p.type))
            if (t.power > 0) made += t.power * f
            if (t.power < 0) used += -t.power * BuildingType.levelFactor(p.level)
        }
        return made - used
    }

    private fun nightNeed(): Double {
        var steady = 0.0
        var used = 0.0
        for (p in state.buildings) {
            val t = MoonData.building(p.type)
            val f = BuildingType.levelFactor(p.level)
            if (t.power > 0 && !t.solar) steady += t.power * f
            if (t.power < 0) used += -t.power * f
        }
        return max(0.0, used - steady) * NIGHT_SECONDS
    }

    /** What the player is saving up for next: remaining research, lab levels, then the Mass Driver. */
    private fun goals(): List<Cost> {
        val out = mutableListOf<Cost>()
        MoonData.techs.filter { engine.techAvailable(it) }.sortedBy { it.cost.amount }.take(3).forEach { out += it.cost }
        state.buildings.firstOrNull { it.type == "mass_driver" }?.let { md -> engine.upgradeCost(md)?.let { out += it } }
        if (engine.techOwned("massdriver") && count("mass_driver") == 0) out += MoonData.building("mass_driver").cost
        return out
    }

    /** The resource most holding up the goals (by time to save up), or null if research is. */
    private fun bottleneck(goals: List<Cost>): Res? {
        var worst: Res? = null
        var worstTime = 0.0
        val rates = engine.rates.perSecond.toMutableMap()
        engine.droneRates().forEach { (r, n) -> rates[r] = (rates[r] ?: 0.0) + n }
        for (g in goals) for ((r, n) in g.resources) {
            val short = n - state.resources.getValue(r)
            if (short <= 0) continue
            val time = short / max(1e-3, rates[r] ?: 0.0)
            if (time > worstTime) {
                worstTime = time
                worst = r
            }
        }
        return worst
    }

    private fun recordWaiting(goals: List<Cost>) {
        val g = goals.firstOrNull() ?: return
        val reason = when {
            engine.canAfford(g) -> return
            g.research != null && state.research.getValue(g.research) < g.amount -> "research (${g.research.label})"
            else -> "resources (" + g.resources.filter { (r, n) -> state.resources.getValue(r) < n }.keys.joinToString { it.label } + ")"
        }
        blocked[reason] = (blocked[reason] ?: 0.0) + 10
    }

    private fun produce(r: Res): Boolean = when (r) {
        Res.REGOLITH -> (count("drill") < 6 && growth("drill")) || droneTo("flats") || growth("drill")
        Res.ICE -> growth("ice_miner") || droneTo("ice_field")
        Res.WATER -> (state.resources.getValue(Res.ICE) > 30 || count("ice_miner") > count("water_plant")) && growth("water_plant") ||
            produce(Res.ICE)
        Res.METAL -> droneTo("probe") || (count("smelter") < 4 && growth("smelter")) || droneTo("ilmenite") || growth("smelter")
        Res.HELIUM3 -> droneTo("he3") || growth("observatory")
    }

    private fun droneTo(site: String): Boolean {
        if (engine.visibleDeposits().none { it.id == site } || engine.exhausted(MoonData.deposit(site))) return false
        // Move an idle drone, or one on a site that's run out, before buying another.
        state.drones.firstOrNull { it.target == null }?.let { engine.setTarget(it, site); return true }
        val bay = state.buildings.filter { it.type == "drone_bay" }.firstOrNull { engine.dronesOf(it).size < engine.droneSlots(it) }
        if (bay != null) {
            val cost = engine.nextDroneCost()
            if (engine.canAfford(cost)) {
                spendingOn = "drones"
                payTracked(cost)
                engine.buyDrone(bay)
                engine.setTarget(state.drones.last(), site)
                log("drone to $site")
                return true
            }
            return false
        }
        return growth("drone_bay")
    }

    private fun decide() {
        repeat(12) {
            val goals = goals()
            if (it == 0) recordWaiting(goals)
            // 0. Just unlocked something? Put one up.
            for (t in MoonData.techs) {
                val b = t.unlocksBuilding ?: continue
                if (t.id in state.techs && count(b) == 0 && b != "mass_driver" && tryBuild(b)) return@repeat
            }
            // 1. Research whatever's affordable, cheapest first.
            MoonData.techs.filter { engine.techAvailable(it) }.sortedBy { it.cost.amount }.forEach { t ->
                if (tryResearch(t)) return@repeat
            }
            // 2. The Mass Driver, stage by stage.
            if (engine.techOwned("massdriver") && count("mass_driver") == 0 && tryBuild("mass_driver")) return@repeat
            state.buildings.firstOrNull { it.type == "mass_driver" }?.let { if (tryUpgrade(it)) return@repeat }
            // 3. Power ahead of demand, and batteries for the night.
            if (dayPowerSpare() < 4) {
                if (engine.techOwned("fusion") && state.resources.getValue(Res.HELIUM3) > 20 && growth("fusion")) return@repeat
                if (growth("solar")) return@repeat
            }
            if (engine.techOwned("battery") && engine.batteryCap() < nightNeed() && growth("battery")) return@repeat
            // 4. A Research Lab (everything goes faster with more research).
            if (engine.techOwned("lab") && state.buildings.filter { it.type == "lab" }.sumOf { it.level } < 1 + engine.state.techs.size / 6 &&
                growth("lab")) return@repeat
            if (engine.techOwned("observatory") && count("observatory") == 0 && tryBuild("observatory")) return@repeat
            if (engine.techOwned("comms") && count("comms_dish") == 0 && tryBuild("comms_dish")) return@repeat
            // 5. Storage when a goal needs more room than there is.
            val needRoom = goals.flatMap { it.resources.values }.maxOrNull() ?: 0.0
            if (needRoom > engine.storageCap() * 0.95) {
                if (growth("storage")) return@repeat
                state.buildings.firstOrNull { it.type == "lander" }?.let { if (tryUpgrade(it)) return@repeat }
            }
            // 6. More of whatever's holding things up.
            bottleneck(goals)?.let { r -> if (produce(r)) return@repeat }
            // 7. Stuck waiting for research you aren't earning? Swap some (3 for 1).
            if (it == 0) goals.firstOrNull()?.let { g ->
                val r = g.research ?: return@let
                val short = g.amount - state.research.getValue(r)
                if (short <= 0) return@let
                val earning = profile.subjects.keys
                if (r in earning) return@let
                val from = earning.maxBy { e -> state.research.getValue(e) }
                val need = short * GameEngine.EXCHANGE_RATE
                if (state.research.getValue(from) >= need) {
                    engine.exchange(from, r, need)
                    log("swap research")
                    return@repeat
                }
            }
            // 8. Otherwise, keep growing steadily.
            if (count("drill") < 2 && growth("drill")) return@repeat
            if (count("ice_miner") < 1 && growth("ice_miner")) return@repeat
            if (count("smelter") < 1 && growth("smelter")) return@repeat
            if (count("water_plant") < 1 && growth("water_plant")) return@repeat
            if (state.drones.any { it.target == null }) {
                state.drones.first { it.target == null }.let { d ->
                    engine.visibleDeposits().filter { !engine.exhausted(it) }.minByOrNull { state.resources.getValue(it.resource) }
                        ?.let { engine.setTarget(d, it.id); return@repeat }
                }
            }
            return
        }
    }

    // ---- results ----

    fun report(): String = buildString {
        val p = profile
        appendLine("### ${p.name}")
        appendLine()
        appendLine("${p.cardsPerMinute} cards a minute, ${(p.accuracy * 100).toInt()}% right, ${p.sessionsPerDay} sessions of " +
            "${p.sessionMinutes} min a day" + (if (p.shortsPerDay > 0) ", ${p.shortsPerDay} Shorts questions a day" else "") + ".")
        appendLine()
        val hours = studyMinutes / 60
        appendLine("- Revision: ${"%.1f".format(hours)} h (${cardsAnswered} cards), " +
            "${"%.1f".format(hours * 60 / (p.sessionMinutes * p.sessionsPerDay))} days")
        appendLine("- Region complete: " + (completeMinute?.let { "after %.1f h of revision".format(it / 60) } ?: "no"))
        appendLine("- Research spent: " + spent.entries.joinToString { "${it.key.label} ${it.value.toInt()}" } +
            " (" + spent.values.sum().let { tot -> spent.entries.joinToString(" / ") { "%.0f%%".format(100 * it.value / max(1.0, tot)) } } + ")")
        val waits = blocked.values.sum()
        appendLine("- Waiting for (share of time the next goal was out of reach): " +
            blocked.entries.sortedByDescending { it.value }.joinToString { "${it.key} ${"%.0f".format(100 * it.value / max(1.0, waits))}%" })
        appendLine("- Underpowered: ${"%.0f".format(100 * underpoweredSeconds / max(1.0, studySeconds))}% of revision time")
        appendLine("- Resources made while away: ${"%.0f".format(100 * offlineGain / max(1.0, offlineGain + onlineGain))}%")
        appendLine("- Base: " + state.buildings.groupBy { it.type }.entries.joinToString { (t, l) ->
            "${l.size} ${MoonData.building(t).name} (lv ${l.joinToString("/") { it.level.toString() }})" } +
            ", ${state.drones.size} drones, grid ${state.gridSize}")
        appendLine()
        appendLine("Research spent on (Bits / Sparks / Proofs):")
        appendLine()
        for ((k, m) in spentOn.entries.sortedByDescending { e -> e.value.values.sum() }) {
            appendLine("- $k: " + Research.entries.joinToString(" / ") { m.getValue(it).toInt().toString() })
        }
        appendLine()
        appendLine("| Revision time | Research done |")
        appendLine("|---|---|")
        val byHour = techMinute.entries.groupBy { (it.value / 60).toInt() }
        for (h in 0..(hours.toInt())) {
            val list = byHour[h]?.joinToString { MoonData.tech(it.key).name } ?: "–"
            appendLine("| ${h}–${h + 1} h | $list |")
        }
        appendLine()
        val firstBuild = events.firstOrNull { it.what.startsWith("build") }
        appendLine("First building after ${"%.1f".format(firstBuild?.studyMinutes ?: -1.0)} min. New things per hour of revision: " +
            (0..hours.toInt()).joinToString { h -> events.count { (it.studyMinutes / 60).toInt() == h }.toString() })
        appendLine()
    }

    /** Things gained (research, builds, upgrades, drones) in each hour of revision. */
    fun perHour(): List<Int> = (0..(studyMinutes / 60).toInt()).map { h -> events.count { (it.studyMinutes / 60).toInt() == h } }

    fun spentShares(): Map<Research, Double> {
        val tot = spent.values.sum()
        return spent.mapValues { it.value / max(1.0, tot) }
    }

    fun waitingShare(prefix: String): Double {
        val tot = blocked.values.sum()
        return blocked.filterKeys { it.startsWith(prefix) }.values.sum() / max(1.0, tot)
    }

    companion object {
        /** Roughly how long the lunar night lasts each cycle (seconds), for sizing batteries. */
        val NIGHT_SECONDS = (0 until 480).count { Daylight.isNight(it.toDouble()) }.toDouble()

        val PROFILES = listOf(
            Profile("Typical: all three subjects"),
            Profile("Keen: all three subjects, quick and accurate", cardsPerMinute = 1.6, accuracy = 0.9),
            Profile("Finding it hard: all three subjects", cardsPerMinute = 1.0, accuracy = 0.6),
            Profile("Mostly Shorts: one session a day plus Shorts", sessionsPerDay = 1, shortsPerDay = 40),
            Profile("Physics only", subjects = mapOf(Research.SPARKS to 1.0)),
            Profile("Computer Science only", subjects = mapOf(Research.BITS to 1.0)),
            Profile("Maths only", subjects = mapOf(Research.PROOFS to 1.0)),
        )
    }
}
