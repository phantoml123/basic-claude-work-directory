package com.scrollrevise.app.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The lunar day near the south pole, sped up. The sun circles low around the horizon and dips below
 * it for part of each cycle: solar panels stop and batteries have to carry the base.
 */
object Daylight {
    const val CYCLE_SECONDS = 480.0

    /** Sun height above the horizon in degrees (negative = night). */
    fun elevation(dayTime: Double): Double = 7.0 + 13.0 * sin(2 * PI * dayTime / CYCLE_SECONDS)

    /** Sun direction around the horizon in degrees. */
    fun azimuth(dayTime: Double): Double = 360.0 * dayTime / CYCLE_SECONDS

    /** How much sunlight solar panels get, 0 to 1. */
    fun solarFactor(dayTime: Double): Double = (elevation(dayTime) / 6.0).coerceIn(0.0, 1.0)

    fun isNight(dayTime: Double) = elevation(dayTime) < 0
}

/** The base's current flows, for the screen. */
data class Rates(
    val perSecond: Map<Res, Double> = emptyMap(),
    val powerMade: Double = 0.0,
    val powerUsed: Double = 0.0,
    /** 0..1: how much of the base is running (less than 1 when power runs out). */
    val powered: Double = 1.0,
)

/** The rules of the base. Pure logic (no Android), so it can be tested and run quickly. */
class GameEngine(val state: GameState) {
    var rates = Rates()
        private set

    // ---- what's allowed ----

    fun techOwned(id: String) = id in state.techs

    fun isUnlocked(type: BuildingType): Boolean =
        type.id == "lander" || MoonData.techs.any { it.unlocksBuilding == type.id && it.id in state.techs }

    fun techAvailable(t: Tech) = t.id !in state.techs && t.requires.all { it in state.techs }

    fun canAfford(cost: Cost): Boolean =
        (cost.research == null || state.research.getValue(cost.research) >= cost.amount - 1e-9) &&
            cost.resources.all { (r, n) -> state.resources.getValue(r) >= n - 1e-9 }

    private fun pay(cost: Cost) {
        cost.research?.let { state.research[it] = state.research.getValue(it) - cost.amount }
        cost.resources.forEach { (r, n) -> state.resources[r] = state.resources.getValue(r) - n }
    }

    fun inGrid(x: Int, y: Int): Boolean {
        val k = state.gridSize / 2
        return abs(x) <= k && abs(y) <= k
    }

    fun buildingAt(x: Int, y: Int) = state.buildings.firstOrNull { it.x == x && it.y == y }

    // ---- actions (each returns null on success, or why it can't be done) ----

    fun build(typeId: String, x: Int, y: Int): String? {
        val type = MoonData.building(typeId)
        return when {
            !isUnlocked(type) -> "Research it first."
            type.unique && state.buildings.any { it.type == typeId } -> "You only get one ${type.name}."
            !inGrid(x, y) -> "That's outside your base."
            buildingAt(x, y) != null -> "Something's already there."
            !canAfford(type.cost) -> "Not enough yet."
            else -> {
                pay(type.cost)
                state.buildings += Placed(state.nextId++, typeId, x, y)
                null
            }
        }
    }

    fun upgradeCost(p: Placed): Cost? {
        val type = MoonData.building(p.type)
        return if (p.level >= type.maxLevel) null else type.upgradeCost(p.level + 1)
    }

    fun upgrade(p: Placed): String? {
        val cost = upgradeCost(p) ?: return "It's fully upgraded."
        if (!canAfford(cost)) return "Not enough yet."
        pay(cost)
        p.level++
        return null
    }

    /** Remove a building, getting half its resources back (research isn't refunded). */
    fun demolish(p: Placed): String? {
        if (p.type == "lander") return "You can't remove the lander."
        val type = MoonData.building(p.type)
        type.cost.resources.forEach { (r, n) -> add(r, n * 0.5) }
        state.buildings.remove(p)
        return null
    }

    /** Move a building to an empty tile (free). */
    fun move(p: Placed, x: Int, y: Int): String? {
        if (!inGrid(x, y)) return "That's outside your base."
        if (buildingAt(x, y) != null) return "Something's already there."
        val i = state.buildings.indexOf(p)
        state.buildings[i] = p.copy(x = x, y = y)
        return null
    }

    fun research(t: Tech): String? {
        if (!techAvailable(t)) return "Not available yet."
        if (!canAfford(t.cost)) return "Not enough yet."
        pay(t.cost)
        state.techs += t.id
        t.gridSize?.let { state.gridSize = max(state.gridSize, it) }
        return null
    }

    // ---- rewards ----

    fun addResearch(r: Research, amount: Double) {
        state.research[r] = state.research.getValue(r) + amount
        state.earned[r] = state.earned.getValue(r) + amount
    }

    /** +10% per Research Lab level. */
    fun researchMultiplier(): Double =
        1.0 + state.buildings.sumOf { MoonData.building(it.type).researchBonus * it.level }

    fun overclocked(now: Long) = state.overclockUntil > now

    /** A right answer: boost production for a while (stacking up to a limit). */
    fun addOverclock(now: Long) {
        state.overclockUntil = min(max(state.overclockUntil, now) + OVERCLOCK_PER_ANSWER_MS, now + OVERCLOCK_MAX_MS)
    }

    /** Every [CRATE_EVERY] right answers, a supply crate. Returns what was in it, or null. */
    fun countCorrect(): Map<Res, Double>? {
        state.correctSinceCrate++
        if (state.correctSinceCrate < CRATE_EVERY) return null
        state.correctSinceCrate = 0
        // A minute and a half of what you make now, with a sensible minimum.
        val contents = Res.entries.associateWith { r ->
            max(if (r == Res.REGOLITH) 40.0 else 15.0, (rates.perSecond[r] ?: 0.0).coerceAtLeast(0.0) * 90)
        }.filterKeys { r -> r == Res.REGOLITH || state.buildings.any { r in MoonData.building(it.type).produces } }
        contents.forEach { (r, n) -> add(r, n) }
        return contents
    }

    // ---- simulation ----

    fun storageCap(): Double = MoonData.BASE_STORAGE + state.buildings.sumOf {
        val t = MoonData.building(it.type)
        t.storage * BuildingType.levelFactor(it.level) * (1 + typeBonus(it.type))
    }

    fun batteryCap(): Double = 20.0 + state.buildings.sumOf {
        MoonData.building(it.type).batteryCapacity * BuildingType.levelFactor(it.level)
    }

    private fun add(r: Res, n: Double) {
        state.resources[r] = min(storageCap(), state.resources.getValue(r) + n)
    }

    private fun globalBonus() = 1.0 + MoonData.techs.filter { it.id in state.techs }.sumOf { it.productionBonus }

    private fun typeBonus(type: String) = MoonData.techs.filter { it.id in state.techs && it.buildingBonus?.first == type }
        .sumOf { it.buildingBonus!!.second }

    /**
     * Run the base for [dt] seconds. [speed] scales everything (0.5 while you're away), and
     * [now] is the wall clock, for the overclock boost.
     */
    fun tick(dt: Double, now: Long, speed: Double = 1.0) {
        state.dayTime = (state.dayTime + dt) % Daylight.CYCLE_SECONDS
        val sun = Daylight.solarFactor(state.dayTime)
        val boost = (if (overclocked(now)) OVERCLOCK_FACTOR else 1.0) * globalBonus() * speed

        // Power: what's made against what's wanted; batteries cover the gap.
        var made = 0.0
        var wanted = 0.0
        for (p in state.buildings) {
            val t = MoonData.building(p.type)
            val f = BuildingType.levelFactor(p.level)
            if (t.power > 0) made += t.power * f * (if (t.solar) sun else 1.0)
            if (t.power < 0) wanted += -t.power * f
        }
        val cap = batteryCap()
        var powered = 1.0
        val net = (made - wanted) * dt
        if (net >= 0) {
            state.battery = min(cap, state.battery + net)
        } else if (state.battery >= -net) {
            state.battery += net
        } else {
            powered = if (wanted > 0) ((made * dt + state.battery) / (wanted * dt)).coerceIn(0.0, 1.0) else 1.0
            state.battery = 0.0
        }
        state.battery = state.battery.coerceIn(0.0, cap)

        // Production: simple producers first, then converters, which need their inputs.
        val flow = Res.entries.associateWith { 0.0 }.toMutableMap()
        val storage = storageCap()
        val ordered = state.buildings.sortedBy { MoonData.building(it.type).consumes.size }
        for (p in ordered) {
            val t = MoonData.building(p.type)
            if (t.produces.isEmpty()) continue
            val needsPower = t.power < 0
            var rate = BuildingType.levelFactor(p.level) * boost * (1 + typeBonus(p.type)) * (if (needsPower) powered else 1.0)
            // Converters slow down when their inputs run short.
            for ((r, n) in t.consumes) {
                val need = n * rate * dt
                if (need > 0) rate *= min(1.0, state.resources.getValue(r) / need)
            }
            for ((r, n) in t.consumes) {
                val used = n * rate * dt
                state.resources[r] = state.resources.getValue(r) - used
                flow[r] = flow.getValue(r) - used / dt
            }
            for ((r, n) in t.produces) {
                val before = state.resources.getValue(r)
                state.resources[r] = min(storage, before + n * rate * dt)
                flow[r] = flow.getValue(r) + (state.resources.getValue(r) - before) / dt
            }
        }
        rates = Rates(flow, made, wanted, powered)
    }

    /** Catch up on time away: half speed, at most [OFFLINE_MAX_SECONDS]. Returns what was gained. */
    fun catchUp(secondsAway: Double, now: Long): Map<Res, Double> {
        val before = state.resources.toMap()
        var left = min(secondsAway, OFFLINE_MAX_SECONDS)
        while (left > 0) {
            val step = min(5.0, left)
            tick(step, now, speed = OFFLINE_SPEED)
            left -= step
        }
        return Res.entries.associateWith { state.resources.getValue(it) - before.getValue(it) }.filterValues { it > 0.5 }
    }

    companion object {
        const val OVERCLOCK_FACTOR = 1.5
        const val OVERCLOCK_PER_ANSWER_MS = 30_000L
        const val OVERCLOCK_MAX_MS = 10 * 60_000L
        const val CRATE_EVERY = 10
        const val OFFLINE_SPEED = 0.5
        const val OFFLINE_MAX_SECONDS = 2 * 3600.0
    }
}
