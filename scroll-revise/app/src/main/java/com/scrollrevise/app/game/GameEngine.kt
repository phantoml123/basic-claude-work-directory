package com.scrollrevise.app.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The Moon's day (kept for code that only cares about the Moon). See [Light] for every world's. */
object Daylight {
    val MOON = Worlds.MOON.light
    val CYCLE_SECONDS get() = MOON.cycleSeconds
    fun elevation(dayTime: Double) = MOON.elevation(dayTime)
    fun azimuth(dayTime: Double) = MOON.azimuth(dayTime)
    fun solarFactor(dayTime: Double) = MOON.solarFactor(dayTime)
    fun isNight(dayTime: Double) = MOON.isNight(dayTime)
}

/** A world's current flows, for the screen. */
data class Rates(
    val perSecond: Map<Res, Double> = emptyMap(),
    val powerMade: Double = 0.0,
    val powerUsed: Double = 0.0,
    /** 0..1: how much of the power wanted was supplied. */
    val powered: Double = 1.0,
    /** Buildings switched off for lack of power. */
    val switchedOff: Int = 0,
    /** Mercury: heat coming in and being shed per second, and how fast the base is working (1 = full speed). */
    val heatIn: Double = 0.0,
    val heatOut: Double = 0.0,
    val speed: Double = 1.0,
    /** Ceres: how much of each resource is boiling off per second. */
    val boilOff: Map<Res, Double> = emptyMap(),
)

/** Where a drone is: ground position (metres), height above the ground, which way it faces, and whether it's at work. */
data class DronePose(val x: Double, val y: Double, val altitude: Double, val heading: Double, val working: Boolean)

/** A storm front just hit: how many drones it caught out and arrays it scoured ([n] counts fronts, to show each once). */
data class StormNews(val drones: Int, val arrays: Int, val n: Int)

/** A warning from the Weather Relay: [what] reaches [world] in [inSeconds] and lasts about [lasts]. */
data class Forecast(val world: String, val what: String, val inSeconds: Double, val lasts: Double)

/**
 * The rules of one world's base: building, power, production and drones. Research comes from the
 * shared pool in [game]; everything physical belongs to this world ([state]).
 * Pure logic (no Android), so it can be tested and simulated quickly.
 */
class WorldEngine(val def: WorldDef, val state: WorldState, private val sys: GameEngine) {
    /** The whole game this world is part of (for what's flying between worlds). */
    internal val engine: GameEngine get() = sys

    private val game get() = sys.game

    private val flowRates = java.util.EnumMap<Res, Double>(Res::class.java).apply {
        for (r in Res.entries) put(r, GameEngine.flowRate(def.id, r))
    }

    /** How fast [r] flows here ([GameEngine.FLOW_RATES]): what's made and used, drone loads and fuel burned. */
    fun rateOf(r: Res): Double = flowRates.getValue(r)
    var rates = Rates()
        private set

    /** Power going into the Olympus Data Core's charge, per second (Mars only). */
    var aiIntake = 0.0
        private set

    // ---- what's allowed ----

    fun techOwned(id: String) = id in state.techs

    fun allowed(type: BuildingType) = type.id in def.buildings

    fun isUnlocked(type: BuildingType): Boolean =
        allowed(type) && def.techs.any { it.unlocksBuilding == type.id && it.id in state.techs }

    fun techAvailable(t: Tech) = t.id !in state.techs && t.requires.all { it in state.techs }

    fun canAfford(cost: Cost): Boolean =
        (cost.research == null || game.research.getValue(cost.research) >= cost.amount - 1e-9) &&
            cost.resources.all { (r, n) -> state.resources.getValue(r) >= n - 1e-9 }

    internal fun pay(cost: Cost) {
        cost.research?.let { game.research[it] = game.research.getValue(it) - cost.amount }
        cost.resources.forEach { (r, n) -> state.resources[r] = state.resources.getValue(r) - n }
    }

    /** Is the point (x, y) inside the base's circle? */
    fun inBase(x: Double, y: Double) = hypot(x, y) <= state.radius

    /** The building whose footprint is at (x, y), if any. */
    fun buildingAt(x: Double, y: Double) = state.buildings.lastOrNull { it.covers(x, y) }

    /** Can a [type] go with its centre at (x, y), turned by [angle]? Null if so, else why not. */
    fun placementProblem(type: BuildingType, x: Double, y: Double, angle: Double, ignore: Placed? = null): String? {
        if (sys.areaPlacement) return if (roomByArea(type, ignore)) null else "There's no room left in your base."
        if (!Placement.inside(type.shape, x, y, angle, state.radius)) return "It doesn't fit inside your base there."
        if (state.buildings.any { it !== ignore && Placement.overlaps(type.shape, x, y, angle, it.shape, it.x, it.y, it.angle) }) {
            return "Something's in the way."
        }
        return null
    }

    /** The nearest free spot for a [type] (turned by [angle]) to (nearX, nearY), or null if there's no room anywhere. */
    fun freeSpot(type: BuildingType, angle: Double = 0.0, nearX: Double = 0.0, nearY: Double = 0.0): Pair<Double, Double>? =
        if (sys.areaPlacement) spotByArea(type, state.buildings)
        else Placement.freeSpot(type.shape, state.radius, state.buildings, angle, nearX, nearY)

    /**
     * Simulations only ([GameEngine.areaPlacement]): does [type] fit, by area alone? It does while every footprint
     * together (besides [ignore]) stays within the share of the circle real placement manages to fill ([GameEngine.packing]).
     */
    fun roomByArea(type: BuildingType, ignore: Placed? = null, others: List<Placed> = state.buildings): Boolean =
        type.shape.reach <= state.radius &&
            others.filter { it !== ignore }.sumOf { it.shape.area } + type.shape.area <= GameEngine.packing(state.radius) * PI * state.radius * state.radius

    /**
     * Simulations only: where the next building goes when placing by area, if it fits. Buildings spread over the circle
     * on a sunflower spiral (no overlap checks), so drones still fly realistic distances between them.
     */
    fun spotByArea(type: BuildingType, others: List<Placed>): Pair<Double, Double>? {
        if (!roomByArea(type, others = others)) return null
        val k = others.size
        val used = (others.sumOf { it.shape.area } + type.shape.area) / (GameEngine.packing(state.radius) * PI * state.radius * state.radius)
        val r = (state.radius - type.shape.reach).coerceAtLeast(0.0) * kotlin.math.sqrt(used.coerceIn(0.0, 1.0))
        val a = k * 2.399963229728653
        return r * cos(a) to r * sin(a)
    }

    // ---- actions (each returns null on success, or why it can't be done) ----

    /** What the next one of [type] costs here (each extra copy costs more). */
    fun buildCost(type: BuildingType): Cost =
        sys.lighter(def.costHere(type.buildCost(state.buildings.count { it.type == type.id })))

    fun build(typeId: String, x: Double, y: Double, angle: Double = 0.0): String? {
        val type = MoonData.building(typeId)
        if (!allowed(type)) return "You can't build that on ${def.name}."
        placementProblem(type, x, y, angle)?.let { return it }
        val cost = buildCost(type)
        return when {
            !isUnlocked(type) -> "Research it first."
            type.unique && state.buildings.any { it.type == typeId } -> "You only get one ${type.name}."
            !canAfford(cost) -> "Not enough yet."
            else -> {
                pay(cost)
                val p = Placed(game.newId(), typeId, x, y, angle = angle)
                state.buildings += p
                // A new Drone Bay comes with its first drone.
                if (type.droneSlots > 0) state.drones += Drone(game.newId(), p.id)
                null
            }
        }
    }

    fun upgradeCost(p: Placed): Cost? {
        val type = MoonData.building(p.type)
        if (p.level >= type.maxLevel) return null
        val cost = sys.lighter(def.costHere(type.upgradeCost(p.level + 1)))
        // The final level also takes epic material: the epic of the subject it's paid in.
        val epic = cost.research?.epic
        return if (isFinalStep(p) && epic != null) cost.copy(resources = cost.resources + (epic to GameEngine.FINAL_EPIC)) else cost
    }

    /** The next upgrade is [p]'s last: it takes epic material and brings its final ability ([Specs.final]). */
    fun isFinalStep(p: Placed): Boolean {
        val type = MoonData.building(p.type)
        return !type.isProject && p.level + 1 == type.maxLevel && Specs.final(p.type) != null
    }

    // ---- one building's numbers (its level, the techs that help its kind, and its specialisations) ----

    fun specsOf(p: Placed): List<Spec> = p.specs.mapNotNull { Specs.get(p.type, it) }

    private inline fun spec(p: Placed, f: (Spec) -> Double) = p.specs.fold(1.0) { a, id -> Specs.get(p.type, id)?.let { a * f(it) } ?: a }

    /** How much more it does than a level 1 one: its level, its kind's techs and its specialisations. */
    fun outputFactor(p: Placed) = BuildingType.levelFactor(p.level) * (1 + typeBonus(p.type)) * spec(p) { it.output }

    /** What it makes of [r] per second at full speed. */
    fun makes(p: Placed, r: Res): Double = (MoonData.building(p.type).produces[r] ?: 0.0) * outputFactor(p) * rateOf(r) *
        p.specs.fold(1.0) { a, id -> Specs.get(p.type, id)?.boost?.takeIf { it.first == r }?.let { a * it.second } ?: a }

    /** What it uses up of [r] per second at full speed. */
    fun uses(p: Placed, r: Res): Double {
        val t = MoonData.building(p.type)
        // A converter's inputs keep pace with what it makes.
        val pace = t.produces.keys.firstOrNull()?.let(::rateOf) ?: 1.0
        return (t.consumes[r] ?: 0.0) * outputFactor(p) * pace * spec(p) { it.inputs }
    }

    /** Fuel a generator burns for each unit of power, after its specialisations. */
    fun fuelUseOf(p: Placed, r: Res) = rateOf(r) * spec(p) { it.inputs }

    fun storageOf(p: Placed) = MoonData.building(p.type).storage * outputFactor(p) * GameEngine.STORAGE_SCALE
    fun batteryOf(p: Placed) = MoonData.building(p.type).batteryCapacity * outputFactor(p)
    fun coolingOf(p: Placed) = MoonData.building(p.type).cooling * outputFactor(p)
    fun heatBufferOf(p: Placed) = MoonData.building(p.type).heatBuffer * BuildingType.levelFactor(p.level) * spec(p) { it.output }
    fun vaultOf(p: Placed) = MoonData.building(p.type).vault * outputFactor(p)
    fun liftOf(p: Placed) = MoonData.building(p.type).lift * outputFactor(p)
    /** What it weighs (Venus): bigger and upgraded buildings weigh more; Lift Cells don't count. */
    fun weightOf(p: Placed): Double = if (MoonData.building(p.type).lift > 0) 0.0 else
        p.shape.area * (1 + 0.8 * (p.level - 1)) * spec(p) { it.weight }

    /** How fast it wears, against the usual. */
    fun wearOf(p: Placed) = MoonData.building(p.type).wearFactor * spec(p) { it.wear }

    /** Its special effect, against the usual (a lab's speed-up, a turret's aim). */
    fun effectOf(p: Placed) = spec(p) { it.effect }

    /** The power it draws when it's running normally (not a project, a transmitter, or the Mass Driver mid-launch). */
    fun powerUseOf(p: Placed): Double {
        val t = MoonData.building(p.type)
        if (!t.isConsumer || t.isProject) return 0.0
        return -t.power * BuildingType.powerFactor(p.level) * powerUseFactor() * spec(p) { it.power } * workPace(t)
    }

    /**
     * A building that makes materials works at the pace they flow here ([rateOf]), so it draws less power than its
     * listed number: the square root of that pace (a drill making a twentieth draws about a fifth). Making materials
     * still costs power, more of it for each unit than the listed numbers.
     */
    private fun workPace(t: BuildingType): Double = t.produces.keys.firstOrNull()?.let { kotlin.math.sqrt(rateOf(it)) } ?: 1.0

    /** Extra drones or rockets its specialisations make room for. */
    fun extraSlots(p: Placed) = specsOf(p).sumOf { it.extra }

    /** The great project still compiling after its last stage (Mars): seconds left, or 0. */
    fun computeLeft(p: Placed): Double {
        val type = MoonData.building(p.type)
        val need = type.computeSeconds.getOrNull(p.level - 1) ?: return 0.0
        return max(0.0, need - state.projectCompute)
    }

    /** Upgrade [p]; at level 3 that needs [spec], one of the two specialisations on offer (see [Specs]). */
    fun upgrade(p: Placed, spec: String? = null): String? {
        val cost = upgradeCost(p) ?: return "It's fully upgraded."
        if (computeLeft(p) > 0) return "It's still compiling the last stage."
        val choices = Specs.choices(p.type, p.level + 1)
        val pick = if (choices.isEmpty()) null else choices.firstOrNull { it.id == spec } ?: return "Pick one of the two specialisations."
        if (!canAfford(cost)) return "Not enough yet."
        val final = isFinalStep(p)
        pay(cost)
        p.level++
        pick?.let { p.specs += it.id }
        if (final && Specs.FINAL !in p.specs) p.specs += Specs.FINAL
        val type = MoonData.building(p.type)
        if (type.isProject) {
            state.projectCompute = 0.0
            if (p.level >= type.maxLevel && type.computeSeconds.isEmpty()) state.capstoneDone = true
        }
        return null
    }

    /** Remove a building, getting half its resources back (research isn't refunded). */
    fun demolish(p: Placed): String? {
        val type = MoonData.building(p.type)
        if (type.isProject) return "The ${type.name} is too important to take down."
        type.cost.resources.forEach { (r, n) -> add(r, n * 0.5) }
        state.buildings.remove(p)
        state.drones.removeAll { it.bayId == p.id }
        game.beams.removeAll { (it.fromWorld == def.id && it.transmitterId == p.id) || (it.toWorld == def.id && it.receiverId == p.id) }
        return null
    }

    /** Move (and maybe turn) a building somewhere free (free of charge). */
    fun move(p: Placed, x: Double, y: Double, angle: Double = p.angle): String? {
        placementProblem(MoonData.building(p.type), x, y, angle, ignore = p)?.let { return it }
        val i = state.buildings.indexOf(p)
        state.buildings[i] = p.copy(x = x, y = y, angle = angle)
        return null
    }

    /** What a tech costs now (network research can make it cheaper). */
    fun techCost(t: Tech): Cost = sys.lighter(t.cost)

    fun research(t: Tech): String? {
        if (!techAvailable(t)) return "Not available yet."
        val cost = techCost(t)
        if (!canAfford(cost)) return "Not enough yet."
        pay(cost)
        state.techs += t.id
        t.radius?.let { state.radius = max(state.radius, it) }
        return null
    }

    // ---- drones ----

    /** The techs researched here (kept until another is researched: asked for many times a tick). */
    internal fun techs(): List<Tech> {
        if (techsSeen != state.techs.size) {
            techsCache = def.techs.filter { it.id in state.techs }
            techsSeen = state.techs.size
            typeBonuses.clear()
        }
        return techsCache
    }

    /** Each kind of building's bonus from the techs researched (worked out once per kind until another tech is researched). */
    private val typeBonuses = HashMap<String, Double>()
    private var techsCache: List<Tech> = emptyList()
    private var techsSeen = -1

    /**
     * How much of this world is done (0 to 1): its techs and its network research. The great project
     * opens the next world before this reaches 100%; the rest can be finished any time after.
     */
    fun completion(): Double {
        val lines = SystemUpgrade.all.filter { it.world == def.id }
        val total = def.techs.size + lines.sumOf { it.maxLevel }
        val done = state.techs.count { id -> def.techs.any { it.id == id } } + lines.sumOf { sys.upgradeLevel(it) }
        return if (total == 0) 1.0 else done.toDouble() / total
    }

    fun droneSlots(bay: Placed): Int {
        val t = MoonData.building(bay.type)
        return if (t.droneSlots == 0) 0 else t.droneSlots + (bay.level - 1) + techs().sumOf { it.extraDroneSlots } + extraSlots(bay)
    }

    fun dronesOf(bay: Placed) = state.drones.filter { it.bayId == bay.id }

    fun nextDroneCost(): Cost = sys.lighter(def.costHere(MoonData.droneCost(state.drones.size)))

    fun buyDrone(bay: Placed): String? {
        if (dronesOf(bay).size >= droneSlots(bay)) return "This bay is full: upgrade it for more room."
        val cost = nextDroneCost()
        if (!canAfford(cost)) return "Not enough yet."
        pay(cost)
        state.drones += Drone(game.newId(), bay.id)
        return null
    }

    fun droneSpeed(): Double = MoonData.DRONE_SPEED * (1 + techs().sumOf { it.droneSpeedBonus })

    internal fun bayOf(d: Drone) = state.buildings.firstOrNull { it.id == d.bayId }

    /** Can this drone work: not hurt, not called home, and its bay is working (it charges there)? */
    private fun droneReady(d: Drone) = d.hurt <= 0 && !d.recalled && bayOf(d)?.let { isWorking(it) } == true

    /** Condition per hour one drone from [bay] restores (its techs, network research and the bay's specialisation). */
    fun droneRepair(bay: Placed): Double =
        MoonData.DRONE_REPAIR * (1 + techs().sumOf { it.droneSpeedBonus } + sys.systemSum { it.droneRepair }) * spec(bay) { it.output }

    /** Condition per hour the drones out repairing restore (only those at their building, not still flying there). */
    fun repairCapacity(): Double = state.drones.filter { droneReady(it) && it.target != null && arrived(it) }
        .sumOf { d -> bayOf(d)?.let(::droneRepair) ?: 0.0 }

    /** Seconds for a drone to fly from its bay to its target. */
    private fun flight(d: Drone): Double {
        val bay = bayOf(d) ?: return 0.0
        val target = d.target?.let { id -> state.buildings.firstOrNull { it.id == id } } ?: return 0.0
        return hypot(target.x - bay.x, target.y - bay.y) / droneSpeed()
    }

    private fun arrived(d: Drone) = d.t >= flight(d)

    /** Send idle drones to the most worn buildings (one drone to each), and bring home those whose work is done. */
    private fun dispatchDrones(dt: Double) {
        val busy = HashSet<Int>()
        for (d in state.drones) {
            val target = d.target?.let { id -> state.buildings.firstOrNull { it.id == id } }
            if (target == null || !droneReady(d) || target.condition >= 0.999) {
                d.target = null
                d.t = 0.0
            } else busy += target.id
        }
        val needy = state.buildings.filter { it.condition < GameEngine.REPAIR_BELOW && it.id !in busy && canRepair(it) }
            .sortedBy { it.condition }.toMutableList()
        for (d in state.drones) {
            if (d.hurt > 0) d.hurt = max(0.0, d.hurt - dt)
            if (!droneReady(d)) continue
            if (d.target == null) {
                val next = needy.removeFirstOrNull() ?: continue
                d.target = next.id
                d.t = 0.0
            } else d.t += dt
        }
    }

    /** Drones only fix what the base can pay for: one metal for each point of a building's level. */
    private fun canRepair(p: Placed) = state.resources.getValue(Res.METAL) >= GameEngine.REPAIR_METAL * p.level * 0.05

    /**
     * Where a drone is, [ahead] seconds on from the last tick (the screen draws many frames between ticks, so it moves
     * the drone on smoothly rather than in jumps): resting on its bay, flying out, or hovering over a building it's fixing.
     */
    fun pose(d: Drone, ahead: Double = 0.0): DronePose? {
        val bay = bayOf(d) ?: return null
        val target = d.target?.let { id -> state.buildings.firstOrNull { it.id == id } }
        val restX = bay.x
        val restY = bay.y
        if (target == null || !droneReady(d)) return DronePose(restX, restY, 0.36, bay.angle, false)
        val leg = max(0.01, flight(d))
        val t = d.t + ahead
        val heading = kotlin.math.atan2(target.y - restY, target.x - restX)
        if (t < leg) {
            val u = (t / leg).coerceIn(0.0, 1.0)
            val e = u * u * (3 - 2 * u)
            return DronePose(restX + (target.x - restX) * e, restY + (target.y - restY) * e, 0.36 + 1.6 * sin(PI * u * 0.5 + PI * 0.25), heading, false)
        }
        // Circling slowly over the building it's fixing.
        val a = (t - leg) * 0.8 + d.id
        val r = 0.25 + 0.1 * target.shape.reach
        return DronePose(target.x + r * cos(a), target.y + r * sin(a), 1.1 + 0.06 * sin(t * 3), a + PI / 2, true)
    }

    /** Is production boosted by right answers right now? */
    fun overclocked(now: Long) = sys.overclocked(now)

    // ---- dust storms (Mars) ----

    /** Does this world have dust storms (so arrays can be folded and drones called home)? */
    fun hasStorms() = def.stormEvery > 0

    /** Drones out working, and ones called home that can be sent back out. */
    fun dronesOut() = state.drones.count { it.target != null }
    fun dronesParked() = state.drones.count { it.recalled }

    /** Call every drone home (they're safe from a storm at their bay); they stay in until sent back out. */
    fun recallDrones() {
        for (d in state.drones) {
            d.recalled = true
            d.target = null
            d.t = 0.0
        }
    }

    /** Let the drones called home go back to work. */
    fun sendDronesOut() {
        for (d in state.drones) d.recalled = false
    }

    /** Fold the Solar Arrays away for a storm (they make no power folded), or open them again. Takes [GameEngine.FOLD_SECONDS]. */
    fun setFolded(folded: Boolean) {
        state.foldArrays = folded
    }

    /**
     * A dust storm's front reaches the base: drones caught out flying are damaged (grounded for repairs), and Solar
     * Arrays left open are scoured. Folded arrays and drones at their bays are safe.
     */
    private fun stormFront() {
        var drones = 0
        for (d in state.drones) if (d.target != null && d.hurt <= 0) {
            d.hurt = GameEngine.DRONE_STORM_REPAIR
            d.t = 0.0
            drones++
        }
        var arrays = 0
        for (p in state.buildings) if (p.type == "solar" && state.fold < 0.999) {
            p.condition = max(0.0, p.condition - GameEngine.STORM_SCOUR * (1 - state.fold))
            arrays++
        }
        stormNews = StormNews(drones, arrays, ++stormFronts)
    }

    /** What the last storm front did (the screen shows it once). */
    var stormNews: StormNews? = null
        private set
    private var stormFronts = 0

    // ---- rockets ----

    /** Rockets this world's Launch Pads hold. */
    fun shipCapacity(): Int = state.buildings.filter { MoonData.building(it.type).padShips > 0 }
        .sumOf { MoonData.building(it.type).padShips + it.level - 1 + extraSlots(it) }

    /** Can rockets from other worlds come down here (a Landing Pad, or a Launch Pad)? */
    fun canReceiveRockets() = state.buildings.any { val t = MoonData.building(it.type); t.landing || t.padShips > 0 }

    /** Rockets busy on cargo routes, colony flights or asteroid runs from here. */
    fun shipsInUse(): Int = game.routes.count { it.from == def.id } + game.flights.count { it.from == def.id } +
        game.asteroidRuns.count { it.from == def.id }

    fun freeShips() = shipCapacity() - shipsInUse()

    /** Every system project payload launched so far (the 3D view shows each one leaving the Mass Driver). */
    fun launchesSoFar() = game.launchesTotal

    // ---- power ----

    /** Which buildings got power on the last tick. */
    var poweredIds: Set<Int> = emptySet()
        private set

    /**
     * How much of the last second or so each building has spent switched off for lack of power, 0..1. When there's only
     * just enough, a building can flick on and off from one moment to the next; this is what the screen goes by.
     */
    private val offShare = HashMap<Int, Double>()

    /** Off for lack of power most of the time lately (not just for a moment). */
    fun mostlyUnpowered(p: Placed) = (offShare[p.id] ?: 0.0) > 0.6

    /** Buildings that have been off for lack of power most of the time lately (steady, unlike a single tick's count). */
    fun offCount() = state.buildings.count { mostlyUnpowered(it) }

    /** Short of power some of the time: it runs, but not all the time. */
    fun partlyUnpowered(p: Placed) = (offShare[p.id] ?: 0.0) in 0.15..0.6

    /** Does this building have the power it needs? (Buildings that don't need power always do.) */
    fun isPowered(p: Placed) = demand(p) == 0.0 || p.id in poweredIds

    /** Is it working: powered, and not knocked out by a meteor? */
    fun isWorking(p: Placed) = p.damaged <= 0 && !p.paused && isPowered(p)

    private fun launching() = def.id == "moon" && game.projectActive && state.capstoneDone

    /** How much of its power a building actually draws (Smart Grid, Efficient Code save some). */
    fun powerUseFactor(): Double = GameEngine.powerUse(def.id) * (1 - techs().sumOf { it.powerSaving } - sys.systemSum { it.powerSaving }).coerceAtLeast(0.2)

    /** A transmitter's sending power, or a receiver's catching power (both grow with level; Helios boosts Mercury's). */
    fun beamCapacity(p: Placed): Double {
        val t = MoonData.building(p.type)
        if (t.beam == 0.0) return 0.0
        val helios = if (def.id == "mercury" && !t.receiver) 1 + 0.5 * sys.heliosStages() else 1.0
        return t.beam * BuildingType.levelFactor(p.level) * spec(p) { it.output } * helios
    }

    /** Power a building needs to run right now (0 for ones that don't use any). */
    fun demand(p: Placed): Double {
        if (p.damaged > 0 || p.paused) return 0.0
        val t = MoonData.building(p.type)
        if (t.beam > 0 && !t.receiver) return sys.beamLoad(def.id, p) // a transmitter uses what it sends
        if (!t.isConsumer) return 0.0
        // The Data Core draws its power while a stage compiles; after that it only takes spare power, into its charge.
        if (t.computeSeconds.isNotEmpty() && computeLeft(p) <= 0) return 0.0
        val base = if (p.type == "mass_driver" && launching()) MoonData.LAUNCH_POWER else -t.power
        val stage = if (t.computeSeconds.isNotEmpty()) p.level.toDouble() else BuildingType.powerFactor(p.level)
        return base * stage * powerUseFactor() * (if (t.isProject) 1.0 else spec(p) { it.power } * workPace(t))
    }

    /** What a generator can make at full output now. */
    fun output(p: Placed, sunNow: Double = def.solarNow(state.dayTime, state.age)): Double {
        if (p.damaged > 0 || p.paused) return 0.0
        val t = MoonData.building(p.type)
        if (t.receiver) return sys.beamIn[p.id] ?: 0.0
        if (!t.isGenerator) return 0.0
        val sun = when {
            !t.solar -> 1.0
            p.type == "solar" && def.inStorm(state.age) && techOwned("ma_dust") -> sunNow / def.stormSolar * 0.4
            else -> sunNow
        }
        val open = if (p.type == "solar" && hasStorms()) 1 - state.fold else 1.0
        return t.power * outputFactor(p) * sun * efficiency(p) * open
    }

    /** Priority buildings first, then each type's usual order, then oldest first. */
    val powerQueue: Comparator<Placed> = compareBy<Placed>({ !it.priority }, { MoonData.building(it.type).powerOrder }, { it.id })

    private class Supply(val free: Double, val dispatchable: Double, val generators: List<Pair<Placed, Double>>)

    /**
     * Free power (solar, fission, beams, finished system projects) and what fuelled generators could add
     * (limited by their fuel); fusion is burned before fuel cells, since helium-3 goes further than water.
     */
    private fun powerSupply(dtFuel: Double, sun: Double): Supply {
        var free = 0.0
        val gens = ArrayList<Pair<Placed, Double>>()
        for (p in state.buildings) {
            val t = MoonData.building(p.type)
            if (!t.isGenerator && !t.receiver) continue
            if (!t.dispatchable) {
                free += output(p, sun)
                continue
            }
            var cap = output(p, sun)
            for ((r, perPower) in t.fuelPerPower) {
                if (perPower > 0 && dtFuel > 0) cap = min(cap, state.resources.getValue(r) / (perPower * fuelUseOf(p, r) * dtFuel))
            }
            if (cap > 0) gens += p to cap
        }
        gens.sortBy { (p, _) -> if (p.type == "fusion") 0 else 1 }
        return Supply(free, gens.sumOf { it.second }, gens)
    }

    // ---- Mercury: heat ----

    /** Heat the base can soak up before it overheats. */
    fun heatBuffer(): Double = (def.heat?.buffer ?: 0.0) +
        state.buildings.sumOf { heatBufferOf(it) }

    /** Heat shed into space per second (radiators work better in the dark). */
    fun heatShed(dayTime: Double = state.dayTime): Double {
        val h = def.heat ?: return 0.0
        val dark = if (def.light.isNight(dayTime)) h.darkBoost else 1.0
        return h.baseShed + dark * state.buildings.sumOf { coolingOf(it) }
    }

    /** Heat the Sun pours into the buildings per second. */
    fun sunHeat(dayTime: Double = state.dayTime): Double {
        val h = def.heat ?: return 0.0
        val area = state.buildings.sumOf { it.shape.area }
        return h.sunPerTile * GameEngine.SUN_HEAT * def.light.solarFactor(dayTime) * area * (1 - techs().sumOf { it.sunShade }).coerceAtLeast(0.0)
    }

    /** Heat from the power the base uses at full speed (power beamed to another world doesn't count). */
    fun workHeat(): Double = state.buildings.filter { MoonData.building(it.type).beam == 0.0 && isWorking(it) }.sumOf { demand(it) }

    fun overheated() = def.heat != null && state.heat >= heatBuffer() - 1e-6 && rates.speed < 1.0

    // ---- Ceres: boil-off ----

    /** How much of each boiling resource the Cryo Vaults keep safe. */
    fun vaultCap(): Double = state.buildings.sumOf { vaultOf(it) }

    /** How long it takes for half of what's in the open to boil away, in seconds (null if nothing does here). */
    fun halfLife(): Double? = def.sublimation?.let {
        it.halfLifeSeconds / (1 - techs().sumOf { t -> t.sublimationCut }).coerceAtLeast(0.1)
    }

    fun boilsOff(r: Res) = def.sublimation?.resources?.contains(r) == true

    // ---- Ceres: meteors ----

    /** One turret's chance of shooting down a rock. */
    fun turretChance(p: Placed): Double {
        val t = MoonData.building(p.type)
        if (t.defence == 0.0) return 0.0
        return ((t.defence + 0.1 * (p.level - 1) + techs().sumOf { it.defenceBonus }) * effectOf(p)).coerceAtMost(0.95)
    }

    /** The chance a rock is stopped: 1 − (chance every working turret misses). */
    fun defenceChance(): Double = 1 - state.buildings.filter { isWorking(it) }.fold(1.0) { miss, p -> miss * (1 - turretChance(p)) }

    /**
     * What it costs to repair a building by hand: its wear (twice what the maintenance drones pay for the
     * same repair) plus, if a meteor knocked it out, getting it going again.
     */
    fun repairCost(p: Placed): Cost {
        val wear = (1 - p.condition).coerceAtLeast(0.0) * GameEngine.REPAIR_METAL * p.level * GameEngine.HAND_REPAIR
        val restart = if (p.damaged > 0) 15.0 * p.level else 0.0
        // Always at least 1 metal, rounded up: a repair is never free.
        return Cost(null, 0.0, mapOf(Res.METAL to kotlin.math.ceil(wear + restart).coerceAtLeast(1.0)))
    }

    /** Worth repairing: knocked out, or worn below [GameEngine.REPAIR_BELOW]. */
    fun needsRepair(p: Placed) = p.damaged > 0 || p.condition < GameEngine.REPAIR_BELOW

    fun repairNow(p: Placed): String? {
        if (!needsRepair(p)) return "It's in good condition."
        val cost = repairCost(p)
        if (!canAfford(cost)) return "Not enough metal yet."
        pay(cost)
        p.damaged = 0.0
        p.condition = 1.0
        return null
    }

    /** A number from 0 to 1 from the world's own dice (saved, so it carries on the same after a reload). */
    private fun random(): Double {
        var x = state.rng
        x = x xor (x ushr 12)
        x = x xor (x shl 25)
        x = x xor (x ushr 27)
        state.rng = x
        return ((x * 2685821657736338717L) ushr 11).toDouble() / (1L shl 53).toDouble()
    }

    /** Throw this tick's rocks at the base. */
    private fun meteors(im: Impacts, dt: Double, flow: MutableMap<Res, Double>, realDt: Double) {
        var expected = im.rocksPerShower / im.showerSeconds * dt
        while (expected > 1e-12) {
            val chance = min(1.0, expected)
            expected -= 1.0
            if (random() >= chance) continue
            val targets = state.buildings
            if (targets.isEmpty()) continue
            if (random() < defenceChance()) {
                state.stopped++
                val before = state.resources.getValue(Res.METAL)
                add(Res.METAL, im.debrisMetal)
                flow[Res.METAL] = flow.getValue(Res.METAL) + (state.resources.getValue(Res.METAL) - before) / realDt
            } else {
                // Bigger buildings are bigger targets.
                var pick = random() * targets.sumOf { it.shape.area }
                val hit = targets.firstOrNull { pick -= it.shape.area; pick < 0 } ?: targets.last()
                hit.damaged = im.repairSeconds
                hit.condition = max(0.0, hit.condition - GameEngine.METEOR_WEAR)
                state.hits++
            }
        }
    }

    // ---- condition: wear and repairs ----

    /** A worn building works less well: full strength down to half condition, then less and less. */
    fun efficiency(p: Placed) = min(1.0, 0.4 + 1.2 * p.condition)

    /** The great projects never collapse; they just stop until they're repaired. */
    fun canCollapse(p: Placed) = !MoonData.building(p.type).isProject

    /**
     * Wear from the world itself, per hour: dust storms on Mars and overheating on Mercury make it four
     * times worse; on Venus, coatings cut the acid's wear and sinking into the heat adds to it.
     */
    fun environmentWear(): Double {
        var w = def.wear * (1 - techs().sumOf { it.acidCut }).coerceAtLeast(0.2) * (1 - sys.systemSum { it.wearSaving }).coerceAtLeast(0.4)
        if (def.inStorm(state.age)) w *= 4
        // Too hot (Mercury): the slower the heat makes the base run, the faster it wears, up to four times as fast at its
        // slowest. (A base only just over its radiators wears only a little faster, so it can still afford more of them.)
        def.heat?.let { h -> if (rates.speed < 0.999) w *= 1 + 3 * ((1 - rates.speed) / (1 - h.minSpeed)).coerceIn(0.0, 1.0) }
        def.lift?.let { w *= 1 + (it.worstWear - 1) * state.sink }
        return w
    }

    // ---- Venus: lift ----

    /** What the city weighs: every building but the Lift Cells, more for big and upgraded ones. */
    fun weight(): Double = state.buildings.sumOf { weightOf(it) } * GameEngine.WEIGHT

    /** What the Lift Cells (and the colony ship's own envelope) hold up. A worn or knocked-out cell holds less. */
    fun liftTotal(): Double = (def.lift?.baseLift ?: 0.0) + state.buildings.sumOf {
        if (it.damaged <= 0) liftOf(it) * efficiency(it) else 0.0
    }

    fun sinking() = def.lift != null && state.sink > 0.01

    /** Buildings worn below a third (working badly, and at risk of collapsing). */
    fun failing() = state.buildings.filter { it.condition < 0.34 }

    /**
     * Buildings wear down with the world's wear (nothing mends them by itself, and nothing is paid for them
     * automatically): you repair them, for metal, when you choose, or build a Drone Bay whose drones do it for you.
     */
    private fun wearAndRepairs(h: Double, flow: MutableMap<Res, Double>, dt: Double) {
        val wear = environmentWear()
        // Folded Solar Arrays are out of the dust: a storm wears them no more than usual.
        val folded = if (def.inStorm(state.age)) wear * 0.75 * state.fold else 0.0
        for (p in state.buildings) {
            val wp = if (p.type == "solar") wear - folded else wear
            p.condition = max(0.0, p.condition - wp * h * wearOf(p))
        }

        // Maintenance drones fix the buildings they're at (the most worn first), paying metal for each repair.
        var capacity = repairCapacity() * h
        if (capacity > 0) {
            val beingFixed = state.drones.mapNotNull { it.target }.toSet()
            for (p in state.buildings.filter { it.condition < 0.999 && it.id in beingFixed }.sortedBy { it.condition }) {
                if (capacity <= 0) break
                val perPoint = GameEngine.REPAIR_METAL * p.level
                val affordable = state.resources.getValue(Res.METAL) / perPoint
                val amount = minOf(1 - p.condition, capacity, affordable)
                if (amount <= 0) break
                p.condition += amount
                capacity -= amount
                state.resources[Res.METAL] = state.resources.getValue(Res.METAL) - amount * perPoint
                flow[Res.METAL] = flow.getValue(Res.METAL) - amount * perPoint / dt
            }
        }

        // Anything worn right down collapses and is lost.
        for (p in state.buildings.filter { it.condition <= 0 && canCollapse(it) }) {
            state.buildings.remove(p)
            state.drones.removeAll { it.bayId == p.id }
            game.beams.removeAll { (it.fromWorld == def.id && it.transmitterId == p.id) || (it.toWorld == def.id && it.receiverId == p.id) }
            state.lost++
        }
    }

    // ---- storage and bonuses ----

    /** What refineries leave of each of their inputs in store: a quarter of the room, and at least [GameEngine.INPUT_RESERVE]. */
    fun inputReserve(): Double = max(GameEngine.INPUT_RESERVE, 0.25 * storageCap())

    fun storageCap(): Double = (MoonData.BASE_STORAGE * GameEngine.STORAGE_SCALE + state.buildings.sumOf { storageOf(it) }) *
        (1 + sys.systemSum { it.storageBonus })

    fun batteryCap(): Double = 20.0 + state.buildings.sumOf { batteryOf(it) }

    /** Put [n] of [r] into storage, as much as fits (never taking any away if it's already over full). */
    internal fun add(r: Res, n: Double) {
        val have = state.resources.getValue(r)
        state.resources[r] = max(have, min(storageCap(), have + n))
    }

    fun globalBonus() = 1.0 + techs().sumOf { it.productionBonus } + sys.systemSum { it.production } +
        state.buildings.filter { isWorking(it) }.sumOf { MoonData.building(it.type).productionBonus * it.level * effectOf(it) }

    fun typeBonus(type: String): Double {
        val researched = techs()
        return typeBonuses.getOrPut(type) { researched.sumOf { t -> t.buildingBonus?.takeIf { it.first == type }?.second ?: 0.0 } }
    }

    // ---- running the world ----

    /**
     * Run this world for [dt] seconds (time only passes while the game is open). [speed] scales everything, and
     * [now] is the wall clock, for the overclock boost.
     */
    fun tick(dt: Double, now: Long, speed: Double = 1.0) {
        state.dayTime = (state.dayTime + dt) % def.light.cycleSeconds
        state.age += dt
        if (hasStorms()) {
            // Solar Arrays fold away (or open up) over FOLD_SECONDS; a storm's front batters what's left out.
            val target = if (state.foldArrays) 1.0 else 0.0
            val step = dt * speed / GameEngine.FOLD_SECONDS
            state.fold = if (state.fold < target) min(target, state.fold + step) else max(target, state.fold - step)
            val storm = def.inStorm(state.age)
            if (storm && !state.stormBlowing) stormFront()
            state.stormBlowing = storm
        }
        val sun = def.solarNow(state.dayTime, state.age)
        // Knocked-out buildings fix themselves over time.
        val repairRate = 1 + techs().sumOf { it.repairBonus }
        for (p in state.buildings) if (p.damaged > 0) p.damaged = max(0.0, p.damaged - dt * speed * repairRate)
        val overclock = if (sys.overclocked(now)) GameEngine.OVERCLOCK_FACTOR else 1.0
        val boost = overclock * globalBonus() * speed
        val flow = Res.entries.associateWith { 0.0 }.toMutableMap()

        // Power. Every working building needs its full power to run; when there isn't enough to go
        // round, buildings are switched on in priority order and the rest stay off.
        val supply = powerSupply(dt * speed, sun)
        val consumers = state.buildings.filter { demand(it) > 0 }.sortedWith(powerQueue)
        var available = supply.free + supply.dispatchable + state.battery / dt
        var used = 0.0
        val on = HashSet<Int>()
        for (p in consumers) {
            val d = demand(p)
            if (d <= available + 1e-9) {
                on += p.id
                available -= d
                used += d
            }
        }
        // Pay for what was used: free power first, then fuelled generators, then the batteries.
        var need = used
        val fromFree = min(supply.free, need)
        need -= fromFree
        var burned = 0.0
        for ((gen, cap) in supply.generators) {
            if (need <= 0) break
            val out = min(cap, need)
            need -= out
            burned += out
            val t = MoonData.building(gen.type)
            for ((r, perPower) in t.fuelPerPower) {
                val fuel = out * perPower * fuelUseOf(gen, r) * dt * speed
                state.resources[r] = max(0.0, state.resources.getValue(r) - fuel)
                flow[r] = flow.getValue(r) - fuel / dt
            }
        }
        // What's left of the free power goes into the batteries. On Mars a working Data Core takes the rest into its
        // charge (or takes it first, before the batteries, if it has power first).
        var spare = (supply.free - fromFree) * dt
        val core = if (def.id == "mars") state.buildings.firstOrNull { it.type == "data_core" && sys.aiCanCharge(this, it) } else null
        var intake = 0.0
        if (core != null && core.priority) {
            intake = sys.chargeAi(spare)
            spare -= intake
        }
        val battery = state.battery - need * dt + spare
        state.battery = battery.coerceIn(0.0, batteryCap())
        if (core != null && !core.priority && battery > state.battery) intake += sys.chargeAi(battery - state.battery)
        aiIntake = intake / dt
        poweredIds = on
        val k = min(1.0, dt / 1.5)
        for (p in consumers) offShare[p.id] = (offShare[p.id] ?: 0.0) * (1 - k) + (if (p.id in on) 0.0 else k)
        if (offShare.size > consumers.size) offShare.keys.retainAll(consumers.map { it.id }.toSet())
        val wanted = consumers.sumOf { demand(it) }
        fun running(p: Placed) = p.damaged <= 0 && !p.paused && (demand(p) == 0.0 || p.id in on)

        // Mercury: once the base's heat store is full, everything slows to what the radiators can shed.
        var working = 1.0
        var heatIn = 0.0
        var heatOut = 0.0
        def.heat?.let { h ->
            val cap = heatBuffer()
            heatOut = heatShed()
            val sunIn = sunHeat()
            val work = workHeat()
            if (state.heat >= cap - 1e-6 && sunIn + work > heatOut && work > 0) {
                working = ((heatOut - sunIn) / work).coerceIn(h.minSpeed, 1.0)
            }
            heatIn = sunIn + work * working
            state.heat = (state.heat + (heatIn - heatOut) * dt * speed).coerceIn(0.0, cap)
        }
        // Venus: short of lift, the city sinks into the hotter, more acidic air and everything slows; with
        // spare lift it rises again.
        def.lift?.let { l ->
            val heavy = weight()
            val up = liftTotal()
            state.sink = if (up < heavy) {
                min(1.0, state.sink + l.sinkPerSecond * min(1.0, 5 * (heavy - up) / max(1.0, heavy)) * dt * speed)
            } else {
                max(0.0, state.sink - l.risePerSecond * dt * speed)
            }
            working *= 1 - (1 - l.slowest) * state.sink
        }

        // Production: simple producers first, then converters, which need their inputs.
        val storage = storageCap()
        val reserve = inputReserve()
        for (p in state.buildings.sortedBy { MoonData.building(it.type).consumes.size }) {
            val t = MoonData.building(p.type)
            if (t.produces.isEmpty() || !running(p)) continue
            // A converter with nowhere to put what it makes stands idle rather than burning its inputs.
            if (t.consumes.isNotEmpty() && t.produces.keys.all { state.resources.getValue(it) >= storage - 1e-9 }) continue
            // The share of its full rate it runs at (bonuses, heat or sinking, condition, then short inputs). It leaves
            // a reserve of each input in store, so there's always some to build with (more of what makes it, say).
            var rate = boost * working * efficiency(p)
            for (r in t.consumes.keys) {
                val need2 = uses(p, r) * rate * dt
                if (need2 > 0) rate *= min(1.0, max(0.0, state.resources.getValue(r) - (if (p.forced) 0.0 else reserve)) / need2)
            }
            for (r in t.consumes.keys) {
                val usedR = uses(p, r) * rate * dt
                state.resources[r] = state.resources.getValue(r) - usedR
                flow[r] = flow.getValue(r) - usedR / dt
            }
            for (r in t.produces.keys) {
                val before = state.resources.getValue(r)
                state.resources[r] = min(storage, before + makes(p, r) * rate * dt)
                flow[r] = flow.getValue(r) + (state.resources.getValue(r) - before) / dt
            }
        }

        // Maintenance drones go out to the most worn buildings while their bay has power to charge them.
        dispatchDrones(dt * speed)

        // A great project that has to compile (Mars) counts the time it runs with power.
        state.buildings.firstOrNull { it.type == def.capstone }?.let { cap ->
            val t = MoonData.building(cap.type)
            if (t.computeSeconds.isNotEmpty() && !state.capstoneDone && running(cap)) {
                state.projectCompute += dt * speed
                if (cap.level >= t.maxLevel && computeLeft(cap) <= 0) state.capstoneDone = true
            }
        }

        // The Moon's Mass Driver launches the system project's payloads, one every LAUNCH_SECONDS while
        // it has the materials and the power.
        val driver = state.buildings.firstOrNull { it.type == "mass_driver" }
        if (launching() && driver != null && running(driver)) sys.launchFrom(this, dt * speed, flow, dt)

        // Ceres: meteor showers.
        def.impacts?.let { im -> if (im.inShower(state.age)) meteors(im, dt * speed, flow, dt) }

        // Wear, repairs, and buildings collapsing.
        wearAndRepairs(dt * speed / 3600, flow, dt)

        // Ceres: ice, water and fuel outside the vaults boil away, halving every half-life.
        val boiled = HashMap<Res, Double>()
        halfLife()?.let { half ->
            val k = ln(2.0) / half
            val safe = vaultCap()
            for (r in def.sublimation!!.resources) {
                val open = state.resources.getValue(r) - safe
                if (open <= 0) continue
                val lost = open * (1 - exp(-k * dt * speed))
                state.resources[r] = state.resources.getValue(r) - lost
                flow[r] = flow.getValue(r) - lost / dt
                boiled[r] = lost / dt
            }
        }

        rates = Rates(flow, supply.free + burned, wanted, if (wanted > 0) used / wanted else 1.0, consumers.size - on.size,
            heatIn, heatOut, working, boiled)
    }

}

/**
 * The whole game: every world with a base, the shared research pool, and what links the worlds:
 * colony rockets, cargo routes, power beams and the system projects (the Relay Network).
 */
class GameEngine(val game: GameState) {
    private val engines = HashMap<String, WorldEngine>()

    /**
     * For simulations only: decide whether a building fits by its area alone ([WorldEngine.roomByArea]) instead of
     * searching the ground for a real free spot, which is far faster. The game never sets this.
     */
    var areaPlacement = false

    fun world(id: String): WorldEngine = engines.getOrPut(id) { WorldEngine(Worlds.get(id), game.worlds.getValue(id), this) }

    /** The world on screen. */
    val active: WorldEngine get() = world(game.active)

    val worlds: List<WorldEngine> get() = game.worlds.keys.map(::world)

    /** Power arriving at each receiver this tick (from last tick's transmitters). */
    internal var beamIn: Map<Int, Double> = emptyMap()
        private set

    // ---- research ----

    fun addResearch(r: Research, amount: Double) {
        game.research[r] = game.research.getValue(r) + amount
        game.earned[r] = game.earned.getValue(r) + amount
    }

    /**
     * Research for an answer worth [base] in [r]. Nothing in the game changes how much an answer earns or
     * what things cost in research: how much revision the game takes is fixed by the cards.
     */
    fun earn(r: Research, base: Double): Double {
        if (base <= 0) return 0.0
        val n = Math.round(base).toDouble()
        addResearch(r, n)
        return n
    }

    fun overclocked(now: Long) = game.overclockUntil > now

    /** A right answer: boost production everywhere for a while (stacking up to a limit). */
    fun addOverclock(now: Long) {
        game.overclockUntil = min(max(game.overclockUntil, now) + OVERCLOCK_PER_ANSWER_MS, now + OVERCLOCK_MAX_MS)
    }

    /**
     * Every [CRATE_EVERY] right answers, a supply crate lands on the world you're looking at: a set amount of each basic
     * material, or [CRATE_SECONDS] of what the base makes if that's more. Early on (on each new world) that's a big share
     * of what you get, so revising brings materials as well as research; later the base's own production takes over.
     * Returns what was in it, or null.
     */
    fun countCorrect(): Map<Res, Double>? {
        game.correctSinceCrate++
        if (game.correctSinceCrate < CRATE_EVERY) return null
        game.correctSinceCrate = 0
        val w = active
        val contents = CRATE_MINIMUM.mapValues { (r, n) -> max(n, (w.rates.perSecond[r] ?: 0.0).coerceAtLeast(0.0) * CRATE_SECONDS) }
        contents.forEach { (r, n) -> w.add(r, n) }
        return contents
    }

    // ---- Solar System upgrades ----

    fun upgradeLevel(u: SystemUpgrade) = game.upgrades[u.id] ?: 0

    /** The total of one effect over every Solar System upgrade bought. */
    fun systemSum(effect: (SystemUpgrade) -> Double): Double = SystemUpgrade.all.sumOf { effect(it) * upgradeLevel(it) }

    /** A world's network research opens once its great project is finished. */
    fun upgradeOpen(u: SystemUpgrade) = game.worlds[u.world]?.capstoneDone == true

    /** Any network research open yet (the Moon's comes first). */
    fun systemOpen() = SystemUpgrade.all.any(::upgradeOpen)

    /** The network research left on [worldId] (empty until its great project is finished). */
    fun networkResearch(worldId: String) = SystemUpgrade.all.filter { it.world == worldId && upgradeOpen(it) }

    fun systemCost(u: SystemUpgrade): Cost? = if (!upgradeOpen(u) || upgradeLevel(u) >= u.maxLevel) null else u.cost(upgradeLevel(u))

    fun buySystem(u: SystemUpgrade): String? {
        if (!upgradeOpen(u)) return "Finish the ${MoonData.building(Worlds.get(u.world).capstone).name} first."
        val cost = systemCost(u) ?: return "That's as far as it goes."
        if (game.research.getValue(u.research) < cost.amount - 1e-9) return "Not enough yet."
        game.research[u.research] = game.research.getValue(u.research) - cost.amount
        game.upgrades[u.id] = upgradeLevel(u) + 1
        return null
    }

    /** What a rocket carries on each trip. */
    fun cargoPerTrip() = Worlds.CARGO_PER_TRIP * (1 + systemSum { it.cargo })

    /** How much of the usual fuel rockets burn (Ion Drives cut it). */
    fun fuelFactor() = (1 - systemSum { it.fuelSaving }).coerceAtLeast(0.3)

    /**
     * The same for a rocket leaving [from]: it also keeps pace with how fast fuel is made there, so a trip costs the
     * same share of a world's fuel however slowly fuel comes in.
     */
    fun fuelFactor(from: String) = fuelFactor() * world(from).rateOf(Res.FUEL)

    /** Rocket fuel for an empty round trip between two worlds (a load burns more). */
    fun tripFuel(a: String, b: String) = Worlds.tripFuel(a, b) * fuelFactor(a)

    // ---- founding new worlds ----

    fun founded(id: String) = id in game.worlds

    fun inFlightTo(id: String) = game.flights.any { it.to == id }

    /** The world whose great project is [capstone]. */
    private fun capstoneDone(capstone: String) = game.worlds.values.any { it.def.capstone == capstone && it.capstoneDone }

    /** Is [dest] open to settle yet (its previous world's project finished)? */
    fun isOpen(dest: WorldDef) = !dest.comingSoon && dest.foundNeeds.all(::capstoneDone)

    // ---- orbits and transfer windows ----

    /** Can these two worlds beam power or send rockets to each other right now? */
    fun windowOpen(a: String, b: String) = Worlds.windowOpen(a, b, game.time)

    /** Seconds until the window between two worlds opens (if shut) or shuts (if open). */
    fun windowChange(a: String, b: String) = Worlds.windowChange(a, b, game.time)

    private fun windowText(a: String, b: String) = "The transfer window to ${Worlds.get(b).name} opens in " + clockText(windowChange(a, b)) + "."

    /** Why a colony rocket can't go from [from] to [dest] now, or null if it can. */
    fun foundProblem(dest: WorldDef, from: WorldEngine): String? = when {
        founded(dest.id) -> "You already have a base there."
        inFlightTo(dest.id) -> "A rocket's already on its way."
        !isOpen(dest) -> "Finish the " + dest.foundNeeds.joinToString { MoonData.building(it).name } + " first."
        from.shipCapacity() == 0 -> "${from.def.name} needs a Launch Pad."
        from.freeShips() <= 0 -> "Every rocket on ${from.def.name} is busy."
        !windowOpen(from.def.id, dest.id) -> windowText(from.def.id, dest.id)
        !from.canAfford(Cost(null, 0.0, dest.foundCost)) -> "${from.def.name} needs " +
            dest.foundCost.entries.joinToString { "${it.value.toInt()} ${it.key.label}" } + " for the rocket."
        else -> null
    }

    /** Launch a colony rocket: it arrives after the flight and sets up a new base. */
    fun found(dest: WorldDef, from: WorldEngine): String? {
        foundProblem(dest, from)?.let { return it }
        from.pay(Cost(null, 0.0, dest.foundCost))
        val cargo = dest.foundCost.filterKeys { it != Res.FUEL }.mapValues { it.value * 0.5 }
        game.flights += Flight(game.newId(), from.def.id, dest.id, Worlds.travelSeconds(from.def.id, dest.id), cargo)
        return null
    }

    // ---- cargo routes ----

    fun addRoute(from: String, to: String, res: Res): String? {
        if (from == to) return "Pick two different worlds."
        if (!founded(from) || !founded(to)) return "You need a base at both ends."
        if (world(from).freeShips() <= 0) return "${world(from).def.name} has no free rocket: build or upgrade a Launch Pad."
        if (!world(to).canReceiveRockets()) return "${world(to).def.name} needs a Landing Pad (or a Launch Pad) for rockets to land on."
        game.routes += Route(game.newId(), from, to, res)
        return null
    }

    fun removeRoute(r: Route) {
        // Anything on board is lost if it's cancelled mid-flight... unless it's on the way back.
        game.routes.remove(r)
    }

    // ---- the Transfer Relay ----

    /** Is the Transfer Relay up (so cargo and beams can go by way of it when the Sun's in the way)? */
    fun relayOpen() = game.hasRelay(RelayJob.TRANSFER)

    /**
     * How long (in steps) a trip from [a] to [b] would be now: direct while the window's open; by way of the
     * Transfer Relay if [viaRelay] is chosen and it's up; otherwise it can't go (null).
     */
    fun pathSteps(a: String, b: String, viaRelay: Boolean): Double? = when {
        windowOpen(a, b) -> Worlds.gap(a, b).toDouble()
        viaRelay && relayOpen() -> relaySteps(a, b)
        else -> null
    }

    /** The steps of the trip a route's rocket is on (or would go on now). */
    private fun tripSteps(r: Route) = if (r.relayTrip) relaySteps(r.from, r.to) else Worlds.gap(r.from, r.to).toDouble()

    /** Steps by way of the Transfer Relay: the longer trip there and on, or (upgraded with Axiomite) no more than direct. */
    fun relaySteps(a: String, b: String): Double =
        if ("transfer_relay" in game.relayUpgrades) Worlds.gap(a, b).toDouble() else Worlds.viaRelaySteps(a, b)

    /** One-way flight time of the trip a route's rocket is on. */
    fun routeTravel(r: Route) = Worlds.travelFor(tripSteps(r))

    /** What a rocket would load now, and the fuel the round trip with it takes, over [steps]. */
    private fun loadFor(r: Route, steps: Double = tripSteps(r)): Pair<Double, Double> {
        val from = game.worlds.getValue(r.from)
        val burn = fuelFactor(r.from)
        val trip = Worlds.tripFuelFor(steps) * burn
        var amount = min(cargoPerTrip(), from.resources.getValue(r.resource))
        if (r.resource == Res.FUEL) {
            // Shipping fuel: what's carried and what's burned come out of the same tanks.
            val perUnit = Worlds.cargoFuelFor(steps, 1.0) * burn
            amount = min(amount, ((from.resources.getValue(Res.FUEL) - trip) / (1 + perUnit)).coerceAtLeast(0.0))
        }
        return amount to trip + Worlds.cargoFuelFor(steps, amount) * burn
    }

    /** How much of a cargo arrives: ice, water, fuel and helium-3 partly boil off on long trips. */
    fun delivered(r: Route, amount: Double) =
        if (Worlds.boilsInTransit(r.resource)) amount * (1 - transitLoss() * tripSteps(r)).coerceAtLeast(0.3) else amount

    /** The share boiling off per step of distance (network research cuts it). */
    fun transitLoss() = Worlds.TRANSIT_LOSS * (1 - systemSum { it.transitCut }).coerceAtLeast(0.2)

    /** Why a route's rocket is sitting on the pad, or null if it's flying. */
    fun routeProblem(r: Route): String? {
        if (r.t > 0) return null
        val from = world(r.from)
        val steps = pathSteps(r.from, r.to, r.viaRelay)
            ?: return "Waiting for the transfer window: it opens in ${clockText(windowChange(r.from, r.to))}." +
                if (relayOpen()) " Or send it by the Transfer Relay." else ""
        val (amount, fuel) = loadFor(r, steps)
        return when {
            !world(r.to).canReceiveRockets() -> "${world(r.to).def.name} needs a Landing Pad for the rocket to land on."
            from.state.resources.getValue(r.resource) < 1 -> "Nothing to send yet."
            amount < 1 || from.state.resources.getValue(Res.FUEL) < fuel -> "Waiting for ${fuel.toInt()} rocket fuel on ${from.def.name}."
            else -> null
        }
    }

    /** Let a route go by way of the Transfer Relay when the Sun's in the way (or not). */
    fun setRouteRelay(r: Route, on: Boolean) {
        r.viaRelay = on
    }

    private fun tickRoutes(dt: Double) {
        for (r in game.routes) {
            val from = game.worlds[r.from] ?: continue
            val to = game.worlds[r.to] ?: continue
            if (r.t <= 0) {
                // Launch while the transfer window is open (or by way of the Transfer Relay, if chosen), with fuel
                // for the round trip (more with a heavier load) and something to carry.
                val steps = pathSteps(r.from, r.to, r.viaRelay) ?: continue
                if (!world(to.id).canReceiveRockets()) continue
                val (amount, fuel) = loadFor(r, steps)
                if (amount < 1 || from.resources.getValue(Res.FUEL) < fuel) continue
                from.resources[Res.FUEL] = from.resources.getValue(Res.FUEL) - fuel
                from.resources[r.resource] = from.resources.getValue(r.resource) - amount
                r.carrying = amount
                r.relayTrip = !windowOpen(r.from, r.to)
                r.t = 1e-6
            }
            val travel = routeTravel(r)
            val before = r.t
            r.t += dt
            if (before < travel && r.t >= travel) {
                world(to.id).add(r.resource, delivered(r, r.carrying))
                r.carrying = 0.0
            }
            if (r.t >= 2 * travel) {
                r.t = 0.0
                r.relayTrip = false
            }
        }
    }

    // ---- power beams ----

    fun addBeam(fromWorld: String, transmitter: Placed, toWorld: String, receiver: Placed): String? {
        if (fromWorld == toWorld) return "Beams go between worlds."
        if (game.beams.any { it.fromWorld == fromWorld && it.transmitterId == transmitter.id }) return "That transmitter is already beaming."
        if (game.beams.any { it.toWorld == toWorld && it.receiverId == receiver.id }) return "That receiver is already linked."
        game.beams += Beam(game.newId(), fromWorld, transmitter.id, toWorld, receiver.id)
        return null
    }

    fun removeBeam(b: Beam) {
        game.beams.remove(b)
    }

    /**
     * How much of a beam arrives over [steps] (direct, unless it's bouncing off the Transfer Relay): less the further
     * it goes; the Helios Array cuts Mercury's losses a little, and network research everyone's (never above 90%).
     */
    fun beamEfficiency(fromWorld: String, toWorld: String, steps: Double = Worlds.gap(fromWorld, toWorld).toDouble()) =
        if (fromWorld == toWorld) 1.0
        else min(0.9, Worlds.beamEfficiencyFor(steps) + (if (fromWorld == "mercury") 0.06 * heliosStages() else 0.0) +
            systemSum { it.beamBonus })

    /** How far a beam goes right now: direct, by way of the Transfer Relay, or nowhere (null) while the Sun's in the way. */
    fun beamSteps(b: Beam): Double? = pathSteps(b.fromWorld, b.toWorld, b.viaRelay)

    /** Let a beam bounce off the Transfer Relay when the Sun's in the way (or not). */
    fun setBeamRelay(b: Beam, on: Boolean) {
        b.viaRelay = on
    }

    fun heliosStages(): Int = game.worlds["mercury"]?.buildings?.firstOrNull { it.type == "helios" }?.level ?: 0

    /** How much a transmitter sends (its demand): limited by itself and by what its receiver can catch. */
    internal fun beamLoad(world: String, tx: Placed): Double {
        val b = game.beams.firstOrNull { it.fromWorld == world && it.transmitterId == tx.id } ?: return 0.0
        val steps = beamSteps(b) ?: return 0.0
        val rx = game.worlds[b.toWorld]?.buildings?.firstOrNull { it.id == b.receiverId } ?: return 0.0
        val send = world(world).beamCapacity(tx)
        val catch = world(b.toWorld).beamCapacity(rx)
        return min(send, catch / beamEfficiency(world, b.toWorld, steps))
    }

    private fun updateBeams() {
        val incoming = HashMap<Int, Double>()
        for (b in game.beams) {
            val from = game.worlds[b.fromWorld] ?: continue
            val tx = from.buildings.firstOrNull { it.id == b.transmitterId } ?: continue
            val steps = beamSteps(b) ?: continue
            if (!world(b.fromWorld).isWorking(tx)) continue
            incoming[b.receiverId] = (incoming[b.receiverId] ?: 0.0) + beamLoad(b.fromWorld, tx) * beamEfficiency(b.fromWorld, b.toWorld, steps)
        }
        beamIn = incoming
    }

    // ---- system projects (the Relay Network in this version) ----

    /** The project being built now: the first one (in this version) that isn't finished. */
    fun currentProject(): SystemProject? =
        MoonData.systemProjects.firstOrNull { !it.comingSoon && game.stagesDone(it.id) < it.stages.size }

    /** The stage the Mass Driver is launching now (paid for), if any. */
    fun activeStage(): ProjectStage? = game.activeStage?.let { id -> MoonData.systemProjects.flatMap { it.stages }.firstOrNull { it.id == id } }

    /** The current project's stages still to build, in the order they're built. */
    fun stagesLeft(): List<ProjectStage> = currentProject()?.stages?.filter { it.id !in game.stagesBuilt }.orEmpty()

    /** The stage to build next: they go up one after another (the Asteroid Tracker, the Transfer Relay, the Weather Relay). */
    fun nextStage(): ProjectStage? = stagesLeft().firstOrNull()

    /** A project opens once its great projects are finished; it's launched from the Moon's Mass Driver. */
    fun projectOpen(p: SystemProject? = currentProject()) =
        p != null && !p.comingSoon && p.opensAfter.all(::capstoneDone) && game.moon.capstoneDone

    fun canStartStage(stage: ProjectStage) = projectOpen() && !game.projectActive && stage == nextStage()

    /** Pay to start [stage]; the Moon's Mass Driver then launches its payloads one by one. */
    fun startStage(stage: ProjectStage): String? {
        val project = currentProject() ?: return "Every project in this version is finished."
        if (stage !in stagesLeft()) return "${stage.name} is already up."
        if (!projectOpen(project)) return "Finish the " + project.opensAfter.joinToString(" and ") { MoonData.building(it).name } + " first."
        nextStage()?.takeIf { it != stage }?.let { return "The ${it.name} comes first." }
        if (game.projectActive) return "${activeStage()?.name ?: "Another one"} is being launched: one at a time."
        val moon = world("moon")
        val cost = stageCost(stage)
        if (!moon.canAfford(cost)) return "Not enough yet."
        moon.pay(cost)
        game.activeStage = stage.id
        game.projectLaunches = 0
        game.launchTimer = 0.0
        return null
    }

    /** Why the Mass Driver isn't launching right now (null if it is, or nothing's planned). */
    fun launchProblem(): String? {
        val stage = activeStage() ?: return null
        val moon = world("moon")
        val short = stage.payload.filter { (r, n) -> moon.state.resources.getValue(r) < n - 1e-9 }.keys
        return when {
            short.isNotEmpty() -> "Waiting on the Moon for " + short.joinToString(" and ") { it.label } + " for the next payload." +
                short.mapNotNull { r -> Worlds.onlyMadeOn(r)?.let { maker ->
                    "${maker.name} makes ${r.label.lowercase()}" +
                        if (founded(maker.id) && world(maker.id).shipCapacity() == 0) " (it needs a Launch Pad to send it)" else ""
                } }.takeIf { it.isNotEmpty() }?.joinToString("; ", prefix = " ", postfix = ": send it to the Moon by cargo route.").orEmpty()
            moon.state.buildings.firstOrNull { it.type == "mass_driver" }?.let { !moon.isWorking(it) } == true ->
                "Not enough power on the Moon to launch."
            else -> null
        }
    }

    internal fun launchFrom(moon: WorldEngine, dt: Double, flow: MutableMap<Res, Double>, realDt: Double) {
        val stage = activeStage() ?: return
        game.launchTimer = min(game.launchTimer + dt, MoonData.LAUNCH_SECONDS)
        if (game.launchTimer < MoonData.LAUNCH_SECONDS) return
        if (!stage.payload.all { (r, n) -> moon.state.resources.getValue(r) >= n - 1e-9 }) return
        game.launchTimer = 0.0
        stage.payload.forEach { (r, n) ->
            moon.state.resources[r] = moon.state.resources.getValue(r) - n
            flow[r] = flow.getValue(r) - n / max(realDt, MoonData.LAUNCH_SECONDS)
        }
        game.projectLaunches++
        game.launchesTotal++
        if (game.projectLaunches >= stage.launches) {
            game.stagesBuilt += stage.id
            game.activeStage = null
            game.projectLaunches = 0
        }
    }

    // ---- the Asteroid Tracker: asteroids to mine ----

    /** Asteroids passing now that no rocket has gone after yet. */
    fun asteroidsNow(): List<Asteroid> = game.asteroids.filter { !it.claimed && game.time >= it.appears && game.time < it.leaves }

    /** With the Tracker upgraded (Quantium), you can see what kind an asteroid is before a rocket gets there. */
    fun kindKnown(a: Asteroid) = "asteroid_tracker" in game.relayUpgrades

    /** How far a rocket from [worldId] flies to reach [a]: from its orbit out (or in) to where the asteroid passes. */
    fun asteroidSteps(a: Asteroid, worldId: String): Double = max(0.5, abs(Worlds.ringOf(worldId) - a.ring))

    fun asteroidTravel(a: Asteroid, worldId: String) = Worlds.travelFor(asteroidSteps(a, worldId))

    /** Rocket fuel to fly out to [a] and bring its pieces home. */
    fun asteroidFuel(a: Asteroid, worldId: String): Double {
        val steps = asteroidSteps(a, worldId)
        return Math.round((Worlds.tripFuelFor(steps) + Worlds.cargoFuelFor(steps, 120 * a.size)) * fuelFactor(worldId)).toDouble()
    }

    /** Why a rocket from [from] can't go after [a] now, or null if it can. */
    fun sendProblem(a: Asteroid, from: WorldEngine): String? {
        val fuel = asteroidFuel(a, from.def.id)
        return when {
            a.claimed -> "A rocket's already gone after it."
            game.time >= a.leaves -> "It's gone."
            from.shipCapacity() == 0 -> "${from.def.name} needs a Launch Pad."
            from.freeShips() <= 0 -> "Every rocket on ${from.def.name} is busy."
            game.time + asteroidTravel(a, from.def.id) > a.leaves -> "Too far: it'll be gone before a rocket from ${from.def.name} gets there."
            from.state.resources.getValue(Res.FUEL) < fuel -> "${from.def.name} needs ${fuel.toInt()} rocket fuel."
            else -> null
        }
    }

    /** Send a rocket from [from] to [a]: it flies out and waits there for you to mine it. */
    fun sendRocket(a: Asteroid, from: WorldEngine): String? {
        sendProblem(a, from)?.let { return it }
        from.state.resources[Res.FUEL] = from.state.resources.getValue(Res.FUEL) - asteroidFuel(a, from.def.id)
        a.claimed = true
        game.asteroidRuns += AsteroidRun(game.newId(), a.id, a.name, a.kind, a.size, from.def.id, asteroidTravel(a, from.def.id))
        return null
    }

    /** The rocket going after [a], if one is. */
    fun runFor(a: Asteroid) = game.asteroidRuns.firstOrNull { it.asteroidId == a.id }

    /** Rockets waiting at their asteroids to be mined. */
    fun waitingRuns() = game.asteroidRuns.filter { it.state == RunState.WAITING }

    /**
     * What's inside the asteroid [run] is at: plenty of commons, sometimes a rare material, and a little of its kind's
     * epic (the same every time for the same asteroid).
     */
    fun asteroidLoot(run: AsteroidRun): Map<Res, Double> {
        val rnd = java.util.Random(run.asteroidId * 31L + run.kind.ordinal)
        val out = LinkedHashMap<Res, Double>()
        for ((r, n) in ASTEROID_COMMONS) out[r] = Math.round(n * run.size * (0.7 + 0.6 * rnd.nextDouble())).toDouble()
        if (rnd.nextDouble() < RARE_CHANCE) {
            val rare = listOf(Res.SILICON, Res.CARBON, Res.ARGON)[rnd.nextInt(3)]
            out[rare] = Math.round(RARE_AMOUNT * run.size * (0.6 + 0.8 * rnd.nextDouble())).toDouble()
        }
        out[run.kind.epic] = (1 + (if (run.size > 1.2) 1 else 0) + (if (rnd.nextDouble() < 0.25) 1 else 0)).toDouble()
        return out
    }

    /**
     * The rocket at [runId]'s asteroid is done: with all three answers right ([allRight]) the charges break it open and
     * what's inside goes to the base the rocket came from (returned, as much as fitted); with any wrong it escapes and the
     * rocket comes home empty (null). Either way the rocket then flies home.
     */
    fun mine(runId: Int, allRight: Boolean): Map<Res, Double>? {
        val run = game.asteroidRuns.firstOrNull { it.id == runId && it.state == RunState.WAITING } ?: return null
        run.state = RunState.HOME
        run.t = 0.0
        if (!allRight) {
            game.asteroidsEscaped++
            return null
        }
        game.asteroidsMined++
        val w = game.worlds[run.from]?.let { world(run.from) } ?: return emptyMap()
        val loot = asteroidLoot(run)
        return loot.mapValues { (r, n) ->
            val before = w.state.resources.getValue(r)
            w.add(r, n)
            w.state.resources.getValue(r) - before
        }
    }

    private fun spotAsteroid() {
        val n = game.asteroidsSpotted++
        val rnd = java.util.Random(n * 7919L + 104_729L)
        val size = 0.7 + 0.9 * rnd.nextDouble()
        val appears = game.nextAsteroidAt
        val kind = AsteroidKind.entries[rnd.nextInt(AsteroidKind.entries.size)]
        val letters = "ABCDEFGHJKLMNOPQRSTUVWXY"
        game.asteroids += Asteroid(
            game.newId(), "${2041 + n / 6} ${letters[n % letters.length]}${1 + n / letters.length}",
            appears = appears, leaves = appears + 1500 + 900 * rnd.nextDouble(),
            ring = 0.3 + 3.2 * rnd.nextDouble(), angle = rnd.nextDouble() * 2 * PI, kind = kind, size = size,
        )
        val gap = 2400 + 1800 * rnd.nextDouble()
        game.nextAsteroidAt = appears + if ("asteroid_tracker" in game.relayUpgrades) gap / 2 else gap
    }

    private fun tickAsteroids(dt: Double) {
        if (game.hasRelay(RelayJob.ASTEROIDS)) {
            if (game.nextAsteroidAt < 0) game.nextAsteroidAt = game.time + FIRST_ASTEROID_SECONDS
            while (game.time >= game.nextAsteroidAt) spotAsteroid()
        }
        val home = ArrayList<AsteroidRun>()
        for (r in game.asteroidRuns) {
            when (r.state) {
                RunState.OUT -> {
                    r.t += dt
                    if (r.t >= r.travel) {
                        r.state = RunState.WAITING
                        r.t = 0.0
                    }
                }
                RunState.WAITING -> {}
                RunState.HOME -> {
                    r.t += dt
                    if (r.t >= r.travel) home += r
                }
            }
        }
        game.asteroidRuns.removeAll(home)
        game.asteroids.removeAll { c -> game.time > c.leaves + 60 && game.asteroidRuns.none { it.asteroidId == c.id } }
    }

    // ---- relay upgrades (each with its own epic material) ----

    /** The epic that upgrades each relay. */
    fun relayUpgradeEpic(stageId: String): Res? = RELAY_UPGRADES[stageId]

    /** What upgrading the relay [stageId] costs (paid on the Moon, where the Mass Driver launches it): null if it can't be. */
    fun relayUpgradeCost(stageId: String): Cost? {
        val epic = RELAY_UPGRADES[stageId] ?: return null
        if (stageId !in game.stagesBuilt || stageId in game.relayUpgrades) return null
        return Cost(null, 0.0, mapOf(epic to RELAY_UPGRADE_EPIC, Res.METAL to RELAY_UPGRADE_METAL))
    }

    fun upgradeRelay(stageId: String): String? {
        if (stageId in game.relayUpgrades) return "It's already upgraded."
        if (stageId !in game.stagesBuilt) return "Launch it first."
        val cost = relayUpgradeCost(stageId) ?: return "That can't be upgraded."
        val moon = world("moon")
        if (!moon.canAfford(cost)) return "Not enough on the Moon yet."
        moon.pay(cost)
        game.relayUpgrades += stageId
        return null
    }

    /** Seconds of warning the Weather Relay gives (twice as long upgraded). */
    fun warnSeconds() = WARN_SECONDS * (if ("weather_relay" in game.relayUpgrades) 2 else 1)

    // ---- the Weather Relay ----

    /** Warnings from the Weather Relay (none without it): the next dust storm (or meteor shower) on each of your worlds. */
    fun forecasts(): List<Forecast> {
        if (!game.hasRelay(RelayJob.WEATHER)) return emptyList()
        val out = ArrayList<Forecast>()
        for (w in worlds) {
            val age = w.state.age
            if (w.hasStorms()) out += Forecast(w.def.id, "Dust storm", w.def.nextStormIn(age),
                if (w.def.inStorm(age)) Storms.leftIn(w.def, age) else Storms.nextLength(w.def, age))
            w.def.impacts?.let { im -> out += Forecast(w.def.id, "Meteor shower", if (im.inShower(age)) 0.0 else im.untilShower(age),
                if (im.inShower(age)) im.showerLeft(age) else im.showerSeconds) }
        }
        return out.sortedBy { it.inSeconds }
    }

    // ---- the Sky Foundry (Venus) and the Olympus AI (Mars): help for the whole network ----

    /** Stages of a great project that are finished (a compiling stage doesn't count until it's compiled). */
    private fun stagesBuilt(worldId: String, type: String): Int {
        val w = game.worlds[worldId] ?: return 0
        val p = w.buildings.firstOrNull { it.type == type } ?: return 0
        return if (world(worldId).computeLeft(p) > 0) p.level - 1 else p.level
    }

    /** Each finished stage of the Sky Foundry makes every building cost this much less metal. */
    fun metalSaving(): Double = 0.08 * stagesBuilt("venus", "sky_foundry")

    /** Share of regolith and metal prices the network research has cut (the Moon's Prefabricated Parts). */
    fun materialSaving(): Double = min(MAX_MATERIAL_SAVING, systemSum { it.materialSaving })

    /**
     * A price with the network's savings on materials: the Sky Foundry's on metal and Prefabricated Parts'
     * on regolith and metal. Research prices never change.
     */
    fun lighter(c: Cost): Cost {
        val metal = 1 - min(0.7, metalSaving() + materialSaving())
        val regolith = 1 - materialSaving()
        return c.copy(resources = c.resources.mapValues { (r, n) ->
            when (r) {
                Res.METAL -> Math.round(n * metal).toDouble()
                Res.REGOLITH -> Math.round(n * regolith).toDouble()
                else -> n
            }
        })
    }

    /** What a system project stage costs now. */
    fun stageCost(s: ProjectStage): Cost = lighter(s.cost)

    // ---- running everything ----

    fun tick(dt: Double, now: Long, speed: Double = 1.0) {
        game.time += dt
        for (w in worlds) w.tick(dt, now, speed)
        updateBeams()
        tickRoutes(dt * speed)
        tickAsteroids(dt * speed)
        // Colony rockets land and set up their bases.
        val landed = game.flights.filter { f -> f.secondsLeft - dt * speed <= 0 }
        game.flights.forEach { it.secondsLeft -= dt * speed }
        for (f in landed) {
            game.flights.remove(f)
            if (f.to in game.worlds) continue
            val ws = WorldState.founded(f.to, game::newId)
            f.cargo.forEach { (r, n) -> ws.resources[r] = ws.resources.getValue(r) + n }
            game.worlds[f.to] = ws
        }
    }

    // ---- the Olympus Data Core's AI (Mars) ----

    /** Stages of the Olympus Data Core that have finished compiling, 0 to 3: its AI works from the first. */
    fun aiStages(): Int = stagesBuilt("mars", "data_core")

    /** Whether [core] is taking spare power into its charge now: compiled, working and not yet full. */
    internal fun aiCanCharge(w: WorldEngine, core: Placed): Boolean =
        aiStages() > 0 && w.computeLeft(core) <= 0 && core.damaged <= 0 && game.aiCharge < AI_CHARGE - 1e-9

    /** Puts up to [energy] into the charge; returns what it took. */
    internal fun chargeAi(energy: Double): Double {
        val take = min(energy, AI_CHARGE - game.aiCharge).coerceAtLeast(0.0)
        game.aiCharge += take
        return take
    }

    /** Fully charged: ready to fabricate. */
    fun aiReady() = aiStages() > 0 && game.aiCharge >= AI_CHARGE - 1e-6

    /** What one fabrication makes of [r]: half as much again with each stage after the first. */
    fun fabricateLoad(r: Res): Double = (FABRICATE_LOAD[r] ?: 0.0) * (1 + 0.5 * (aiStages() - 1).coerceAtLeast(0))

    /**
     * Spend a full charge: the AI fabricates one load of [r] (a basic material) at the base on [worldId] (as much as
     * fits). Returns why it can't, or null.
     */
    fun fabricate(worldId: String, r: Res): String? {
        if (aiStages() == 0) return "The Olympus Data Core has to finish compiling its first stage."
        if (r !in FABRICATE_LOAD) return "The AI can only make basic materials."
        if (!aiReady()) return "It's still charging."
        if (worldId !in game.worlds) return "You have no base there."
        world(worldId).add(r, fabricateLoad(r))
        game.aiCharge = 0.0
        return null
    }

    /** Everything in this version is finished: free play from here. */
    fun gameComplete() = game.systemComplete

    companion object {
        /**
         * How much of a base circle of [radius] real placement manages to fill with buildings: measured (PackingTest) at
         * about 52% at radius 2.5, rising to 61% at 6.5, as the gaps at the edge matter less in a bigger circle.
         */
        fun packing(radius: Double): Double = 0.665 * (1 - 0.53 / radius)

        /**
         * How fast each material flows on each world against the base numbers in [MoonData] and [Worlds]: what buildings
         * make and use (a converter's inputs keep pace with what it makes), drone loads, the fuel generators and rockets
         * burn, and the least a supply crate brings. Prices stay as they are, so this is what makes materials something
         * you plan for as well as research. Keys are "world.MATERIAL" (like "moon.REGOLITH") or "MATERIAL" for every
         * world; tuned with the balance simulator (see docs/balance.md). Mutable only so the balance tests can try others.
         */
        val FLOW_RATES: MutableMap<String, Double> = java.util.concurrent.ConcurrentHashMap(defaultFlowRates())

        /**
         * Each world's own flows. The Moon is the gentle one to learn on; Mercury is rich in metal (and power) but its
         * challenge is heat; Venus makes carbon from its air but has to lift everything it builds; Mars is short of power
         * and slow on ice. Each world's rare material (silicon, carbon, argon) only comes from its own buildings.
         */
        private fun defaultFlowRates(): Map<String, Double> = buildMap {
            fun world(id: String, vararg flows: Pair<Res, Double>) = flows.forEach { (r, v) -> put("$id.${r.name}", v) }
            world("moon", Res.REGOLITH to 0.0119, Res.METAL to 0.0357, Res.ICE to 0.0298, Res.WATER to 0.0179, Res.FUEL to 0.0298,
                Res.HELIUM3 to 0.0238, Res.CARBON to 0.0374, Res.SILICON to 0.0595, Res.ARGON to 0.0595)
            world("mercury", Res.REGOLITH to 0.0179, Res.METAL to 0.0428, Res.ICE to 0.0357, Res.WATER to 0.0357, Res.FUEL to 0.0255,
                Res.HELIUM3 to 0.0286, Res.CARBON to 0.0449, Res.SILICON to 0.0714, Res.ARGON to 0.0714)
            world("venus", Res.REGOLITH to 0.0595, Res.METAL to 0.051, Res.ICE to 0.0595, Res.WATER to 0.0595, Res.FUEL to 0.0595,
                Res.HELIUM3 to 0.0476, Res.CARBON to 0.102, Res.SILICON to 0.119, Res.ARGON to 0.119)
            world("mars", Res.REGOLITH to 0.0225, Res.METAL to 0.0327, Res.ICE to 0.017, Res.WATER to 0.0298, Res.FUEL to 0.0213,
                Res.HELIUM3 to 0.0238, Res.CARBON to 0.0374, Res.SILICON to 0.0595, Res.ARGON to 0.0595)
        }

        fun flowRate(world: String, r: Res): Double = (FLOW_RATES["$world.${r.name}"] ?: FLOW_RATES[r.name] ?: 1.0) * FLOW_SCALE

        /**
         * Every material everywhere flows at this many times [FLOW_RATES]: raised research prices ([Pace.LENGTH]) are
         * matched by slower materials, so a longer game keeps the same mix of waiting for research and for materials.
         */
        @Volatile var FLOW_SCALE = 1.0
        /**
         * Every building draws this many times its listed power, so power has to be planned: keys are world ids, and
         * "all" for the rest. The Moon's long night makes it plan most for power; Venus has to lift every panel and
         * battery it adds, so it draws less; Mercury, where all the power it uses turns into heat, draws less too; Mars, the power-poor world, draws most for its weak sun. Mutable only so the
         * balance tests can try others.
         */
        val POWER_USES: MutableMap<String, Double> = java.util.concurrent.ConcurrentHashMap(mapOf("all" to 2.0, "moon" to 3.0, "venus" to 0.8, "mars" to 2.6, "mercury" to 1.2))

        fun powerUse(world: String): Double = POWER_USES[world] ?: POWER_USES["all"] ?: 1.0

        /** Storage (the base's own and the silos') is this many times the numbers in [MoonData]. */
        @Volatile var STORAGE_SCALE = 1.0
        /**
         * Mercury's sun heat on each tile, and Venus's weight of each building, against [Worlds]: turned up so that even
         * a player who plays well has to keep building radiators and lift as the base grows (tuned with the simulator).
         */
        @Volatile var SUN_HEAT = 2.5
        @Volatile var WEIGHT = 2.0

        const val OVERCLOCK_FACTOR = 1.5
        const val OVERCLOCK_PER_ANSWER_MS = 30_000L
        const val OVERCLOCK_MAX_MS = 10 * 60_000L
        const val CRATE_EVERY = 10
        const val CRATE_SECONDS = 180.0
        /** Power a full charge of the Olympus Data Core takes. */
        const val AI_CHARGE = 20_000.0
        /** What one fabrication makes with the first stage (more with each stage after). */
        val FABRICATE_LOAD = mapOf(Res.REGOLITH to 300.0, Res.METAL to 120.0, Res.ICE to 150.0, Res.WATER to 150.0, Res.FUEL to 120.0)
        /** The least a supply crate brings of each basic material. */
        val CRATE_MINIMUM = mapOf(Res.REGOLITH to 15.0, Res.METAL to 4.0, Res.ICE to 4.0, Res.WATER to 4.0)

        /** Metal to repair one whole building's worth of wear, per level (what the maintenance drones pay). */
        const val REPAIR_METAL = 30.0
        /** Repairing by hand costs this many times as much as the maintenance drones do. */
        const val HAND_REPAIR = 2.0
        /** Wear from a meteor that gets through. */
        const val METEOR_WEAR = 0.1
        /** Network research can cut material prices by at most this share. */
        const val MAX_MATERIAL_SAVING = 0.4
        /** A building is worth repairing once it's worn below this. */
        const val REPAIR_BELOW = 0.95
        /** Refineries leave at least this much of each of their inputs in store (so you can still build with it). */
        const val INPUT_RESERVE = 50.0

        /** Seconds for Solar Arrays to fold away (or open up) for a dust storm. */
        const val FOLD_SECONDS = 45.0
        /** Seconds of repairs a drone needs after being caught out by a storm front. */
        const val DRONE_STORM_REPAIR = 180.0
        /** Condition a storm front scours off an open Solar Array. */
        const val STORM_SCOUR = 0.012
        /** What an asteroid holds of each common material (times its size). */
        val ASTEROID_COMMONS = mapOf(Res.REGOLITH to 240.0, Res.METAL to 90.0, Res.ICE to 120.0)
        /** The chance an asteroid holds a rare material, and how much (times its size). */
        const val RARE_CHANCE = 0.35
        const val RARE_AMOUNT = 30.0
        /** The epic a building's final level takes. */
        const val FINAL_EPIC = 3.0
        /** Each relay's upgrade: its epic and what it costs. */
        val RELAY_UPGRADES = mapOf("asteroid_tracker" to Res.QUANTIUM, "transfer_relay" to Res.AXIOMITE, "weather_relay" to Res.LOGICITE)
        const val RELAY_UPGRADE_EPIC = 6.0
        const val RELAY_UPGRADE_METAL = 400.0
        /** Seconds of warning before a storm (the Weather Relay). */
        const val WARN_SECONDS = 120.0
        /** The Asteroid Tracker spots its first asteroid this soon after it's up. */
        const val FIRST_ASTEROID_SECONDS = 240.0

        fun clockText(seconds: Double): String {
            val s = seconds.coerceAtLeast(0.0).toInt()
            val h = s / 3600
            val m = (s % 3600) / 60
            return if (h > 0) "${h} h ${m} min" else "${m} min"
        }
    }
}
