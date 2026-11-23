package com.scrollrevise.app.game

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.hypot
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
 * everywhere; rares are slow to make (titanium, lithium and platinum anywhere, and each subject world's own silicon,
 * carbon or argon); epics come only from asteroids, a few at a time.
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
    /** Machined from metal in an Assembler: every level 2 upgrade and the more advanced buildings need them. */
    COMPONENTS("Components"),
    /** Venus: split from the carbon dioxide air. */
    CARBON("Carbon", Rarity.RARE),
    /** Mercury: drawn out of its regolith in a Silicon Works. */
    SILICON("Silicon", Rarity.RARE),
    /** Mars: left over from the air the Sabatier Reactors breathe in. */
    ARGON("Argon", Rarity.RARE),
    /** Refined slowly from regolith anywhere: level 3 of extraction, storage and logistics buildings. */
    TITANIUM("Titanium", Rarity.RARE),
    /** From the brine left when water's evaporated, anywhere: level 3 of power and energy storage. */
    LITHIUM("Lithium", Rarity.RARE),
    /** From a Deep Core Bore, very slowly, anywhere (and in asteroids): level 3 of refineries and special buildings. */
    PLATINUM("Platinum", Rarity.RARE),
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
    /** (A var only so the balance tests can try others before any price is worked out.) */
    @Volatile var LENGTH = 1.65

    /**
     * Research prices on each world against the Moon's (its tree and its buildings): how long the world takes, tuned
     * so each world is a full chapter (see docs/balance.md). Read when [Worlds] is set up.
     */
    val WORLD_COST: MutableMap<String, Double> = java.util.concurrent.ConcurrentHashMap(mapOf("mercury" to 0.9, "venus" to 0.9, "mars" to 1.0))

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

/** Where a building sits in the build tray, and which rare material its level 3 needs (see [BuildingType.rare]). */
enum class Category(val label: String, val rare: Res) {
    POWER("Power", Res.LITHIUM),
    EXTRACTION("Extraction", Res.TITANIUM),
    REFINING("Refining & Storage", Res.PLATINUM),
    LOGISTICS("Logistics", Res.TITANIUM),
    SPECIAL("Special", Res.PLATINUM),
}

/**
 * A building's shape on the ground, the same at every level: a circle [a] across in radius, or a rectangle [a] wide
 * (along its own x) and [b] deep. Buildings can go anywhere inside the base's circle, at any angle, as long as their
 * shapes don't overlap.
 */
data class Footprint(val round: Boolean, val a: Double, val b: Double = a) {
    val area: Double get() = if (round) PI * a * a else a * b

    /** The radius of the smallest circle round it. */
    val reach: Double get() = if (round) a else hypot(a / 2, b / 2)

    companion object {
        fun circle(r: Double) = Footprint(true, r)
        fun rect(w: Double, d: Double) = Footprint(false, w, d)
    }
}

/**
 * A kind of building. Rates are per second at level 1; each level multiplies them ([levelFactor]).
 * [power] is generated (positive) or used (negative) while working. [shape] is its footprint on the ground.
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
    val maxLevel: Int = 4,
    /** Only one allowed. */
    val unique: Boolean = false,
    val shape: Footprint = Footprint.circle(0.5),
    val category: Category = Category.SPECIAL,
    /** The rare material its level 3 needs, if not its category's. */
    val rareMaterial: Res? = null,
    /** Drone Bay: maintenance drones it can hold at level 1 (one more per level). */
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
    /** Landing Pad: rockets from other worlds can come down on it to unload (a Launch Pad can too). */
    val landing: Boolean = false,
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

    /** Venus: weight a Lift Cell holds up at level 1 (every other building is weight; see WorldEngine.weight). */
    val lift: Double = 0.0,
    /** Wears out this many times as fast as other buildings (Venus's Surface Dredges, down at 460 °C). */
    val wearFactor: Double = 1.0,
) {
    val isGenerator get() = power > 0
    val isConsumer get() = power < 0
    val dispatchable get() = fuelPerPower.isNotEmpty()

    val isProject get() = stages.isNotEmpty()

    /** The rare material its level 3 (and final level) needs. */
    val rare: Res get() = rareMaterial ?: category.rare

    /**
     * Upgrading to [toLevel]: each costs much more research than the last, and more materials still ([MATERIAL_STEP]).
     * Level 2 also needs components; level 3 more components and its rare material; level 4 (the final level) more of
     * both (and epic material, added by the engine).
     */
    fun upgradeCost(toLevel: Int): Cost {
        if (isProject) return stages[toLevel - 1]
        val base = cost.grown(RESEARCH_STEPS[toLevel], MATERIAL_STEPS[toLevel] * MATERIAL_STEP.pow(toLevel - 1))
        val bulk = cost.resources.values.sum()
        val extra = LinkedHashMap<Res, Double>()
        val parts = Math.round(COMPONENTS_PER[toLevel] * max(20.0, bulk)).toDouble()
        if (parts > 0) extra[Res.COMPONENTS] = parts
        val rares = Math.round(RARE_PER[toLevel] * max(40.0, bulk)).toDouble()
        if (rares > 0) extra[rare] = rares
        return base.copy(resources = base.resources + extra)
    }

    /** Each extra copy of the same building costs more, so upgrading is worth it too (materials faster, [MATERIAL_COPY]). */
    fun buildCost(owned: Int): Cost = cost.grown(BUILD_ESCALATION.pow(owned), (BUILD_ESCALATION * MATERIAL_COPY).pow(owned))

    companion object {
        /** Four levels, each a big step: what a building does at each level, against level 1... */
        private val OUTPUT = doubleArrayOf(0.0, 1.0, 2.4, 5.0, 9.0)
        /** ...the power it draws (more slowly, so upgrading saves power)... */
        private val POWER = doubleArrayOf(0.0, 1.0, 1.8, 3.0, 4.6)
        /** ...and what each upgrade costs against the building itself: research, and materials. */
        private val RESEARCH_STEPS = doubleArrayOf(0.0, 1.0, 3.0, 8.0, 20.0)
        private val MATERIAL_STEPS = doubleArrayOf(0.0, 1.0, 3.0, 8.0, 18.0)
        /** Components and the rare material each upgrade adds, per unit of the building's own materials. */
        private val COMPONENTS_PER = doubleArrayOf(0.0, 0.0, 0.5, 1.2, 2.5)
        private val RARE_PER = doubleArrayOf(0.0, 0.0, 0.0, 0.25, 0.5)
        const val BUILD_ESCALATION = 1.3
        /**
         * The materials in an upgrade or another copy grow this much faster again than its research, so a bigger base
         * keeps needing more materials, not only more research. (Mutable only so the balance tests can try others.)
         */
        @Volatile @JvmStatic var MATERIAL_STEP = 1.0
        @Volatile @JvmStatic var MATERIAL_COPY = 1.2
        fun levelFactor(level: Int) = OUTPUT[level.coerceIn(1, 4)]
        fun powerFactor(level: Int) = POWER[level.coerceIn(1, 4)]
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
    /** Pushes the base's circle out to this radius. */
    val radius: Double? = null,
    /** Multiplies every building's output. */
    val productionBonus: Double = 0.0,
    /** Multiplies one building type's output. */
    val buildingBonus: Pair<String, Double>? = null,
    /** Maintenance drones fly and repair this much faster, e.g. 0.3 = 30% faster. */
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
    /** Maintenance drones on every world repair this much faster. */
    val droneRepair: Double = 0.0,
    /** Storage on every world holds this much more. */
    val storageBonus: Double = 0.0,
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
            SystemUpgrade("sys_drones", "Fleet Maintenance", "Maintenance drones on every world repair 15% faster.", Research.PROOFS,
                90.0, LEVELS, world = "moon", droneRepair = 0.15),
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
            SystemUpgrade("sys_netai", "Network AI", "Smarter stock-keeping: storage on every world holds 8% more.",
                Research.BITS, 110.0, LEVELS, world = "mars", storageBonus = 0.08),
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

    private val S = Research.SPARKS
    private val B = Research.BITS
    private val P = Research.PROOFS
    private fun round(r: Double) = Footprint.circle(r)
    private fun rect(w: Double, d: Double) = Footprint.rect(w, d)

    val buildings: List<BuildingType> = listOf(
        // ---- power ----
        BuildingType(
            "solar", "Solar Array", "Panels on swivelling yokes that follow the Sun. They stop at night.",
            c(S, 12, Res.REGOLITH to 20), power = 5.0, solar = true, shape = round(0.5), category = Category.POWER,
        ),
        BuildingType(
            "battery", "Battery Bank", "Stores spare power for the night.",
            c(S, 35, Res.METAL to 30), batteryCapacity = 250.0, shape = round(0.35), category = Category.POWER,
        ),
        BuildingType(
            "fission", "Fission Reactor", "A small, sealed reactor: steady power day and night, no fuel needed.",
            c(S, 90, Res.METAL to 80, Res.REGOLITH to 60), power = 12.0, shape = round(0.62), category = Category.POWER,
        ),
        BuildingType(
            "fusion", "Fusion Reactor", "Fuses helium-3 for huge amounts of power, day and night.",
            c(S, 260, Res.METAL to 300, Res.REGOLITH to 300), power = 40.0, fuelPerPower = mapOf(Res.HELIUM3 to 0.0008),
            shape = round(1.0), category = Category.POWER,
        ),
        BuildingType(
            "fuel_cell", "Fuel Cell Plant", "Splits water and recombines it for power, but only when the base needs it " +
                "(at night, say). Burns water as it goes.",
            c(B, 60, Res.METAL to 40, Res.REGOLITH to 40), power = 10.0, fuelPerPower = mapOf(Res.WATER to 0.04),
            shape = round(0.45), category = Category.POWER,
        ),
        BuildingType(
            "concentrator", "Solar Concentrator", "A big dish of mirrors, shaped by geometry, focuses sunlight onto a boiler: " +
                "lots of power in daylight.",
            c(P, 120, Res.METAL to 90, Res.REGOLITH to 120), power = 24.0, solar = true, shape = round(0.9), category = Category.POWER,
        ),
        BuildingType(
            "thermal_storage", "Molten Salt Store", "A tank of salt melted by the day's heat: a huge store of power for long nights.",
            c(S, 60, Res.METAL to 60, Res.REGOLITH to 80), batteryCapacity = 2500.0, heatBuffer = 400.0, shape = round(0.6),
            category = Category.POWER,
        ),
        BuildingType(
            "flux_tap", "Flux Tube Tap", "Taps the huge electric current that flows between Io and Jupiter: steady, enormous power.",
            c(S, 300, Res.METAL to 400, Res.REGOLITH to 300), power = 60.0, shape = round(1.0), unique = true, category = Category.POWER,
        ),
        // ---- extraction ----
        BuildingType(
            "drill", "Regolith Bore", "Bores into the ground anywhere and lifts out regolith, which almost everything is built from.",
            c(S, 10, Res.REGOLITH to 15), produces = mapOf(Res.REGOLITH to 0.6), power = -1.5, powerOrder = 8, shape = round(0.45),
            category = Category.EXTRACTION,
        ),
        BuildingType(
            "ice_miner", "Ice Miner", "A heated bore that melts its way down to buried ice and pumps it up.",
            c(B, 15, Res.REGOLITH to 25), produces = mapOf(Res.ICE to 0.4), power = -2.0, powerOrder = 6, shape = round(0.45),
            category = Category.EXTRACTION,
        ),
        BuildingType(
            "deep_bore", "Deep Core Bore", "Bores kilometres down to the dense rock where platinum settled: very slow, very " +
                "power hungry.",
            c(P, 140, Res.METAL to 140, Res.REGOLITH to 100), produces = mapOf(Res.PLATINUM to 0.04), power = -9.0, powerOrder = 8,
            shape = round(0.7), category = Category.EXTRACTION,
        ),
        BuildingType(
            "acid_condenser", "Acid Condenser", "Scoops droplets of sulphuric acid out of the clouds and splits water from them.",
            c(P, 25, Res.METAL to 30, Res.REGOLITH to 20), produces = mapOf(Res.WATER to 0.25), power = -3.0, shape = round(0.5),
            category = Category.EXTRACTION,
        ),
        BuildingType(
            "carbon_cracker", "Carbon Cracker", "Splits carbon dioxide (the air outside is 96% CO₂) into carbon and oxygen. " +
                "Power hungry.",
            c(P, 45, Res.METAL to 50, Res.REGOLITH to 30), produces = mapOf(Res.CARBON to 0.2), power = -8.0, shape = round(0.6),
            category = Category.EXTRACTION,
        ),
        BuildingType(
            "dredge", "Surface Dredge", "Lowers a heat-proof bucket 50 km on a cable to the 460 °C surface and hauls up rock " +
                "and metal. The heat wears it out five times as fast as anything else.",
            c(P, 30, Res.METAL to 25, Res.REGOLITH to 10), produces = mapOf(Res.REGOLITH to 0.5, Res.METAL to 0.12),
            power = -4.0, wearFactor = 5.0, shape = round(0.55), category = Category.EXTRACTION,
        ),
        // ---- refining and storage ----
        BuildingType(
            "smelter", "Smelter", "Bakes regolith in a furnace to pull out metal. Baking it also lets out a trickle of the " +
                "helium-3 the solar wind left in it.",
            c(S, 30, Res.REGOLITH to 50), produces = mapOf(Res.METAL to 0.25, Res.HELIUM3 to 0.02), consumes = mapOf(Res.REGOLITH to 1.0),
            power = -4.0,
            powerOrder = 7, shape = round(0.6), category = Category.REFINING,
        ),
        BuildingType(
            "assembler", "Assembler", "Robot arms machine metal into standard components: the parts every upgrade needs.",
            c(B, 40, Res.METAL to 40, Res.REGOLITH to 30), produces = mapOf(Res.COMPONENTS to 0.25), consumes = mapOf(Res.METAL to 0.5),
            power = -4.0, powerOrder = 6, shape = round(0.55), category = Category.REFINING,
        ),
        BuildingType(
            "water_plant", "Water Plant", "Melts and filters ice into clean water.",
            c(B, 35, Res.REGOLITH to 40, Res.ICE to 20), produces = mapOf(Res.WATER to 0.35), consumes = mapOf(Res.ICE to 0.4),
            power = -2.5, powerOrder = 5, shape = round(0.5), category = Category.REFINING,
        ),
        BuildingType(
            "fuel_refinery", "Fuel Refinery", "Splits water into hydrogen and oxygen and chills them into rocket fuel.",
            c(P, 70, Res.REGOLITH to 60, Res.METAL to 40), produces = mapOf(Res.FUEL to 0.2), consumes = mapOf(Res.WATER to 0.4),
            power = -4.0, powerOrder = 6, shape = round(0.6), category = Category.REFINING,
        ),
        BuildingType(
            "ti_refinery", "Titanium Refinery", "Separates titanium from the iron-titanium grains in regolith: slow, " +
                "power-hungry work.",
            c(S, 90, Res.METAL to 80, Res.REGOLITH to 60), produces = mapOf(Res.TITANIUM to 0.06), consumes = mapOf(Res.REGOLITH to 0.8),
            power = -6.0, powerOrder = 7, shape = round(0.65), category = Category.REFINING,
        ),
        BuildingType(
            "brine_well", "Brine Extractor", "Evaporates water down to a salty brine and draws the lithium out of it.",
            c(B, 90, Res.METAL to 70, Res.REGOLITH to 50), produces = mapOf(Res.LITHIUM to 0.06), consumes = mapOf(Res.WATER to 0.4),
            power = -5.0, powerOrder = 7, shape = round(0.55), category = Category.REFINING,
        ),
        BuildingType(
            "sabatier", "Sabatier Reactor", "Turns Martian ice and the carbon dioxide air into methane rocket fuel, and keeps " +
                "the argon left over from the air (ion thrusters for the Relay Network run on it).",
            c(B, 70, Res.REGOLITH to 60, Res.METAL to 40), produces = mapOf(Res.FUEL to 0.25, Res.ARGON to 0.04),
            consumes = mapOf(Res.ICE to 0.4), power = -3.0, powerOrder = 6, shape = round(0.6), category = Category.REFINING,
        ),
        BuildingType(
            "silicon_works", "Silicon Works", "Melts regolith in a furnace lit by focused sunlight and draws out pure silicon, " +
                "for the Relay Network's solar wings and electronics. Power hungry, so it makes a lot of heat.",
            c(S, 60, Res.METAL to 50, Res.REGOLITH to 40), produces = mapOf(Res.SILICON to 0.12), consumes = mapOf(Res.REGOLITH to 0.6),
            power = -10.0, powerOrder = 7, shape = round(0.6), category = Category.REFINING,
        ),
        BuildingType(
            "storage", "Storage Silo", "Big tanks and bins: more room in the base's store for every material.",
            c(B, 20, Res.REGOLITH to 40), storage = 150.0, shape = round(0.55), category = Category.REFINING,
            rareMaterial = Res.TITANIUM,
        ),
        BuildingType(
            "cryo_vault", "Cryo Vault", "A shaded, sealed cold store dug into the crust. Ice, water and fuel inside it don't " +
                "boil away, and it adds a little storage.",
            c(P, 30, Res.REGOLITH to 50, Res.METAL to 20), vault = 150.0, storage = 60.0, shape = round(0.6),
            category = Category.REFINING, rareMaterial = Res.TITANIUM,
        ),
        // ---- logistics ----
        BuildingType(
            "drone_bay", "Drone Bay", "A hangar of maintenance drones: they fly out and repair the most worn buildings first, " +
                "paying metal for each repair. Holds 2 drones, plus 1 per upgrade.",
            c(B, 70, Res.REGOLITH to 80, Res.METAL to 25), power = -3.0, droneSlots = 2, powerOrder = 3, shape = round(0.65),
            category = Category.LOGISTICS,
        ),
        BuildingType(
            "launch_pad", "Launch Pad", "Rockets for founding bases on other worlds and running cargo between them. " +
                "Holds 1 rocket, plus 1 per upgrade.",
            c(P, 120, Res.REGOLITH to 150, Res.METAL to 100), power = -2.0, padShips = 1, powerOrder = 4,
            shape = round(1.0), category = Category.LOGISTICS,
        ),
        BuildingType(
            "landing_pad", "Landing Pad", "Where cargo rockets from your other worlds come down: its doors open, the rocket sinks " +
                "inside to unload, and it takes off again for home. A world needs one (or a Launch Pad) to receive cargo.",
            c(P, 40, Res.REGOLITH to 80, Res.METAL to 40), power = -1.0, landing = true, powerOrder = 4, shape = round(0.8), maxLevel = 1,
            category = Category.LOGISTICS,
        ),
        BuildingType(
            "transmitter", "Power Transmitter", "Beams spare power by microwave to a Power Receiver on another world. " +
                "Uses the power it sends.",
            c(S, 110, Res.METAL to 120, Res.REGOLITH to 80), beam = 20.0, powerOrder = 3, shape = round(0.6),
            category = Category.LOGISTICS,
        ),
        BuildingType(
            "receiver", "Power Receiver", "A field of antennas that catches power beamed from a Transmitter on another world " +
                "(some is lost on the way).",
            c(B, 90, Res.METAL to 80, Res.REGOLITH to 60), beam = 20.0, receiver = true, shape = round(0.75),
            category = Category.LOGISTICS,
        ),
        // ---- special: labs, each world's own challenge, defences ----
        BuildingType(
            "lab", "Research Lab", "Engineers keep improving the base's machines: each level makes every building on this " +
                "world work 5% faster.",
            c(P, 70, Res.REGOLITH to 60, Res.METAL to 40), power = -3.0, productionBonus = 0.05, powerOrder = 2, shape = round(0.6),
            category = Category.SPECIAL,
        ),
        BuildingType(
            "radiator", "Radiator Fins", "Tall fins that shed the base's heat into space, twice as fast in the dark.",
            c(S, 25, Res.METAL to 30, Res.REGOLITH to 20), cooling = 8.0, shape = round(0.55), category = Category.SPECIAL,
            rareMaterial = Res.TITANIUM,
        ),
        BuildingType(
            "lift_cell", "Lift Cell", "A giant envelope of breathable air (on Venus, ordinary air floats in the heavy " +
                "carbon dioxide). Each holds up part of the city: every other building is weight.",
            c(P, 20, Res.METAL to 20, Res.REGOLITH to 20), lift = 12.0, shape = round(0.6), category = Category.SPECIAL,
            rareMaterial = Res.LITHIUM,
        ),
        BuildingType(
            "defence", "Point Defence", "A radar-guided turret that shoots down meteors heading for the base (anywhere in " +
                "it). Each turret has its own chance of stopping a rock, and they add up.",
            c(P, 40, Res.METAL to 40, Res.REGOLITH to 30), power = -2.0, defence = 0.5, powerOrder = 2, shape = round(0.5),
            category = Category.SPECIAL,
        ),
        // ---- each world's great project ----
        BuildingType(
            "mass_driver", "Mass Driver", "The Moon's great project: an electromagnetic rail that throws cargo into orbit. " +
                "Built in three stages; then it launches the Relay Network's satellites.",
            c(P, 260, Res.REGOLITH to 1440, Res.METAL to 720), power = -2.0, shape = rect(2.8, 0.9), unique = true, powerOrder = 9,
            maxLevel = 3, category = Category.SPECIAL,
            stages = listOf(
                c(P, 260, Res.REGOLITH to 1440, Res.METAL to 720),
                c(S, 300, Res.METAL to 1260, Res.WATER to 540, Res.TITANIUM to 60),
                c(B, 300, Res.METAL to 1260, Res.HELIUM3 to 140, Res.COMPONENTS to 200),
            ),
        ),
        BuildingType(
            "helios", "Helios Array", "Mercury's great project: a vast field of mirrors and transmitters. Each stage makes " +
                "Mercury's power beams stronger and lose less on the way.",
            c(S, 260, Res.METAL to 1620, Res.REGOLITH to 1080), power = -3.0, shape = round(1.3), unique = true, maxLevel = 3,
            powerOrder = 9, category = Category.SPECIAL,
            stages = listOf(
                c(S, 260, Res.METAL to 1620, Res.REGOLITH to 1080),
                c(S, 320, Res.METAL to 2340, Res.WATER to 540, Res.PLATINUM to 40),
                c(S, 380, Res.METAL to 3060, Res.FUEL to 540, Res.COMPONENTS to 300),
            ),
        ),
        BuildingType(
            "sky_foundry", "Sky Foundry", "Venus's great project: weaves carbon from the air into composites lighter and " +
                "stronger than steel. Each stage makes every building on every world cost 8% less metal.",
            c(P, 260, Res.METAL to 1080, Res.CARBON to 1080), power = -6.0, shape = round(1.3), unique = true, maxLevel = 3,
            powerOrder = 9, category = Category.SPECIAL,
            stages = listOf(
                c(P, 260, Res.METAL to 1080, Res.CARBON to 1080),
                c(P, 320, Res.METAL to 1620, Res.CARBON to 1620, Res.LITHIUM to 40),
                c(P, 380, Res.CARBON to 2160, Res.FUEL to 540, Res.COMPONENTS to 300),
            ),
        ),
        BuildingType(
            "data_core", "Olympus Data Core", "Mars's great project: a planet-scale computer, the brain of the Relay Network. " +
                "After each stage it must run (using lots of power) to compile before the next can start. Once a stage has " +
                "compiled, its AI soaks up Mars's spare power; fully charged, it can fabricate a load of any basic material at " +
                "any of your bases (more with each stage).",
            c(B, 300, Res.METAL to 1260, Res.REGOLITH to 900), power = -15.0, shape = round(1.0), unique = true, maxLevel = 3,
            powerOrder = 9, category = Category.SPECIAL,
            stages = listOf(
                c(B, 300, Res.METAL to 1260, Res.REGOLITH to 900),
                c(B, 380, Res.METAL to 1800, Res.WATER to 540, Res.PLATINUM to 60),
                c(B, 460, Res.METAL to 2340, Res.FUEL to 540, Res.COMPONENTS to 400),
            ),
            computeSeconds = listOf(900.0, 1200.0, 1500.0),
        ),
        BuildingType(
            "shipyard", "Orbital Shipyard", "Ceres's great project: in its low gravity, a shipyard big enough to build the " +
                "ship for Jupiter.",
            c(P, 300, Res.METAL to 800, Res.REGOLITH to 500), power = -4.0, shape = rect(2.8, 1.8), unique = true, maxLevel = 3,
            powerOrder = 9, category = Category.SPECIAL,
            stages = listOf(
                c(P, 300, Res.METAL to 800, Res.REGOLITH to 500),
                c(P, 380, Res.METAL to 1200, Res.FUEL to 300),
                c(P, 460, Res.METAL to 1600, Res.FUEL to 600),
            ),
        ),
        BuildingType(
            "ring_station", "Jovian Ring Station", "The last great project before the swarm: a ring of habitats and docks in " +
                "orbit round Jupiter.",
            c(B, 900, Res.METAL to 2000, Res.REGOLITH to 1200), power = -6.0, shape = rect(2.8, 1.8), unique = true, maxLevel = 3,
            powerOrder = 9, category = Category.SPECIAL,
            stages = listOf(
                c(B, 900, Res.METAL to 2000, Res.REGOLITH to 1200),
                c(S, 1100, Res.METAL to 2500, Res.HELIUM3 to 300),
                c(P, 1300, Res.METAL to 3000, Res.FUEL to 800),
            ),
        ),
    )

    val techs: List<Tech> = listOf(
        // Sparks
        Tech("drill", "Boring", "Build Regolith Bores.", c(S, 8), unlocksBuilding = "drill"),
        Tech("solar", "Solar Power", "Build Solar Arrays.", c(S, 12), unlocksBuilding = "solar"),
        Tech("smelt", "Smelting", "Build Smelters.", c(S, 30), listOf("drill", "solar"), unlocksBuilding = "smelter"),
        Tech("battery", "Energy Storage", "Build Battery Banks.", c(S, 45), listOf("smelt"), unlocksBuilding = "battery"),
        Tech("titanium", "Titanium Refining", "Build Titanium Refineries: titanium for level 3 of bores, silos and pads.",
            c(S, 70), listOf("smelt"), unlocksBuilding = "ti_refinery"),
        Tech("fission", "Fission Power", "Build Fission Reactors: steady power, day and night.", c(S, 90), listOf("battery"),
            unlocksBuilding = "fission"),
        Tech("grid", "Smart Grid", "Every building uses 20% less power.", c(S, 130), listOf("battery"), powerSaving = 0.2),
        Tech("nightshift", "Night Shift", "Battery Banks hold 50% more.", c(S, 120), listOf("battery"),
            buildingBonus = "battery" to 0.5),
        Tech("thermal", "Hot Furnaces", "Smelters make 40% more metal.", c(S, 100), listOf("battery"),
            buildingBonus = "smelter" to 0.4),
        Tech("drills2", "Diamond Bits", "Regolith Bores dig 50% more.", c(S, 160), listOf("thermal"),
            buildingBonus = "drill" to 0.5),
        Tech("panels2", "Better Cells", "Solar Arrays make 40% more power.", c(S, 200), listOf("drills2"),
            buildingBonus = "solar" to 0.4),
        Tech("fusion", "Fusion Power", "Build Fusion Reactors (they burn helium-3, which Smelters let out of regolith).", c(S, 260),
            listOf("panels2"), unlocksBuilding = "fusion"),
        // Bits
        Tech("ice", "Ice Prospecting", "Build Ice Miners.", c(B, 10), unlocksBuilding = "ice_miner"),
        Tech("depot", "Storage", "Build Storage Silos.", c(B, 20), unlocksBuilding = "storage"),
        Tech("assembly", "Fabrication", "Build Assemblers: they make the components every level 2 upgrade needs.", c(B, 30),
            listOf("depot"), unlocksBuilding = "assembler"),
        Tech("water", "Water Processing", "Build Water Plants.", c(B, 30), listOf("ice"), unlocksBuilding = "water_plant"),
        Tech("drones", "Maintenance Drones", "Build Drone Bays: drones fly out and repair worn buildings by themselves, paying " +
            "metal for each repair.", c(B, 90), listOf("depot", "survey7"), unlocksBuilding = "drone_bay"),
        Tech("fuelcells", "Fuel Cells", "Build Fuel Cell Plants: power on demand from water.", c(B, 50), listOf("water"),
            unlocksBuilding = "fuel_cell"),
        Tech("brine", "Brine Extraction", "Build Brine Extractors: lithium for level 3 of power buildings.", c(B, 80),
            listOf("water"), unlocksBuilding = "brine_well"),
        Tech("icedrills", "Ice Drills", "Ice Miners dig 50% more ice.", c(B, 110), listOf("water"),
            buildingBonus = "ice_miner" to 0.5),
        Tech("auto1", "Automation I", "Every building works 15% faster.", c(B, 100), listOf("water"),
            productionBonus = 0.15),
        Tech("filters", "Better Filters", "Water Plants make 40% more water.", c(B, 130), listOf("auto1"),
            buildingBonus = "water_plant" to 0.4),
        Tech("tooling", "Better Tooling", "Assemblers make 50% more components.", c(B, 140), listOf("assembly", "auto1"),
            buildingBonus = "assembler" to 0.5),
        Tech("swarm", "Drone Swarms", "Every Drone Bay holds one more drone.", c(B, 220), listOf("drones"),
            extraDroneSlots = 1),
        Tech("auto2", "Automation II", "Every building works another 25% faster.", c(B, 260), listOf("filters", "swarm"),
            productionBonus = 0.25),
        // Proofs
        Tech("survey5", "Expansion I", "Push the base's circle out to a radius of 3.5.", c(P, 15), radius = 3.5),
        Tech("mirrors", "Parabolic Mirrors", "Build Solar Concentrators: big power in daylight.", c(P, 90),
            listOf("survey5"), unlocksBuilding = "concentrator"),
        Tech("survey7", "Expansion II", "Push the base's circle out to a radius of 4.5.", c(P, 60), listOf("survey5"), radius = 4.5),
        Tech("lab", "Research Lab", "Build Research Labs.", c(P, 80), listOf("survey7"), unlocksBuilding = "lab"),
        Tech("deepbore", "Deep Boring", "Build Deep Core Bores: platinum for level 3 of refineries and labs.", c(P, 100),
            listOf("survey7"), unlocksBuilding = "deep_bore"),
        Tech("learning", "Process Optimisation", "Every building here works 10% faster.", c(P, 150), listOf("lab"),
            productionBonus = 0.1),
        Tech("survey9", "Expansion III", "Push the base's circle out to a radius of 5.5.", c(P, 160, Res.REGOLITH to 300),
            listOf("lab"), radius = 5.5),
        Tech("orbits", "Flight Dynamics", "Maintenance drones fly and repair 30% faster.", c(S, 180), listOf("drones"),
            droneSpeedBonus = 0.3),
        Tech("optimise", "Optimised Geometry", "Storage Silos hold 50% more.", c(P, 200), listOf("survey9"),
            buildingBonus = "storage" to 0.5),
        Tech("survey11", "Expansion IV", "Push the base's circle out to a radius of 6.5.",
            c(P, 220, Res.REGOLITH to 600, Res.METAL to 150), listOf("survey9"), radius = 6.5),
        Tech("landing", "Landing Pads", "Build Landing Pads: cargo rockets from your other worlds come down on them.", c(P, 40),
            listOf("survey5"), unlocksBuilding = "landing_pad"),
        Tech("refining", "Rocket Fuel", "Build Fuel Refineries: water into rocket fuel.", c(P, 70), listOf("survey5"),
            unlocksBuilding = "fuel_refinery"),
        Tech("rocketry", "Rocketry", "Build Launch Pads: rockets to found bases on other worlds, and to carry cargo between " +
            "them.", c(P, 140), listOf("refining", "survey7"), unlocksBuilding = "launch_pad"),
        Tech("beams", "Power Beaming", "Build Power Transmitters, to send spare power to other worlds.", c(S, 150),
            listOf("fission"), unlocksBuilding = "transmitter"),
        Tech("receivers", "Rectennas", "Build Power Receivers, to catch power beamed from other worlds.", c(B, 110),
            listOf("water"), unlocksBuilding = "receiver"),
        Tech("massdriver", "Mass Driver", "Build the Mass Driver: finish all three stages to complete the Moon. Then it " +
            "launches the Relay Network.", c(P, 250), listOf("optimise", "orbits"), unlocksBuilding = "mass_driver"),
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

    /** Storage for each material before any Storage Silos. */
    const val BASE_STORAGE = 200.0
    /** The base's circle on a new world, before any expansion. */
    const val START_RADIUS = 2.5

    // Maintenance drones
    /** Condition one drone restores per hour (1.0 = one whole building), at full speed. */
    const val DRONE_REPAIR = 0.6
    /** How fast a drone flies, in metres (units) per second. */
    const val DRONE_SPEED = 1.6
    fun droneCost(owned: Int): Cost = Cost(Research.BITS, Pace.scale(25.0 * 1.25.pow(owned)), mapOf(Res.METAL to 15.0 + 5.0 * owned))
}
