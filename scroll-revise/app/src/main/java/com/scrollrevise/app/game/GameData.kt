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

    companion object {
        fun forSubject(subject: String): Research? = entries.firstOrNull { subject.startsWith(it.subjectPrefix) }
    }
}

/** Physical resources, made by buildings and brought in by drones. */
enum class Res(val label: String) {
    REGOLITH("Regolith"),
    ICE("Ice"),
    WATER("Water"),
    METAL("Metal"),
    HELIUM3("Helium-3"),
}

/** A price: one research currency plus some physical resources. */
data class Cost(val research: Research?, val amount: Double, val resources: Map<Res, Double> = emptyMap()) {
    fun times(f: Double) = Cost(research, amount * f, resources.mapValues { it.value * f })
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
    /** Extra research per answer, e.g. 0.1 = +10% (per level). */
    val researchBonus: Double = 0.0,
    /** Extra drone cargo per level, e.g. 0.15 = +15%. */
    val cargoBonus: Double = 0.0,
    val maxLevel: Int = 5,
    /** Only one allowed. */
    val unique: Boolean = false,
    val w: Int = 1,
    val h: Int = 1,
    /** Drone Bay: drones it can hold at level 1 (one more per level). */
    val droneSlots: Int = 0,
    /** A project built in stages, each with its own price (the Mass Driver). */
    val stages: List<Cost> = emptyList(),
) {
    val isProject get() = stages.isNotEmpty()

    fun upgradeCost(toLevel: Int): Cost =
        if (isProject) stages[toLevel - 1] else cost.times(UPGRADE_GROWTH.pow(toLevel - 1))

    /** Each extra copy of the same building costs more, so upgrading is worth it too. */
    fun buildCost(owned: Int): Cost = cost.times(BUILD_ESCALATION.pow(owned))

    companion object {
        /** Each level multiplies output by this... */
        const val LEVEL_GROWTH = 1.8
        /** ...and each upgrade costs this much more than the last. */
        const val UPGRADE_GROWTH = 2.2
        const val BUILD_ESCALATION = 1.3
        fun levelFactor(level: Int) = LEVEL_GROWTH.pow(level - 1)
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
    /** Extra research for every answer, e.g. 0.1 = +10%. */
    val researchBonus: Double = 0.0,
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

/** Everything on the first part of the Moon: the rim of Shackleton crater, by the south pole. */
object MoonData {
    private fun c(r: Research?, n: Int, vararg res: Pair<Res, Int>) = Cost(r, n.toDouble(), res.associate { it.first to it.second.toDouble() })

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
            c(Research.SPARKS, 10, Res.REGOLITH to 15), produces = mapOf(Res.REGOLITH to 0.6), power = -1.0,
        ),
        BuildingType(
            "solar", "Solar Array", "Panels that follow the sun. Near the pole the sun barely sets, but they still stop at night.",
            c(Research.SPARKS, 12, Res.REGOLITH to 20), power = 5.0, solar = true,
        ),
        BuildingType(
            "smelter", "Smelter", "Bakes regolith in a furnace to pull out metal.",
            c(Research.SPARKS, 30, Res.REGOLITH to 50),
            produces = mapOf(Res.METAL to 0.25), consumes = mapOf(Res.REGOLITH to 1.0), power = -3.0,
        ),
        BuildingType(
            "battery", "Battery Bank", "Stores spare solar power for the lunar night.",
            c(Research.SPARKS, 35, Res.METAL to 20), batteryCapacity = 600.0,
        ),
        BuildingType(
            "fusion", "Fusion Reactor", "Fuses helium-3 for huge amounts of power, day and night. Takes up 2 × 2 tiles.",
            c(Research.SPARKS, 260, Res.METAL to 300, Res.REGOLITH to 300),
            consumes = mapOf(Res.HELIUM3 to 0.03), power = 40.0, w = 2, h = 2,
        ),
        // ---- Bits (Computer Science): robots, automation and logistics ----
        BuildingType(
            "ice_miner", "Ice Miner", "A robot pump that digs water ice out of the permanently shadowed crater floor.",
            c(Research.BITS, 15, Res.REGOLITH to 25), produces = mapOf(Res.ICE to 0.4), power = -1.5,
        ),
        BuildingType(
            "water_plant", "Water Plant", "Melts and filters ice into clean water.",
            c(Research.BITS, 35, Res.REGOLITH to 40, Res.ICE to 20),
            produces = mapOf(Res.WATER to 0.35), consumes = mapOf(Res.ICE to 0.4), power = -2.0,
        ),
        BuildingType(
            "storage", "Storage Depot", "Crates and a silo, tracked by an inventory database: more room for every resource.",
            c(Research.BITS, 20, Res.REGOLITH to 40), storage = 150.0,
        ),
        BuildingType(
            "comms_dish", "Comms Dish", "Picks up the research you earn answering questions in YouTube Shorts.",
            c(Research.BITS, 45, Res.REGOLITH to 60, Res.METAL to 10), power = -1.0, maxLevel = 1, unique = true,
        ),
        BuildingType(
            "drone_bay", "Drone Bay", "Home to cargo drones that fly out to resource sites around the base and bring back " +
                "loads. Holds 2 drones, plus 1 per upgrade. Takes up 2 × 1 tiles.",
            c(Research.BITS, 70, Res.REGOLITH to 80, Res.METAL to 25), power = -2.0, w = 2, h = 1, droneSlots = 2,
        ),
        // ---- Proofs (Maths): surveying, measuring and big plans ----
        BuildingType(
            "lab", "Research Lab", "Each level adds 10% to the research you get for every answer.",
            c(Research.PROOFS, 70, Res.REGOLITH to 60, Res.METAL to 40), power = -2.0, researchBonus = 0.10,
        ),
        BuildingType(
            "observatory", "Observatory", "Maps the surroundings: reveals the crashed probe and the helium-3 hotspot, and adds " +
                "15% to every drone load per level. Takes up 2 × 2 tiles.",
            c(Research.PROOFS, 110, Res.REGOLITH to 120, Res.METAL to 60), power = -2.0, cargoBonus = 0.15, w = 2, h = 2,
            unique = true,
        ),
        BuildingType(
            "mass_driver", "Mass Driver", "An electromagnetic rail that throws cargo into orbit: the first step towards " +
                "the rest of the Moon. Built in three stages. Takes up 3 × 1 tiles.",
            c(Research.PROOFS, 260, Res.REGOLITH to 800, Res.METAL to 400), power = -6.0, w = 3, h = 1, unique = true,
            maxLevel = 3,
            stages = listOf(
                c(Research.PROOFS, 260, Res.REGOLITH to 800, Res.METAL to 400),
                c(Research.SPARKS, 300, Res.METAL to 700, Res.WATER to 300),
                c(Research.BITS, 300, Res.METAL to 700, Res.HELIUM3 to 80),
            ),
        ),
    )

    val techs: List<Tech> = listOf(
        // Sparks
        Tech("drill", "Drilling", "Build Regolith Drills.", c(Research.SPARKS, 8), unlocksBuilding = "drill"),
        Tech("solar", "Solar Power", "Build Solar Arrays.", c(Research.SPARKS, 12), unlocksBuilding = "solar"),
        Tech("smelt", "Smelting", "Build Smelters.", c(Research.SPARKS, 30), listOf("drill", "solar"), unlocksBuilding = "smelter"),
        Tech("battery", "Energy Storage", "Build Battery Banks.", c(Research.SPARKS, 45), listOf("smelt"), unlocksBuilding = "battery"),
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
        Tech("comms", "Comms Link", "Build a Comms Dish to receive research from Shorts.", c(Research.BITS, 40), listOf("ice"),
            unlocksBuilding = "comms_dish"),
        Tech("drones", "Cargo Drones", "Build Drone Bays: drones fetch regolith, ice and metal from sites around the base.",
            c(Research.BITS, 60), listOf("depot"), unlocksBuilding = "drone_bay"),
        Tech("icedrills", "Ice Drills", "Ice Miners dig 50% more ice.", c(Research.BITS, 110), listOf("water"),
            buildingBonus = "ice_miner" to 0.5),
        Tech("auto1", "Automation I", "Every building works 15% faster.", c(Research.BITS, 100), listOf("water", "comms"),
            productionBonus = 0.15),
        Tech("cargo", "Bigger Pods", "Drones carry 50% more.", c(Research.BITS, 140), listOf("drones"), droneCargoBonus = 0.5),
        Tech("filters", "Better Filters", "Water Plants make 40% more water.", c(Research.BITS, 130), listOf("auto1"),
            buildingBonus = "water_plant" to 0.4),
        Tech("swarm", "Drone Swarms", "Every Drone Bay holds one more drone.", c(Research.BITS, 220), listOf("cargo"),
            extraDroneSlots = 1),
        Tech("auto2", "Automation II", "Every building works another 25% faster.", c(Research.BITS, 260), listOf("filters", "swarm"),
            productionBonus = 0.25),
        // Proofs
        Tech("survey5", "Survey: 5 × 5", "Grow the base to a 5 × 5 grid.", c(Research.PROOFS, 15), gridSize = 5),
        Tech("sinter", "Sintering", "The lander makes twice as much regolith.", c(Research.PROOFS, 60), listOf("survey5"),
            buildingBonus = "lander" to 1.0),
        Tech("survey7", "Survey: 7 × 7", "Grow the base to a 7 × 7 grid.", c(Research.PROOFS, 60), listOf("survey5"), gridSize = 7),
        Tech("lab", "Research Lab", "Build Research Labs.", c(Research.PROOFS, 80), listOf("survey7"), unlocksBuilding = "lab"),
        Tech("observatory", "Astronomy", "Build an Observatory to find new resource sites.", c(Research.PROOFS, 100),
            listOf("survey7"), unlocksBuilding = "observatory"),
        Tech("learning", "Learning Theory", "Every answer earns 10% more research.", c(Research.PROOFS, 150), listOf("lab"),
            researchBonus = 0.1),
        Tech("survey9", "Survey: 9 × 9", "Grow the base to a 9 × 9 grid.", c(Research.PROOFS, 160, Res.REGOLITH to 300), listOf("lab"), gridSize = 9),
        Tech("orbits", "Flight Dynamics", "Drones fly 30% faster.", c(Research.SPARKS, 180), listOf("observatory"), droneSpeedBonus = 0.3),
        Tech("optimise", "Optimised Geometry", "Storage Depots hold 50% more.", c(Research.PROOFS, 200), listOf("survey9"),
            buildingBonus = "storage" to 0.5),
        Tech("survey11", "Survey: 11 × 11", "Grow the base to an 11 × 11 grid.", c(Research.PROOFS, 220, Res.REGOLITH to 600, Res.METAL to 150), listOf("survey9"),
            gridSize = 11),
        Tech("massdriver", "Mass Driver", "Build the Mass Driver: finish all three stages to complete this part of the Moon.",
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

    fun building(id: String) = buildings.first { it.id == id }
    fun tech(id: String) = techs.first { it.id == id }
    fun deposit(id: String) = deposits.first { it.id == id }

    /** Base storage for each resource before depots and lander upgrades. */
    const val BASE_STORAGE = 120.0
    const val START_GRID = 3

    // Drones
    const val DRONE_CARGO = 12.0
    const val DRONE_SPEED = 1.6           // tiles per second
    const val DRONE_LOAD_SECONDS = 5.0
    fun droneCost(owned: Int): Cost = Cost(Research.BITS, 25.0 * 1.25.pow(owned), mapOf(Res.METAL to 15.0 + 5.0 * owned))
}
