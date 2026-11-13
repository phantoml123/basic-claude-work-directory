package com.scrollrevise.app.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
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
    fun elevation(dayTime: Double): Double = 9.0 + 13.0 * sin(2 * PI * dayTime / CYCLE_SECONDS)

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

/** Where a drone is: tile coordinates, height above the ground, and whether it's carrying a load. */
data class DronePose(val x: Double, val y: Double, val altitude: Double, val heading: Double, val loaded: Boolean)

/** The rules of the base. Pure logic (no Android), so it can be tested and simulated quickly. */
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

    fun buildingAt(x: Int, y: Int) = state.buildings.firstOrNull { it.covers(x, y) }

    /** Can a [type] (turned if [rotated]) go with its corner at (x, y)? Null if so, else why not. */
    fun placementProblem(type: BuildingType, x: Int, y: Int, rotated: Boolean, ignore: Placed? = null): String? {
        val w = if (rotated) type.h else type.w
        val h = if (rotated) type.w else type.h
        for (tx in x until x + w) for (ty in y until y + h) {
            if (!inGrid(tx, ty)) return "It doesn't fit inside your base there."
            val other = buildingAt(tx, ty)
            if (other != null && other !== ignore) return "Something's in the way."
        }
        return null
    }

    // ---- actions (each returns null on success, or why it can't be done) ----

    /** What the next one of [type] costs (each extra copy costs more). */
    fun buildCost(type: BuildingType): Cost = type.buildCost(state.buildings.count { it.type == type.id })

    fun build(typeId: String, x: Int, y: Int, rotated: Boolean = false): String? {
        val type = MoonData.building(typeId)
        placementProblem(type, x, y, rotated)?.let { return it }
        val cost = buildCost(type)
        return when {
            !isUnlocked(type) -> "Research it first."
            type.unique && state.buildings.any { it.type == typeId } -> "You only get one ${type.name}."
            !canAfford(cost) -> "Not enough yet."
            else -> {
                pay(cost)
                val p = Placed(state.nextId++, typeId, x, y, rotated = rotated)
                state.buildings += p
                // A new Drone Bay comes with its first drone.
                if (type.droneSlots > 0) state.drones += Drone(state.nextId++, p.id, defaultTarget())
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
        val type = MoonData.building(p.type)
        if (type.isProject && p.level >= type.maxLevel) state.regionComplete = true
        return null
    }

    /** Remove a building, getting half its resources back (research isn't refunded). */
    fun demolish(p: Placed): String? {
        val type = MoonData.building(p.type)
        if (p.type == "lander") return "You can't remove the lander."
        if (type.isProject) return "The Mass Driver is too important to take down."
        type.cost.resources.forEach { (r, n) -> add(r, n * 0.5) }
        state.buildings.remove(p)
        state.drones.removeAll { it.bayId == p.id }
        return null
    }

    /** Move (and maybe turn) a building to free tiles (free of charge). */
    fun move(p: Placed, x: Int, y: Int, rotated: Boolean = p.rotated): String? {
        placementProblem(MoonData.building(p.type), x, y, rotated, ignore = p)?.let { return it }
        val i = state.buildings.indexOf(p)
        state.buildings[i] = p.copy(x = x, y = y, rotated = rotated)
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

    // ---- swapping research ----

    /**
     * Swap [amount] of one research for a third as much of another: never a dead end if you've only
     * been revising one subject, but revising all three is three times better.
     */
    fun exchange(from: Research, to: Research, amount: Double): String? {
        if (from == to || amount <= 0) return "Pick two different kinds."
        if (state.research.getValue(from) < amount - 1e-9) return "Not enough ${from.label}."
        state.research[from] = state.research.getValue(from) - amount
        state.research[to] = state.research.getValue(to) + amount / EXCHANGE_RATE
        return null
    }

    // ---- drones ----

    private fun techs() = MoonData.techs.filter { it.id in state.techs }

    fun droneSlots(bay: Placed): Int {
        val t = MoonData.building(bay.type)
        return if (t.droneSlots == 0) 0 else t.droneSlots + (bay.level - 1) + techs().sumOf { it.extraDroneSlots }
    }

    fun dronesOf(bay: Placed) = state.drones.filter { it.bayId == bay.id }

    fun nextDroneCost(): Cost = MoonData.droneCost(state.drones.size)

    fun buyDrone(bay: Placed): String? {
        if (dronesOf(bay).size >= droneSlots(bay)) return "This bay is full: upgrade it for more room."
        val cost = nextDroneCost()
        if (!canAfford(cost)) return "Not enough yet."
        pay(cost)
        state.drones += Drone(state.nextId++, bay.id, defaultTarget())
        return null
    }

    /** Send a drone to a site (or null to park it). */
    fun setTarget(d: Drone, depositId: String?) {
        d.target = depositId?.takeIf { id -> visibleDeposits().any { it.id == id } && !exhausted(MoonData.deposit(id)) }
        d.t = 0.0
    }

    fun observatoryLevel() = state.buildings.filter { it.type == "observatory" }.maxOfOrNull { it.level } ?: 0

    fun visibleDeposits() = MoonData.deposits.filter { it.observatory <= observatoryLevel() }

    fun exhausted(d: Deposit) = d.total != null && (state.mined[d.id] ?: 0.0) >= d.total - 1e-6

    fun remaining(d: Deposit): Double? = d.total?.let { max(0.0, it - (state.mined[d.id] ?: 0.0)) }

    private fun defaultTarget(): String? {
        // Go where the base is shortest of something.
        val sites = visibleDeposits().filter { !exhausted(it) }
        return sites.minByOrNull { state.resources.getValue(it.resource) / it.richness }?.id
    }

    fun droneCargo(): Double =
        MoonData.DRONE_CARGO * (1 + techs().sumOf { it.droneCargoBonus }) *
            (1 + state.buildings.sumOf { MoonData.building(it.type).cargoBonus * it.level })

    fun droneSpeed(): Double = MoonData.DRONE_SPEED * (1 + techs().sumOf { it.droneSpeedBonus })

    private fun bayOf(d: Drone) = state.buildings.firstOrNull { it.id == d.bayId }

    /** Seconds for one leg of the flight, and for the whole round trip. */
    fun trip(d: Drone): Pair<Double, Double>? {
        val bay = bayOf(d) ?: return null
        val site = d.target?.let(MoonData::deposit) ?: return null
        val leg = hypot(site.x - bay.centreX, site.y - bay.centreY) / droneSpeed()
        return leg to (2 * leg + MoonData.DRONE_LOAD_SECONDS)
    }

    /** What one load from [site] brings back. */
    fun load(site: Deposit): Double = droneCargo() * site.richness

    /** Where a drone is right now, for drawing it. */
    fun pose(d: Drone): DronePose? {
        val bay = bayOf(d) ?: return null
        val homeX = bay.centreX
        val homeY = bay.centreY
        val site = d.target?.let(MoonData::deposit)
        val trip = trip(d)
        if (site == null || trip == null) return DronePose(homeX, homeY, 0.32, 0.0, false)
        val (leg, total) = trip
        val t = d.t.coerceIn(0.0, total)
        val headingOut = kotlin.math.atan2(site.y - homeY, site.x - homeX)
        fun along(u: Double, fromX: Double, fromY: Double, toX: Double, toY: Double, loaded: Boolean, heading: Double): DronePose {
            val e = u * u * (3 - 2 * u)
            return DronePose(fromX + (toX - fromX) * e, fromY + (toY - fromY) * e, 0.32 + 1.9 * sin(PI * u), heading, loaded)
        }
        return when {
            t < leg -> along(t / leg, homeX, homeY, site.x, site.y, false, headingOut)
            t < leg + MoonData.DRONE_LOAD_SECONDS -> DronePose(site.x, site.y, 0.5 + 0.08 * sin(t * 5), headingOut, true)
            else -> along((t - leg - MoonData.DRONE_LOAD_SECONDS) / leg, site.x, site.y, homeX, homeY, true, headingOut + PI)
        }
    }

    // ---- rewards ----

    fun addResearch(r: Research, amount: Double) {
        state.research[r] = state.research.getValue(r) + amount
        state.earned[r] = state.earned.getValue(r) + amount
    }

    /** +10% per Research Lab level. */
    fun researchMultiplier(): Double =
        1.0 + state.buildings.sumOf { MoonData.building(it.type).researchBonus * it.level } + techs().sumOf { it.researchBonus }

    fun overclocked(now: Long) = state.overclockUntil > now

    /** A right answer: boost production for a while (stacking up to a limit). */
    fun addOverclock(now: Long) {
        state.overclockUntil = min(max(state.overclockUntil, now) + OVERCLOCK_PER_ANSWER_MS, now + OVERCLOCK_MAX_MS)
    }

    /**
     * Every [CRATE_EVERY] right answers, a supply crate. It always has some of each basic resource, so
     * you can keep building whichever subject you're revising. Returns what was in it, or null.
     */
    fun countCorrect(): Map<Res, Double>? {
        state.correctSinceCrate++
        if (state.correctSinceCrate < CRATE_EVERY) return null
        state.correctSinceCrate = 0
        val scale = 1.0 + state.techs.size / 4.0
        val minimum = mapOf(Res.REGOLITH to 40.0, Res.ICE to 10.0, Res.WATER to 10.0, Res.METAL to 12.0)
        val contents = minimum.mapValues { (r, n) -> max(n * scale, (rates.perSecond[r] ?: 0.0).coerceAtLeast(0.0) * 60) }
        contents.forEach { (r, n) -> add(r, n) }
        return contents
    }

    // ---- simulation ----

    fun storageCap(): Double = MoonData.BASE_STORAGE + state.buildings.sumOf {
        val t = MoonData.building(it.type)
        t.storage * BuildingType.levelFactor(it.level) * (1 + typeBonus(it.type))
    }

    fun batteryCap(): Double = 20.0 + state.buildings.sumOf {
        MoonData.building(it.type).batteryCapacity * BuildingType.levelFactor(it.level) * (1 + typeBonus(it.type))
    }

    /** How much of its power a building actually draws (Smart Grid saves some). */
    fun powerUseFactor(): Double = (1 - techs().sumOf { it.powerSaving }).coerceAtLeast(0.2)

    private fun add(r: Res, n: Double) {
        state.resources[r] = min(storageCap(), state.resources.getValue(r) + n)
    }

    fun globalBonus() = 1.0 + techs().sumOf { it.productionBonus }

    fun typeBonus(type: String) = techs().filter { it.buildingBonus?.first == type }.sumOf { it.buildingBonus!!.second }

    /**
     * Run the base for [dt] seconds. [speed] scales everything (0.5 while you're away), and
     * [now] is the wall clock, for the overclock boost.
     */
    fun tick(dt: Double, now: Long, speed: Double = 1.0) {
        state.dayTime = (state.dayTime + dt) % Daylight.CYCLE_SECONDS
        val sun = Daylight.solarFactor(state.dayTime)
        val boost = (if (overclocked(now)) OVERCLOCK_FACTOR else 1.0) * globalBonus() * speed
        val flow = Res.entries.associateWith { 0.0 }.toMutableMap()

        // Power: what's made against what's wanted; batteries cover the gap. Fuelled generators
        // (fusion) burn their fuel as they go.
        var made = 0.0
        var wanted = 0.0
        for (p in state.buildings) {
            val t = MoonData.building(p.type)
            val f = BuildingType.levelFactor(p.level) * (1 + typeBonus(p.type))
            if (t.power > 0) {
                var fuel = 1.0
                for ((r, n) in t.consumes) {
                    val need = n * f * dt * speed
                    if (need > 0) fuel = min(fuel, state.resources.getValue(r) / need)
                }
                for ((r, n) in t.consumes) {
                    val used = n * f * dt * speed * fuel
                    state.resources[r] = state.resources.getValue(r) - used
                    flow[r] = flow.getValue(r) - used / dt
                }
                made += t.power * f * fuel * (if (t.solar) sun else 1.0)
            }
            if (t.power < 0) wanted += -t.power * BuildingType.levelFactor(p.level) * powerUseFactor()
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
        val storage = storageCap()
        val ordered = state.buildings.sortedBy { MoonData.building(it.type).consumes.size }
        for (p in ordered) {
            val t = MoonData.building(p.type)
            if (t.produces.isEmpty()) continue
            val needsPower = t.power < 0
            var rate = BuildingType.levelFactor(p.level) * boost * (1 + typeBonus(p.type)) * (if (needsPower) powered else 1.0)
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

        // Drones fly their rounds (slower if their bay is short of power) and unload at the bay.
        for (d in state.drones) {
            val site = d.target?.let(MoonData::deposit) ?: continue
            if (exhausted(site)) {
                d.target = null
                continue
            }
            val total = trip(d)?.second ?: continue
            d.t += dt * powered * speed * (if (overclocked(now)) OVERCLOCK_FACTOR else 1.0)
            while (d.t >= total) {
                d.t -= total
                var amount = load(site)
                remaining(site)?.let { amount = min(amount, it) }
                if (site.total != null) state.mined[site.id] = (state.mined[site.id] ?: 0.0) + amount
                val before = state.resources.getValue(site.resource)
                add(site.resource, amount)
                flow[site.resource] = flow.getValue(site.resource) + (state.resources.getValue(site.resource) - before) / max(dt, total)
                if (exhausted(site)) {
                    d.target = null
                    break
                }
            }
        }
        rates = Rates(flow, made, wanted, powered)
    }

    /** Average resources per second the drones bring in (for the screen). */
    fun droneRates(): Map<Res, Double> {
        val out = HashMap<Res, Double>()
        for (d in state.drones) {
            val site = d.target?.let(MoonData::deposit) ?: continue
            val total = trip(d)?.second ?: continue
            out[site.resource] = (out[site.resource] ?: 0.0) + load(site) / total
        }
        return out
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
        /** How many of one research make one of another in an exchange. */
        const val EXCHANGE_RATE = 3.0
        const val OVERCLOCK_FACTOR = 1.5
        const val OVERCLOCK_PER_ANSWER_MS = 30_000L
        const val OVERCLOCK_MAX_MS = 10 * 60_000L
        const val CRATE_EVERY = 10
        const val OFFLINE_SPEED = 0.5
        const val OFFLINE_MAX_SECONDS = 2 * 3600.0
    }
}
