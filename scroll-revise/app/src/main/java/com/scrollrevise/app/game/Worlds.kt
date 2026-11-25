package com.scrollrevise.app.game

import kotlin.math.PI
import kotlin.math.sin

/**
 * A world's day: the sun's height above the horizon rises and falls over [cycleSeconds] (sped up).
 * Below the horizon it's night and solar power stops.
 */
data class Light(val cycleSeconds: Double, val base: Double, val swing: Double) {
    fun elevation(t: Double): Double = base + swing * sin(2 * PI * t / cycleSeconds)
    fun azimuth(t: Double): Double = 360.0 * t / cycleSeconds
    fun solarFactor(t: Double): Double = (elevation(t) / 6.0).coerceIn(0.0, 1.0)
    fun isNight(t: Double) = elevation(t) < 0

    /** Seconds from [t] until night falls (by day) or the Sun rises (at night). */
    fun untilChange(t: Double): Double {
        val night = isNight(t)
        val step = cycleSeconds / 720
        var dt = step
        while (dt < cycleSeconds && isNight(t + dt) == night) dt += step
        return dt
    }
}

/** How a world looks in 3D: its ground model, sky, and what hangs in its sky. */
data class WorldLook(
    val terrain: String,
    val sky: String,
    /** A big body in the sky (Earth from the Moon, Jupiter from Callisto), its size and how high it sits. */
    val skyBody: String?,
    val skyBodyScale: Double,
    val sunScale: Double,
    /** The ambient light's tint (sky above, ground below), for the shading. */
    val ambientUp: FloatArray,
    val ambientDown: FloatArray,
    val sunColour: FloatArray,
    /** How bright the sky still is at night (1 = as by day): starry skies barely change; Mars's dusty sky goes dark. */
    val nightSky: Float = 0.75f,
    /** How strong the ambient light is by day (lux): a black, airless sky gives less than a hazy one. */
    val ambientDay: Double = 34_000.0,
    /** The camera's sensitivity (ISO) by day, and how much more it opens up at night (as eyes adjust to the dark). */
    val iso: Double = 100.0,
    val nightAdapt: Double = 1.0,
    /** Light from the big body in the sky ([skyBody]) that fills in the night, as its colour times its strength: the
     *  Earthshine on the Moon. It fades in as the Sun goes down. */
    val skyShine: FloatArray? = null,
)

/**
 * Mercury's limit: everything the base uses turns into heat, and the Sun bakes every building by day.
 * Radiators shed heat; once the base's heat store is full, everything slows down to what it can shed.
 */
data class HeatRules(
    /** Heat per second the Sun pours into each square metre of buildings at full sun. */
    val sunPerTile: Double,
    /** Heat the base sheds on its own, per second. */
    val baseShed: Double,
    /** Radiators shed this many times as much in the dark. */
    val darkBoost: Double,
    /** Heat the base soaks up before it overheats (Molten Salt Stores add more). */
    val buffer: Double,
    /** The slowest an overheated base runs. */
    val minSpeed: Double,
)

/**
 * Ceres's limit: [resources] left out in the open boil off into space, halving every [halfLifeSeconds],
 * unless they're kept in Cryo Vaults.
 */
data class Sublimation(val resources: Set<Res>, val halfLifeSeconds: Double)

/**
 * Ceres's second limit: it sits in the asteroid belt, so every [everySeconds] a meteor shower lasting
 * [showerSeconds] throws about [rocksPerShower] rocks at the base. A rock that gets through knocks a
 * building out for [repairSeconds] (it's never destroyed); one that's shot down scatters [debrisMetal] metal.
 */
data class Impacts(
    val everySeconds: Double,
    val showerSeconds: Double,
    val rocksPerShower: Double,
    val repairSeconds: Double,
    val debrisMetal: Double,
) {
    fun inShower(age: Double) = (age % everySeconds) >= everySeconds - showerSeconds

    /** Seconds until the next shower starts (0 during one). */
    fun untilShower(age: Double) = if (inShower(age)) 0.0 else everySeconds - showerSeconds - (age % everySeconds)

    /** Seconds left of the shower going on now. */
    fun showerLeft(age: Double) = if (inShower(age)) everySeconds - (age % everySeconds) else 0.0
}

/**
 * Venus's limit: the city floats. Every building but the Lift Cells is weight; the colony ship's own
 * envelope holds up [baseLift]. Short of lift, the city sinks into hotter, more acidic air ([sink] goes
 * from 0 to 1 at [sinkPerSecond] times the share it's short by), and everything slows down (to
 * [slowest] at the bottom) and wears faster (up to [worstWear] times). With spare lift it rises again.
 */
data class LiftRules(
    val baseLift: Double,
    val sinkPerSecond: Double,
    val risePerSecond: Double,
    val slowest: Double,
    val worstWear: Double,
)

/** Something that makes a world hard, and how to deal with it. */
data class Limit(val name: String, val help: String)

/**
 * One world you can build on. Mercury, Venus, Mars and Ceres each have one subject ([subjects] has one
 * entry): every building there is paid for in it, and most of the research too; the rest of the
 * research comes from the other worlds in the network, in the other subjects.
 */
data class WorldDef(
    val id: String,
    val name: String,
    val tagline: String,
    val description: String,
    val subjects: Set<Research>,
    /** How strong sunlight is compared with the Moon's (solar panels and concentrators). */
    val sunlight: Double,
    val light: Light,
    /**
     * Dust storms come round about every [stormEvery] seconds (not like clockwork: see [Storms]) and last about
     * [stormLength]; solar drops to [stormSolar].
     */
    val stormEvery: Double = 0.0,
    val stormLength: Double = 0.0,
    val stormSolar: Double = 1.0,
    val buildings: List<String>,
    val techs: List<Tech>,
    /** The great project that completes the world. */
    val capstone: String,
    val startResources: Map<Res, Double>,
    /**
     * What a rocket must bring to found a base here, and the great project that must be finished
     * first: the worlds open one at a time (Moon, Mercury, Venus, Mars; more to come).
     */
    val foundCost: Map<Res, Double> = emptyMap(),
    val foundNeeds: List<String> = emptyList(),
    val look: WorldLook,
    /** What makes this world hard (each subject world has its own), and how to deal with it. */
    val limits: List<Limit> = emptyList(),
    /**
     * How fast buildings wear down here (fraction of their condition per hour). Nothing mends them by itself and nothing
     * is paid for them automatically: you repair them for metal (or build a Drone Bay, whose maintenance drones do it). One that wears down to
     * nothing collapses. The Moon is gentle; Jupiter isn't.
     */
    val wear: Double = 0.01,
    val heat: HeatRules? = null,
    val sublimation: Sublimation? = null,
    val impacts: Impacts? = null,
    val lift: LiftRules? = null,
    /** Not in this version yet: shown as "Coming soon" and can't be founded. */
    val comingSoon: Boolean = false,
    /**
     * Research prices for buildings here (and, set in [Worlds], its tree) are this many times the Moon's:
     * how long the world takes, tuned so each world is a full chapter (see docs/balance.md).
     */
    val costFactor: Double = 1.0,
) {
    /** The research a building costs here: a one-subject world always uses its own. */
    fun researchFor(type: BuildingType): Research? =
        if (subjects.size == 1) subjects.first() else type.cost.research

    fun costHere(c: Cost): Cost {
        val r = if (subjects.size == 1 && c.research != null) subjects.first() else c.research
        return c.copy(research = r, amount = if (r == null) c.amount else Math.round(c.amount * costFactor).toDouble())
    }

    /** Storms run on the world's own clock ([age], seconds it has been running), not the time of day. */
    fun inStorm(age: Double): Boolean = Storms.blowing(this, age)

    /** Seconds until the next dust storm reaches the base (0 while one's blowing; infinite on a world without them). */
    fun nextStormIn(age: Double): Double = Storms.nextIn(this, age)

    fun solarNow(dayTime: Double, age: Double): Double =
        sunlight * light.solarFactor(dayTime) * (if (inStorm(age)) stormSolar else 1.0)
}

/**
 * When each world's dust storms blow. They come round about every [WorldDef.stormEvery] seconds and last about
 * [WorldDef.stormLength], but the gaps and lengths vary (the same for everyone, worked out from the world and
 * the storm's number), so you can't set your watch by them: the Weather Relay can warn you.
 */
object Storms {
    /** Every world's storms so far worked out: their starts and ends (world age), in order. Read without locking. */
    private class Table(val starts: DoubleArray, val ends: DoubleArray)
    private val tables = java.util.concurrent.ConcurrentHashMap<String, Table>()

    /** Storm [n] on [def]: when it starts and ends (world age). */
    private fun storm(def: WorldDef, prevEnd: Double, n: Int): DoubleArray {
        val r = java.util.Random(def.id.hashCode() * 1_000_003L + n * 7919L)
        val gap = def.stormEvery * (if (n == 0) 0.76 else 0.55 + 0.9 * r.nextDouble()) - (if (n == 0) 0.0 else def.stormLength)
        val start = prevEnd + kotlin.math.max(def.stormEvery * 0.3, gap)
        return doubleArrayOf(start, start + def.stormLength * (0.75 + 0.5 * r.nextDouble()))
    }

    /** The storms on [def] up to well past [age] (worked out once, in a big batch, then only read). */
    private fun table(def: WorldDef, age: Double): Table {
        tables[def.id]?.let { if (it.starts.last() > age) return it }
        return grow(def, age)
    }

    @Synchronized
    private fun grow(def: WorldDef, age: Double): Table {
        tables[def.id]?.let { if (it.starts.last() > age) return it }
        val starts = ArrayList<Double>()
        val ends = ArrayList<Double>()
        tables[def.id]?.let { t -> starts += t.starts.toList(); ends += t.ends.toList() }
        val until = age + 500 * def.stormEvery
        while (starts.isEmpty() || starts.last() <= until) {
            val s = storm(def, ends.lastOrNull() ?: 0.0, starts.size)
            starts += s[0]
            ends += s[1]
        }
        return Table(starts.toDoubleArray(), ends.toDoubleArray()).also { tables[def.id] = it }
    }

    /** The index of the last storm to start at or before [age] (-1 if none has yet). */
    private fun last(t: Table, age: Double): Int {
        var lo = 0
        var hi = t.starts.size - 1
        if (t.starts[0] > age) return -1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (t.starts[mid] <= age) lo = mid else hi = mid - 1
        }
        return lo
    }

    /** The storm blowing at [age] (start, end), or null. */
    fun at(def: WorldDef, age: Double): DoubleArray? {
        if (def.stormEvery <= 0) return null
        val t = table(def, age)
        val i = last(t, age)
        return if (i >= 0 && age < t.ends[i]) doubleArrayOf(t.starts[i], t.ends[i]) else null
    }

    /** Is a storm blowing at [age]? */
    fun blowing(def: WorldDef, age: Double): Boolean {
        if (def.stormEvery <= 0) return false
        val t = table(def, age)
        val i = last(t, age)
        return i >= 0 && age < t.ends[i]
    }

    /** Seconds until the next storm starts (0 while one is blowing). */
    fun nextIn(def: WorldDef, age: Double): Double {
        if (def.stormEvery <= 0) return Double.POSITIVE_INFINITY
        val t = table(def, age)
        val i = last(t, age)
        if (i >= 0 && age < t.ends[i]) return 0.0
        return t.starts[i + 1] - age
    }

    /** How long the storm blowing at [age] has left (0 if none). */
    fun leftIn(def: WorldDef, age: Double): Double = at(def, age)?.let { it[1] - age } ?: 0.0

    /** How long the next storm after [age] will last. */
    fun nextLength(def: WorldDef, age: Double): Double {
        if (def.stormEvery <= 0) return 0.0
        val t = table(def, age)
        val i = last(t, age) + 1
        return t.ends[i] - t.starts[i]
    }
}

object Worlds {
    private fun c(r: Research?, n: Int, vararg res: Pair<Res, Int>) =
        Cost(r, Pace.scale(n.toDouble()), res.associate { it.first to it.second.toDouble() })

    /** A world's tree, priced at its [WorldDef.costFactor]. */
    private fun List<Tech>.priced(f: Double) = map { t -> t.copy(cost = t.cost.copy(amount = Math.round(t.cost.amount * f).toDouble())) }

    private val MERCURY_COST = Pace.WORLD_COST.getValue("mercury")
    private val VENUS_COST = Pace.WORLD_COST.getValue("venus")
    private val MARS_COST = Pace.WORLD_COST.getValue("mars")

    val MOON = WorldDef(
        id = "moon", name = "The Moon", tagline = "Where it all starts: every subject",
        description = "The rim of Shackleton crater by the south pole: near-constant sunlight on the rim, and ice in the " +
            "dark crater below.",
        subjects = Research.entries.toSet(),
        sunlight = 1.0, light = Light(480.0, 9.0, 13.0),
        buildings = listOf("drill", "solar", "smelter", "battery", "fission", "fusion", "ice_miner", "water_plant",
            "storage", "drone_bay", "fuel_cell", "lab", "concentrator", "fuel_refinery", "launch_pad", "transmitter",
            "receiver", "assembler", "ti_refinery", "brine_well", "deep_bore", "landing_pad", "mass_driver"),
        techs = MoonData.techs, capstone = "mass_driver",
        startResources = mapOf(Res.REGOLITH to 80.0, Res.METAL to 30.0),
        // The gentlest world: a building here goes about 200 hours (in game time) before it collapses.
        wear = 0.005,
        // Grey regolith under a black sky: the fill light is grey light bouncing off the ground (not a blue sky's), the
        // sunlight does most of the lighting, and at night the Earth lights the base a soft blue.
        look = WorldLook("terrain", "sky", "earth", 4.0, 2.4,
            floatArrayOf(0.29f, 0.31f, 0.36f), floatArrayOf(0.36f, 0.35f, 0.335f), floatArrayOf(1.0f, 0.9f, 0.76f),
            ambientDay = 28_000.0, iso = 125.0, nightAdapt = 1.9, skyShine = floatArrayOf(0.6f, 0.75f, 1.1f)),
    )

    // ---- Mercury: Physics. Endless power, but heat is the limit. ----
    private val S = Research.SPARKS
    val MERCURY = WorldDef(
        id = "mercury", name = "Mercury", tagline = "Physics: all the power you want, but nowhere to put the heat. Opens when the Moon's Mass Driver is done",
        description = "The Sun looks three times bigger and solar panels make four and a half times as much. The trouble is " +
            "heat: the Sun bakes the base by day, and every bit of power it uses ends up as heat too. Rich in metal; ice " +
            "only in the polar craters.",
        limits = listOf(Limit("Heat", "Everything the base uses turns into heat, and the Sun bakes every building by day. " +
            "Radiator Fins shed it (twice as fast at night). When the base can't shed it fast enough, every building slows " +
            "down and wears out faster: the hotter it is, the faster, up to four times as fast. Power you beam to another world makes no heat here.")),
        heat = HeatRules(sunPerTile = 0.5, baseShed = 5.0, darkBoost = 2.0, buffer = 500.0, minSpeed = 0.25),
        subjects = setOf(S),
        sunlight = 4.5, light = Light(960.0, 0.0, 30.0),
        buildings = listOf("drill", "solar", "smelter", "battery", "thermal_storage", "radiator", "fission",
            "water_plant", "storage", "drone_bay", "fuel_refinery", "launch_pad", "transmitter", "lab",
            "silicon_works", "ice_miner", "assembler", "ti_refinery", "brine_well", "deep_bore", "landing_pad", "helios"),
        techs = listOf(
            Tech("me_solar", "Furnace Light", "Build Solar Arrays: they're four and a half times as strong here.", c(S, 10), unlocksBuilding = "solar"),
            Tech("me_drill", "Drilling", "Build Regolith Bores.", c(S, 10), unlocksBuilding = "drill"),
            Tech("me_radiator", "Radiators", "Build Radiator Fins, to shed the base's heat into space.", c(S, 15),
                unlocksBuilding = "radiator"),
            Tech("me_landing", "Landing Pads", "Build Landing Pads: cargo rockets from your other worlds come down on them.",
                c(S, 40), listOf("me_survey5"), unlocksBuilding = "landing_pad"),
            Tech("me_survey5", "Expansion I", "Push the base's circle out to a radius of 3.5.", c(S, 20), radius = 3.5),
            Tech("me_smelt", "Iron Smelting", "Build Smelters.", c(S, 30), listOf("me_drill"), unlocksBuilding = "smelter"),
            Tech("me_salt", "Molten Salt", "Build Molten Salt Stores: they soak up heat by day and keep the power on " +
                "through the long night.", c(S, 40), listOf("me_solar", "me_radiator"), unlocksBuilding = "thermal_storage"),
            Tech("me_pipes", "Heat Pipes", "Radiator Fins shed 50% more heat.", c(S, 70), listOf("me_radiator", "me_survey5"),
                buildingBonus = "radiator" to 0.5),
            Tech("me_shade", "Sunshades", "Reflective shades: the Sun heats the base 40% less.", c(S, 100), listOf("me_pipes"),
                sunShade = 0.4),
            Tech("me_battery", "Batteries", "Build Battery Banks.",
                c(S, 30), listOf("me_solar"), unlocksBuilding = "battery"),
            Tech("me_ice", "Polar Ice", "Build Ice Miners: the polar craters hide ice the Sun never reaches.", c(S, 40),
                listOf("me_survey5"), unlocksBuilding = "ice_miner"),
            Tech("me_water", "Ice Melting", "Build Water Plants.", c(S, 45), listOf("me_ice"), unlocksBuilding = "water_plant"),
            Tech("me_assembly", "Fabrication", "Build Assemblers: the components every level 2 upgrade needs.", c(S, 30),
                listOf("me_smelt"), unlocksBuilding = "assembler"),
            Tech("me_titanium", "Titanium Refining", "Build Titanium Refineries: Mercury's iron-rich regolith is full of it.", c(S, 70),
                listOf("me_smelt"), unlocksBuilding = "ti_refinery"),
            Tech("me_brine", "Brine Extraction", "Build Brine Extractors: lithium from the polar water.", c(S, 80),
                listOf("me_water"), unlocksBuilding = "brine_well"),
            Tech("me_depot", "Storage", "Build Storage Silos.", c(S, 30),
                listOf("me_survey5"), unlocksBuilding = "storage"),
            Tech("me_fission", "Fission", "Build Fission Reactors.", c(S, 75), listOf("me_salt"), unlocksBuilding = "fission"),
            Tech("me_beams", "Power Export", "Build Power Transmitters, to beam Mercury's spare power to other worlds.",
                c(S, 80), listOf("me_salt"), unlocksBuilding = "transmitter"),
            Tech("me_survey7", "Expansion II", "Push the base's circle out to a radius of 4.5.", c(S, 90), listOf("me_survey5"), radius = 4.5),
            Tech("me_refine", "Fuel Refining", "Build Fuel Refineries.", c(S, 70), listOf("me_water"), unlocksBuilding = "fuel_refinery"),
            Tech("me_pad", "Launch Pads", "Build Launch Pads.",
                c(S, 90), listOf("me_refine"), unlocksBuilding = "launch_pad"),
            Tech("me_drones", "Maintenance Drones", "Build Drone Bays: drones that repair the heat-worn base by themselves.", c(S, 150),
                listOf("me_survey7"), unlocksBuilding = "drone_bay"),
            Tech("me_deepbore", "Deep Boring", "Build Deep Core Bores: platinum from deep under the scorched crust.", c(S, 100),
                listOf("me_survey7"), unlocksBuilding = "deep_bore"),
            Tech("me_lab", "Hot Lab", "Build Research Labs.", c(S, 90),
                listOf("me_survey7"), unlocksBuilding = "lab"),
            Tech("me_cells", "Heat-Proof Cells", "Solar Arrays make 50% more.", c(S, 120), listOf("me_survey7"),
                buildingBonus = "solar" to 0.5),
            Tech("me_fins", "Black-Body Fins", "Radiator Fins shed another 50% more heat.", c(S, 150), listOf("me_pipes", "me_survey7"),
                buildingBonus = "radiator" to 0.5),
            Tech("me_furnace", "Solar Furnaces", "Smelters make 50% more metal.",
                c(S, 120), listOf("me_smelt"),
                buildingBonus = "smelter" to 0.5),
            Tech("me_silicon", "Silicon Works", "Build Silicon Works: pure silicon from Mercury's regolith, for the Relay " +
                "Network's satellites.", c(S, 140), listOf("me_furnace"), unlocksBuilding = "silicon_works"),
            Tech("me_survey9", "Expansion III", "Push the base's circle out to a radius of 5.5.", c(S, 180, Res.REGOLITH to 300), listOf("me_survey7"),
                radius = 5.5),
            // (Mercury needs room for radiators, salt stores and reactors on top of everything else, so it grows as far as
            // the Moon.)
            Tech("me_survey11", "Expansion IV", "Push the base's circle out to a radius of 6.5.",
                c(S, 240, Res.REGOLITH to 600, Res.METAL to 150), listOf("me_survey9"), radius = 6.5),
            Tech("me_helios", "Helios Array", "Build the Helios Array, Mercury's great project.", c(S, 210),
                listOf("me_survey9", "me_beams"), unlocksBuilding = "helios"),
            Tech("me_deep", "Deep Drilling", "Regolith Bores dig 50% more: the crust is loose and iron-rich further down.",
                c(S, 160), listOf("me_survey9"), buildingBonus = "drill" to 0.5),
            Tech("me_salts", "Hotter Salts", "Molten Salt Stores hold 50% more heat.", c(S, 170), listOf("me_salt", "me_survey9"),
                buildingBonus = "thermal_storage" to 0.5),
            Tech("me_visors", "Multi-Layer Insulation", "Foil blankets: the Sun heats the base another 25% less.", c(S, 200),
                listOf("me_shade", "me_survey9"), sunShade = 0.25),
        ).priced(MERCURY_COST),
        capstone = "helios",
        startResources = mapOf(Res.REGOLITH to 80.0, Res.METAL to 60.0),
        foundCost = mapOf(Res.FUEL to 250.0, Res.METAL to 300.0, Res.REGOLITH to 200.0),
        foundNeeds = listOf("mass_driver"),
        wear = 0.03, costFactor = MERCURY_COST,
        look = WorldLook("terrain_mercury", "sky_mercury", null, 0.0, 6.5,
            floatArrayOf(0.6f, 0.45f, 0.5f), floatArrayOf(0.32f, 0.26f, 0.22f), floatArrayOf(1.0f, 0.88f, 0.7f)),
    )

    // ---- Venus: Maths. A city floating in the clouds. ----
    private val P = Research.PROOFS
    val VENUS = WorldDef(
        id = "venus", name = "Venus", tagline = "Maths: a city floating in the acid clouds. Opens when Mercury's Helios Array is done",
        description = "Fifty kilometres up, the air is at Earth's pressure and a mild temperature, so the base floats on giant " +
            "Lift Cells above the clouds, where the Sun is twice as strong as on Earth. There's no ground to stand on: dredges " +
            "lowered on cables scrape rock and metal from the 460 °C surface, and the air itself is the richest resource.",
        limits = listOf(
            Limit("Lift", "Every building is weight, and the city floats on its Lift Cells. Short of lift, it sinks into " +
                "hotter, more acidic air: everything slows down and wears faster until you add lift (or upgrade the cells), " +
                "and then it rises again."),
            Limit("Acid", "The clouds are sulphuric acid, so buildings wear out faster here; Surface Dredges, down at 460 °C, " +
                "wear five times as fast. Acid-Proof Coatings halve it."),
        ),
        lift = LiftRules(baseLift = 14.0, sinkPerSecond = 0.004, risePerSecond = 0.008, slowest = 0.5, worstWear = 3.0),
        subjects = setOf(P),
        sunlight = 1.9, light = Light(800.0, 6.0, 34.0),
        buildings = listOf("lift_cell", "solar", "battery", "acid_condenser", "dredge", "smelter", "carbon_cracker",
            "storage", "fuel_refinery", "launch_pad", "transmitter", "receiver", "lab", "drone_bay", "assembler",
            "ti_refinery", "brine_well", "landing_pad", "sky_foundry"),
        techs = listOf(
            Tech("ve_lift", "Lift Cells", "Build Lift Cells to hold up the city.", c(P, 10), unlocksBuilding = "lift_cell"),
            Tech("ve_solar", "Above the Clouds", "Build Solar Arrays: nearly twice as strong as on the Moon.", c(P, 10),
                unlocksBuilding = "solar"),
            Tech("ve_dredge", "Surface Dredges", "Build Surface Dredges, to haul rock and metal up from the surface.", c(P, 15),
                listOf("ve_lift"), unlocksBuilding = "dredge"),
            Tech("ve_landing", "Landing Pads", "Build Landing Pads: cargo rockets from your other worlds come down on them.",
                c(P, 40), listOf("ve_survey5"), unlocksBuilding = "landing_pad"),
            Tech("ve_survey5", "Expansion I", "Grow the city's floating platform out to a radius of 3.5.", c(P, 20), radius = 3.5),
            Tech("ve_condense", "Acid Condensers", "Build Acid Condensers: water from the clouds.", c(P, 25), unlocksBuilding = "acid_condenser"),
            Tech("ve_battery", "Batteries", "Build Battery Banks, made for the long night: they hold twice as much here.",
                c(P, 30), listOf("ve_solar"),
                unlocksBuilding = "battery", buildingBonus = "battery" to 1.0),
            Tech("ve_smelt", "Smelting", "Build Smelters.", c(P, 35), listOf("ve_dredge"), unlocksBuilding = "smelter"),
            Tech("ve_depot", "Storage", "Build Storage Silos.", c(P, 35), listOf("ve_survey5"), unlocksBuilding = "storage"),
            Tech("ve_assembly", "Fabrication", "Build Assemblers: the components every level 2 upgrade needs.", c(P, 30),
                listOf("ve_smelt"), unlocksBuilding = "assembler"),
            Tech("ve_titanium", "Titanium Refining", "Build Titanium Refineries, for the rock the dredges haul up.", c(P, 70),
                listOf("ve_smelt"), unlocksBuilding = "ti_refinery"),
            Tech("ve_brine", "Brine Extraction", "Build Brine Extractors: lithium from the acid clouds' water.", c(P, 80),
                listOf("ve_condense"), unlocksBuilding = "brine_well"),
            Tech("ve_crack", "Carbon Cracking", "Build Carbon Crackers: carbon out of the carbon dioxide air.", c(P, 50),
                listOf("ve_condense"), unlocksBuilding = "carbon_cracker"),
            Tech("ve_coat", "Acid-Proof Coatings", "Carbon coatings: buildings here wear half as fast.", c(P, 70),
                listOf("ve_crack"), acidCut = 0.5),
            Tech("ve_envelope", "Graphene Envelopes", "Lift Cells hold up 50% more.", c(P, 80), listOf("ve_crack"),
                buildingBonus = "lift_cell" to 0.5),
            Tech("ve_refine", "Fuel Refining", "Build Fuel Refineries.", c(P, 70),
                listOf("ve_condense"), unlocksBuilding = "fuel_refinery"),
            Tech("ve_survey7", "Expansion II", "Grow the city's floating platform out to a radius of 4.5.", c(P, 90), listOf("ve_survey5"), radius = 4.5),
            Tech("ve_beams", "Power Export", "Build Power Transmitters, to beam Venus's strong sunlight to other worlds.", c(P, 80),
                listOf("ve_battery"), unlocksBuilding = "transmitter"),
            Tech("ve_receive", "Power Import", "Build Power Receivers.", c(P, 60), listOf("ve_battery"),
                unlocksBuilding = "receiver"),
            Tech("ve_pad", "Launch Pads", "Build Launch Pads: carbon for the rest of the network.",
                c(P, 90), listOf("ve_refine"),
                unlocksBuilding = "launch_pad"),
            Tech("ve_lab", "Cloud Lab", "Build Research Labs.", c(P, 90), listOf("ve_survey7"), unlocksBuilding = "lab"),
            Tech("ve_bucket", "Ceramic Buckets", "Surface Dredges haul 50% more.", c(P, 110), listOf("ve_smelt", "ve_survey7"),
                buildingBonus = "dredge" to 0.5),
            Tech("ve_plasma", "Plasma Cracking", "Carbon Crackers make 50% more carbon.", c(P, 120), listOf("ve_crack", "ve_survey7"),
                buildingBonus = "carbon_cracker" to 0.5),
            Tech("ve_drones", "Maintenance Drones", "Build Drone Bays: drones that patch up the acid-worn city by themselves.",
                c(P, 150), listOf("ve_coat", "ve_survey7"), unlocksBuilding = "drone_bay"),
            Tech("ve_survey9", "Expansion III", "Grow the city's floating platform out to a radius of 5.5.", c(P, 180, Res.METAL to 300), listOf("ve_survey7"),
                radius = 5.5),
            Tech("ve_foundry", "Sky Foundry", "Build the Sky Foundry, Venus's great project.", c(P, 210),
                listOf("ve_survey9", "ve_plasma"), unlocksBuilding = "sky_foundry"),
            Tech("ve_mist", "Mist Nets", "Acid Condensers pull 50% more water out of the clouds.", c(P, 150),
                listOf("ve_condense", "ve_survey9"), buildingBonus = "acid_condenser" to 0.5),
            Tech("ve_mirror", "Cloud-Top Mirrors", "Solar Arrays also catch the sunlight the clouds reflect: 30% more.", c(P, 180),
                listOf("ve_survey9"), buildingBonus = "solar" to 0.3),
            Tech("ve_aerogel", "Aerogel Frames", "Lighter frames: Lift Cells hold up another 30%.", c(P, 200),
                listOf("ve_envelope", "ve_survey9"), buildingBonus = "lift_cell" to 0.3),
        ).priced(VENUS_COST),
        capstone = "sky_foundry",
        startResources = mapOf(Res.REGOLITH to 80.0, Res.METAL to 80.0),
        foundCost = mapOf(Res.FUEL to 250.0, Res.METAL to 300.0, Res.REGOLITH to 200.0),
        foundNeeds = listOf("helios"),
        wear = 0.03, costFactor = VENUS_COST,
        look = WorldLook("terrain_venus", "sky_venus", null, 0.0, 3.2,
            floatArrayOf(0.8f, 0.66f, 0.45f), floatArrayOf(0.72f, 0.58f, 0.44f), floatArrayOf(1.0f, 0.9f, 0.7f), nightSky = 0.25f),
    )

    // ---- Mars: Computer Science. Robots and data, but very little power. ----
    private val B = Research.BITS
    val MARS = WorldDef(
        id = "mars", name = "Mars", tagline = "Computer Science: robots, data, and almost no power. Opens when Venus's Sky Foundry is done",
        description = "Weak sunlight, and dust storms that black out solar for minutes at a time. Power here means burning " +
            "fuel in fuel cells, or beaming it in from another world. Plenty of ice under the ground.",
        limits = listOf(Limit("Power", "Solar Arrays make less than half what they do on the Moon, and dust storms black " +
            "them out every so often (and the dust wears buildings out four times as fast). Burn water in Fuel Cell " +
            "Plants, write Efficient Code, or beam power in from Mercury while the transfer window is open.")),
        subjects = setOf(B),
        sunlight = 0.43, light = Light(600.0, 15.0, 35.0),
        stormEvery = 1500.0, stormLength = 360.0, stormSolar = 0.1,
        buildings = listOf("drill", "solar", "smelter", "battery", "ice_miner", "water_plant", "fuel_cell",
            "sabatier", "storage", "drone_bay", "receiver", "launch_pad", "lab", "assembler", "ti_refinery",
            "brine_well", "deep_bore", "landing_pad", "data_core"),
        techs = listOf(
            Tech("ma_drill", "Rovers' Drills", "Build Regolith Bores.", c(B, 15), unlocksBuilding = "drill"),
            Tech("ma_ice", "Ground Ice", "Build Ice Miners.", c(B, 15), unlocksBuilding = "ice_miner"),
            Tech("ma_film", "Thin-Film Solar", "Build Solar Arrays (weak here, and useless in a dust storm).", c(B, 20),
                unlocksBuilding = "solar"),
            Tech("ma_water", "Water Plants", "Build Water Plants.", c(B, 30), listOf("ma_ice"), unlocksBuilding = "water_plant"),
            Tech("ma_cells", "Fuel Cells", "Build Fuel Cell Plants: power from water, storm or not.", c(B, 40), listOf("ma_water"),
                unlocksBuilding = "fuel_cell"),
            Tech("ma_landing", "Landing Pads", "Build Landing Pads: cargo rockets from your other worlds come down on them.",
                c(B, 40), listOf("ma_survey5"), unlocksBuilding = "landing_pad"),
            Tech("ma_survey5", "Expansion I", "Push the base's circle out to a radius of 3.5.", c(B, 30), radius = 3.5),
            Tech("ma_receiver", "Rectennas", "Build Power Receivers, to catch power beamed from Mercury or Venus.", c(B, 60),
                listOf("ma_survey5"), unlocksBuilding = "receiver"),
            Tech("ma_battery", "Batteries", "Build Battery Banks.", c(B, 50), listOf("ma_film"),
                unlocksBuilding = "battery"),
            Tech("ma_sabatier", "Sabatier Process", "Build Sabatier Reactors: rocket fuel from ice and air.", c(B, 70),
                listOf("ma_water"), unlocksBuilding = "sabatier"),
            Tech("ma_smelt", "Hematite Smelting", "Build Smelters.", c(B, 60), listOf("ma_drill"), unlocksBuilding = "smelter"),
            Tech("ma_depot", "Storage", "Build Storage Silos.", c(B, 40), listOf("ma_survey5"),
                unlocksBuilding = "storage"),
            Tech("ma_drones", "Maintenance Drones", "Build Drone Bays: drones that clear dust and fix storm damage by themselves.",
                c(B, 90), listOf("ma_depot"), unlocksBuilding = "drone_bay"),
            Tech("ma_assembly", "Fabrication", "Build Assemblers: the components every level 2 upgrade needs.", c(B, 30),
                listOf("ma_smelt"), unlocksBuilding = "assembler"),
            Tech("ma_titanium", "Titanium Refining", "Build Titanium Refineries.", c(B, 70), listOf("ma_smelt"),
                unlocksBuilding = "ti_refinery"),
            Tech("ma_brine", "Brine Extraction", "Build Brine Extractors: the old Martian lake beds are rich in lithium.", c(B, 70),
                listOf("ma_water"), unlocksBuilding = "brine_well"),
            Tech("ma_pad", "Launch Pads", "Build Launch Pads.", c(B, 110), listOf("ma_sabatier"), unlocksBuilding = "launch_pad"),
            Tech("ma_survey7", "Expansion II", "Push the base's circle out to a radius of 4.5.", c(B, 120),
                listOf("ma_survey5"), radius = 4.5),
            Tech("ma_deepbore", "Deep Boring", "Build Deep Core Bores: platinum from far under the dust.", c(B, 110),
                listOf("ma_survey7"), unlocksBuilding = "deep_bore"),
            Tech("ma_lab", "Mars Lab", "Build Research Labs.", c(B, 120), listOf("ma_survey7"), unlocksBuilding = "lab"),
            Tech("ma_dust", "Dust Shields", "Solar Arrays keep 40% of their power in dust storms instead of 10%.", c(B, 140),
                listOf("ma_film", "ma_survey7")),
            Tech("ma_efficient", "Efficient Code", "Every building here uses 25% less power.", c(B, 200), listOf("ma_lab"),
                powerSaving = 0.25),
            Tech("ma_survey9", "Expansion III", "Push the base's circle out to a radius of 5.5.", c(B, 240, Res.REGOLITH to 300), listOf("ma_survey7"),
                radius = 5.5),
            Tech("ma_core", "Olympus Data Core", "Build the Data Core, Mars's great project (it needs a lot of power).", c(B, 280),
                listOf("ma_survey9", "ma_receiver"), unlocksBuilding = "data_core"),
            Tech("ma_paths", "Pathfinding", "A* route planning round the boulders: drones here fly and repair 40% faster.", c(B, 180),
                listOf("ma_drones", "ma_survey9"), droneSpeedBonus = 0.4),
            Tech("ma_fleet", "Fleet Control", "One more drone fits in every Drone Bay here.", c(B, 220), listOf("ma_paths"),
                extraDroneSlots = 1),
            Tech("ma_sched", "Task Scheduling", "A scheduler shares out the work: every building here works 10% faster.", c(B, 260),
                listOf("ma_efficient", "ma_survey9"), productionBonus = 0.1),
        ).priced(MARS_COST),
        capstone = "data_core",
        startResources = mapOf(Res.REGOLITH to 80.0, Res.METAL to 60.0, Res.WATER to 60.0),
        foundCost = mapOf(Res.FUEL to 300.0, Res.METAL to 300.0, Res.REGOLITH to 200.0),
        foundNeeds = listOf("sky_foundry"),
        wear = 0.028, costFactor = MARS_COST,
        look = WorldLook("terrain_mars", "sky_mars", null, 0.0, 1.6,
            floatArrayOf(0.75f, 0.55f, 0.5f), floatArrayOf(0.4f, 0.24f, 0.17f), floatArrayOf(1.0f, 0.85f, 0.68f), nightSky = 0.15f),
    )

    // ---- Ceres: Maths. Dim, icy, and the gateway to the asteroid belt. ----
    val CERES = WorldDef(
        id = "ceres", name = "Ceres", tagline = "Maths: ice everywhere, but it won't stay put. Opens after Mars",
        description = "Ice everywhere, bright salty brine spots, and metal-rich asteroids nearby, but no air: ice, water and " +
            "fuel left in the open boil off into space. Low gravity makes it the place to build big ships.",
        limits = listOf(
            Limit("Boil-off", "Ice, water and fuel left in the open boil off into space: whatever isn't in a Cryo Vault " +
                "halves every 5 minutes. You can't stockpile here, so build vaults to save up, use it as you make it, or " +
                "ship it to another world."),
            Limit("Meteors", "Ceres is in the asteroid belt. Every so often a meteor shower hits, and any rock that gets " +
                "through knocks a building out until it's repaired. Point Defence turrets guard the whole base: each one " +
                "has its own chance of stopping a rock, and the chances combine (two 50% turrets stop 75%). Rocks they " +
                "shoot down scatter metal."),
        ),
        sublimation = Sublimation(setOf(Res.ICE, Res.WATER, Res.FUEL), halfLifeSeconds = 300.0),
        impacts = Impacts(everySeconds = 1800.0, showerSeconds = 120.0, rocksPerShower = 4.0, repairSeconds = 240.0,
            debrisMetal = 12.0),
        subjects = setOf(P),
        sunlight = 0.15, light = Light(360.0, 10.0, 30.0),
        buildings = listOf("drill", "concentrator", "fission", "smelter", "battery", "ice_miner", "water_plant",
            "fuel_cell", "fuel_refinery", "storage", "cryo_vault", "defence", "drone_bay", "receiver", "launch_pad",
            "lab", "shipyard"),
        techs = listOf(
            Tech("ce_ice", "Ice Mining", "Build Ice Miners.", c(P, 15), unlocksBuilding = "ice_miner"),
            Tech("ce_drill", "Drilling", "Build Regolith Bores.", c(P, 15), unlocksBuilding = "drill"),
            Tech("ce_vault", "Cryo Vaults", "Build Cryo Vaults: ice, water and fuel inside them don't boil away.", c(P, 20),
                listOf("ce_ice"), unlocksBuilding = "cryo_vault"),
            Tech("ce_mirror", "Mirror Geometry", "Build Solar Concentrators: big mirrors make the most of dim sunlight.", c(P, 40),
                unlocksBuilding = "concentrator"),
            Tech("ce_water", "Brine Processing", "Build Water Plants.", c(P, 30), listOf("ce_ice"), unlocksBuilding = "water_plant"),
            Tech("ce_cells", "Fuel Cells", "Build Fuel Cell Plants.", c(P, 40), listOf("ce_water"), unlocksBuilding = "fuel_cell"),
            Tech("ce_fission", "Compact Fission", "Build Fission Reactors: steady power this far from the Sun, with no water to boil away.",
                c(P, 80), listOf("ce_survey5"), unlocksBuilding = "fission"),
            Tech("ce_survey5", "Expansion I", "Push the base's circle out to a radius of 3.5.", c(P, 30), radius = 3.5),
            Tech("ce_refine", "Fuel Refining", "Build Fuel Refineries.", c(P, 60), listOf("ce_water"), unlocksBuilding = "fuel_refinery"),
            Tech("ce_smelt", "Smelting", "Build Smelters.", c(P, 50), listOf("ce_drill"), unlocksBuilding = "smelter"),
            Tech("ce_battery", "Batteries", "Build Battery Banks.", c(P, 50), listOf("ce_mirror"), unlocksBuilding = "battery"),
            Tech("ce_depot", "Storage", "Build Storage Silos.", c(P, 40), listOf("ce_survey5"), unlocksBuilding = "storage"),
            Tech("ce_drones", "Maintenance Drones", "Build Drone Bays: drones that patch meteor damage.", c(P, 90), listOf("ce_depot"), unlocksBuilding = "drone_bay"),
            Tech("ce_receiver", "Rectennas", "Build Power Receivers.", c(P, 70), listOf("ce_survey5"), unlocksBuilding = "receiver"),
            Tech("ce_pad", "Low-Gravity Pads", "Build Launch Pads.", c(P, 100), listOf("ce_refine"), unlocksBuilding = "launch_pad"),
            Tech("ce_survey7", "Expansion II", "Push the base's circle out to a radius of 4.5.", c(P, 120), listOf("ce_survey5"), radius = 4.5),
            Tech("ce_lab", "Belt Lab", "Build Research Labs.", c(P, 120), listOf("ce_survey7"), unlocksBuilding = "lab"),
            Tech("ce_defence", "Point Defence", "Build Point Defence turrets, to shoot down meteors before they hit.", c(P, 35),
                listOf("ce_drill"), unlocksBuilding = "defence"),
            Tech("ce_tracking", "Orbit Prediction", "Plot each rock's path: every turret's chance of a hit goes up by 15 points.",
                c(P, 130), listOf("ce_defence", "ce_survey5"), defenceBonus = 0.15),
            Tech("ce_repair", "Repair Bots", "Knocked-out buildings fix themselves twice as fast.", c(P, 90), listOf("ce_defence"),
                repairBonus = 1.0),
            Tech("ce_shade", "Shaded Tanks", "Everything boils off half as fast (its half-life doubles).", c(P, 110),
                listOf("ce_vault", "ce_survey5"), sublimationCut = 0.5),
            Tech("ce_halflife", "Insulated Tanks", "Everything boils off a quarter as fast as at first.", c(P, 200),
                listOf("ce_shade", "ce_survey7"), sublimationCut = 0.25),
            Tech("ce_focus", "Optimal Focus", "Solar Concentrators make 50% more.", c(P, 160), listOf("ce_mirror", "ce_survey7"),
                buildingBonus = "concentrator" to 0.5),
            Tech("ce_survey9", "Expansion III", "Push the base's circle out to a radius of 5.5.", c(P, 240, Res.REGOLITH to 300), listOf("ce_survey7"),
                radius = 5.5),
            Tech("ce_yard", "Orbital Shipyard", "Build the Shipyard, Ceres's great project.", c(P, 280), listOf("ce_survey9", "ce_pad"),
                unlocksBuilding = "shipyard"),
        ),
        capstone = "shipyard",
        startResources = mapOf(Res.REGOLITH to 80.0, Res.METAL to 60.0, Res.ICE to 60.0),
        foundCost = mapOf(Res.FUEL to 350.0, Res.METAL to 300.0, Res.REGOLITH to 200.0),
        foundNeeds = listOf("data_core"),
        comingSoon = true,
        wear = 0.03,
        look = WorldLook("terrain_ceres", "sky_ceres", null, 0.0, 0.8,
            floatArrayOf(0.4f, 0.42f, 0.65f), floatArrayOf(0.2f, 0.22f, 0.3f), floatArrayOf(1.0f, 0.92f, 0.82f)),
    )

    // ---- The Jupiter system: every subject. The finale. ----
    val JUPITER = WorldDef(
        id = "jupiter", name = "Callisto, by Jupiter", tagline = "Every subject: the Jupiter system. Opens after Ceres",
        description = "A base on Callisto, outside Jupiter's deadly radiation. Drones skim helium-3 from Jupiter's clouds and " +
            "fetch water from Europa; a tap on the Io flux tube makes enormous power. Sunlight is useless out here.",
        subjects = Research.entries.toSet(),
        sunlight = 0.04, light = Light(1200.0, 5.0, 30.0),
        buildings = listOf("drill", "smelter", "battery", "ice_miner", "water_plant", "fuel_refinery", "fission",
            "fusion", "flux_tap", "storage", "drone_bay", "receiver", "launch_pad", "lab", "ring_station"),
        techs = listOf(
            Tech("ju_ice", "Callisto Ice", "Build Ice Miners.", c(B, 50), unlocksBuilding = "ice_miner"),
            Tech("ju_drill", "Drilling", "Build Regolith Bores.", c(S, 50), unlocksBuilding = "drill"),
            Tech("ju_survey5", "Expansion I", "Push the base's circle out to a radius of 3.5.", c(P, 65), radius = 3.5),
            Tech("ju_water", "Water Plants", "Build Water Plants.", c(B, 80), listOf("ju_ice"), unlocksBuilding = "water_plant"),
            Tech("ju_smelt", "Smelting", "Build Smelters.", c(S, 95), listOf("ju_drill"), unlocksBuilding = "smelter"),
            Tech("ju_battery", "Batteries", "Build Battery Banks.", c(S, 95), listOf("ju_drill"), unlocksBuilding = "battery"),
            Tech("ju_depot", "Storage", "Build Storage Silos.", c(B, 95), listOf("ju_survey5"), unlocksBuilding = "storage"),
            Tech("ju_drones", "Maintenance Drones", "Build Drone Bays: drones that fix radiation-worn machinery.", c(B, 190), listOf("ju_depot"), unlocksBuilding = "drone_bay"),
            Tech("ju_fission", "Shielded Fission", "Build Fission Reactors, shielded from Jupiter's radiation: steady power with no fuel.",
                c(S, 110), listOf("ju_battery"), unlocksBuilding = "fission"),
            Tech("ju_fusion", "Fusion", "Build Fusion Reactors (fed with helium-3 from Jupiter).", c(S, 255),
                listOf("ju_battery"), unlocksBuilding = "fusion"),
            Tech("ju_refine", "Fuel Refining", "Build Fuel Refineries.", c(P, 160), listOf("ju_survey5"), unlocksBuilding = "fuel_refinery"),
            Tech("ju_pad", "Launch Pads", "Build Launch Pads.", c(P, 225), listOf("ju_refine"), unlocksBuilding = "launch_pad"),
            Tech("ju_receiver", "Rectennas", "Build Power Receivers.", c(B, 160), listOf("ju_water"), unlocksBuilding = "receiver"),
            Tech("ju_survey7", "Expansion II", "Push the base's circle out to a radius of 4.5.", c(P, 255), listOf("ju_survey5"), radius = 4.5),
            Tech("ju_lab", "Jovian Lab", "Build Research Labs.", c(P, 255), listOf("ju_survey7"), unlocksBuilding = "lab"),
            Tech("ju_flux", "Flux Tube", "Build the Flux Tube Tap.", c(S, 415), listOf("ju_fusion"), unlocksBuilding = "flux_tap"),
            Tech("ju_auto", "Swarm Automation", "Every building here works 30% faster.", c(B, 415), listOf("ju_drones"),
                productionBonus = 0.3),
            Tech("ju_survey9", "Expansion III", "Push the base's circle out to a radius of 5.5.", c(P, 480, Res.REGOLITH to 400), listOf("ju_survey7"),
                radius = 5.5),
            Tech("ju_ring", "Ring Station", "Build the Jovian Ring Station. Finishing it opens the Dyson swarm.", c(P, 510),
                listOf("ju_survey9", "ju_flux"), unlocksBuilding = "ring_station"),
        ),
        capstone = "ring_station",
        startResources = mapOf(Res.REGOLITH to 150.0, Res.METAL to 200.0, Res.ICE to 100.0),
        foundCost = mapOf(Res.FUEL to 1000.0, Res.METAL to 800.0, Res.REGOLITH to 400.0),
        foundNeeds = listOf("shipyard"),
        comingSoon = true,
        wear = 0.05,
        look = WorldLook("terrain_callisto", "sky_callisto", "jupiter", 18.0, 0.5,
            floatArrayOf(0.5f, 0.42f, 0.6f), floatArrayOf(0.24f, 0.2f, 0.24f), floatArrayOf(1.0f, 0.9f, 0.75f)),
    )

    val all = listOf(MOON, MERCURY, VENUS, MARS, CERES, JUPITER)
    private val byId by lazy { all.associateBy { it.id } }
    fun get(id: String) = byId[id] ?: throw NoSuchElementException("No world $id")

    /** The worlds you can found in this version, in the order they open. */
    val playable get() = all.filter { !it.comingSoon }

    /** The one world in this version that makes [r], when only one does (carbon on Venus, silicon on Mercury, argon on Mars). */
    fun onlyMadeOn(r: Res): WorldDef? =
        playable.filter { w -> w.buildings.any { (MoonData.building(it).produces[r] ?: 0.0) > 0 } }.singleOrNull()

    /** Worlds still to come, shown in the Worlds list as "Coming soon". */
    val future = listOf(
        "Ceres" to "Maths: ice that boils away, and meteor showers",
        "Callisto, by Jupiter" to "Every subject: far from the Sun",
        "Europa" to "Physics: radiation, and an ocean under the ice",
        "Io" to "Computer Science: volcanoes, and the Io flux tube",
        "Titan" to "Maths: −180 °C, and lakes of methane",
        "Enceladus" to "Physics: the geysers of the tiger stripes",
        "Triton" to "Computer Science: a long, fading Neptune season",
        "Pluto" to "Every subject: the edge of the Solar System",
    )

    /** The worlds in order out from the Sun (for distances). */
    private val ORDER = listOf("mercury", "venus", "moon", "mars", "ceres", "jupiter")

    /** One-way rocket flight time between worlds (seconds of game time). */
    fun travelSeconds(a: String, b: String): Double {
        if (a == b) return 0.0
        return travelFor(gap(a, b).toDouble())
    }

    /** Flight time for a trip [steps] long. */
    fun travelFor(steps: Double): Double = 90.0 + 70.0 * steps

    /**
     * How far a world is from the Transfer Relay, high above the Sun, in the same steps as between worlds:
     * the further out its orbit, the further from the relay (Mercury 1, Venus 1.5, the Moon 2, Mars 2.5...).
     */
    fun relaySteps(id: String): Double = 1.0 + 0.5 * ORDER.indexOf(id)

    /** A trip by way of the Transfer Relay: there and on again, and always at least a step longer than going direct. */
    fun viaRelaySteps(a: String, b: String): Double = kotlin.math.max(relaySteps(a) + relaySteps(b), gap(a, b) + 1.0)

    /** Where a world's orbit is, in steps out from the Sun (Mercury 0, Venus 1, the Moon 2, Mars 3...). */
    fun ringOf(id: String): Int = ORDER.indexOf(id)

    /** How many steps apart two worlds are, in order from the Sun. */
    fun gap(a: String, b: String): Int {
        return kotlin.math.abs(ORDER.indexOf(a) - ORDER.indexOf(b))
    }

    /** Rocket fuel for an empty round trip between two worlds (a full rocket burns more: see [cargoFuel]). */
    fun tripFuel(a: String, b: String): Double = tripFuelFor(gap(a, b).toDouble())

    fun tripFuelFor(steps: Double): Double = 15.0 + 0.2 * travelFor(steps)

    /** Extra fuel to carry [amount] of cargo between two worlds: heavier and further costs more. */
    fun cargoFuel(a: String, b: String, amount: Double): Double = cargoFuelFor(gap(a, b).toDouble(), amount)

    fun cargoFuelFor(steps: Double, amount: Double): Double = 0.12 * amount * steps

    /** How much a rocket carries at once. */
    const val CARGO_PER_TRIP = 120.0

    /** Ice, water, fuel and helium-3 partly boil off on the way: this share per step of distance. */
    const val TRANSIT_LOSS = 0.10

    fun boilsInTransit(r: Res) = r == Res.ICE || r == Res.WATER || r == Res.FUEL || r == Res.HELIUM3

    /** How much of a power beam arrives (the rest is lost on the way): less the further it goes. */
    fun beamEfficiency(a: String, b: String): Double = beamEfficiencyFor(gap(a, b).toDouble())

    private val BEAM = doubleArrayOf(1.0, 0.58, 0.42, 0.32, 0.25, 0.2)

    /** How much of a beam arrives over [steps] (between whole steps it's in between; past five it keeps falling). */
    fun beamEfficiencyFor(steps: Double): Double {
        if (steps >= BEAM.size - 1) return BEAM.last() * (BEAM.size - 1) / steps
        val i = steps.toInt()
        val f = steps - i
        return BEAM[i] + (BEAM[i + 1] - BEAM[i]) * f
    }

    // ---- orbits and transfer windows ----

    /**
     * Each world's orbit (sped up a lot): its period in seconds of game time and where it starts. The
     * Moon goes round the Sun with the Earth, and Callisto with Jupiter.
     */
    private val ORBITS = mapOf(
        "mercury" to (1800.0 to 0.0),
        "venus" to (2950.0 to 0.4),
        "moon" to (4800.0 to 1.1),
        "mars" to (9000.0 to 2.3),
        "ceres" to (21600.0 to 3.7),
        "jupiter" to (57000.0 to 5.0),
    )

    /** Where a world is round the Sun at [time] (radians). */
    fun orbitAngle(id: String, time: Double): Double {
        val (period, start) = ORBITS.getValue(id)
        return (2 * PI * time / period + start).mod(2 * PI)
    }

    /**
     * Two worlds can beam power or launch rockets to each other only while the Sun isn't too nearly
     * between them: within this angle of each other, round the Sun (open a little over half the time).
     */
    val WINDOW_HALF_ANGLE = Math.toRadians(105.0)

    fun windowOpen(a: String, b: String, time: Double): Boolean {
        if (a == b) return true
        var d = (orbitAngle(a, time) - orbitAngle(b, time)).mod(2 * PI)
        if (d > PI) d -= 2 * PI
        return kotlin.math.abs(d) <= WINDOW_HALF_ANGLE
    }

    /** Seconds until the window between two worlds opens (if shut) or shuts (if open). */
    fun windowChange(a: String, b: String, time: Double): Double {
        val open = windowOpen(a, b, time)
        var t = 0.0
        while (t < 200_000) {
            t += 20
            if (windowOpen(a, b, time + t) != open) return t
        }
        return t
    }
}
