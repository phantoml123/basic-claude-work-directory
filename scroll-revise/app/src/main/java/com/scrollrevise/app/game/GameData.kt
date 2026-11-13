package com.scrollrevise.app.game

import kotlin.math.pow

/**
 * The three research currencies, one per subject. You only earn them by answering questions, and
 * every building, upgrade and research costs exactly one of them, so revising is what drives the base.
 * Over the whole game each is needed about equally; each world leans on the subject that fits it.
 */
enum class Research(val label: String, val subjectPrefix: String, val subjectName: String, val look: String) {
    BITS("Bits", "Computer Science", "Computer Science", "cyan data cubes"),
    SPARKS("Sparks", "Physics", "Physics", "golden energy orbs"),
    PROOFS("Proofs", "Maths", "Maths", "violet crystals");

    companion object {
        fun forSubject(subject: String): Research? = entries.firstOrNull { subject.startsWith(it.subjectPrefix) }
    }
}

/** Physical resources, made by buildings. */
enum class Res(val label: String) {
    REGOLITH("Regolith"),
    ICE("Ice"),
    WATER("Water"),
    METAL("Metal"),
}

/** A price: one research currency plus some physical resources. */
data class Cost(val research: Research?, val amount: Double, val resources: Map<Res, Double> = emptyMap()) {
    fun times(f: Double) = Cost(research, amount * f, resources.mapValues { it.value * f })
}

/**
 * A kind of building. Rates are per second at level 1; each level multiplies them by [LEVEL_GROWTH].
 * [power] is generated (positive) or used (negative) while working.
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
    /** Extra research per answer, e.g. 0.1 = +10%. */
    val researchBonus: Double = 0.0,
    val maxLevel: Int = 5,
    /** Only one allowed (the lander). */
    val unique: Boolean = false,
) {
    fun upgradeCost(toLevel: Int): Cost = cost.times(UPGRADE_GROWTH.pow(toLevel - 1))

    companion object {
        const val LEVEL_GROWTH = 1.65
        const val UPGRADE_GROWTH = 2.3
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
)

/** Everything on the first part of the Moon: the rim of Shackleton crater, by the south pole. */
object MoonData {
    private fun c(r: Research?, n: Int, vararg res: Pair<Res, Int>) = Cost(r, n.toDouble(), res.associate { it.first to it.second.toDouble() })

    val buildings: List<BuildingType> = listOf(
        BuildingType(
            "lander", "Lander", "Where you touched down: your base's HQ. Trickles out a little regolith and power. " +
                "Upgrading it adds storage.",
            c(Research.PROOFS, 60, Res.METAL to 30), produces = mapOf(Res.REGOLITH to 0.2), power = 2.0, storage = 60.0,
            unique = true,
        ),
        BuildingType(
            "drill", "Regolith Drill", "Drills the grey lunar soil, regolith, which almost everything is built from.",
            c(Research.SPARKS, 10, Res.REGOLITH to 15), produces = mapOf(Res.REGOLITH to 0.6), power = -1.0,
        ),
        BuildingType(
            "solar", "Solar Array", "Panels that follow the sun. Near the pole the sun barely sets, but they still stop at night.",
            c(Research.SPARKS, 15, Res.REGOLITH to 25), power = 5.0, solar = true,
        ),
        BuildingType(
            "ice_miner", "Ice Miner", "A robot pump that digs water ice out of the permanently shadowed crater floor.",
            c(Research.BITS, 25, Res.REGOLITH to 30), produces = mapOf(Res.ICE to 0.4), power = -1.5,
        ),
        BuildingType(
            "water_plant", "Water Plant", "Melts and filters ice into clean water.",
            c(Research.BITS, 45, Res.REGOLITH to 40, Res.ICE to 20),
            produces = mapOf(Res.WATER to 0.35), consumes = mapOf(Res.ICE to 0.4), power = -2.0,
        ),
        BuildingType(
            "smelter", "Smelter", "Bakes regolith in a furnace to pull out metal.",
            c(Research.SPARKS, 30, Res.REGOLITH to 60),
            produces = mapOf(Res.METAL to 0.25), consumes = mapOf(Res.REGOLITH to 1.0), power = -3.0,
        ),
        BuildingType(
            "battery", "Battery Bank", "Stores spare solar power for the lunar night.",
            c(Research.SPARKS, 45, Res.METAL to 25), batteryCapacity = 150.0,
        ),
        BuildingType(
            "storage", "Storage Depot", "Crates and a silo, tracked by an inventory database: more room for every resource.",
            c(Research.BITS, 25, Res.REGOLITH to 40), storage = 150.0,
        ),
        BuildingType(
            "comms_dish", "Comms Dish", "Picks up the research you earn answering questions in YouTube Shorts.",
            c(Research.BITS, 60, Res.METAL to 20), power = -1.0, maxLevel = 1,
        ),
        BuildingType(
            "lab", "Research Lab", "Each level adds 10% to the research you get for every answer.",
            c(Research.PROOFS, 110, Res.METAL to 40, Res.WATER to 30), power = -2.0, researchBonus = 0.10,
        ),
    )

    val techs: List<Tech> = listOf(
        Tech("drill", "Drilling", "Build Regolith Drills.", c(Research.SPARKS, 8), unlocksBuilding = "drill"),
        Tech("solar", "Solar Power", "Build Solar Arrays.", c(Research.SPARKS, 12), unlocksBuilding = "solar"),
        Tech("ice", "Ice Prospecting", "Build Ice Miners.", c(Research.BITS, 12), unlocksBuilding = "ice_miner"),
        Tech("survey5", "Survey: 5 × 5", "Grow the base to a 5 × 5 grid.", c(Research.PROOFS, 15), gridSize = 5),
        Tech("water", "Water Processing", "Build Water Plants.", c(Research.BITS, 35), listOf("ice"), unlocksBuilding = "water_plant"),
        Tech("smelt", "Smelting", "Build Smelters.", c(Research.SPARKS, 30), listOf("drill", "solar"), unlocksBuilding = "smelter"),
        Tech("depot", "Logistics", "Build Storage Depots.", c(Research.BITS, 30), listOf("survey5"), unlocksBuilding = "storage"),
        Tech("comms", "Comms Link", "Build a Comms Dish to receive research from Shorts.", c(Research.BITS, 50), listOf("ice"),
            unlocksBuilding = "comms_dish"),
        Tech("battery", "Energy Storage", "Build Battery Banks.", c(Research.SPARKS, 50), listOf("smelt"), unlocksBuilding = "battery"),
        Tech("survey7", "Survey: 7 × 7", "Grow the base to a 7 × 7 grid.", c(Research.PROOFS, 80), listOf("depot"), gridSize = 7),
        Tech("lab", "Research Lab", "Build Research Labs.", c(Research.PROOFS, 100), listOf("survey7"), unlocksBuilding = "lab"),
        Tech("auto1", "Automation I", "Every building works 15% faster.", c(Research.BITS, 120), listOf("water", "comms"),
            productionBonus = 0.15),
        Tech("thermal", "Hot Furnaces", "Smelters make 40% more metal.", c(Research.SPARKS, 110), listOf("battery"),
            buildingBonus = "smelter" to 0.4),
        Tech("filters", "Better Filters", "Water Plants make 40% more water.", c(Research.BITS, 150), listOf("auto1"),
            buildingBonus = "water_plant" to 0.4),
        Tech("survey9", "Survey: 9 × 9", "Grow the base to a 9 × 9 grid.", c(Research.PROOFS, 260), listOf("lab"), gridSize = 9),
        Tech("auto2", "Automation II", "Every building works another 25% faster.", c(Research.BITS, 380), listOf("filters"),
            productionBonus = 0.25),
        Tech("drills2", "Diamond Bits", "Drills dig 50% more regolith.", c(Research.SPARKS, 260), listOf("thermal"),
            buildingBonus = "drill" to 0.5),
        Tech("optimise", "Optimised Geometry", "Storage Depots hold 50% more.", c(Research.PROOFS, 300), listOf("survey9"),
            buildingBonus = "storage" to 0.5),
    )

    fun building(id: String) = buildings.first { it.id == id }
    fun tech(id: String) = techs.first { it.id == id }

    /** Base storage for each resource before depots and lander upgrades. */
    const val BASE_STORAGE = 120.0
    const val START_GRID = 3
}
