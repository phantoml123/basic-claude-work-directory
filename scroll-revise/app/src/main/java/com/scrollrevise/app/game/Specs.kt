package com.scrollrevise.app.game

/**
 * A specialisation: when a building is upgraded to level 3, and again to level 6, you pick one of two, and it makes
 * that one building better at one thing. Everything here multiplies that building's own numbers; nothing touches
 * research (revision is never worth more or less).
 */
data class Spec(
    val id: String,
    val name: String,
    val description: String,
    /** What it does: what it makes, the power it generates, and its storage, battery, cooling, lift, beam or repairs. */
    val output: Double = 1.0,
    /** One of its products only, on top of [output] (a Sabatier Reactor's argon). */
    val boost: Pair<Res, Double>? = null,
    /** What it uses up: its inputs, or a generator's fuel. */
    val inputs: Double = 1.0,
    /** The power it draws. */
    val power: Double = 1.0,
    /** How fast it wears out. */
    val wear: Double = 1.0,
    /** What it weighs (it matters on Venus). */
    val weight: Double = 1.0,
    /** Its special effect: a lab's speed-up, an observatory's drone loads, a turret's aim. */
    val effect: Double = 1.0,
    /** Extra drones (Drone Bay) or rockets (Launch Pad) it holds. */
    val extra: Int = 0,
)

object Specs {
    /** The levels that come with a choice. */
    val LEVELS = listOf(3, 6)

    private fun s(id: String, name: String, description: String, output: Double = 1.0, boost: Pair<Res, Double>? = null,
                  inputs: Double = 1.0, power: Double = 1.0, wear: Double = 1.0, weight: Double = 1.0,
                  effect: Double = 1.0, extra: Int = 0) =
        Spec(id, name, description, output, boost, inputs, power, wear, weight, effect, extra)

    // Shared tough-and-cheap choices.
    private fun rugged(id: String, name: String, what: String) = s(id, name, "$what: wears out half as fast.",
        wear = 0.5)
    private fun frugal(id: String, name: String, what: String) = s(id, name, "$what: draws 40% less power.", power = 0.6)

    /** For each kind of building: the pair offered at level 3, then the pair at level 6. */
    private val table: Map<String, List<List<Spec>>> = mapOf(
        "lander" to listOf(
            listOf(s("holds", "Extra Holds", "Packs more into the old lander: 30% more storage.", output = 1.3),
                rugged("patched", "Patched Hull", "Welded and sealed")),
            listOf(s("deck", "Command Deck", "Rebuilt around a bigger hold: 50% more storage, and more power and regolith.",
                output = 1.5), s("light", "Stripped Down", "Everything it doesn't need goes: half the weight, and it wears out half as fast.",
                wear = 0.5, weight = 0.5)),
        ),
        "drill" to listOf(
            listOf(s("wide_bit", "Wide Bit", "A wider cutting head: 30% more regolith.", output = 1.3),
                frugal("quiet_motor", "Quiet Motor", "A geared-down motor")),
            listOf(s("twin_augers", "Twin Augers", "Two augers side by side: 50% more regolith, for 30% more power.",
                output = 1.5, power = 1.3), rugged("hard_bits", "Diamond Bits", "Diamond-tipped bits")),
        ),
        "solar" to listOf(
            listOf(s("trackers", "Sun Trackers", "Turns to follow the Sun: 25% more power.", output = 1.25),
                s("dust_glass", "Self-Cleaning Glass", "Sheds dust and acid: wears out half as fast.", wear = 0.5)),
            listOf(s("multi_junction", "Multi-Junction Cells", "Three layers of cells, each catching different light: 40% " +
                "more power.", output = 1.4), s("light_frames", "Featherweight Frames", "Half the weight, and wears " +
                "out 40% slower (good for a floating city).", weight = 0.5, wear = 0.6)),
        ),
        "smelter" to listOf(
            listOf(s("hot_furnace", "Hotter Furnace", "30% more metal, for 20% more power.", output = 1.3, power = 1.2),
                s("slag_recycler", "Slag Recycler", "Gets more out of each load: 30% less regolith for the same metal.",
                    inputs = 0.7)),
            listOf(s("arc_furnace", "Arc Furnace", "Lightning-hot electric arcs: 50% more metal, for 40% more power.",
                output = 1.5, power = 1.4), s("heat_recovery", "Heat Recovery", "Reuses its own heat: 40% less power and " +
                "15% less regolith.", power = 0.6, inputs = 0.85)),
        ),
        "battery" to listOf(
            listOf(s("dense_cells", "Denser Cells", "30% more storage.", output = 1.3),
                rugged("long_life", "Long-Life Cells", "Gentler charging")),
            listOf(s("solid_state", "Solid-State Cells", "50% more storage.", output = 1.5),
                s("light_cells", "Light Cells", "Half the weight and wears out 30% slower.", weight = 0.5, wear = 0.7)),
        ),
        "fusion" to listOf(
            listOf(s("magnets", "Stronger Magnets", "Holds a hotter plasma: 25% more power.", output = 1.25),
                s("lean_burn", "Lean Burn", "30% less helium-3 for the same power.", inputs = 0.7)),
            listOf(s("big_torus", "Bigger Torus", "40% more power.", output = 1.4),
                s("direct", "Direct Conversion", "Turns the plasma straight into electricity: 40% less helium-3.", inputs = 0.6)),
        ),
        "fission" to listOf(
            listOf(s("rods", "Better Fuel Rods", "25% more power.", output = 1.25), rugged("long_core", "Long-Life Core", "A tougher core")),
            listOf(s("breeder", "Breeder Core", "Makes some of its own fuel as it runs: 40% more power.", output = 1.4),
                s("compact", "Compact Core", "Half the weight and wears out 40% slower.", weight = 0.5, wear = 0.6)),
        ),
        "ice_miner" to listOf(
            listOf(s("heated_scoop", "Heated Scoop", "30% more ice.", output = 1.3), frugal("low_pumps", "Low-Power Pumps", "Smaller pumps")),
            listOf(s("deep_cores", "Deep Cores", "Drills down to the thick ice: 50% more, for 30% more power.", output = 1.5,
                power = 1.3), rugged("sealed", "Sealed Tracks", "Dust-proof tracks and joints")),
        ),
        "water_plant" to listOf(
            listOf(s("fast_melt", "Fast Melt", "Melts 30% more ice an hour into 30% more water.", output = 1.3),
                s("fine_filters", "Fine Filters", "Loses less on the way: 25% less ice for the same water.", inputs = 0.75)),
            listOf(s("big_tanks", "Big Tanks", "50% more water, for 30% more power.", output = 1.5, power = 1.3),
                s("closed_loop", "Closed Loop", "Recycles almost everything: 35% less ice.", inputs = 0.65)),
        ),
        "storage" to listOf(
            listOf(s("tall_silos", "Taller Silos", "30% more storage.", output = 1.3), rugged("robot_stackers", "Robot Stackers", "Tidier stacking")),
            listOf(s("domes", "Pressurised Domes", "50% more storage.", output = 1.5),
                s("light_silos", "Light Silos", "Half the weight and wears out 30% slower.", weight = 0.5, wear = 0.7)),
        ),
        "drone_bay" to listOf(
            listOf(s("extra_berth", "Extra Berth", "Room for one more drone.", extra = 1), frugal("fast_chargers", "Fast Chargers", "Smarter chargers")),
            listOf(s("hangar", "Big Hangar", "Room for two more drones.", extra = 2), rugged("rugged_hangar", "Rugged Hangar", "Dust-sealed doors")),
        ),
        "fuel_cell" to listOf(
            listOf(s("big_stacks", "Bigger Stacks", "25% more power.", output = 1.25),
                s("water_recovery", "Water Recovery", "Catches the water it makes: 40% less water burned.", inputs = 0.6)),
            listOf(s("hot_cells", "Hot Cells", "Run hot for 40% more power.", output = 1.4),
                rugged("membranes", "Self-Cleaning Membranes", "Membranes that clean themselves")),
        ),
        "concentrator" to listOf(
            listOf(s("wide_mirror", "Wider Mirror", "25% more power.", output = 1.25), s("polished", "Polished Mirror",
                "A hard coating: wears out half as fast.", wear = 0.5)),
            listOf(s("second_boiler", "Second Boiler", "40% more power.", output = 1.4),
                s("light_mirror", "Thin-Film Mirror", "Half the weight and wears out 40% slower.", weight = 0.5, wear = 0.6)),
        ),
        "lab" to listOf(
            listOf(s("engineers", "Process Engineers", "Its speed-up for every building here is 30% bigger.", effect = 1.3),
                frugal("low_power_kit", "Low-Power Kit", "Efficient equipment")),
            listOf(s("automation", "Automated Lines", "Its speed-up is 50% bigger, for 30% more power.", effect = 1.5, power = 1.3),
                rugged("clean_room", "Clean Room", "Sealed and filtered")),
        ),
        "observatory" to listOf(
            listOf(s("wide_lens", "Wider Lens", "Spots richer seams: its bonus to drone loads is 30% bigger.", effect = 1.3),
                frugal("low_mount", "Low-Power Mount", "A lighter mount")),
            listOf(s("deep_survey", "Deep Survey", "Its bonus to drone loads is 50% bigger.", effect = 1.5),
                rugged("dome", "Sealed Dome", "A dust-proof dome")),
        ),
        "fuel_refinery" to listOf(
            listOf(s("electrolyser", "Bigger Electrolyser", "30% more fuel, for 20% more power.", output = 1.3, power = 1.2),
                s("efficient_cells", "Efficient Cells", "25% less water for the same fuel.", inputs = 0.75)),
            listOf(s("cryo_liquefier", "Cryo Liquefier", "50% more fuel, for 40% more power.", output = 1.5, power = 1.4),
                frugal("catalyst", "Catalyst Beds", "Catalysts do the work")),
        ),
        "sabatier" to listOf(
            listOf(s("hot_catalyst", "Hot Catalyst", "30% more fuel and argon, for 20% more power.", output = 1.3, power = 1.2),
                s("water_recycler", "Ice Recycler", "Reuses its water: 30% less ice.", inputs = 0.7)),
            listOf(s("twin_reactors", "Twin Reactors", "50% more fuel and argon, for 30% more power.", output = 1.5, power = 1.3),
                s("argon_trap", "Argon Trap", "Catches every bit of argon in the air it takes in: three times the argon.",
                    boost = Res.ARGON to 3.0)),
        ),
        "launch_pad" to listOf(
            listOf(s("second_gantry", "Second Gantry", "Room for one more rocket.", extra = 1),
                s("quick_turnaround", "Quick Turnaround", "Half the power and wears out half as fast.", power = 0.5, wear = 0.5)),
        ),
        "transmitter" to listOf(
            listOf(s("big_emitter", "Bigger Emitter", "Beams 30% more.", output = 1.3), rugged("cool_emitter", "Cooled Emitter", "Liquid-cooled")),
            listOf(s("phased_emitter", "Phased Emitter", "Beams 50% more.", output = 1.5),
                s("light_emitter", "Light Emitter", "Half the weight and wears out 40% slower.", weight = 0.5, wear = 0.6)),
        ),
        "receiver" to listOf(
            listOf(s("big_rectenna", "Bigger Rectenna", "Catches 30% more.", output = 1.3), rugged("tough_rectenna", "Tough Rectenna", "A sealed grid")),
            listOf(s("wide_rectenna", "Wide Rectenna", "Catches 50% more.", output = 1.5),
                s("mesh_rectenna", "Mesh Rectenna", "A fine wire mesh: half the weight and wears out 40% slower.", weight = 0.5, wear = 0.6)),
        ),
        "thermal_storage" to listOf(
            listOf(s("more_salt", "More Salt", "30% more power stored, and 30% more heat soaked up.", output = 1.3),
                rugged("insulation", "Better Insulation", "Thicker insulation")),
            listOf(s("deep_tanks", "Deep Tanks", "50% more power and heat.", output = 1.5),
                s("salt_pumps", "Salt Pumps", "Keeps the salt moving: wears out 40% slower.", wear = 0.6)),
        ),
        "radiator" to listOf(
            listOf(s("wide_fins", "Wider Fins", "Sheds 30% more heat.", output = 1.3), rugged("ceramic_fins", "Ceramic Fins", "Heat-proof ceramic")),
            listOf(s("black_coating", "Black Coating", "A coating that glows heat away: sheds 50% more.", output = 1.5),
                s("folding_fins", "Folding Fins", "Fold away from the noon Sun: wear out a third as fast.", wear = 0.33)),
        ),
        "defence" to listOf(
            listOf(s("tracking", "Faster Tracking", "Aims better: its chance to stop each rock is 20% higher.", effect = 1.2),
                frugal("low_radar", "Low-Power Radar", "A smaller radar")),
            listOf(s("twin_barrels", "Twin Barrels", "Its chance to stop each rock is 30% higher.", effect = 1.3),
                rugged("armoured", "Armoured Turret", "Armour plate")),
        ),
        "repair_hub" to listOf(
            listOf(s("more_rovers", "More Rovers", "Repairs 30% more.", output = 1.3),
                s("efficient_rovers", "Efficient Rovers", "40% less power and wears out 30% slower.", power = 0.6, wear = 0.7)),
            listOf(s("fast_rovers", "Fast Rovers", "Repairs 50% more.", output = 1.5),
                s("scrap", "Scrap Recycling", "Wears out half as fast.", wear = 0.5)),
        ),
        "cryo_vault" to listOf(
            listOf(s("deep_freeze", "Deep Freeze", "Keeps 30% more safe.", output = 1.3), rugged("tough_vault", "Tough Vault", "Thicker walls")),
            listOf(s("big_vault", "Bigger Vault", "Keeps 50% more safe.", output = 1.5), frugal("passive", "Passive Cooling", "Shaded radiators")),
        ),
        "flux_tap" to listOf(
            listOf(s("more_coils", "More Coils", "25% more power.", output = 1.25), rugged("shielded", "Shielded Coils", "Radiation shielding")),
            listOf(s("superconducting", "Superconducting Loop", "40% more power.", output = 1.4),
                s("light_tap", "Light Tap", "Wears out 40% slower.", wear = 0.6)),
        ),
        "lift_cell" to listOf(
            listOf(s("big_envelope", "Bigger Envelope", "Lifts 30% more.", output = 1.3),
                rugged("acid_skin", "Acid-Proof Skin", "A coated skin")),
            listOf(s("hydrogen", "Hydrogen Fill", "Lighter gas: lifts 50% more.", output = 1.5),
                s("double_skin", "Double Skin", "Wears out at a third the speed.", wear = 0.33)),
        ),
        "acid_condenser" to listOf(
            listOf(s("wide_scoops", "Wider Scoops", "30% more water.", output = 1.3), rugged("acid_lining", "Acid-Proof Lining", "Lined with glass")),
            listOf(s("mist_nets", "Mist Nets", "50% more water, for 30% more power.", output = 1.5, power = 1.3),
                frugal("quiet_pumps", "Quiet Pumps", "Slower pumps")),
        ),
        "carbon_cracker" to listOf(
            listOf(s("plasma_torch", "Plasma Torch", "30% more carbon, for 30% more power.", output = 1.3, power = 1.3),
                frugal("cold_split", "Cold Splitting", "A catalyst does the splitting")),
            listOf(s("twin_chambers", "Twin Chambers", "50% more carbon, for 30% more power.", output = 1.5, power = 1.3),
                rugged("ceramic", "Ceramic Liners", "Acid-proof liners")),
        ),
        "silicon_works" to listOf(
            listOf(s("big_mirror", "Bigger Mirror", "30% more silicon.", output = 1.3),
                s("crucibles", "Recycled Crucibles", "30% less regolith for the same silicon.", inputs = 0.7)),
            listOf(s("zone_refining", "Zone Refining", "50% more silicon, for 30% more power.", output = 1.5, power = 1.3),
                frugal("cool_running", "Cool Running", "Better insulation (and less heat)")),
        ),
        "dredge" to listOf(
            listOf(s("big_bucket", "Bigger Bucket", "30% more rock and metal.", output = 1.3),
                s("heat_shield", "Heat Shield", "Wears out half as fast down in the heat.", wear = 0.5)),
            listOf(s("second_cable", "Second Cable", "Two buckets: 50% more, for 30% more power.", output = 1.5, power = 1.3),
                s("ore_sorter", "Ore Sorter", "Keeps the richest rock: 60% more metal.", boost = Res.METAL to 1.6)),
        ),
    )

    /** The pair offered when a [type] building goes up to [level] (empty if there's no choice then). */
    fun choices(type: String, level: Int): List<Spec> {
        val i = LEVELS.indexOf(level)
        if (i < 0) return emptyList()
        val t = MoonData.building(type)
        if (t.isProject || level > t.maxLevel) return emptyList()
        return table[type]?.getOrNull(i).orEmpty()
    }

    /** The next level that comes with a choice, after [level] (null if none is left). */
    fun nextChoiceLevel(type: String, level: Int): Int? = LEVELS.firstOrNull { it > level && choices(type, it).isNotEmpty() }

    /**
     * Each building's final level (it takes epic material, see [GameEngine.FINAL_EPIC]): its own strong ability, given
     * with that level.
     */
    private fun f(name: String, description: String, output: Double = 1.0, boost: Pair<Res, Double>? = null, inputs: Double = 1.0,
                  power: Double = 1.0, wear: Double = 1.0, effect: Double = 1.0, extra: Int = 0) =
        Spec(FINAL, name, description, output, boost, inputs, power, wear, 1.0, effect, extra)

    const val FINAL = "final"

    private val finals: Map<String, Spec> = mapOf(
        "lander" to f("Command Hub", "Twice the regolith, power and storage, and it never wears.", output = 2.0, wear = 0.0),
        "drill" to f("Deep Core Drill", "Twice the regolith, and it never wears.", output = 2.0, wear = 0.0),
        "solar" to f("Perfect Panels", "Twice the power, and they never wear.", output = 2.0, wear = 0.0),
        "smelter" to f("Arc Furnace", "Twice the metal from the same regolith.", output = 2.0, inputs = 1.0),
        "battery" to f("Supercapacitor", "Holds two and a half times as much.", output = 2.5),
        "fusion" to f("Stellarator", "Twice the power from half the helium-3 for each unit.", output = 2.0, inputs = 0.5),
        "fission" to f("Breeder Core", "Twice the power.", output = 2.0),
        "ice_miner" to f("Cryo Bore", "Twice the ice, for half the power.", output = 2.0, power = 0.5),
        "water_plant" to f("Perfect Filter", "Twice the water from the same ice.", output = 2.0, inputs = 1.0),
        "storage" to f("Compression Vault", "Holds two and a half times as much.", output = 2.5),
        "drone_bay" to f("Swarm Hangar", "Room for three more drones.", extra = 3),
        "fuel_cell" to f("Solid-State Cells", "Twice the power, each unit from half the fuel.", output = 2.0, inputs = 0.5),
        "concentrator" to f("Heliostat Field", "Twice the power.", output = 2.0),
        "lab" to f("Think Tank", "Twice the speed-up for every building here.", effect = 2.0),
        "observatory" to f("Deep Sky Array", "Twice its effect on drone loads.", effect = 2.0),
        "fuel_refinery" to f("Catalytic Cracker", "Twice the fuel from the same water.", output = 2.0, inputs = 1.0),
        "sabatier" to f("Twin Loop Reactor", "Twice as much, and half as much argon again.", output = 2.0, boost = Res.ARGON to 1.5),
        "launch_pad" to f("Spaceport", "Room for two more rockets.", extra = 2),
        "transmitter" to f("Phased Emitter", "Beams twice as much.", output = 2.0),
        "receiver" to f("Wide Rectenna", "Catches twice as much.", output = 2.0),
        "thermal_storage" to f("Deep Salt Tank", "Soaks up two and a half times as much heat.", output = 2.5),
        "radiator" to f("Spike Radiators", "Sheds two and a half times as much heat.", output = 2.5),
        "defence" to f("Smart Turret", "Twice as likely to stop a rock.", effect = 2.0),
        "repair_hub" to f("Nanite Bay", "Three times the repairs.", output = 3.0),
        "cryo_vault" to f("Zero-Loss Vault", "Keeps two and a half times as much safe.", output = 2.5),
        "flux_tap" to f("Flux Conduit", "Twice the power.", output = 2.0),
        "lift_cell" to f("Vacuum Cell", "Holds up more than twice as much.", output = 2.2),
        "acid_condenser" to f("Acid Tower", "Twice the water.", output = 2.0),
        "carbon_cracker" to f("Plasma Cracker", "Twice the carbon, for 40% less power.", output = 2.0, power = 0.6),
        "silicon_works" to f("Zone Refiner", "Twice the silicon.", output = 2.0),
        "dredge" to f("Titan Dredge", "Twice the rock and metal, and it barely wears.", output = 2.0, wear = 0.2),
    )

    /** What [type] gets at its final level (null for a great project). */
    fun final(type: String): Spec? = finals[type]

    private val byId by lazy {
        (table.keys + finals.keys).associateWith { type ->
            (table[type]?.flatten().orEmpty() + listOfNotNull(finals[type])).associateBy { it.id }
        }
    }
    fun get(type: String, id: String): Spec? = byId[type]?.get(id)

    /** Every kind of building with choices (for the tests). */
    val types get() = table.keys
}
