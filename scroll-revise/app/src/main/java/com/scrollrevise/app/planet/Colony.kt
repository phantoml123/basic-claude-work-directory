package com.scrollrevise.app.planet

import com.scrollrevise.app.game.Research
import java.util.EnumMap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * The Moon as a game (docs/planet): outposts on the real globe, buildings on real ground, surveying, power through the
 * night, links between outposts with supplies that move by themselves, research from revision, and the Mass Driver.
 *
 * Plain Kotlin with no Android in it, so all of it is unit-tested and can be played through by a script off the phone.
 * Time only passes while the game is open ([Colony.tick] with the seconds that went by), and there's no speed-up.
 */

// ---------------------------------------------------------------------------------------------------- materials

enum class Mat(val label: String, val rare: Boolean = false) {
    REGOLITH("Regolith"), ORE("Ore"), ICE("Ice"), WATER("Water"), METAL("Metal"), FUEL("Rocket fuel"),
    COMPONENTS("Components"), HELIUM3("Helium-3"), TITANIUM("Titanium", true), PLATINUM("Platinum", true),
}

/** What an outpost does with its spare of a material (docs/planet/07-logistics.md). */
enum class Supply(val label: String) { SHARE("Share"), KEEP("Keep"), GATHER("Gather here") }

enum class Category(val label: String) {
    POWER("Power"), EXTRACTION("Extraction"), REFINING("Refining"), STORAGE("Storage"), SURVEY("Survey"),
    LOGISTICS("Logistics"), SPECIAL("Special"),
}

/** A building's footprint in its own frame (metres: x east, y north before it's turned), from its model. */
data class Foot(val x0: Double, val x1: Double, val y0: Double, val y1: Double) {
    val radius get() = maxOf(Sky.hypot(x0, y0), Sky.hypot(x1, y0), Sky.hypot(x0, y1), Sky.hypot(x1, y1))
}

/** A recipe: what goes in and comes out per second at level 1. */
class Recipe(val inputs: Map<Mat, Double>, val outputs: Map<Mat, Double>)

/**
 * A kind of building. Rates are per second at level 1 (levels multiply them by [Colony.levelFactor]). [power] is made
 * (positive) or used (negative) while it works. A mine has a [deposit] kind and its output is times the deposit's stars.
 */
class Spec(
    val id: String,
    val name: String,
    val blurb: String,
    val category: Category,
    val model: String,
    guess: Foot,
    val cost: Map<Mat, Double>,
    val seconds: Double,
    val power: Double = 0.0,
    val solar: Boolean = false,
    val recipes: List<Recipe> = emptyList(),
    val deposit: Resource? = null,
    val storage: Double = 0.0,
    val battery: Double = 0.0,
    /** Makes power only when the outpost would otherwise run short, burning fuel (a Fuel Cell). */
    val backup: Boolean = false,
    val onePerOutpost: Boolean = false,
    /** The research that unlocks it (null: from the start). */
    val tech: String? = null,
    /** In the build tray (the hub is founded with an outpost instead). */
    val buildable: Boolean = true,
    /** What level 3 needs. */
    val rare: Mat = Mat.TITANIUM,
    val maxLevel: Int = 3,
) {
    val makes: Set<Mat> get() = recipes.flatMap { it.outputs.keys }.toSet()
    /** Its footprint: from its model when there is one. */
    val foot: Foot = ModelFoot.of[model] ?: guess

    /**
     * The research it costs, paid when you place it (as in the old game, every building costs one subject's research, so
     * Study is what builds the base): power is physics (Sparks), mines and stores are maths (Proofs), and the automated
     * plants, survey and logistics are computer science (Bits). About a quarter of its material cost, rounded to 5.
     */
    val research: Research get() = when (category) {
        Category.POWER -> Research.SPARKS
        Category.EXTRACTION, Category.STORAGE -> Research.PROOFS
        else -> Research.BITS
    }
    val study: Double get() = if (!buildable) 0.0 else max(10.0, Math.round(cost.values.sum() * 0.25 / 5) * 5.0)
    /** The research a level-up to [level] costs: twice the building's for level 2, four times for level 3. */
    fun studyFor(level: Int) = study * if (level <= 2) 2 else 4
}

/** A great project stage: what it needs delivered, and how long the drones then take. */
class Stage(val name: String, val needs: Map<Mat, Double>, val seconds: Double, /** The research it needs before it can start. */ val tech: String)

object Specs {
    private fun m(vararg p: Pair<Mat, Number>) = p.associate { it.first to it.second.toDouble() }
    private fun r(i: Map<Mat, Double>, o: Map<Mat, Double>) = Recipe(i, o)

    // footprints from the models (tools/models/export_planet.py writes them; these are the same, rounded out)
    val HUB = Spec("hub", "Outpost Hub", "The outpost's heart: its landing strip, control tower, store, batteries and construction drones.",
        Category.SPECIAL, "hub", Foot(-70.0, 70.0, -50.0, 40.0), m(Mat.METAL to 150), 180.0, power = 3.0, storage = 600.0,
        battery = 200.0, buildable = false, maxLevel = 1)
    val SOLAR = Spec("solar", "Solar Array", "Tracking panels on a slewing mast. Power while the Sun is up: on a polar crater rim, that's most of the time.",
        Category.POWER, "solar", Foot(-22.0, 22.0, -22.0, 22.0), m(Mat.METAL to 25, Mat.REGOLITH to 20), 90.0, power = 6.0, solar = true,
        rare = Mat.PLATINUM)
    val BATTERY = Spec("battery", "Battery", "Armoured cabinets that store spare power for the night.",
        Category.POWER, "battery", Foot(-34.0, 34.0, -8.0, 8.0), m(Mat.METAL to 30, Mat.REGOLITH to 10), 120.0, battery = 500.0,
        tech = "p_battery", rare = Mat.PLATINUM)
    val FUEL_CELL = Spec("fuel_cell", "Fuel Cell", "Burns rocket fuel for power, only when the outpost would otherwise run short.",
        Category.POWER, "fuel_cell", Foot(-25.0, 25.0, -15.0, 15.0), m(Mat.METAL to 60, Mat.COMPONENTS to 10), 180.0, power = 12.0,
        backup = true, tech = "p_fc", rare = Mat.PLATINUM)
    val FISSION = Spec("fission", "Fission Reactor", "A reactor behind a berm: steady power day and night.",
        Category.POWER, "fission", Foot(-22.0, 48.0, -22.0, 32.0), m(Mat.METAL to 260, Mat.COMPONENTS to 80), 900.0, power = 40.0,
        tech = "p_fission", rare = Mat.PLATINUM)
    val FUSION = Spec("fusion", "Fusion Reactor", "A torus hall round a fusion machine. Huge power, burning helium-3.",
        Category.POWER, "fusion", Foot(-32.0, 32.0, -32.0, 32.0), m(Mat.METAL to 400, Mat.COMPONENTS to 200, Mat.TITANIUM to 30), 1200.0,
        power = 120.0, recipes = listOf(r(m(Mat.HELIUM3 to 0.02), emptyMap())), tech = "p_fusion", rare = Mat.PLATINUM)
    val BORE = Spec("bore", "Regolith Bore", "Cuts regolith anywhere and lifts it out: what almost everything is built from.",
        Category.EXTRACTION, "bore", Foot(-30.0, 30.0, -22.0, 22.0), m(Mat.METAL to 15, Mat.REGOLITH to 10), 90.0, power = -1.5,
        recipes = listOf(r(emptyMap(), m(Mat.REGOLITH to 0.6))))
    val ORE_MINE = Spec("ore_mine", "Ore Mine", "The bore's gantry over an ore deposit: far more metal than regolith gives.",
        Category.EXTRACTION, "bore", Foot(-30.0, 30.0, -22.0, 22.0), m(Mat.METAL to 40, Mat.REGOLITH to 20), 180.0, power = -3.0,
        recipes = listOf(r(emptyMap(), m(Mat.ORE to 0.12))), deposit = Resource.ORE, tech = "e_ore")
    val ICE_MINER = Spec("ice_miner", "Ice Miner", "A heated dome over an ice deposit in a dark crater floor: it melts the ice out and pumps it up.",
        Category.EXTRACTION, "ice_miner", Foot(-25.0, 25.0, -25.0, 25.0), m(Mat.METAL to 20, Mat.REGOLITH to 20), 120.0, power = -2.0,
        recipes = listOf(r(emptyMap(), m(Mat.ICE to 0.1))), deposit = Resource.ICE)
    val HE3 = Spec("he3", "Helium-3 Extractor", "A gantry that crawls over the maria, heating the soil to drive off its helium-3.",
        Category.EXTRACTION, "he3", Foot(-30.0, 30.0, -20.0, 20.0), m(Mat.METAL to 120, Mat.COMPONENTS to 30), 420.0, power = -5.0,
        recipes = listOf(r(emptyMap(), m(Mat.HELIUM3 to 0.01))), deposit = Resource.HELIUM3, tech = "e_he3")
    val TI_MINE = Spec("ti_mine", "Titanium Mine", "A bore on a titanium-rich deposit in the darkest maria.",
        Category.EXTRACTION, "bore", Foot(-30.0, 30.0, -22.0, 22.0), m(Mat.METAL to 150, Mat.COMPONENTS to 40), 420.0, power = -4.0,
        recipes = listOf(r(emptyMap(), m(Mat.TITANIUM to 0.01))), deposit = Resource.TITANIUM, tech = "e_ti")
    val PT_BORE = Spec("pt_bore", "Platinum Bore", "A deep bore into an old asteroid's remains, rich in platinum.",
        Category.EXTRACTION, "bore", Foot(-30.0, 30.0, -22.0, 22.0), m(Mat.METAL to 200, Mat.COMPONENTS to 60, Mat.TITANIUM to 10), 600.0,
        power = -6.0, recipes = listOf(r(emptyMap(), m(Mat.PLATINUM to 0.006))), deposit = Resource.PLATINUM, tech = "e_pt")
    val SMELTER = Spec("smelter", "Smelter", "A rotary kiln: ore makes far more metal than regolith does.",
        Category.REFINING, "smelter", Foot(-30.0, 30.0, -22.0, 22.0), m(Mat.METAL to 20, Mat.REGOLITH to 50), 150.0, power = -4.0,
        recipes = listOf(r(m(Mat.ORE to 0.5), m(Mat.METAL to 0.5)), r(m(Mat.REGOLITH to 1.0), m(Mat.METAL to 0.25))),
        tech = "r_smelt", rare = Mat.PLATINUM)
    val WATER_PLANT = Spec("water_plant", "Water Plant", "Melts and filters ice into clean water.",
        Category.REFINING, "water_plant", Foot(-25.0, 25.0, -20.0, 20.0), m(Mat.METAL to 30, Mat.REGOLITH to 30), 150.0, power = -2.5,
        recipes = listOf(r(m(Mat.ICE to 0.4), m(Mat.WATER to 0.35))), tech = "r_water", rare = Mat.PLATINUM)
    val FUEL_REFINERY = Spec("fuel_refinery", "Fuel Refinery", "Splits water into hydrogen and oxygen and chills them into rocket fuel.",
        Category.REFINING, "water_plant", Foot(-25.0, 25.0, -20.0, 20.0), m(Mat.METAL to 60, Mat.REGOLITH to 40), 240.0, power = -4.0,
        recipes = listOf(r(m(Mat.WATER to 0.4), m(Mat.FUEL to 0.2))), tech = "r_fuel", rare = Mat.PLATINUM)
    val ASSEMBLER = Spec("assembler", "Assembler", "Robot arms in a hangar machine metal into components.",
        Category.REFINING, "assembler", Foot(-35.0, 35.0, -22.0, 22.0), m(Mat.METAL to 80, Mat.REGOLITH to 40), 300.0, power = -4.0,
        recipes = listOf(r(m(Mat.METAL to 0.5), m(Mat.COMPONENTS to 0.2))), tech = "r_asm", rare = Mat.PLATINUM)
    val STORAGE = Spec("storage", "Storage Silo", "Silos and a vault: more room in the outpost's store for every material.",
        Category.STORAGE, "storage", Foot(-25.0, 25.0, -25.0, 25.0), m(Mat.METAL to 30, Mat.REGOLITH to 40), 120.0, storage = 800.0,
        tech = "r_store")
    val LAUNCH = Spec("launch", "Launch Complex", "A launch platform and service tower: it puts survey satellites into orbit.",
        Category.SURVEY, "launch", Foot(-35.0, 35.0, -30.0, 30.0), m(Mat.METAL to 120, Mat.REGOLITH to 80), 600.0, power = -2.0,
        onePerOutpost = true, tech = "s_launch")
    val HANGAR = Spec("survey_hangar", "Survey Hangar", "A hangar of scan drones: one more drone, flying from here.",
        Category.SURVEY, "survey_hangar", Foot(-25.0, 25.0, -25.0, 25.0), m(Mat.METAL to 60, Mat.REGOLITH to 40), 240.0, power = -1.5,
        onePerOutpost = true, tech = "s_hangar")
    val HOPPER_PORT = Spec("hopper_port", "Hopper Port", "Pads and a crane for hoppers: needed at both ends of a hopper link.",
        Category.LOGISTICS, "hopper_port", Foot(-30.0, 30.0, -25.0, 25.0), m(Mat.METAL to 80, Mat.COMPONENTS to 20), 300.0, power = -1.0,
        onePerOutpost = true, tech = "l_hopper")
    val MASS_DRIVER = Spec("mass_driver", "Mass Driver", "The Moon's great project: a long electromagnetic launcher near the equator. " +
        "Finishing it launches the Relay Network and opens Mercury.", Category.SPECIAL, "mass_driver", Foot(-25.0, 112.0, -20.0, 14.0),
        emptyMap(), 0.0, power = -20.0, tech = "g_md", maxLevel = 1)

    val ALL = listOf(HUB, SOLAR, BATTERY, FUEL_CELL, FISSION, FUSION, BORE, ORE_MINE, ICE_MINER, HE3, TI_MINE, PT_BORE, SMELTER,
        WATER_PLANT, FUEL_REFINERY, ASSEMBLER, STORAGE, LAUNCH, HANGAR, HOPPER_PORT, MASS_DRIVER)
    private val byId = ALL.associateBy { it.id }
    fun get(id: String) = byId.getValue(id)

    /** The Mass Driver goes up in three stages, each a big delivery to one place (docs/planet/09-worlds.md). */
    val MASS_DRIVER_STAGES = listOf(
        Stage("Foundations and track bed", m(Mat.METAL to 600, Mat.REGOLITH to 1500, Mat.COMPONENTS to 100), 20 * 60.0, "g_md"),
        Stage("Coils and pylons", m(Mat.METAL to 1000, Mat.COMPONENTS to 400, Mat.TITANIUM to 40), 30 * 60.0, "g_coils"),
        Stage("Capsule loader and power", m(Mat.COMPONENTS to 600, Mat.FUEL to 500, Mat.PLATINUM to 20, Mat.HELIUM3 to 50), 40 * 60.0, "g_loader"),
    )
}

// ---------------------------------------------------------------------------------------------------- research

enum class Branch(val label: String) {
    SURVEY("Survey"), EXTRACTION("Extraction"), REFINING("Refining"), POWER("Power"), LOGISTICS("Logistics"),
    COMMAND("Command"), PROJECT("Great project"),
}

class Tech(val id: String, val name: String, val blurb: String, val branch: Branch, val cost: Map<Research, Double>,
           val needs: List<String> = emptyList())

object Techs {
    private val B = Research.BITS
    private val S = Research.SPARKS
    private val P = Research.PROOFS
    /**
     * A price. Cheap first unlocks stay cheap so you can build within minutes; the rest are scaled up to twice their base,
     * so the Moon takes the 35 to 45 hours of revision the plan aims at (docs/planet/15, checked by MoonBalanceTest).
     */
    /** How much dearer the bigger technologies are made (tuned with MoonBalanceTest). */
    const val PRICE_SCALE = 1.2
    private fun c(vararg p: Pair<Research, Number>) = p.associate { (r, n) ->
        val x = n.toDouble()
        r to Math.round(x * (1 + PRICE_SCALE * minOf(1.0, x / 60.0))).toDouble()
    }

    val ALL = listOf(
        // survey
        Tech("s_hangar", "Survey Hangar", "Build Survey Hangars: one more scan drone, flying from that outpost.", Branch.SURVEY, c(B to 15)),
        Tech("s_launch", "Launch Complex", "Build a Launch Complex and launch survey satellites that map a strip at a time, looking for ice.",
            Branch.SURVEY, c(S to 40)),
        Tech("s_metals", "Metals survey", "Satellites can look for metals: ore and titanium in the maria.", Branch.SURVEY, c(B to 60), listOf("s_launch")),
        Tech("s_drill", "Test drill", "Test-drill a deposit to find its sweet spot: a mine there gets a star more.", Branch.SURVEY, c(P to 50), listOf("s_hangar")),
        Tech("s_he3", "Helium-3 survey", "Satellites can look for helium-3 in the old soil of the maria.", Branch.SURVEY, c(S to 90), listOf("s_metals")),
        Tech("s_drones", "More drones", "Every hangar flies two scan drones.", Branch.SURVEY, c(B to 120), listOf("s_hangar")),
        Tech("s_range", "Longer range", "Scan drones fly up to 450 km.", Branch.SURVEY, c(P to 150), listOf("s_drones")),
        Tech("s_wide", "Wider strips", "Satellites map strips 450 km wide.", Branch.SURVEY, c(P to 200), listOf("s_metals")),
        Tech("s_fast", "Faster mapping", "Satellites map their strips 60% faster.", Branch.SURVEY, c(B to 250), listOf("s_wide")),
        Tech("s_rare", "Rare survey", "Satellites can look for rare materials: titanium, and the platinum in old asteroids' remains (spotted from orbit, ready to test-drill).",
            Branch.SURVEY, c(S to 300), listOf("s_he3")),
        Tech("s_deep", "Deep scan", "Scans find deposits buried too deep before: strips mapped early are worth sweeping again.",
            Branch.SURVEY, c(P to 500), listOf("s_rare", "s_range")),
        // extraction
        Tech("e_ore", "Ore Mine", "Build Ore Mines on ore deposits.", Branch.EXTRACTION, c(S to 50)),
        Tech("e_he3", "Helium-3 Extractor", "Build Helium-3 Extractors on helium-3 deposits.", Branch.EXTRACTION, c(S to 200), listOf("e_ore")),
        Tech("e_ti", "Titanium Mine", "Build Titanium Mines on titanium deposits.", Branch.EXTRACTION, c(P to 300), listOf("e_ore")),
        Tech("e_pt", "Platinum Bore", "Build Platinum Bores on platinum deposits.", Branch.EXTRACTION, c(P to 400), listOf("e_ti")),
        // refining
        Tech("r_water", "Water Plant", "Build Water Plants: ice into water.", Branch.REFINING, c(B to 10)),
        Tech("r_smelt", "Smelter", "Build Smelters: regolith (or, much better, ore) into metal.", Branch.REFINING, c(S to 12)),
        Tech("r_store", "Storage Silo", "Build Storage Silos: more room for every material.", Branch.REFINING, c(P to 20)),
        Tech("r_fuel", "Fuel Refinery", "Build Fuel Refineries: water into rocket fuel.", Branch.REFINING, c(P to 30), listOf("r_water")),
        Tech("r_asm", "Assembler", "Build Assemblers: metal into components.", Branch.REFINING, c(B to 80), listOf("r_smelt")),
        // power
        Tech("p_battery", "Battery", "Build Batteries to store spare power for the night.", Branch.POWER, c(S to 15)),
        Tech("p_fc", "Fuel Cell", "Build Fuel Cells: power from rocket fuel when you'd run short.", Branch.POWER, c(S to 60), listOf("p_battery", "r_fuel")),
        Tech("p_line", "Power lines", "Link outposts with power lines to share spare power.", Branch.POWER, c(S to 100), listOf("p_battery")),
        Tech("p_fission", "Fission Reactor", "Build Fission Reactors: steady power day and night.", Branch.POWER, c(S to 300), listOf("p_fc", "r_asm")),
        Tech("p_fusion", "Fusion Reactor", "Build Fusion Reactors: huge power from helium-3.", Branch.POWER, c(S to 700), listOf("p_fission", "e_he3")),
        // logistics
        Tech("l_road", "Roads", "Link outposts with roads: cheap, slow, and they carry a little.", Branch.LOGISTICS, c(P to 40)),
        Tech("l_hopper", "Hoppers", "Build Hopper Ports and link outposts with hoppers: fast and anywhere, but they burn fuel.",
            Branch.LOGISTICS, c(B to 120), listOf("l_road", "r_fuel")),
        Tech("l_level2", "Link level 2", "Upgrade links to carry more.", Branch.LOGISTICS, c(P to 200), listOf("l_road")),
        Tech("l_level3", "Link level 3", "Upgrade links further.", Branch.LOGISTICS, c(P to 400), listOf("l_level2")),
        Tech("l_level4", "Link level 4", "Links at their biggest.", Branch.LOGISTICS, c(P to 600), listOf("l_level3")),
        // command
        Tech("c_level2", "Level 2 buildings", "Upgrade buildings to level 2 with components: 60% more.", Branch.COMMAND, c(B to 150), listOf("r_asm")),
        Tech("c_level3", "Level 3 buildings", "Upgrade buildings to level 3 with titanium or platinum: two and a half times level 1.",
            Branch.COMMAND, c(B to 500), listOf("c_level2")),
        Tech("c_out3", "Fourth outpost", "Found a fourth outpost.", Branch.COMMAND, c(B to 150)),
        Tech("c_drones", "More construction drones", "Every outpost has three construction drones.", Branch.COMMAND, c(P to 120)),
        Tech("c_site", "Bigger sites", "Every outpost's site reaches 550 m from its hub, not 350 m.", Branch.COMMAND, c(P to 250), listOf("c_out3")),
        Tech("c_out4", "Fifth outpost", "Found a fifth outpost.", Branch.COMMAND, c(B to 300), listOf("c_out3")),
        Tech("c_out6", "Six outposts", "Found up to six outposts.", Branch.COMMAND, c(B to 500), listOf("c_out4")),
        Tech("c_out8", "Eight outposts", "Found up to eight outposts.", Branch.COMMAND, c(B to 800), listOf("c_out6")),
        // the great project
        Tech("g_md", "Mass Driver", "Plan the Mass Driver: an electromagnetic launcher near the equator, built in three big stages. " +
            "This starts the first: its foundations and track bed.", Branch.PROJECT, c(B to 300, S to 300, P to 300), listOf("l_hopper", "c_level2", "e_ti")),
        Tech("g_coils", "Driver coils", "The Mass Driver's second stage: the coils and pylons that throw the capsules (titanium).",
            Branch.PROJECT, c(S to 450), listOf("g_md")),
        Tech("g_loader", "Capsule loader", "The Mass Driver's last stage: the capsule loader and its power (platinum and helium-3).",
            Branch.PROJECT, c(B to 300, P to 300), listOf("g_coils", "e_pt")),
    )
    private val byId = ALL.associateBy { it.id }
    fun get(id: String) = byId.getValue(id)
}

// ---------------------------------------------------------------------------------------------------- links

enum class LinkKind(val label: String, val tech: String) {
    ROAD("Road", "l_road"), HOPPER("Hopper link", "l_hopper"), POWER("Power line", "p_line");

    /** Material units a second it can carry (power for a power line), by level 1 to 4. */
    fun capacity(level: Int): Double = when (this) {
        ROAD -> doubleArrayOf(0.4, 0.8, 1.4, 2.2)
        HOPPER -> doubleArrayOf(1.5, 3.0, 5.0, 8.0)
        POWER -> doubleArrayOf(6.0, 14.0, 26.0, 45.0)
    }[level - 1]

    /** How fast loads travel (km a second of play: sped up, like every timer). */
    val speed: Double get() = when (this) { ROAD -> 4.0; HOPPER -> 50.0; POWER -> 0.0 }

    fun buildCost(km: Double): Map<Mat, Double> = when (this) {
        ROAD -> mapOf(Mat.METAL to 10 + 0.06 * km)
        HOPPER -> mapOf(Mat.METAL to 20.0)
        POWER -> mapOf(Mat.METAL to 10 + 0.05 * km)
    }

    fun buildSeconds(km: Double): Double = when (this) {
        ROAD -> 60 + 0.25 * km
        HOPPER -> 60.0
        POWER -> 60 + 0.2 * km
    }

    fun upgradeCost(km: Double, toLevel: Int): Map<Mat, Double> = when (this) {
        ROAD -> mapOf(Mat.METAL to 0.05 * km * toLevel, Mat.COMPONENTS to 10.0 * toLevel)
        HOPPER -> mapOf(Mat.METAL to 40.0 * toLevel, Mat.COMPONENTS to 20.0 * toLevel)
        POWER -> mapOf(Mat.METAL to 0.04 * km * toLevel, Mat.COMPONENTS to 5.0 * toLevel)
    }

    /** Hoppers burn fuel for every unit they carry, more on a longer hop (they fill up at either end). */
    fun fuelPerUnit(km: Double) = if (this == HOPPER) 0.01 + km * 0.00002 else 0.0

    /** A power line loses a little over distance: the share that arrives. */
    fun delivered(km: Double) = if (this == POWER) max(0.4, 1 - km * 0.0003) else 1.0
}

// ---------------------------------------------------------------------------------------------------- the world's state

enum class BuildState { CONSTRUCTING, RUNNING, UPGRADING }

class Building(
    val id: Int,
    val spec: Spec,
    val outpost: Int,
    val at: V3,
    /** Which way it faces: degrees clockwise from north, in 45° steps. */
    val heading: Double,
    /** The height the ground is levelled to under it (m). */
    val ground: Double,
) {
    var level = 1
    var state = BuildState.CONSTRUCTING
    /** Seconds of drone work done on the current job. */
    var progress = 0.0
    /** Materials still to come for the current job. */
    val needs = EnumMap<Mat, Double>(Mat::class.java)
    var paused = false
    var priority = false
    /** For a mine: its deposit and stars. */
    var deposit = 0
    var stars = 0
    /** Mass Driver: the stage under way (0 to 2), or 3 when it's finished. */
    var stage = 0
    /** Its horizon (solar arrays), worked out once. */
    @Transient var horizon: DoubleArray? = null
    // what happened in the last tick, for its card and the world
    var status = ""; internal set
    var working = 0.0; internal set
    var lit = 0.0; internal set

    val done get() = state == BuildState.RUNNING
    fun jobSeconds(): Double = when {
        spec == Specs.MASS_DRIVER -> Specs.MASS_DRIVER_STAGES[stage.coerceAtMost(2)].seconds
        state == BuildState.UPGRADING -> spec.seconds * 0.6
        else -> spec.seconds
    }
    val jobFraction get() = (progress / jobSeconds()).coerceIn(0.0, 1.0)
}

class Outpost(val id: Int, var name: String, val at: V3) {
    /** The height the whole site is levelled to (m): every building stands on it. */
    var ground = 0.0
    val store = EnumMap<Mat, Double>(Mat::class.java).apply { for (m in Mat.entries) put(m, 0.0) }
    val supply = EnumMap<Mat, Supply>(Mat::class.java).apply { for (m in Mat.entries) put(m, Supply.SHARE) }
    var priority = false
    var charge = 0.0
    // the last tick's figures, for the bars and cards
    var made = 0.0; internal set
    var used = 0.0; internal set
    var capacity = 0.0; internal set
    var batteryCap = 0.0; internal set
    var short = false; internal set
    var imported = 0.0; internal set
    /** ▲/▼ per material: how fast it's changing (units a second, smoothed). */
    val trend = EnumMap<Mat, Double>(Mat::class.java).apply { for (m in Mat.entries) put(m, 0.0) }

    fun has(m: Mat) = store.getValue(m)
}

class Link(val id: Int, val kind: LinkKind, val a: Int, val b: Int, val km: Double) {
    var level = 1
    var built = false
    var progress = 0.0
    val needs = EnumMap<Mat, Double>(Mat::class.java)
    var upgrading = false
    /** How full it was in the last supply round (0 to 1). */
    var load = 0.0; internal set
    fun other(o: Int) = if (o == a) b else a
}

/** A load on its way along links. */
class Shipment(val from: Int, val to: Int, val mat: Mat, val amount: Double, val path: List<Int>, val seconds: Double) {
    var elapsed = 0.0
}

/** Something to tell the player, as a chip ("Scan done · 2 deposits"); [at] is where to fly to. */
class News(val text: String, val kind: Kind, val at: V3? = null, val building: Int = 0, val outpost: Int = 0) {
    enum class Kind { GOOD, INFO, WARN, SURVEY }
}

/** The real terrain: its height (m) under a direction, with detail down to features about [finest] metres across. */
fun interface Ground {
    fun height(d: V3, finest: Double): Double
}

/**
 * The whole game on the Moon. [terrain] gives the height of the real ground; [seed] places this save's deposits.
 */
class Colony(val seed: Long, val terrain: Ground) {
    /** The ground as buildings stand on it (slopes, levelling). */
    val ground: (V3) -> Double = { d -> terrain.height(d, 30.0) }
    /** Horizons come from the real heights without the small generated bumps (a few metres close by would hide a Sun
     *  that's only a degree up at the poles). */
    val sky = Sky { d -> terrain.height(d, 1500.0) }
    val survey = Survey(Geology.moon(seed), seed = seed)
    val outposts = ArrayList<Outpost>()
    val buildings = ArrayList<Building>()
    val links = ArrayList<Link>()
    val shipments = ArrayList<Shipment>()
    val techs = HashSet<String>()
    val research = EnumMap<Research, Double>(Research::class.java).apply { for (r in Research.entries) put(r, 0.0) }
    val earned = EnumMap<Research, Double>(Research::class.java).apply { for (r in Research.entries) put(r, 0.0) }
    /** What each deposit has left (units), by deposit id, once a mine has started on it. */
    val reserves = HashMap<Int, Double>()
    /** Which outpost each scan-drone hangar belongs to. */
    val hangarOf = HashMap<Int, Int>()
    val news = ArrayList<News>()
    /** The survey's own events (new signals and the rest), for the screen to show. */
    val surveyEvents = ArrayList<SurveyEvent>()
    /** Seconds of play so far (the Sun's clock). */
    var time = 0.0
    var overclockUntil = 0.0
    var correctSinceCrate = 0
    /** The outpost the player is looking at (where crates land). */
    var focus = 1
    var complete = false
    private var nextId = 1
    private var supplyClock = 0.0
    internal fun nextIdForSave() = nextId
    internal fun setNextIdFromSave(n: Int) { nextId = n }
    /** Things saved for in the Study screen's saving list. */
    val wishes = LinkedHashSet<String>()
    /** Facts already paid for (a fact pays once). */
    val rewardedFacts = HashSet<String>()

    // ------------------------------------------------------------------------------------------------ setting up

    /**
     * A new game: the lander on the best-lit spot of Shackleton crater's rim, by a small dark hollow holding ice (a cold
     * trap like the real ones dotted round the rim), its signal already marked so the first scan and mine come quickly.
     */
    fun start() {
        val shackleton = Geology.dir(-89.67, 129.78)
        var best: V3 = Geology.dir(-89.45, 135.0)
        var bestLit = -1.0
        for (r in listOf(10_800.0, 11_600.0, 12_500.0)) for (k in 0 until 16) {
            val a = 2 * Math.PI * k / 16
            val p = Sky.offset(shackleton, r * cos(a), r * sin(a))
            val lit = sky.litShare(p)
            if (lit > bestLit) { bestLit = lit; best = p }
        }
        val o = newOutpost(best, "Shackleton Base")
        o.ground = siteHeight(best)
        val hub = Building(nextId++, Specs.HUB, o.id, best, 0.0, o.ground)
        hub.state = BuildState.RUNNING
        buildings += hub
        hangarOf[survey.addHangar(best).id] = o.id
        for ((m, n) in START) o.store[m] = n
        for (r in Research.entries) research[r] = START_RESEARCH
        // the ice: inside the site, its middle a little way from the hub
        val ice = Sky.offset(best, 170.0, -120.0)
        val dep = Deposit(survey.geology.deposits.maxOf { it.id } + 1, Resource.ICE, ice, 1.2, 3, DepositSize.LARGE,
            Sky.offset(best, 210.0, -150.0), false)
        survey.geology.deposits += dep
        survey.mark(Sky.offset(best, 400.0, -300.0), Focus.ICE, Strength.STRONG)
        focus = o.id
        news += News("Landed at Shackleton. An ice signal is marked right by the base: scan it.", News.Kind.INFO, best, outpost = o.id)
    }

    /** The height a site is levelled to: the average of the ground across it. */
    fun siteHeight(at: V3): Double {
        val r = siteRadius
        val pts = ArrayList<V3>()
        pts += at
        for (k in 0 until 12) {
            val a = 2 * Math.PI * k / 12
            pts += Sky.offset(at, r * 0.5 * cos(a), r * 0.5 * sin(a))
            pts += Sky.offset(at, r * cos(a), r * sin(a))
        }
        return pts.map { terrain.height(it, 200.0) }.average()
    }

    private fun newOutpost(at: V3, name: String): Outpost {
        val o = Outpost(nextId++, name, at.norm())
        outposts += o
        return o
    }

    fun outpost(id: Int) = outposts.firstOrNull { it.id == id }
    fun building(id: Int) = buildings.firstOrNull { it.id == id }
    fun link(id: Int) = links.firstOrNull { it.id == id }
    fun hub(o: Outpost) = buildings.first { it.outpost == o.id && it.spec == Specs.HUB }
    fun buildingsAt(o: Outpost) = buildings.filter { it.outpost == o.id }

    // ------------------------------------------------------------------------------------------------ rules

    fun has(tech: String) = tech in techs
    fun unlocked(s: Spec) = s.tech == null || has(s.tech)
    val siteRadius get() = if (has("c_site")) SITE_BIG_M else SITE_M
    val maxOutposts get() = when {
        has("c_out8") -> 8
        has("c_out6") -> 6
        has("c_out4") -> 5
        has("c_out3") -> 4
        else -> 3
    }
    fun drones(o: Outpost) = if (has("c_drones")) 3 else 2
    val maxLevel get() = if (has("c_level3")) 3 else if (has("c_level2")) 2 else 1
    fun levelFactor(level: Int) = when (level) { 1 -> 1.0; 2 -> 1.6; else -> 2.4 }
    val linkMaxLevel get() = when { has("l_level4") -> 4; has("l_level3") -> 3; has("l_level2") -> 2; else -> 1 }

    fun overclocked() = overclockUntil > time

    private fun surveyUpgrades() = SurveyUpgrades(
        stripWidthKm = if (has("s_wide")) 450.0 else 300.0,
        mapSpeed = if (has("s_fast")) 1.6 else 1.0,
        dronesPerHangar = if (has("s_drones")) 2 else 1,
        droneRangeKm = if (has("s_range")) 450.0 else 260.0,
        deepScan = has("s_deep"),
    )

    fun focusOpen(f: Focus) = when (f) {
        Focus.ICE -> true
        Focus.METALS -> has("s_metals")
        Focus.HELIUM3 -> has("s_he3")
        Focus.RARE -> has("s_rare")
    }

    // ------------------------------------------------------------------------------------------------ the ground

    /** The corners and middles of a footprint turned to [heading], as points on the Moon. */
    fun footPoints(at: V3, foot: Foot, heading: Double): List<V3> {
        val h = Math.toRadians(heading)
        val c = cos(h)
        val s = sin(h)
        val out = ArrayList<V3>()
        for (x in listOf(foot.x0, (foot.x0 + foot.x1) / 2, foot.x1)) for (y in listOf(foot.y0, (foot.y0 + foot.y1) / 2, foot.y1)) {
            // turned clockwise from north: x east, y north
            out += Sky.offset(at, x * c + y * s, -x * s + y * c)
        }
        return out
    }

    // ------------------------------------------------------------------------------------------------ placing

    /** What placing a building somewhere would mean: where it goes, or why it can't. */
    class Placement(val ok: Boolean, val why: String?, val outpost: Outpost?, val deposit: Deposit?, val stars: Int, val lit: Double?,
                    /** Only research is missing: this much more of it (the spot itself is fine). */
                    val short: Double = 0.0)

    fun check(spec: Spec, at: V3, heading: Double): Placement {
        fun no(why: String, o: Outpost? = null) = Placement(false, why, o, null, 0, null)
        if (!unlocked(spec)) return no("Not researched yet")
        if (spec == Specs.MASS_DRIVER && buildings.any { it.spec == Specs.MASS_DRIVER }) return no("There's already a Mass Driver")
        val o = outposts.filter { Sky.metres(it.at, at) + spec.foot.radius * 0.5 <= siteRadius }.minByOrNull { Sky.metres(it.at, at) }
            ?: return no("Outside the outpost's site")
        if (spec.onePerOutpost && buildingsAt(o).any { it.spec == spec }) return no("One per outpost", o)
        if (spec == Specs.MASS_DRIVER) {
            val (lat, _) = CubeSphere.latLon(at)
            if (abs(lat) > 25) return no("Must be within 25° of the equator", o)
        }
        for (b in buildings) {
            if (Sky.metres(b.at, at) > b.spec.foot.radius + spec.foot.radius) continue
            if (overlaps(b.at, b.spec.foot, b.heading, at, spec.foot, heading)) return no("In the way of the ${b.spec.name}", o)
        }
        var dep: Deposit? = null
        var stars = 0
        if (spec.deposit != null) {
            dep = survey.geology.deposits.filter { it.revealed && it.resource == spec.deposit && Geology.km(it.centre, at) <= it.radiusKm }
                .minByOrNull { Geology.km(it.centre, at) }
                ?: return no("Not on a ${spec.deposit.label.lowercase()} deposit you've found", o)
            if ((reserves[dep.id] ?: 1.0) <= 0) return no("That deposit is worked out", o)
            stars = survey.mineStars(dep, at)
        }
        val short = spec.study - research.getValue(spec.research)
        if (short > 1e-9) return Placement(false, "Needs ${fmtR(short)} more ${spec.research.label}: Study to earn them", o, dep, stars, null, short)
        val lit = if (spec.solar) sky.litShare(at) else null
        return Placement(true, null, o, dep, stars, lit)
    }

    private fun fmtR(n: Double) = Math.ceil(n - 1e-9).toInt().toString()

    /** Two footprints overlap (separating-axis test on the turned rectangles, in metres on the local ground). */
    private fun overlaps(a: V3, fa: Foot, ha: Double, b: V3, fb: Foot, hb: Double): Boolean {
        val (east, north) = Sky.frame(a)
        val d = (b - a) * Sky.R
        val bx = d.dot(east)
        val by = d.dot(north)
        fun corners(f: Foot, h: Double, ox: Double, oy: Double): List<Pair<Double, Double>> {
            val r = Math.toRadians(h)
            val c = cos(r)
            val s = sin(r)
            return listOf(f.x0 to f.y0, f.x1 to f.y0, f.x1 to f.y1, f.x0 to f.y1).map { (x, y) -> (ox + x * c + y * s) to (oy - x * s + y * c) }
        }
        val pa = corners(fa, ha, 0.0, 0.0)
        val pb = corners(fb, hb, bx, by)
        for (poly in listOf(pa, pb)) for (i in 0 until 4) {
            val (x1, y1) = poly[i]
            val (x2, y2) = poly[(i + 1) % 4]
            val nx = y2 - y1
            val ny = x1 - x2
            val ra = pa.map { it.first * nx + it.second * ny }
            val rb = pb.map { it.first * nx + it.second * ny }
            if (ra.max() < rb.min() || rb.max() < ra.min()) return false
        }
        return true
    }

    /** Place a building (drones build it once its materials are in). Returns why not, or null. */
    fun place(spec: Spec, at: V3, heading: Double): String? {
        val p = check(spec, at, heading)
        if (!p.ok) return p.why
        val o = p.outpost!!
        val b = Building(nextId++, spec, o.id, at.norm(), heading, o.ground)
        b.deposit = p.deposit?.id ?: 0
        b.stars = p.stars
        if (spec == Specs.MASS_DRIVER) b.needs.putAll(Specs.MASS_DRIVER_STAGES[0].needs) else b.needs.putAll(spec.cost)
        research[spec.research] = research.getValue(spec.research) - spec.study
        buildings += b
        return null
    }

    /** Knock a building down: half of what it cost comes back (and what hadn't been delivered yet). */
    fun remove(b: Building): String? {
        if (b.spec == Specs.HUB) return "The hub can't be removed"
        val o = outpost(b.outpost) ?: return null
        val paid = if (b.state == BuildState.CONSTRUCTING) b.spec.cost.mapValues { (m, n) -> n - (b.needs[m] ?: 0.0) } else b.spec.cost
        for ((m, n) in paid) add(o, m, n * if (b.state == BuildState.CONSTRUCTING) 1.0 else 0.5)
        research[b.spec.research] = research.getValue(b.spec.research) + b.spec.study * if (b.state == BuildState.CONSTRUCTING) 1.0 else 0.5
        if (b.spec == Specs.HANGAR) survey.hangars.firstOrNull { h -> hangarOf[h.id] == o.id && Sky.metres(h.at, b.at) < 1.0 }?.let {
            survey.removeHangar(it)
            hangarOf.remove(it.id)
        }
        buildings.remove(b)
        return null
    }

    fun upgradeCost(b: Building): Map<Mat, Double>? {
        val to = b.level + 1
        if (to > b.spec.maxLevel || to > maxLevel) return null
        val total = b.spec.cost.values.sum()
        return when (to) {
            2 -> mapOf(Mat.COMPONENTS to max(10.0, Math.round(total * 0.15).toDouble()), Mat.METAL to Math.round((b.spec.cost[Mat.METAL] ?: 20.0) * 0.6).toDouble())
            else -> mapOf(b.spec.rare to max(8.0, Math.round(total * 0.05).toDouble()), Mat.COMPONENTS to max(20.0, Math.round(total * 0.2).toDouble()))
        }
    }

    fun upgrade(b: Building): String? {
        if (b.state != BuildState.RUNNING) return "Wait until it's finished"
        val cost = upgradeCost(b) ?: return if (b.level >= b.spec.maxLevel) "Already at its top level" else "Research the next level first"
        val r = b.spec.research
        val need = b.spec.studyFor(b.level + 1)
        if (research.getValue(r) < need - 1e-9) return "Needs ${fmtR(need - research.getValue(r))} more ${r.label}: Study to earn them"
        research[r] = research.getValue(r) - need
        b.state = BuildState.UPGRADING
        b.progress = 0.0
        b.needs.clear()
        b.needs.putAll(cost)
        return null
    }

    // ------------------------------------------------------------------------------------------------ outposts

    /** What founding an outpost at [at] would cost, from which outpost, or why it can't be founded. */
    class Founding(val ok: Boolean, val why: String?, val from: Outpost?, val fuel: Double, val km: Double)

    fun foundCheck(at: V3): Founding {
        fun no(why: String) = Founding(false, why, null, 0.0, 0.0)
        if (outposts.size >= maxOutposts) return no("Research more outposts first")
        val near = outposts.minByOrNull { Sky.metres(it.at, at) }!!
        if (Sky.metres(near.at, at) < siteRadius * 2 + 200) return no("Too close to ${near.name}")
        val km = Geology.km(near.at, at)
        val fuel = Math.round(KIT_FUEL + km * KIT_FUEL_PER_KM).toDouble()
        val from = outposts.filter { it.has(Mat.METAL) >= KIT_METAL && it.has(Mat.FUEL) >= fuel }.minByOrNull { Geology.km(it.at, at) }
            ?: return Founding(false, "Needs ${KIT_METAL.toInt()} metal and ${fuel.toInt()} fuel at one outpost", null, fuel, km)
        val short = FOUND_STUDY - research.getValue(Research.BITS)
        if (short > 1e-9) return Founding(false, "Needs ${fmtR(short)} more Bits: Study to earn them", from, fuel, Geology.km(from.at, at))
        return Founding(true, null, from, fuel, Geology.km(from.at, at))
    }

    fun found(at: V3): String? {
        val f = foundCheck(at)
        if (!f.ok) return f.why
        val from = f.from!!
        take(from, Mat.METAL, KIT_METAL)
        take(from, Mat.FUEL, f.fuel)
        research[Research.BITS] = research.getValue(Research.BITS) - FOUND_STUDY
        val o = newOutpost(at, Places.nameFor(at, outposts.map { it.name }))
        o.ground = siteHeight(at)
        val hub = Building(nextId++, Specs.HUB, o.id, at.norm(), 0.0, o.ground)
        buildings += hub
        news += News("The kit for ${o.name} is on its way.", News.Kind.INFO, at, outpost = o.id)
        return null
    }

    fun rename(o: Outpost, name: String) { if (name.isNotBlank()) o.name = name.trim().take(24) }

    /** Why an outpost can't be closed, or null if it can. */
    fun closeCheck(o: Outpost): String? = when {
        o == outposts.firstOrNull() -> "${o.name} is your first base: it stays"
        buildingsAt(o).any { it.spec == Specs.MASS_DRIVER } -> "The Mass Driver is here"
        else -> null
    }

    /**
     * Close an outpost (its deposits worked out, or it was only there to scan): its drones pack up its store and half of
     * what its buildings cost and fly it to the nearest other outpost (what doesn't fit is lost), and its links come down.
     * The research it cost isn't returned. Frees a place for a new outpost.
     */
    fun close(o: Outpost): String? {
        closeCheck(o)?.let { return it }
        val to = outposts.filter { it != o }.minByOrNull { Geology.km(it.at, o.at) } ?: return "Nowhere to send its store"
        val goods = EnumMap<Mat, Double>(Mat::class.java)
        for (m in Mat.entries) goods[m] = o.has(m)
        for (b in buildingsAt(o)) if (b.done) for ((m, n) in b.spec.cost) goods[m] = (goods[m] ?: 0.0) + n * 0.5
        for ((m, n) in goods) if (n > 0) add(to, m, n)
        for (h in survey.hangars.filter { hangarOf[it.id] == o.id }) { survey.removeHangar(h); hangarOf.remove(h.id) }
        buildings.removeAll { it.outpost == o.id }
        links.removeAll { it.a == o.id || it.b == o.id }
        shipments.removeAll { it.from == o.id || it.to == o.id }
        outposts.remove(o)
        if (focus == o.id) focus = outposts.first().id
        news += News("${o.name} closed: its drones flew its store to ${to.name}", News.Kind.INFO, to.at, outpost = to.id)
        return null
    }

    // ------------------------------------------------------------------------------------------------ links

    class LinkPlan(val ok: Boolean, val why: String?, val km: Double, val cost: Map<Mat, Double>, val seconds: Double)

    fun linkCheck(kind: LinkKind, a: Outpost, b: Outpost): LinkPlan {
        val km = Geology.km(a.at, b.at)
        fun no(why: String) = LinkPlan(false, why, km, kind.buildCost(km), kind.buildSeconds(km))
        if (!has(kind.tech)) return no("Research ${Techs.get(kind.tech).name} first")
        if (a == b) return no("Pick two different outposts")
        if (links.any { it.kind == kind && ((it.a == a.id && it.b == b.id) || (it.a == b.id && it.b == a.id)) }) return no("Already linked")
        if (kind == LinkKind.HOPPER) {
            for (o in listOf(a, b)) if (buildingsAt(o).none { it.spec == Specs.HOPPER_PORT && it.done }) return no("${o.name} needs a Hopper Port")
        }
        return LinkPlan(true, null, km, kind.buildCost(km), kind.buildSeconds(km))
    }

    fun buildLink(kind: LinkKind, a: Outpost, b: Outpost): String? {
        val p = linkCheck(kind, a, b)
        if (!p.ok) return p.why
        val l = Link(nextId++, kind, a.id, b.id, p.km)
        l.needs.putAll(p.cost)
        links += l
        return null
    }

    fun upgradeLink(l: Link): String? {
        if (!l.built || l.upgrading) return "Wait until it's finished"
        if (l.level >= 4) return "Already at its top level"
        if (l.level + 1 > linkMaxLevel) return "Research link level ${l.level + 1} first"
        l.upgrading = true
        l.progress = 0.0
        l.needs.clear()
        l.needs.putAll(l.kind.upgradeCost(l.km, l.level + 1))
        return null
    }

    // ------------------------------------------------------------------------------------------------ survey actions

    fun launchSites() = outposts.filter { o -> buildingsAt(o).any { it.spec == Specs.LAUNCH && it.done } }

    fun satelliteCost() = mapOf(Mat.METAL to SAT_METAL, Mat.FUEL to SAT_FUEL)

    /** Launch a survey satellite whose strip goes round the great circle with this normal. */
    fun launch(normal: V3, f: Focus): String? {
        if (!focusOpen(f)) return "Research the ${f.label.lowercase()} survey first"
        val sites = launchSites()
        if (sites.isEmpty()) return "Build a Launch Complex first"
        val from = sites.firstOrNull { o -> satelliteCost().all { (m, n) -> o.has(m) >= n } }
            ?: return "Needs ${SAT_METAL.toInt()} metal and ${SAT_FUEL.toInt()} fuel at a Launch Complex"
        for ((m, n) in satelliteCost()) take(from, m, n)
        survey.launch(normal, f)
        return null
    }

    fun refocus(sat: Satellite, f: Focus): String? {
        if (!focusOpen(f)) return "Research the ${f.label.lowercase()} survey first"
        if (sat.focus != f) survey.refocus(sat, f)
        return null
    }

    fun scan(sig: Signal): String? {
        val plan = survey.scanPlan(sig) ?: return Survey.Refusal.NoHangar.why
        val o = outpost(hangarOf[plan.first.id] ?: 0) ?: return Survey.Refusal.NoHangar.why
        if (o.has(Mat.FUEL) < SCAN_FUEL) return "${o.name} needs ${SCAN_FUEL.toInt()} fuel for the drone"
        val why = survey.scan(sig)?.why
        if (why == null) take(o, Mat.FUEL, SCAN_FUEL)
        return why
    }

    fun drill(d: Deposit): String? {
        if (!has("s_drill")) return "Research the test drill first"
        val o = outposts.filter { it.has(Mat.METAL) >= DRILL_METAL }.minByOrNull { Geology.km(it.at, d.centre) }
            ?: return "Needs ${DRILL_METAL.toInt()} metal at an outpost"
        val why = survey.drill(d)?.why
        if (why == null) take(o, Mat.METAL, DRILL_METAL)
        return why
    }

    fun drill(d: Discovery): String? {
        if (!has("s_drill")) return "Research the test drill first"
        val o = outposts.filter { it.has(Mat.METAL) >= DRILL_METAL }.minByOrNull { Geology.km(it.at, d.centre) }
            ?: return "Needs ${DRILL_METAL.toInt()} metal at an outpost"
        val why = survey.drill(d)?.why
        if (why == null) take(o, Mat.METAL, DRILL_METAL)
        return why
    }

    // ------------------------------------------------------------------------------------------------ research

    fun canResearch(t: Tech): Boolean = t.id !in techs && t.needs.all { it in techs }

    fun buy(t: Tech): String? {
        if (t.id in techs) return "Already researched"
        if (!t.needs.all { it in techs }) return "Research ${t.needs.filter { it !in techs }.joinToString { Techs.get(it).name }} first"
        val short = t.cost.filter { (r, n) -> research.getValue(r) < n - 1e-9 }
        if (short.isNotEmpty()) return "Needs more ${short.keys.joinToString { it.label }}"
        for ((r, n) in t.cost) research[r] = research.getValue(r) - n
        techs += t.id
        wishes.remove("tech:" + t.id)
        news += News("${t.name} researched", News.Kind.GOOD)
        return null
    }

    fun earn(r: Research, n: Double) {
        research[r] = research.getValue(r) + n
        earned[r] = earned.getValue(r) + n
    }

    /** A right answer: overclock, and a supply crate every [CRATE_EVERY]. Returns the crate's contents, if one came. */
    fun answeredRight(): Map<Mat, Double>? {
        overclockUntil = min(max(overclockUntil, time) + OVERCLOCK_PER, time + OVERCLOCK_MAX)
        correctSinceCrate++
        if (correctSinceCrate < CRATE_EVERY) return null
        correctSinceCrate = 0
        val o = outpost(focus) ?: outposts.first()
        for ((m, n) in CRATE) add(o, m, n)
        news += News("Supply crate landed at ${o.name}", News.Kind.GOOD, o.at, outpost = o.id)
        return CRATE
    }

    // ------------------------------------------------------------------------------------------------ store

    fun capacity(o: Outpost) = buildingsAt(o).filter { it.done }.sumOf { it.spec.storage * levelFactor(it.level) }

    private fun add(o: Outpost, m: Mat, n: Double): Double {
        val cap = if (o.capacity > 0) o.capacity else capacity(o)
        val room = max(0.0, cap - o.store.getValue(m))
        val put = min(n, room)
        o.store[m] = o.store.getValue(m) + put
        return put
    }

    private fun take(o: Outpost, m: Mat, n: Double): Double {
        val got = min(n, o.store.getValue(m))
        o.store[m] = o.store.getValue(m) - got
        return got
    }

    // ------------------------------------------------------------------------------------------------ time

    /** Run [dt] seconds of play. */
    fun tick(dt0: Double) {
        if (dt0 <= 0) return
        // long gaps (a slow frame) run in small steps so nothing jumps
        var left = dt0.coerceAtMost(5.0)
        while (left > 1e-9) {
            val dt = min(left, 0.5)
            step(dt)
            left -= dt
        }
    }

    private fun step(dt: Double) {
        time += dt
        val before = outposts.associate { o -> o.id to Mat.entries.associateWith { o.store.getValue(it) } }
        for (o in outposts) o.capacity = capacity(o)
        construct(dt)
        val sat = power(dt)
        produce(dt, sat)
        supplyClock += dt
        if (supplyClock >= SUPPLY_PERIOD) {
            supply(supplyClock)
            supplyClock = 0.0
        }
        move(dt)
        surveyStep(dt)
        for (o in outposts) {
            val was = before[o.id] ?: continue
            for (m in Mat.entries) {
                val rate = (o.store.getValue(m) - (was[m] ?: 0.0)) / dt
                o.trend[m] = o.trend.getValue(m) * 0.97 + rate * 0.03
            }
        }
    }

    /** Deliveries to construction from each outpost's store, and drone work on what's ready. */
    private fun construct(dt: Double) {
        for (o in outposts) {
            var free = drones(o)
            for (b in buildingsAt(o).sortedBy { it.id }) {
                if (b.state == BuildState.RUNNING) continue
                if (b.spec == Specs.MASS_DRIVER && !has(Specs.MASS_DRIVER_STAGES[b.stage.coerceAtMost(2)].tech)) {
                    b.status = "Research ${Techs.get(Specs.MASS_DRIVER_STAGES[b.stage.coerceAtMost(2)].tech).name} for the next stage"
                    continue
                }
                val hubJob = b.spec == Specs.HUB
                for (m in b.needs.keys.toList()) {
                    val got = take(o, m, b.needs.getValue(m))
                    val left = b.needs.getValue(m) - got
                    if (left <= 1e-9) b.needs.remove(m) else b.needs[m] = left
                }
                if (b.needs.isNotEmpty()) {
                    b.status = "Waiting for " + b.needs.keys.joinToString { it.label.lowercase() }
                    continue
                }
                // the hub is put up by its lander, not the drones
                if (!hubJob) {
                    if (free <= 0) { b.status = "Waiting for a drone"; continue }
                    free--
                }
                b.progress += dt
                b.status = if (b.state == BuildState.UPGRADING) "Upgrading" else "Building"
                if (b.progress >= b.jobSeconds()) finish(b, o)
            }
        }
        for (l in links) {
            if (l.built && !l.upgrading) continue
            val o = outpost(l.a) ?: continue
            val o2 = outpost(l.b)
            for (m in l.needs.keys.toList()) {
                var need = l.needs.getValue(m)
                need -= take(o, m, need)
                if (o2 != null && need > 1e-9) need -= take(o2, m, need)
                if (need <= 1e-9) l.needs.remove(m) else l.needs[m] = need
            }
            if (l.needs.isNotEmpty()) continue
            l.progress += dt
            val total = if (l.upgrading) l.kind.buildSeconds(l.km) * 0.5 else l.kind.buildSeconds(l.km)
            if (l.progress >= total) {
                if (l.upgrading) { l.level++; l.upgrading = false } else l.built = true
                l.progress = 0.0
                news += News(if (l.level > 1) "${l.kind.label} upgraded to level ${l.level}" else
                    "${l.kind.label} between ${outpost(l.a)?.name} and ${outpost(l.b)?.name} is open", News.Kind.GOOD, outpost(l.b)?.at)
            }
        }
    }

    private fun finish(b: Building, o: Outpost) {
        b.progress = 0.0
        if (b.spec == Specs.MASS_DRIVER) {
            b.stage++
            if (b.stage < Specs.MASS_DRIVER_STAGES.size) {
                news += News("Mass Driver: ${Specs.MASS_DRIVER_STAGES[b.stage - 1].name} done", News.Kind.GOOD, b.at, b.id)
                b.needs.putAll(Specs.MASS_DRIVER_STAGES[b.stage].needs)
                return
            }
            b.state = BuildState.RUNNING
            complete = true
            news += News("The Mass Driver is finished! The Relay Network launches, and Mercury is next.", News.Kind.GOOD, b.at, b.id)
            return
        }
        if (b.state == BuildState.UPGRADING) {
            b.level++
            b.state = BuildState.RUNNING
            news += News("${b.spec.name} is now level ${b.level}", News.Kind.GOOD, b.at, b.id)
            return
        }
        b.state = BuildState.RUNNING
        if (b.spec == Specs.HUB) {
            hangarOf[survey.addHangar(b.at).id] = o.id
            o.charge = 0.0
            news += News("${o.name} is up and running", News.Kind.GOOD, b.at, b.id, o.id)
            return
        }
        if (b.spec == Specs.HANGAR) hangarOf[survey.addHangar(b.at).id] = o.id
        news += News("${b.spec.name} finished", News.Kind.GOOD, b.at, b.id, o.id)
    }

    /** How much each outpost's working buildings get of the power they want (priority ones first). */
    private fun power(dt: Double): Map<Int, Pair<Double, Double>> {
        val out = HashMap<Int, Pair<Double, Double>>()
        val gen = HashMap<Int, Double>()
        val want = HashMap<Int, Pair<Double, Double>>()
        for (o in outposts) {
            var g = 0.0
            var wp = 0.0
            var wn = 0.0
            for (b in buildingsAt(o)) {
                if (!b.done) continue
                val lf = levelFactor(b.level)
                if (b.spec.solar) {
                    val h = b.horizon ?: sky.horizon(b.at).also { b.horizon = it }
                    b.lit = sky.light(b.at, h, time)
                    if (!b.paused) g += b.spec.power * lf * b.lit
                } else if (b.spec.power > 0 && !b.spec.backup) {
                    // a fusion reactor needs its helium-3
                    val fuel = b.spec.recipes.firstOrNull()
                    val ok = fuel == null || fuel.inputs.all { (m, n) -> o.has(m) >= n * lf * dt }
                    if (ok && !b.paused) {
                        g += b.spec.power * lf
                        fuel?.inputs?.forEach { (m, n) -> take(o, m, n * lf * dt) }
                    }
                } else if (b.spec.power < 0 && !b.paused && canWork(b, o)) {
                    if (b.priority) wp += -b.spec.power * lf else wn += -b.spec.power * lf
                }
            }
            gen[o.id] = g
            want[o.id] = wp to wn
            o.batteryCap = buildingsAt(o).filter { it.done }.sumOf { it.spec.battery * levelFactor(it.level) }
            o.imported = 0.0
        }
        // power lines carry spare to where it's short
        for (l in links) {
            if (l.kind != LinkKind.POWER || !l.built) continue
            val a = outpost(l.a) ?: continue
            val b = outpost(l.b) ?: continue
            fun spare(o: Outpost) = gen.getValue(o.id) - want.getValue(o.id).let { it.first + it.second }
            val sa = spare(a)
            val sb = spare(b)
            val (from, to) = if (sa > 0 && sb < 0) a to b else if (sb > 0 && sa < 0) b to a else continue
            val sent = minOf(spare(from), -spare(to) / l.kind.delivered(l.km), l.kind.capacity(l.level))
            gen[from.id] = gen.getValue(from.id) - sent
            gen[to.id] = gen.getValue(to.id) + sent * l.kind.delivered(l.km)
            to.imported += sent * l.kind.delivered(l.km)
            l.load = sent / l.kind.capacity(l.level)
        }
        for (o in outposts) {
            var g = gen.getValue(o.id)
            val (wp, wn) = want.getValue(o.id)
            val w = wp + wn
            var shortfall = w - g
            if (shortfall > 0) {
                // the batteries first, then any fuel cells
                val fromBattery = min(o.charge, shortfall * dt) / dt
                o.charge -= fromBattery * dt
                g += fromBattery
                shortfall -= fromBattery
                if (shortfall > 1e-9) for (b in buildingsAt(o)) {
                    if (!b.done || !b.spec.backup || b.paused || shortfall <= 1e-9) continue
                    val can = b.spec.power * levelFactor(b.level)
                    val run = min(can, shortfall)
                    val fuel = FUEL_CELL_FUEL * run / b.spec.power * dt
                    if (o.has(Mat.FUEL) < fuel) continue
                    take(o, Mat.FUEL, fuel)
                    g += run
                    shortfall -= run
                }
            } else {
                o.charge = min(o.batteryCap, o.charge + (g - w) * dt)
            }
            val sp = if (wp > 0) min(1.0, g / wp) else 1.0
            val sn = if (wn > 0) ((g - wp) / wn).coerceIn(0.0, 1.0) else 1.0
            o.made = gen.getValue(o.id)
            o.used = w
            o.short = sn < 0.999 || sp < 0.999
            out[o.id] = sp to sn
        }
        return out
    }

    /** Can a building do anything right now: has it what it needs to work, and room for what it makes? */
    private fun canWork(b: Building, o: Outpost): Boolean = recipeFor(b, o) != null || b.spec.recipes.isEmpty() && b.spec.power < 0

    private fun recipeFor(b: Building, o: Outpost): Recipe? {
        if (b.spec.deposit != null && (reserves[b.deposit] ?: 1.0) <= 0) return null
        return b.spec.recipes.firstOrNull { r ->
            r.inputs.all { (m, _) -> o.has(m) > 1e-6 } && (r.outputs.isEmpty() || r.outputs.keys.any { m -> o.has(m) < o.capacity - 1e-6 })
        }
    }

    private fun produce(dt: Double, sat: Map<Int, Pair<Double, Double>>) {
        val oc = if (overclocked()) 1.5 else 1.0
        for (o in outposts) {
            val (sp, sn) = sat[o.id] ?: (1.0 to 1.0)
            for (b in buildingsAt(o)) {
                b.working = 0.0
                if (b.state != BuildState.RUNNING) continue
                if (b.paused) { b.status = "Paused"; continue }
                if (b.spec.solar) {
                    b.status = if (b.lit > 0.5) "In sunlight" else if (b.lit > 0) "Sun on the horizon" else "In shadow"
                    b.working = b.lit
                    continue
                }
                if (b.spec.recipes.isEmpty() || b.spec.power > 0) {
                    b.status = when {
                        b.spec.backup -> "Ready for when power runs short"
                        b.spec.power > 0 && b.spec.recipes.isNotEmpty() && b.spec.recipes[0].inputs.any { (m, _) -> o.has(m) <= 1e-6 } ->
                            "Needs " + b.spec.recipes[0].inputs.keys.joinToString { it.label.lowercase() }
                        b.spec == Specs.HUB -> "Running"
                        else -> "Running"
                    }
                    b.working = 1.0
                    continue
                }
                val r = recipeFor(b, o)
                if (r == null) {
                    b.status = when {
                        b.spec.deposit != null && (reserves[b.deposit] ?: 1.0) <= 0 -> "Deposit worked out"
                        b.spec.recipes.all { rr -> rr.inputs.any { (m, _) -> o.has(m) <= 1e-6 } } ->
                            "Needs " + b.spec.recipes.last().inputs.keys.joinToString(" or ") { it.label.lowercase() }
                        else -> "Store full"
                    }
                    continue
                }
                val power = if (b.priority) sp else sn
                if (power <= 1e-6) { b.status = "No power"; continue }
                var f = levelFactor(b.level) * power * oc * dt * (if (b.spec.deposit != null) b.stars.toDouble() else 1.0)
                // inputs limit it
                for ((m, n) in r.inputs) f = min(f, o.has(m) / n)
                for ((m, n) in r.inputs) take(o, m, n * f)
                var made = 0.0
                for ((m, n) in r.outputs) made += add(o, m, n * f)
                if (b.spec.deposit != null) {
                    val dep = survey.geology.deposits.firstOrNull { it.id == b.deposit }
                    if (dep != null) {
                        val full = reserves.getOrPut(dep.id) { reserveOf(dep, b.spec) }
                        reserves[dep.id] = full - made
                        if (full - made <= 0) news += News("A ${dep.resource.label.lowercase()} deposit is worked out", News.Kind.WARN, b.at, b.id)
                    }
                }
                b.working = power
                b.status = if (power < 0.999) "Short of power" else "Running"
            }
        }
    }

    /** How much a deposit holds: what one level 1 mine on it makes in its size's hours. */
    fun reserveOf(d: Deposit, spec: Spec): Double = d.size.hours * 3600 * (spec.recipes.firstOrNull()?.outputs?.values?.sum() ?: 0.1) * d.stars

    fun reserveLeft(d: Deposit): Double = reserves[d.id]?.let { it / reserveOf(d, Specs.ALL.first { s -> s.deposit == d.resource }) } ?: 1.0

    // ------------------------------------------------------------------------------------------------ supply

    /** What an outpost wants of a material: for construction, its buildings' next minute of inputs, or all it can hold. */
    fun wants(o: Outpost, m: Mat): Double {
        var w = 0.0
        for (b in buildingsAt(o)) {
            w += b.needs[m] ?: 0.0
            if (b.done && !b.paused) for (r in b.spec.recipes.take(1)) r.inputs[m]?.let { w += it * levelFactor(b.level) * BUFFER_SECONDS }
            if (b.done && b.spec.backup) if (m == Mat.FUEL) w += FUEL_CELL_FUEL * BUFFER_SECONDS
        }
        // a link being built takes its materials from whichever end the rest of the network can reach
        for (l in links) if (!l.built || l.upgrading) if (buildEnd(l) == o.id) w += l.needs[m] ?: 0.0
        // a stock of fuel for the scan drones, and for a satellite where there's a Launch Complex
        if (m == Mat.FUEL) {
            if (survey.hangars.any { hangarOf[it.id] == o.id }) w += SCAN_FUEL * 4
            if (buildingsAt(o).any { it.spec == Specs.LAUNCH && it.done }) w += SAT_FUEL
        }
        if (m == Mat.METAL && buildingsAt(o).any { it.spec == Specs.LAUNCH && it.done }) w += SAT_METAL
        if (o.supply[m] == Supply.GATHER) w = max(w, o.capacity)
        val coming = shipments.filter { it.to == o.id && it.mat == m }.sumOf { it.amount }
        return max(0.0, w - o.has(m) - coming)
    }

    /** The end of a link its materials are delivered to: the end already joined to another outpost, if only one is. */
    fun buildEnd(l: Link): Int {
        fun joined(o: Int) = links.any { it !== l && it.built && it.kind != LinkKind.POWER && (it.a == o || it.b == o) }
        return if (!joined(l.a) && joined(l.b)) l.b else l.a
    }

    /** What an outpost can send of a material: what it holds beyond its own needs (nothing if it keeps or gathers it). */
    fun spare(o: Outpost, m: Mat): Double {
        if (o.supply[m] != Supply.SHARE) return 0.0
        var own = 0.0
        for (b in buildingsAt(o)) {
            own += b.needs[m] ?: 0.0
            if (b.done) for (r in b.spec.recipes.take(1)) r.inputs[m]?.let { own += it * levelFactor(b.level) * BUFFER_SECONDS * 2 }
        }
        return max(0.0, o.has(m) - own)
    }

    private fun supply(period: Double) {
        if (outposts.size < 2) return
        val room = HashMap<Int, Double>()
        for (l in links) {
            if (l.kind == LinkKind.POWER) continue
            room[l.id] = if (l.built) l.kind.capacity(l.level) * period else 0.0
        }
        val order = outposts.sortedByDescending { it.priority }
        for (o in order) for (m in Mat.entries) {
            var want = wants(o, m)
            if (want <= 1e-6) continue
            // nearest outposts with spare, by travel time over the links that still have room; where a hopper's
            // sender is out of fuel, the same over roads alone
            val paths = routes(o.id, room)
            val roads by lazy { routes(o.id, room, hoppers = false).toMap() }
            for ((src, fast) in paths) {
                if (want <= 1e-6) break
                val s = outpost(src) ?: continue
                val spare = spare(s, m)
                if (spare <= 1e-6) continue
                fun fuelFor(p: List<Int>) = p.sumOf { id -> link(id)!!.let { it.kind.fuelPerUnit(it.km) } }
                // hoppers burn fuel for every unit, filling up at whichever end has more
                val tank = if (o.has(Mat.FUEL) > s.has(Mat.FUEL) && m != Mat.FUEL) o else s
                val fuelHave0 = tank.has(Mat.FUEL) - (if (m == Mat.FUEL && tank == s) min(want, spare) else 0.0)
                val path = if (fuelFor(fast) > 0 && fuelHave0 < fuelFor(fast) * min(want, spare) * 0.5) roads[src] ?: fast else fast
                var amount = minOf(want, spare, path.minOf { room.getValue(it) })
                if (amount <= 1e-6) continue
                val fuel = fuelFor(path)
                if (fuel > 0) {
                    val fuelHave = tank.has(Mat.FUEL) - (if (m == Mat.FUEL && tank == s) amount else 0.0)
                    amount = min(amount, max(0.0, fuelHave) / fuel)
                    if (amount <= 1e-6) continue
                    take(tank, Mat.FUEL, amount * fuel)
                }
                take(s, m, amount)
                for (id in path) room[id] = room.getValue(id) - amount
                val secs = path.sumOf { id -> link(id)!!.let { it.km / it.kind.speed } }
                shipments += Shipment(src, o.id, m, amount, path, secs)
                want -= amount
            }
        }
        for (l in links) if (l.kind != LinkKind.POWER) {
            val cap = if (l.built) l.kind.capacity(l.level) * period else 0.0
            l.load = if (cap > 0) 1 - room.getValue(l.id) / cap else 0.0
        }
    }

    /** Every outpost reachable from [to] over built carrying links with room left, quickest first: (outpost, links from it to [to]). */
    private fun routes(to: Int, room: Map<Int, Double>, hoppers: Boolean = true): List<Pair<Int, List<Int>>> {
        val best = HashMap<Int, Double>()
        val via = HashMap<Int, List<Int>>()
        best[to] = 0.0
        via[to] = emptyList()
        val queue = java.util.PriorityQueue<Pair<Int, Double>>(compareBy { it.second })
        queue += to to 0.0
        while (queue.isNotEmpty()) {
            val (at, t) = queue.poll()
            if (t > (best[at] ?: Double.MAX_VALUE)) continue
            for (l in links) {
                if (l.kind == LinkKind.POWER || !l.built || (room[l.id] ?: 0.0) <= 1e-6 || (!hoppers && l.kind == LinkKind.HOPPER)) continue
                if (l.a != at && l.b != at) continue
                val nb = l.other(at)
                val nt = t + l.km / l.kind.speed
                if (nt < (best[nb] ?: Double.MAX_VALUE)) {
                    best[nb] = nt
                    via[nb] = listOf(l.id) + via.getValue(at)
                    queue += nb to nt
                }
            }
        }
        return best.keys.filter { it != to }.sortedBy { best.getValue(it) }.map { it to via.getValue(it) }
    }

    private fun move(dt: Double) {
        val it = shipments.iterator()
        while (it.hasNext()) {
            val s = it.next()
            s.elapsed += dt
            if (s.elapsed < s.seconds) continue
            outpost(s.to)?.let { add(it, s.mat, s.amount) }
            it.remove()
        }
    }

    // ------------------------------------------------------------------------------------------------ survey

    private fun surveyStep(dt: Double) {
        survey.upgrades = surveyUpgrades()
        val evs = survey.advance(dt)
        surveyEvents += evs
        for (e in evs) when (e) {
            is SurveyEvent.StripMapped -> news += News("Strip mapped · ${e.signals} signal${if (e.signals == 1) "" else "s"}", News.Kind.SURVEY,
                survey.satellites.firstOrNull { it.id == e.satellite }?.let { survey.track(it, 0.98) })
            is SurveyEvent.ScanDone -> {
                val n = e.deposits.size
                val text = when {
                    n > 0 && e.unusual != null -> "Scan done · $n deposit${if (n == 1) "" else "s"} and something unusual"
                    n > 0 -> "Scan done · $n deposit${if (n == 1) "" else "s"}"
                    e.unusual != null -> "Scan done · something unusual"
                    else -> "Scan done · nothing there"
                }
                news += News(text, News.Kind.SURVEY, e.signal.at)
            }
            is SurveyEvent.DrillDone -> {
                e.platinum?.let { news += News("Platinum deposit found", News.Kind.SURVEY, it.centre) }
                e.discovery?.let { news += News("${SurveyLab.shortName(e.discovery.kind)} identified", News.Kind.SURVEY, it.centre) }
                e.deposit?.let { news += News("Sweet spot found · ★ +1", News.Kind.SURVEY, it.sweetSpot) }
            }
            is SurveyEvent.SignalFound -> {}
        }
    }

    // ------------------------------------------------------------------------------------------------ for the screen

    /** Seconds until the light changes at an outpost (dusk or dawn), and whether it's lit now; null where it doesn't change. */
    fun dayClock(o: Outpost): Pair<Boolean, Double?> {
        val h = hubHorizon.getOrPut(o.id) { sky.horizon(o.at) }
        val now = sky.light(o.at, h, time) > 0.5
        return now to Sky.untilChange(sky, o.at, h, time)
    }
    private val hubHorizon = HashMap<Int, DoubleArray>()

    /** What an outpost makes: the materials its working buildings produce (for its role icons). */
    fun roles(o: Outpost): List<Mat> = buildingsAt(o).filter { it.done && it.spec != Specs.HUB }.flatMap { it.spec.makes }.distinct()

    companion object {
        /** A site: how far from its hub an outpost's buildings may go (m): a small, levelled area, like the old game's base. */
        const val SITE_M = 350.0
        const val SITE_BIG_M = 550.0
        const val SUPPLY_PERIOD = 2.0
        const val BUFFER_SECONDS = 60.0
        const val KIT_METAL = 150.0
        const val KIT_FUEL = 20.0
        const val KIT_FUEL_PER_KM = 0.02
        const val SAT_METAL = 50.0
        const val SAT_FUEL = 30.0
        const val SCAN_FUEL = 8.0
        const val DRILL_METAL = 10.0
        const val FUEL_CELL_FUEL = 0.04
        const val OVERCLOCK_PER = 30.0
        const val OVERCLOCK_MAX = 600.0
        const val CRATE_EVERY = 10
        val START = mapOf(Mat.REGOLITH to 150.0, Mat.METAL to 120.0, Mat.FUEL to 40.0, Mat.COMPONENTS to 10.0)
        /** Research of each kind at the start: enough for the first solar array, bore and ice miner. */
        const val START_RESEARCH = 40.0
        /** The Bits a new outpost costs (its hub's systems). */
        const val FOUND_STUDY = 60.0
        val CRATE = mapOf(Mat.METAL to 40.0, Mat.REGOLITH to 60.0, Mat.FUEL to 10.0, Mat.COMPONENTS to 5.0)
    }
}

/** Names for new outposts, from the nearest named place on the Moon. */
object Places {
    private val NAMES = listOf(
        Triple("Shackleton", -89.67, 129.78), Triple("Cabeus", -85.3, -42.1), Triple("Faustini", -87.3, 77.0), Triple("de Gerlache", -88.5, -87.1),
        Triple("Haworth", -87.45, -5.0), Triple("Nobile", -85.2, 53.5), Triple("Malapert", -84.9, 12.9), Triple("Amundsen", -84.4, 82.8),
        Triple("Peary", 88.6, 33.0), Triple("Hermite", 86.0, -89.9), Triple("Rozhdestvenskiy", 85.2, -155.4),
        Triple("Tranquillitatis", 8.5, 31.4), Triple("Serenitatis", 28.0, 17.5), Triple("Imbrium", 33.0, -16.0), Triple("Crisium", 17.0, 59.1),
        Triple("Fecunditatis", -7.8, 51.3), Triple("Nubium", -21.3, -16.6), Triple("Procellarum", 18.0, -57.0), Triple("Frigoris", 56.0, 1.4),
        Triple("Humorum", -24.4, -38.6), Triple("Nectaris", -15.2, 35.5), Triple("Cognitum", -10.0, -21.0), Triple("Copernicus", 9.6, -20.1),
        Triple("Kepler", 8.1, -38.0), Triple("Aristarchus", 23.7, -47.4), Triple("Tycho", -43.3, -11.4), Triple("Plato", 51.6, -9.4),
        Triple("Marius Hills", 14.1, -56.8), Triple("Apollo", -36.1, -151.8), Triple("Tsiolkovskiy", -20.4, 129.1), Triple("Moscoviense", 27.3, 147.9),
        Triple("Ingenii", -33.7, 163.5), Triple("Korolev", -4.0, -157.4), Triple("Hertzsprung", 2.6, -128.7), Triple("Mendeleev", 5.7, 140.9),
        Triple("Schrödinger", -75.0, 132.4), Triple("Grimaldi", -5.2, -68.3), Triple("Langrenus", -8.9, 61.0), Triple("Petavius", -25.3, 60.4),
    )

    fun nameFor(at: V3, taken: List<String>): String {
        for ((name, la, lo) in NAMES.sortedBy { (_, la, lo) -> Geology.km(at, Geology.dir(la, lo)) }) {
            for (kind in listOf("Station", "Outpost", "Camp", "Base")) {
                val n = "$name $kind"
                if (n !in taken) return n
            }
        }
        return "Outpost ${taken.size + 1}"
    }
}
