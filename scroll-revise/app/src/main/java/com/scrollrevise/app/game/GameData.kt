package com.scrollrevise.app.game

import kotlin.math.pow

/**
 * The three research currencies, one per subject. You only earn them by answering questions, and
 * every building, upgrade and research costs exactly one of them, so revising is what drives the base.
 * Over the whole game each is needed about equally (see docs/balance.md); each world leans on the
 * subject that fits it.
 */
enum class Research(val label: String, val subjectPrefix: String, val subjectName: String, val look: String) {
    BITS("Bits", "Computer Science", "Computer Science", "cyan data cubes"),
    SPARKS("Sparks", "Physics", "Physics", "golden energy orbs"),
    PROOFS("Proofs", "Maths", "Maths", "violet crystals");

    /** The epic material that goes with this subject (from its kind of asteroid). */
    val epic: Res get() = when (this) {
        BITS -> Res.LOGICITE
        SPARKS -> Res.QUANTIUM
        PROOFS -> Res.AXIOMITE
    }

    companion object {
        fun forSubject(subject: String): Research? = entries.firstOrNull { subject.startsWith(it.subjectPrefix) }
    }
}

/**
 * How rare a material is (shown as its icon's background: grey, yellow, purple). Commons are the everyday ones you make
 * everywhere; rares are the three subject worlds' own (made only there, and slowly); epics come only from asteroids, a
 * few at a time.
 */
enum class Rarity { COMMON, RARE, EPIC }

/** Physical resources, made by buildings and brought in by drones. */
enum class Res(val label: String, val rarity: Rarity = Rarity.COMMON) {
    REGOLITH("Regolith"),
    ICE("Ice"),
    WATER("Water"),
    METAL("Metal"),
    HELIUM3("Helium-3"),
    FUEL("Rocket fuel"),
    /** Venus: split from the carbon dioxide air. */
    CARBON("Carbon", Rarity.RARE),
    /** Mercury: drawn out of its regolith in a Silicon Works. */
    SILICON("Silicon", Rarity.RARE),
    /** Mars: left over from the air the Sabatier Reactors breathe in. */
    ARGON("Argon", Rarity.RARE),
    /** From Mathsteroids: crystals grown in perfect lattices. Final building levels (Maths) and the Transfer Relay's upgrade. */
    AXIOMITE("Axiomite", Rarity.EPIC),
    /** From Physicoids: matter in a strange, energetic state. Final building levels (Physics) and the Asteroid Tracker's upgrade. */
    QUANTIUM("Quantium", Rarity.EPIC),
    /** From Computoids: naturally formed logic, like a crystal circuit. Final building levels (Computer Science) and the Weather Relay's upgrade. */
    LOGICITE("Logicite", Rarity.EPIC),
}

/**
 * How long the game is. Every research price in the game is written as if the whole game took about
 * 85 hours of revision, then scaled by [scale] here: the real game is meant to take about 200 hours,
 * the time it takes to revise all three A Levels to an A*. Cheap early prices scale less, so you can
 * still build something within minutes of starting. (Materials aren't scaled; how fast they come in is GameEngine.FLOW_RATES.)
 */
object Pace {
    const val LENGTH = 1.9

    fun scale(n: Double): Double {
        if (n <= 0) return n
        val f = 1 + (LENGTH - 1) * (n / 60.0).coerceAtMost(1.0)
        return Math.round(n * f).toDouble()
    }
}

/** A price: one research currency plus some physical resources. */
data class Cost(val research: Research?, val amount: Double, val resources: Map<Res, Double> = emptyMap()) {
    fun times(f: Double) = Cost(research, amount * f, resources.mapValues { it.value * f })
    /** Research times [researchF], materials times [materialF]. */
    fun grown(researchF: Double, materialF: Double) = Cost(research, amount * researchF, resources.mapValues { it.value * materialF })
}

/**
 * A kind of building. Rates are per second at level 1; each level multiplies them by [LEVEL_GROWTH].
 * [power] is generated (positive) or used (negative) while working. [w] x [h] is how many tiles it
 * covers (long ones can be turned round).
 */
data class BuildingType(
    val id: String,
    val name: String,
    val description: String,
    val cost: Cost,
    val produces: Map<Res, Double> = emptyMap(),
    val consumes: Map<Res, Double> = emptyMap(),
    val power: Double = 0.0,
    /** Generates power only in daylight. */
    val solar: Boolean = false,
    val batteryCapacity: Double = 0.0,
    val storage: Double = 0.0,
    /** Every building on its world works this much faster per level, e.g. 0.05 = +5% (Research Labs). */
    val productionBonus: Double = 0.0,
    /** Extra drone cargo per level, e.g. 0.15 = +15%. */
    val cargoBonus: Double = 0.0,
    val maxLevel: Int = 8,
    /** Only one allowed. */
    val unique: Boolean = false,
    val w: Int = 1,
    val h: Int = 1,
    /** Drone Bay: drones it can hold at level 1 (one more per level). */
    val droneSlots: Int = 0,
    /** A project built in stages, each with its own price (the Mass Driver). */
    val stages: List<Cost> = emptyList(),
    /**
     * Generators that only run when needed and burn fuel for it: fuel used per second for each unit
     * of power they make (fusion burns helium-3, fuel cells burn water).
     */
    val fuelPerPower: Map<Res, Double> = emptyMap(),
    /** When there isn't enough power for everything, lower numbers get it first (Priority beats all). */
    val powerOrder: Int = 5,
    /** Power beam transmitter (sends) or receiver (receives): how much it handles at level 1. */
    val beam: Double = 0.0,
    val receiver: Boolean = false,
    /** Launch Pad: rockets it can hold at level 1 (one more per level). */
    val padShips: Int = 0,
    /**
     * Projects that have to run (with power) for a while after each stage before the next one can
     * start: the Mars Data Core "compiles" for this many seconds per stage.
     */
    val computeSeconds: List<Double> = emptyList(),
    /** Heat it sheds into space per second at level 1 (Mercury's Radiators; twice as much in the dark). */
    val cooling: Double = 0.0,
    /** Heat it can soak up before the base overheats (Mercury's Molten Salt Store). */
    val heatBuffer: Double = 0.0,
    /** Ice, water and fuel it keeps safe from boiling off, of each, at level 1 (Ceres's Cryo Vault). */
    val vault: Double = 0.0,
    /** Point Defence: its chance of shooting down each meteor at level 1 (+10 points a level). */
    val defence: Double = 0.0,
    /** Maintenance Hub: condition it restores across the base per hour at level 1 (1.0 = one whole building). */
    val repairRate: Double = 0.0,
    /** Venus: weight a Lift Cell holds up at level 1 (every other building is weight; see WorldEngine.weight). */
    val lift: Double = 0.0,
    /** Wears out this many times as fast as other buildings (Venus's Surface Dredges, down at 460 °C). */
    val wearFactor: Double = 1.0,
) {
    val isGenerator get() = power > 0
    val isConsumer get() = power < 0
    val dispatchable get() = fuelPerPower.isNotEmpty()

    val isProject get() = stages.isNotEmpty()

    /** Each upgrade costs more than the last: its materials a little faster than its research ([MATERIAL_STEP]). */
    fun upgradeCost(toLevel: Int): Cost =
        if (isProject) stages[toLevel - 1] else cost.grown(UPGRADE_GROWTH.pow(toLevel - 1), (UPGRADE_GROWTH * MATERIAL_STEP).pow(toLevel - 1))

    /** Each extra copy of the same building costs more, so upgrading is worth it too (materials faster, [MATERIAL_COPY]). */
    fun buildCost(owned: Int): Cost = cost.grown(BUILD_ESCALATION.pow(owned), (BUILD_ESCALATION * MATERIAL_COPY).pow(owned))

    companion object {
        /** Each level multiplies output by this... */
        const val LEVEL_GROWTH = 1.6
        /** ...and each upgrade costs this much more than the last. */
        const val UPGRADE_GROWTH = 1.85
        const val BUILD_ESCALATION = 1.3
        /**
         * The materials in an upgrade or another copy grow this much faster than its research, so a bigger base keeps
         * needing more materials, not only more research. (Mutable only so the balance tests can try others.)
         */
        @Volatile @JvmStatic var MATERIAL_STEP = 1.0
        @Volatile @JvmStatic var MATERIAL_COPY = 1.0
        /** Power a building needs grows more slowly than what it makes, so upgrading saves power. */
        const val POWER_GROWTH = 1.35
        fun levelFactor(level: Int) = LEVEL_GROWTH.pow(level - 1)
        fun powerFactor(level: Int) = POWER_GROWTH.pow(level - 1)
    }
}

/** A research you can unlock in the research tree. */
data class Tech(
    val id: String,
    val name: String,
    val description: String,
    val cost: Cost,
    val requires: List<String> = emptyList(),
    val unlocksBuilding: String? = null,
    /** Grows the build grid to this size (always odd: the lander stays in the middle). */
    val gridSize: Int? = null,
    /** Multiplies every building's output. */
    val productionBonus: Double = 0.0,
    /** Multiplies one building type's output. */
    val buildingBonus: Pair<String, Double>? = null,
    val droneCargoBonus: Double = 0.0,
    val droneSpeedBonus: Double = 0.0,
    val extraDroneSlots: Int = 0,
    /** Every building uses this much less power, e.g. 0.2 = 20% less. */
    val powerSaving: Double = 0.0,
    /** Mercury: the Sun heats the base this much less, e.g. 0.4 = 40% less. */
    val sunShade: Double = 0.0,
    /** Ceres: things boil off this much more slowly, e.g. 0.5 = half as fast. */
    val sublimationCut: Double = 0.0,
    /** Ceres: every turret's chance of a hit goes up this much, e.g. 0.15 = 15 points. */
    val defenceBonus: Double = 0.0,
    /** Ceres: repairs go this much faster, e.g. 1.0 = twice as fast. */
    val repairBonus: Double = 0.0,
    /** Venus: the acid wears buildings this much less, e.g. 0.5 = half as fast. */
    val acidCut: Double = 0.0,
)

/**
 * A place outside the base where drones fetch resources. [x], [y] are in tiles from the lander.
 * [richness] scales a drone load; [total] limits a one-off find (the crashed probe). Some only show
 * up once the Observatory reaches [observatory].
 */
data class Deposit(
    val id: String,
    val name: String,
    val description: String,
    val resource: Res,
    val x: Double,
    val y: Double,
    val richness: Double,
    val observatory: Int = 0,
    val total: Double? = null,
)

/** What a Relay Network satellite does once it's up: each of the three has its own job. */
enum class RelayJob {
    /** Spots comets swinging in past the Sun, for rockets from any world to catch. */
    ASTEROIDS,
    /** Cargo and power beams can go by way of it when the Sun's in the way (paying for the longer trip). */
    TRANSFER,
    /** Warns you before a dust storm (and, later, other worlds' weather) arrives. */
    WEATHER,
}

/**
 * One stage of a system project: paid for in research, then launched as [launches] payloads from the
 * Moon's Mass Driver. A Relay Network stage is a satellite with its own [job]; a Dyson Swarm stage
 * (coming soon) adds [power] to what the swarm can beam to the world you aim it at.
 */
data class ProjectStage(
    val id: String,
    val name: String,
    val description: String,
    val cost: Cost,
    val launches: Int,
    val payload: Map<Res, Double>,
    val job: RelayJob? = null,
    val power: Double = 0.0,
) {
    val totalPayload get() = payload.mapValues { it.value * launches }
}

/** A great project for the whole Solar System, built in stages after the great projects in [opensAfter]. */
data class SystemProject(
    val id: String,
    val name: String,
    val description: String,
    val stages: List<ProjectStage> = emptyList(),
    val opensAfter: List<String> = emptyList(),
    /** Not in this version yet: shown, but can't be started. */
    val comingSoon: Boolean = false,
)

/**
 * A Solar System upgrade: it helps every world at once, and can be bought again and again (each level
 * costs [GROWTH] times the last). They open once the Moon is finished, so whatever subject you're
 * revising always has something useful to spend on, even while your newest world only takes one kind.
 */
data class SystemUpgrade(
    val id: String,
    val name: String,
    /** What one level does. */
    val description: String,
    val research: Research,
    val baseCost: Double,
    val maxLevel: Int,
    /** The world it's researched on: it opens once that world's great project is finished. */
    val world: String,
    val production: Double = 0.0,
    val cargo: Double = 0.0,
    val fuelSaving: Double = 0.0,
    val powerSaving: Double = 0.0,
    val droneCargo: Double = 0.0,
    /** Buildings on every world wear this much more slowly. */
    val wearSaving: Double = 0.0,
    /** Buildings, upgrades and techs on every world need this much less regolith and metal. */
    val materialSaving: Double = 0.0,
    /** Power beams deliver this much more of what they send (added to the share that arrives). */
    val beamBonus: Double = 0.0,
    /** Cargo boils off this share less on the way. */
    val transitCut: Double = 0.0,
) {
    fun cost(level: Int) = Cost(research, Pace.scale(Math.round(baseCost * GROWTH.pow(level)).toDouble()))

    companion object {
        const val GROWTH = 1.3
        /** Every line of network research has this many levels (so a world can be finished: 100%). */
        const val LEVELS = 6
        /**
         * Network research: once a world's great project is finished (which opens the next world), the world
         * isn't done yet: it has network research that helps every world, in that world's subject (the
         * Moon's in two), plus any of its own techs still to research. Finishing it off is what your other
         * subjects go on while you build the next world. None of it is needed to go on, and none of it
         * changes research: it helps the bases.
         */
        val all = listOf(
            SystemUpgrade("sys_cargo", "Logistics Network", "Rockets carry 25% more on every trip.", Research.BITS, 90.0, LEVELS,
                world = "moon", cargo = 0.25),
            SystemUpgrade("sys_drones", "Optimal Paths", "Drones on every world bring back 12% more.", Research.PROOFS, 90.0, LEVELS,
                world = "moon", droneCargo = 0.12),
            SystemUpgrade("sys_prefab", "Prefabricated Parts",
                "The Moon's factories turn out standard parts: buildings, upgrades and techs on every world need 5% less " +
                    "regolith and metal.",
                Research.BITS, 80.0, LEVELS, world = "moon", materialSaving = 0.05),
            SystemUpgrade("sys_power", "Superconductors", "Every building on every world uses 5% less power.", Research.SPARKS, 100.0, LEVELS,
                world = "mercury", powerSaving = 0.05),
            SystemUpgrade("sys_drive", "Ion Drives", "Rockets burn 10% less fuel on every trip.", Research.SPARKS, 90.0, LEVELS,
                world = "mercury", fuelSaving = 0.10),
            SystemUpgrade("sys_arrays", "Phased Arrays", "Sharper power beams from every world: 3% more of what they send arrives.",
                Research.SPARKS, 90.0, LEVELS, world = "mercury", beamBonus = 0.03),
            SystemUpgrade("sys_tanks", "Composite Tanks", "Venus carbon tanks: ice, water, fuel and helium-3 boil off 10% less " +
                "on the way between worlds.", Research.PROOFS, 90.0, LEVELS, world = "venus", transitCut = 0.10),
            SystemUpgrade("sys_hulls", "Composite Hulls", "Buildings on every world wear out 6% more slowly.", Research.PROOFS, 100.0, LEVELS,
                world = "venus", wearSaving = 0.06),
            SystemUpgrade("sys_auto", "Interplanetary Automation", "Every building on every world works 5% faster.",
                Research.BITS, 110.0, LEVELS, world = "mars", production = 0.05),
            SystemUpgrade("sys_netai", "Network AI", "Smarter routes: drones on every world bring back 5% more each trip.",
                Research.BITS, 110.0, LEVELS, world = "mars", droneCargo = 0.05),
        )

        private val byId by lazy { all.associateBy { it.id } }
        fun get(id: String) = byId[id] ?: throw NoSuchElementException("No upgrade $id")
    }
}

/**
 * Every kind of building, and the Moon (where you start). The other worlds are in [Worlds]; they use
 * the same buildings, but each world only allows some of them, and on Mercury, Mars and Ceres
 * everything is paid for in that world's subject.
 */
object MoonData {
    private fun c(r: Research?, n: Int, vararg res: Pair<Res, Int>) =
        Cost(r, Pace.scale(n.toDouble()), res.associate { it.first to it.second.toDouble() })

    val buildings: List<BuildingType> = listOf(
        BuildingType(
            "lander", "Lander", "Where you touched down: your base's HQ. Trickles out a little regolith and power, " +
                "and each upgrade adds storage.",
            c(Research.PROOFS, 40, Res.METAL to 20), produces = mapOf(Res.REGOLITH to 0.3), power = 4.0, storage = 80.0,
            unique = true,
        ),
        // ---- Sparks (Physics): power, digging and heat ----
        BuildingType(
            "drill", "Regolith Drill", "Drills the grey lunar soil, regolith, which almost everything is built from.",
            c(Research.SPARKS, 10, Res.REGOLITH to 15), produces = mapOf(Res.REGOLITH to 0.6), power = -1.5, powerOrder = 8,
        ),
        BuildingType(
            "solar", "Solar Array", "Panels that follow the sun. Near the pole the sun barely sets, but they still stop at night.",
            c(Research.SPARKS, 12, Res.REGOLITH to 20), power = 5.0, solar = true,
        ),
        BuildingType(
            "smelter", "Smelter", "Bakes regolith in a furnace to pull out metal.",
            c(Research.SPARKS, 30, Res.REGOLITH to 50),
            produces = mapOf(Res.METAL to 0.25), consumes = mapOf(Res.REGOLITH to 1.0), power = -4.0, powerOrder = 7,
        ),
        BuildingType(
            "battery", "Battery Bank", "Stores spare solar power for the lunar night.",
            c(Research.SPARKS, 35, Res.METAL to 20), batteryCapacity = 600.0,
        ),
        BuildingType(
            "fusion", "Fusion Reactor", "Fuses helium-3 for huge amounts of power, day and night. Takes up 2 × 2 tiles.",
            c(Research.SPARKS, 260, Res.METAL to 300, Res.REGOLITH to 300),
            power = 40.0, fuelPerPower = mapOf(Res.HELIUM3 to 0.0008), w = 2, h = 2,
        ),
        BuildingType(
            "fission", "Fission Reactor", "A small, sealed uranium reactor: steady power day and night, no fuel needed.",
            c(Research.SPARKS, 90, Res.METAL to 80, Res.REGOLITH to 60), power = 12.0,
        ),
        // ---- Bits (Computer Science): robots, automation and logistics ----
        BuildingType(
            "ice_miner", "Ice Miner", "A robot pump that digs water ice out of the permanently shadowed crater floor.",
            c(Research.BITS, 15, Res.REGOLITH to 25), produces = mapOf(Res.ICE to 0.4), power = -2.0, powerOrder = 6,
        ),
        BuildingType(
            "water_plant", "Water Plant", "Melts and filters ice into clean water.",
            c(Research.BITS, 35, Res.REGOLITH to 40, Res.ICE to 20),
            produces = mapOf(Res.WATER to 0.35), consumes = mapOf(Res.ICE to 0.4), power = -2.5, powerOrder = 5,
        ),
        BuildingType(
            "storage", "Storage Depot", "Crates and a silo, tracked by an inventory database: more room for every resource.",
            c(Research.BITS, 20, Res.REGOLITH to 40), storage = 150.0,
        ),
        BuildingType(
            "drone_bay", "Drone Bay", "Home to cargo drones that fly out to resource sites around the base and bring back " +
                "loads. Holds 2 drones, plus 1 per upgrade. Takes up 2 × 1 tiles.",
            c(Research.BITS, 70, Res.REGOLITH to 80, Res.METAL to 25), power = -2.0, w = 2, h = 1, droneSlots = 2, powerOrder = 4,
        ),
        BuildingType(
            "fuel_cell", "Fuel Cell Plant", "Splits water and recombines it for power, but only when the base needs it " +
                "(at night, say). Burns water as it goes.",
            c(Research.BITS, 60, Res.METAL to 40, Res.REGOLITH to 40), power = 10.0, fuelPerPower = mapOf(Res.WATER to 0.04),
        ),
        // ---- Proofs (Maths): surveying, measuring and big plans ----
        BuildingType(
            "concentrator", "Solar Concentrator", "Curved mirrors, shaped by geometry, focus sunlight onto a boiler: lots of " +
                "power in daylight. Takes up 2 × 2 tiles.",
            c(Research.PROOFS, 120, Res.METAL to 90, Res.REGOLITH to 120), power = 24.0, solar = true, w = 2, h = 2,
        ),
        BuildingType(
            "lab", "Research Lab", "Scientists keep improving the base's machines: each level makes every building on this " +
                "world work 5% faster.",
            c(Research.PROOFS, 70, Res.REGOLITH to 60, Res.METAL to 40), power = -3.0, productionBonus = 0.05, powerOrder = 2,
        ),
        BuildingType(
            "observatory", "Observatory", "Maps the surroundings: reveals the crashed probe and the helium-3 hotspot, and adds " +
                "15% to every drone load per level. Takes up 2 × 2 tiles.",
            c(Research.PROOFS, 110, Res.REGOLITH to 120, Res.METAL to 60), power = -3.0, cargoBonus = 0.15, w = 2, h = 2, powerOrder = 3,
            unique = true,
        ),
        BuildingType(
            "mass_driver", "Mass Driver", "The Moon's great project: an electromagnetic rail that throws cargo into orbit. " +
                "Built in three stages; later it launches the Relay Network's satellites. Takes up 3 × 1 tiles.",
            c(Research.PROOFS, 260, Res.REGOLITH to 1440, Res.METAL to 720), power = -2.0, w = 3, h = 1, unique = true, powerOrder = 9,
            maxLevel = 3,
            stages = listOf(
                c(Research.PROOFS, 260, Res.REGOLITH to 1440, Res.METAL to 720),
                c(Research.SPARKS, 300, Res.METAL to 1260, Res.WATER to 540),
                c(Research.BITS, 300, Res.METAL to 1260, Res.HELIUM3 to 140),
            ),
        ),
        // ---- getting around the Solar System ----
        BuildingType(
            "fuel_refinery", "Fuel Refinery", "Splits water into hydrogen and oxygen and chills them into rocket fuel.",
            c(Research.PROOFS, 70, Res.REGOLITH to 60, Res.METAL to 40),
            produces = mapOf(Res.FUEL to 0.2), consumes = mapOf(Res.WATER to 0.4), power = -4.0, powerOrder = 6,
        ),
        BuildingType(
            "sabatier", "Sabatier Reactor", "Turns Martian ice and the carbon dioxide air into methane rocket fuel, and keeps " +
                "the argon left over from the air (ion thrusters for the Relay Network run on it).",
            c(Research.BITS, 70, Res.REGOLITH to 60, Res.METAL to 40),
            produces = mapOf(Res.FUEL to 0.25, Res.ARGON to 0.04), consumes = mapOf(Res.ICE to 0.4), power = -3.0, powerOrder = 6,
        ),
        BuildingType(
            "launch_pad", "Launch Pad", "Rockets for founding bases on other worlds and running cargo between them. " +
                "Holds 1 rocket, plus 1 per upgrade. Takes up 2 × 2 tiles.",
            c(Research.PROOFS, 120, Res.REGOLITH to 150, Res.METAL to 100), power = -2.0, w = 2, h = 2, padShips = 1,
            maxLevel = 3, powerOrder = 4,
        ),
        BuildingType(
            "transmitter", "Power Transmitter", "Beams spare power by microwave to a Power Receiver on another world. " +
                "Uses the power it sends. Takes up 2 × 1 tiles.",
            c(Research.SPARKS, 110, Res.METAL to 120, Res.REGOLITH to 80), w = 2, h = 1, beam = 20.0, powerOrder = 3,
        ),
        BuildingType(
            "receiver", "Power Receiver", "A field of antennas that catches power beamed from a Transmitter on another world " +
                "(some is lost on the way). Takes up 2 × 1 tiles.",
            c(Research.BITS, 90, Res.METAL to 80, Res.REGOLITH to 60), w = 2, h = 1, beam = 20.0, receiver = true,
        ),
        BuildingType(
            "thermal_storage", "Molten Salt Store", "A tank of salt melted by the day's heat: a huge store of power for long nights.",
            c(Research.SPARKS, 60, Res.METAL to 60, Res.REGOLITH to 80), batteryCapacity = 2500.0, heatBuffer = 400.0,
        ),
        BuildingType(
            "radiator", "Radiator Fins", "Tall fins that shed the base's heat into space, twice as fast in the dark. Takes up " +
                "2 × 1 tiles.",
            c(Research.SPARKS, 25, Res.METAL to 30, Res.REGOLITH to 20), cooling = 8.0, w = 2, h = 1,
        ),
        BuildingType(
            "defence", "Point Defence", "A radar-guided turret that shoots down meteors heading for the base (anywhere in " +
                "it). Each turret has its own chance of stopping a rock, and they add up.",
            c(Research.PROOFS, 40, Res.METAL to 40, Res.REGOLITH to 30), power = -2.0, defence = 0.5, powerOrder = 2,
        ),
        BuildingType(
            "repair_hub", "Maintenance Hub", "A hangar of repair drones that keeps the base in good condition by itself, " +
                "fixing the most worn buildings first. Expensive to run: lots of power, and metal for every repair. " +
                "Takes up 2 × 1 tiles.",
            c(Research.BITS, 170, Res.METAL to 300, Res.REGOLITH to 200), power = -10.0, repairRate = 1.2, w = 2, h = 1,
            powerOrder = 3,
        ),
        BuildingType(
            "cryo_vault", "Cryo Vault", "A shaded, sealed cold store dug into the crust. Ice, water and fuel inside it don't " +
                "boil away, and it adds a little storage.",
            c(Research.PROOFS, 30, Res.REGOLITH to 50, Res.METAL to 20), vault = 150.0, storage = 60.0,
        ),
        BuildingType(
            "flux_tap", "Flux Tube Tap", "Taps the huge electric current that flows between Io and Jupiter: steady, enormous " +
                "power. Takes up 2 × 2 tiles.",
            c(Research.SPARKS, 300, Res.METAL to 400, Res.REGOLITH to 300), power = 60.0, w = 2, h = 2, unique = true,
        ),
        // ---- Venus: a city floating in the clouds ----
        BuildingType(
            "lift_cell", "Lift Cell", "A giant envelope of breathable air (on Venus, ordinary air floats in the heavy " +
                "carbon dioxide). Each holds up part of the city: every other building is weight.",
            c(Research.PROOFS, 20, Res.METAL to 20, Res.REGOLITH to 20), lift = 12.0,
        ),
        BuildingType(
            "acid_condenser", "Acid Condenser", "Scoops droplets of sulphuric acid out of the clouds and splits water from them.",
            c(Research.PROOFS, 25, Res.METAL to 30, Res.REGOLITH to 20), produces = mapOf(Res.WATER to 0.25), power = -3.0,
        ),
        BuildingType(
            "carbon_cracker", "Carbon Cracker", "Splits carbon dioxide (the air outside is 96% CO₂) into carbon and oxygen. " +
                "Power hungry.",
            c(Research.PROOFS, 45, Res.METAL to 50, Res.REGOLITH to 30), produces = mapOf(Res.CARBON to 0.2), power = -8.0,
        ),
        BuildingType(
            "silicon_works", "Silicon Works", "Melts regolith in a furnace lit by focused sunlight and draws out pure silicon, " +
                "for the Relay Network's solar wings and electronics. Power hungry, so it makes a lot of heat.",
            c(Research.SPARKS, 60, Res.METAL to 50, Res.REGOLITH to 40),
            produces = mapOf(Res.SILICON to 0.12), consumes = mapOf(Res.REGOLITH to 0.6), power = -10.0, powerOrder = 7,
        ),
        BuildingType(
            "dredge", "Surface Dredge", "Lowers a heat-proof bucket 50 km on a cable to the 460 °C surface and hauls up rock " +
                "and metal. The heat wears it out five times as fast as anything else.",
            c(Research.PROOFS, 30, Res.METAL to 25, Res.REGOLITH to 10), produces = mapOf(Res.REGOLITH to 0.5, Res.METAL to 0.12),
            power = -4.0, wearFactor = 5.0,
        ),
        // ---- each world's great project ----
        BuildingType(
            "helios", "Helios Array", "Mercury's great project: a vast field of mirrors and transmitters. Each stage makes " +
                "Mercury's power beams stronger and lose less on the way. Takes up 3 × 2 tiles.",
            c(Research.SPARKS, 260, Res.METAL to 1620, Res.REGOLITH to 1080), power = -3.0, w = 3, h = 2, unique = true, maxLevel = 3,
            powerOrder = 9,
            stages = listOf(
                c(Research.SPARKS, 260, Res.METAL to 1620, Res.REGOLITH to 1080),
                c(Research.SPARKS, 320, Res.METAL to 2340, Res.WATER to 540),
                c(Research.SPARKS, 380, Res.METAL to 3060, Res.FUEL to 540),
            ),
        ),
        BuildingType(
            "sky_foundry", "Sky Foundry", "Venus's great project: weaves carbon from the air into composites lighter and " +
                "stronger than steel. Each stage makes every building on every world cost 8% less metal. Takes up 3 × 2 tiles.",
            c(Research.PROOFS, 260, Res.METAL to 1080, Res.CARBON to 1080), power = -6.0, w = 3, h = 2, unique = true, maxLevel = 3,
            powerOrder = 9,
            stages = listOf(
                c(Research.PROOFS, 260, Res.METAL to 1080, Res.CARBON to 1080),
                c(Research.PROOFS, 320, Res.METAL to 1620, Res.CARBON to 1620),
                c(Research.PROOFS, 380, Res.CARBON to 2160, Res.FUEL to 540),
            ),
        ),
        BuildingType(
            "data_core", "Olympus Data Core", "Mars's great project: a planet-scale computer, the brain of the Relay Network. " +
                "After each stage it must run (using lots of power) to compile before the next can start. Once a stage has " +
                "compiled, its AI soaks up Mars's spare power; fully charged, it can fabricate a load of any basic material at " +
                "any of your bases (more with each stage). Takes up 2 × 2 tiles.",
            c(Research.BITS, 300, Res.METAL to 1260, Res.REGOLITH to 900), power = -15.0, w = 2, h = 2, unique = true, maxLevel = 3,
            powerOrder = 9,
            stages = listOf(
                c(Research.BITS, 300, Res.METAL to 1260, Res.REGOLITH to 900),
                c(Research.BITS, 380, Res.METAL to 1800, Res.WATER to 540),
                c(Research.BITS, 460, Res.METAL to 2340, Res.FUEL to 540),
            ),
            computeSeconds = listOf(900.0, 1200.0, 1500.0),
        ),
        BuildingType(
            "shipyard", "Orbital Shipyard", "Ceres's great project: in its low gravity, a shipyard big enough to build the " +
                "ship for Jupiter. Takes up 3 × 2 tiles.",
            c(Research.PROOFS, 300, Res.METAL to 800, Res.REGOLITH to 500), power = -4.0, w = 3, h = 2, unique = true, maxLevel = 3,
            powerOrder = 9,
            stages = listOf(
                c(Research.PROOFS, 300, Res.METAL to 800, Res.REGOLITH to 500),
                c(Research.PROOFS, 380, Res.METAL to 1200, Res.FUEL to 300),
                c(Research.PROOFS, 460, Res.METAL to 1600, Res.FUEL to 600),
            ),
        ),
        BuildingType(
            "ring_station", "Jovian Ring Station", "The last great project before the swarm: a ring of habitats and docks in " +
                "orbit round Jupiter. Takes up 3 × 2 tiles.",
            c(Research.BITS, 900, Res.METAL to 2000, Res.REGOLITH to 1200), power = -6.0, w = 3, h = 2, unique = true, maxLevel = 3,
            powerOrder = 9,
            stages = listOf(
                c(Research.BITS, 900, Res.METAL to 2000, Res.REGOLITH to 1200),
                c(Research.SPARKS, 1100, Res.METAL to 2500, Res.HELIUM3 to 300),
                c(Research.PROOFS, 1300, Res.METAL to 3000, Res.FUEL to 800),
            ),
        ),
    )

    val techs: List<Tech> = listOf(
        // Sparks
        Tech("drill", "Drilling", "Build Regolith Drills.", c(Research.SPARKS, 8), unlocksBuilding = "drill"),
        Tech("solar", "Solar Power", "Build Solar Arrays.", c(Research.SPARKS, 12), unlocksBuilding = "solar"),
        Tech("smelt", "Smelting", "Build Smelters.", c(Research.SPARKS, 30), listOf("drill", "solar"), unlocksBuilding = "smelter"),
        Tech("battery", "Energy Storage", "Build Battery Banks.", c(Research.SPARKS, 45), listOf("smelt"), unlocksBuilding = "battery"),
        Tech("fission", "Fission Power", "Build Fission Reactors: steady power, day and night.", c(Research.SPARKS, 90), listOf("battery"),
            unlocksBuilding = "fission"),
        Tech("grid", "Smart Grid", "Every building uses 20% less power.", c(Research.SPARKS, 130), listOf("battery"), powerSaving = 0.2),
        Tech("nightshift", "Night Shift", "Battery Banks hold 50% more.", c(Research.SPARKS, 120), listOf("battery"),
            buildingBonus = "battery" to 0.5),
        Tech("thermal", "Hot Furnaces", "Smelters make 40% more metal.", c(Research.SPARKS, 100), listOf("battery"),
            buildingBonus = "smelter" to 0.4),
        Tech("drills2", "Diamond Bits", "Drills dig 50% more regolith.", c(Research.SPARKS, 160), listOf("thermal"),
            buildingBonus = "drill" to 0.5),
        Tech("panels2", "Better Cells", "Solar Arrays make 40% more power.", c(Research.SPARKS, 200), listOf("drills2"),
            buildingBonus = "solar" to 0.4),
        Tech("fusion", "Fusion Power", "Build Fusion Reactors (they need helium-3, which drones can fetch once the " +
            "Observatory has found it).", c(Research.SPARKS, 260), listOf("panels2"), unlocksBuilding = "fusion"),
        // Bits
        Tech("ice", "Ice Prospecting", "Build Ice Miners.", c(Research.BITS, 10), unlocksBuilding = "ice_miner"),
        Tech("depot", "Logistics", "Build Storage Depots.", c(Research.BITS, 20), unlocksBuilding = "storage"),
        Tech("water", "Water Processing", "Build Water Plants.", c(Research.BITS, 30), listOf("ice"), unlocksBuilding = "water_plant"),
        Tech("drones", "Cargo Drones", "Build Drone Bays: drones fetch regolith, ice and metal from sites around the base.",
            c(Research.BITS, 60), listOf("depot"), unlocksBuilding = "drone_bay"),
        Tech("fuelcells", "Fuel Cells", "Build Fuel Cell Plants: power on demand from water.", c(Research.BITS, 50), listOf("water"),
            unlocksBuilding = "fuel_cell"),
        Tech("icedrills", "Ice Drills", "Ice Miners dig 50% more ice.", c(Research.BITS, 110), listOf("water"),
            buildingBonus = "ice_miner" to 0.5),
        Tech("auto1", "Automation I", "Every building works 15% faster.", c(Research.BITS, 100), listOf("water"),
            productionBonus = 0.15),
        Tech("cargo", "Bigger Pods", "Drones carry 50% more.", c(Research.BITS, 140), listOf("drones"), droneCargoBonus = 0.5),
        Tech("filters", "Better Filters", "Water Plants make 40% more water.", c(Research.BITS, 130), listOf("auto1"),
            buildingBonus = "water_plant" to 0.4),
        Tech("maintenance", "Maintenance Drones", "Build a Maintenance Hub: repair drones that keep worn buildings going by " +
            "themselves. Costly to run.", c(Research.BITS, 180), listOf("drones", "survey7"), unlocksBuilding = "repair_hub"),
        Tech("swarm", "Drone Swarms", "Every Drone Bay holds one more drone.", c(Research.BITS, 220), listOf("cargo"),
            extraDroneSlots = 1),
        Tech("auto2", "Automation II", "Every building works another 25% faster.", c(Research.BITS, 260), listOf("filters", "swarm"),
            productionBonus = 0.25),
        // Proofs
        Tech("survey5", "Survey: 5 × 5", "Grow the base to a 5 × 5 grid.", c(Research.PROOFS, 15), gridSize = 5),
        Tech("mirrors", "Parabolic Mirrors", "Build Solar Concentrators: big power in daylight.", c(Research.PROOFS, 90),
            listOf("survey5"), unlocksBuilding = "concentrator"),
        Tech("sinter", "Sintering", "The lander makes twice as much regolith.", c(Research.PROOFS, 60), listOf("survey5"),
            buildingBonus = "lander" to 1.0),
        Tech("survey7", "Survey: 7 × 7", "Grow the base to a 7 × 7 grid.", c(Research.PROOFS, 60), listOf("survey5"), gridSize = 7),
        Tech("lab", "Research Lab", "Build Research Labs.", c(Research.PROOFS, 80), listOf("survey7"), unlocksBuilding = "lab"),
        Tech("observatory", "Astronomy", "Build an Observatory to find new resource sites.", c(Research.PROOFS, 100),
            listOf("survey7"), unlocksBuilding = "observatory"),
        Tech("learning", "Process Optimisation", "Every building here works 10% faster.", c(Research.PROOFS, 150), listOf("lab"),
            productionBonus = 0.1),
        Tech("survey9", "Survey: 9 × 9", "Grow the base to a 9 × 9 grid.", c(Research.PROOFS, 160, Res.REGOLITH to 300), listOf("lab"), gridSize = 9),
        Tech("orbits", "Flight Dynamics", "Drones fly 30% faster.", c(Research.SPARKS, 180), listOf("observatory"), droneSpeedBonus = 0.3),
        Tech("optimise", "Optimised Geometry", "Storage Depots hold 50% more.", c(Research.PROOFS, 200), listOf("survey9"),
            buildingBonus = "storage" to 0.5),
        Tech("survey11", "Survey: 11 × 11", "Grow the base to an 11 × 11 grid.", c(Research.PROOFS, 220, Res.REGOLITH to 600, Res.METAL to 150), listOf("survey9"),
            gridSize = 11),
        Tech("refining", "Rocket Fuel", "Build Fuel Refineries: water into rocket fuel.", c(Research.PROOFS, 70), listOf("survey5"),
            unlocksBuilding = "fuel_refinery"),
        Tech("rocketry", "Rocketry", "Build Launch Pads: rockets to found bases on Mercury, Mars and Ceres, and to carry " +
            "cargo between worlds.", c(Research.PROOFS, 140), listOf("refining", "survey7"), unlocksBuilding = "launch_pad"),
        Tech("beams", "Power Beaming", "Build Power Transmitters, to send spare power to other worlds.", c(Research.SPARKS, 150),
            listOf("fission"), unlocksBuilding = "transmitter"),
        Tech("receivers", "Rectennas", "Build Power Receivers, to catch power beamed from other worlds.", c(Research.BITS, 110),
            listOf("water"), unlocksBuilding = "receiver"),
        Tech("massdriver", "Mass Driver", "Build the Mass Driver: finish all three stages to complete the Moon. Later it launches the Dyson swarm.",
            c(Research.PROOFS, 250), listOf("optimise", "orbits"), unlocksBuilding = "mass_driver"),
    )

    val deposits: List<Deposit> = listOf(
        Deposit("flats", "Regolith Flats", "Loose, fine regolith that's easy to scoop.", Res.REGOLITH, 8.5, 7.5, 1.0),
        Deposit("ice_field", "Crater Ice Field", "Water ice frozen in the crater's permanent shadow.", Res.ICE, -10.5, 2.5, 1.0),
        Deposit("ilmenite", "Ilmenite Outcrop", "Iron-titanium ore: drones bring back refined metal.", Res.METAL, 9.5, -8.0, 0.45),
        Deposit("probe", "Crashed Probe", "An old lander's wreck, full of salvageable metal (until it's used up).", Res.METAL,
            -6.5, -11.0, 2.5, observatory = 1, total = 500.0),
        Deposit("he3", "Helium-3 Hotspot", "Regolith soaked in helium-3 from the solar wind: fuel for fusion.", Res.HELIUM3,
            14.0, 1.5, 0.15, observatory = 1),
    )

    private fun stage(id: String, name: String, description: String, cost: Cost, launches: Int, payload: Map<Res, Double>,
                      job: RelayJob? = null, power: Double = 0.0) = ProjectStage(id, name, description, cost, launches, payload, job, power)

    /**
     * The great projects for the whole Solar System, launched stage by stage from the Moon's Mass Driver
     * (the subjects take turns). Only the Relay Network is in this version; the rest are coming soon.
     */
    val systemProjects: List<SystemProject> = listOf(
        SystemProject(
            "relay", "Relay Network",
            "Three relay satellites, launched one after another from the Moon's Mass Driver as soon as it's finished: the " +
                "Asteroid Tracker, then the Transfer Relay, then the Weather Relay. Each does its own job, and each needs a lot " +
                "of metal and the rare material only one other world makes (silicon, carbon, argon), shipped to the Moon by " +
                "cargo route, so you build them as you reach those worlds.",
            opensAfter = listOf("mass_driver"),
            stages = listOf(
                stage("asteroid_tracker", "Asteroid Tracker", "A telescope out on the Earth's orbit, watching the inner sky. It " +
                    "spots asteroids passing through, and any world with a free rocket can go and mine one: you won't know what " +
                    "kind until the rocket gets there, and it takes three right answers to break it open. Its solar wings need " +
                    "silicon from Mercury.",
                    c(Research.SPARKS, 1500), 36, mapOf(Res.METAL to 34.0, Res.SILICON to 10.0), job = RelayJob.ASTEROIDS),
                stage("transfer_relay", "Transfer Relay", "Sits far above the Sun, out of the plane of the planets, where it " +
                    "can always see every world. Cargo and power beams can go by way of it when the Sun's in the way: any " +
                    "time, but they pay for the trip there and on (fuel, flight time, boil-off and beam losses). Its big dish " +
                    "is carbon fibre, so it needs carbon from Venus.",
                    c(Research.PROOFS, 1500), 36, mapOf(Res.METAL to 30.0, Res.CARBON to 10.0), job = RelayJob.TRANSFER),
                stage("weather_relay", "Weather Relay", "Watches Mars from its L1 point and warns you before a dust storm " +
                    "arrives, in time to fold the solar arrays and bring the drones home. (Later worlds' weather too.) Its " +
                    "ion thrusters run on argon from Mars.",
                    c(Research.BITS, 1500), 36, mapOf(Res.METAL to 32.0, Res.ARGON to 10.0), job = RelayJob.WEATHER),
            ),
        ),
        SystemProject(
            "dyson", "Dyson Swarm", "A swarm of solar collectors circling the Sun that beams its power to whichever world " +
                "you aim it at. Re-aim it whenever you like; every stage makes the beam stronger.",
            opensAfter = listOf("ring_station"), comingSoon = true,
            stages = listOf(
                stage("dyson_1", "Pathfinder Collectors", "The first handful of mirrored collectors, to test the orbit.",
                    c(Research.BITS, 250), 30, mapOf(Res.METAL to 120.0, Res.REGOLITH to 160.0), power = 20.0),
                stage("dyson_2", "First Ring", "A thin ring of collectors circling the Sun.",
                    c(Research.SPARKS, 325), 37, mapOf(Res.METAL to 140.0, Res.WATER to 40.0), power = 25.0),
                stage("dyson_3", "Full Swarm", "Thousands of collectors in many rings: a true Dyson swarm.",
                    c(Research.PROOFS, 850), 67, mapOf(Res.METAL to 280.0, Res.HELIUM3 to 14.0), power = 120.0),
            ),
        ),
        SystemProject("fusion_torch", "Fusion Torch Fleet",
            "Fast fusion ships running on Europa's deuterium and Titan's methane. Send one on an express run: it carries a " +
                "load between any two worlds in a fraction of the time, straight across the system.",
            comingSoon = true),
        SystemProject("starship", "Interstellar Starship",
            "A ship for another star, with a part from every world: the Moon's hull, Mercury's sail lasers, Venus's carbon " +
                "frame, the Mars AI and more. Launching it ends the story.", comingSoon = true),
    )

    fun project(id: String) = systemProjects.first { it.id == id }

    /** The Mass Driver can launch one payload this often (seconds). */
    const val LAUNCH_SECONDS = 6.0
    /** Power the Mass Driver needs while launching (instead of its idle 2). */
    const val LAUNCH_POWER = 12.0

    // Looked up by id many times a tick: indexed, not searched.
    private val buildingsById by lazy { buildings.associateBy { it.id } }
    private val techsById by lazy { techs.associateBy { it.id } }
    fun building(id: String) = buildingsById[id] ?: throw NoSuchElementException("No building $id")
    fun tech(id: String) = techsById[id] ?: throw NoSuchElementException("No tech $id")
    fun deposit(id: String) = deposits.first { it.id == id }

    /** Base storage for each resource before depots and lander upgrades. */
    const val BASE_STORAGE = 120.0
    const val START_GRID = 3

    // Drones
    const val DRONE_CARGO = 12.0
    const val DRONE_SPEED = 1.6           // tiles per second
    const val DRONE_LOAD_SECONDS = 5.0
    fun droneCost(owned: Int): Cost = Cost(Research.BITS, Pace.scale(25.0 * 1.25.pow(owned)), mapOf(Res.METAL to 15.0 + 5.0 * owned))
}
