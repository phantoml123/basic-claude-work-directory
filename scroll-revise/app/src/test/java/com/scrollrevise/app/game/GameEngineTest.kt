package com.scrollrevise.app.game

import com.scrollrevise.app.data.CardProgress
import com.scrollrevise.app.data.QuestionCard
import com.scrollrevise.app.data.Tier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.math.abs

/**
 * The game's rules, on their base numbers: the tuning knobs (how fast materials flow on each world, how much power
 * buildings draw, how fast materials grow with each level and copy) are set to 1 here, so each test's numbers follow
 * from the rules alone. Whether the tuned game plays well is the balance tests' job.
 */
class GameEngineTest {
    private val now = 1_000_000_000L

    private val tunedFlows = HashMap(GameEngine.FLOW_RATES)
    private val tunedPower = HashMap(GameEngine.POWER_USES)
    private val tunedStep = BuildingType.MATERIAL_STEP
    private val tunedCopy = BuildingType.MATERIAL_COPY
    private val tunedHeat = GameEngine.SUN_HEAT
    private val tunedWeight = GameEngine.WEIGHT

    @Before fun baseNumbers() {
        GameEngine.FLOW_RATES.clear()
        GameEngine.POWER_USES.clear()
        BuildingType.MATERIAL_STEP = 1.0
        BuildingType.MATERIAL_COPY = 1.0
        GameEngine.SUN_HEAT = 1.0
        GameEngine.WEIGHT = 1.0
    }

    @After fun tunedNumbers() {
        GameEngine.FLOW_RATES.clear()
        GameEngine.FLOW_RATES.putAll(tunedFlows)
        GameEngine.POWER_USES.clear()
        GameEngine.POWER_USES.putAll(tunedPower)
        BuildingType.MATERIAL_STEP = tunedStep
        BuildingType.MATERIAL_COPY = tunedCopy
        GameEngine.SUN_HEAT = tunedHeat
        GameEngine.WEIGHT = tunedWeight
    }

    @Test fun theTunedNumbersAreTheGamesOwn() {
        tunedNumbers()
        // The Moon is gentle on materials but long nights make it plan for power; Venus has to lift everything it adds.
        assertEquals(3.0, GameEngine.powerUse("moon"), 1e-9)
        assertEquals(0.8, GameEngine.powerUse("venus"), 1e-9)
        assertEquals(2.6, GameEngine.powerUse("mars"), 1e-9)
        assertTrue(GameEngine.SUN_HEAT > 1 && GameEngine.WEIGHT > 1)
        // Mercury's metal flows faster than the Moon's; Mars's ice slower; Venus makes the most carbon.
        assertTrue(GameEngine.flowRate("mercury", Res.METAL) > GameEngine.flowRate("moon", Res.METAL))
        assertTrue(GameEngine.flowRate("mars", Res.ICE) < GameEngine.flowRate("moon", Res.ICE))
        assertEquals("venus", Worlds.playable.maxBy { GameEngine.flowRate(it.id, Res.CARBON) }.id)
        assertTrue(BuildingType.MATERIAL_STEP >= 1 && BuildingType.MATERIAL_COPY > 1)
    }

    private fun rich(): GameEngine {
        val g = GameEngine(GameState.newGame())
        Research.entries.forEach { g.addResearch(it, 100_000.0) }
        Res.entries.forEach { g.active.state.resources[it] = 100.0 }
        return g
    }

    private val GameEngine.moon get() = world("moon")

    /** Settle [id] straight away (as if a rocket had landed). */
    private fun GameEngine.settle(id: String): WorldEngine {
        game.worlds[id] = WorldState.founded(id, game::newId)
        return world(id)
    }

    /** Research everything on [w] (with plenty of materials). */
    private fun allTechs(w: WorldEngine) {
        Res.entries.forEach { w.state.resources[it] = 5000.0 }
        var more = true
        while (more) {
            more = false
            for (t in w.def.techs) if (w.techAvailable(t)) { assertNull(w.research(t)); more = true }
        }
        Res.entries.forEach { w.state.resources[it] = 5000.0 }
    }

    private fun WorldEngine.first(type: String) = state.buildings.first { it.type == type }

    /** Put up a [type] wherever there's room (nearest the middle), or say why not. */
    private fun WorldEngine.place(type: String, angle: Double = 0.0): String? {
        val (x, y) = freeSpot(MoonData.building(type), angle) ?: return "no room"
        return build(type, x, y, angle)
    }

    /** A Solar Array's worth of steady power (a Fission Reactor), for tests that need the base running. */
    private fun WorldEngine.powered() = assertNull(place("fission"))

    /** Move the clock on until the transfer window between two worlds is open, and stays open a while. */
    private fun GameEngine.openWindow(a: String, b: String, forAtLeast: Double = 300.0) {
        while (!windowOpen(a, b) || windowChange(a, b) < forAtLeast) game.time += 120.0
    }

    private fun GameEngine.shutWindow(a: String, b: String) {
        while (windowOpen(a, b) || windowChange(a, b) < 200) game.time += 120.0
    }

    // ---- the basics, on the Moon ----

    @Test fun aNewGameIsAnEmptyPlotOnTheMoon() {
        val s = GameState.newGame()
        assertEquals(listOf("moon"), s.worlds.keys.toList())
        assertTrue(s.moon.buildings.isEmpty())
        assertEquals(MoonData.START_RADIUS, s.moon.radius, 1e-9)
        assertTrue(Research.entries.all { s.research.getValue(it) == GameState.START_RESEARCH })
    }

    @Test fun buildingNeedsResearchRoomAndMoney() {
        val g = GameEngine(GameState.newGame())
        val m = g.moon
        Research.entries.forEach { g.game.research[it] = 0.0 }
        assertNotNull(m.build("drill", 1.0, 0.0)) // not researched
        g.addResearch(Research.SPARKS, MoonData.tech("drill").cost.amount)
        assertNull(m.research(MoonData.tech("drill")))
        assertEquals(0.0, g.game.research.getValue(Research.SPARKS), 1e-9)
        assertNotNull(m.build("drill", 1.0, 0.0)) // no Sparks left
        g.addResearch(Research.SPARKS, 1 + MoonData.building("drill").cost.amount * (1 + BuildingType.BUILD_ESCALATION))
        assertNotNull(m.build("drill", 2.2, 0.0)) // sticks out of the 2.5 circle
        assertNull(m.build("drill", 1.0, 0.0))
        assertNotNull(m.build("drill", 1.5, 0.5)) // on top of the first
        assertEquals(65.0, m.state.resources.getValue(Res.REGOLITH), 1e-9) // 80 - 15
        // Anywhere in the circle, at any angle, is fine.
        assertNull(m.build("drill", -1.0, -1.0, 0.7))
    }

    @Test fun everyPriceIsOneKindOfResearch() {
        val costs = MoonData.buildings.map { it.cost } + MoonData.buildings.flatMap { it.stages } +
            Worlds.all.flatMap { w -> w.techs.map { it.cost } }
        costs.forEach { c -> assertTrue(c.research != null || c.amount == 0.0) }
    }

    @Test fun cheapEarlyPricesScaleLessThanBigOnes() {
        // A cheap early price goes up by well under half as much as a big one (in proportion).
        assertTrue(Pace.scale(10.0) / 10.0 - 1 < 0.5 * (Pace.scale(300.0) / 300.0 - 1))
        assertEquals(300.0 * Pace.LENGTH, Pace.scale(300.0), 1.0)
    }

    @Test fun solarSystemUpgradesHelpEveryWorldAndCostMoreEachLevel() {
        val g = rich()
        val u = SystemUpgrade.get("sys_auto")
        val mars = g.settle("mars")
        assertNotNull(g.buySystem(u)) // it's Mars's network research: Mars isn't finished yet
        mars.state.capstoneDone = true
        g.moon.state.capstoneDone = true
        val first = g.systemCost(u)!!.amount
        assertNull(g.buySystem(u))
        assertTrue(g.systemCost(u)!!.amount > first)
        assertEquals(1 + u.production, mars.globalBonus(), 1e-9)
        assertEquals(1 + u.production, g.moon.globalBonus(), 1e-9)
        val cargo = SystemUpgrade.get("sys_cargo")
        assertNull(g.buySystem(cargo))
        assertEquals(Worlds.CARGO_PER_TRIP * (1 + cargo.cargo), g.cargoPerTrip(), 1e-9)
    }

    @Test fun oneSubjectWorldsOnlyTakeTheirSubject() {
        for ((id, r) in listOf("mercury" to Research.SPARKS, "mars" to Research.BITS, "ceres" to Research.PROOFS)) {
            val def = Worlds.get(id)
            assertEquals(setOf(r), def.subjects)
            assertTrue(def.techs.all { it.cost.research == r })
            assertTrue(def.buildings.map(MoonData::building).all { def.costHere(it.cost).research in listOf(r, null) })
            assertTrue(def.buildings.map(MoonData::building).all { b -> b.stages.all { def.costHere(it).research == r } })
            assertTrue("$id has its own limits", def.limits.isNotEmpty())
        }
        // Each subject world's limits are different.
        val limits = listOf("mercury", "mars", "ceres").map { Worlds.get(it).limits.map(Limit::name).toSet() }
        assertEquals(3, limits.toSet().size)
        assertTrue(limits[0].intersect(limits[1]).isEmpty() && limits[1].intersect(limits[2]).isEmpty() && limits[0].intersect(limits[2]).isEmpty())
    }

    @Test fun everyWorldsTechsUnlockBuildingsItAllows() {
        for (def in Worlds.all) {
            for (t in def.techs) {
                t.unlocksBuilding?.let { assertTrue("${def.id}: ${t.id} unlocks $it", it in def.buildings) }
                t.requires.forEach { r -> assertTrue("${def.id}: ${t.id} needs $r", def.techs.any { it.id == r }) }
            }
            for (b in def.buildings) if (b != "lander") assertTrue("${def.id}: nothing unlocks $b", def.techs.any { it.unlocksBuilding == b })
            assertTrue(def.capstone in def.buildings)
        }
    }

    @Test fun upgradesCostMoreAndProduceMore() {
        val g = rich()
        val m = g.moon
        m.research(MoonData.tech("drill"))
        m.place("drill")
        val drill = m.first("drill")
        val c2 = m.upgradeCost(drill)!!
        assertNull(m.upgrade(drill))
        assertTrue(m.upgradeCost(drill)!!.amount > c2.amount)
        assertEquals(2, drill.level)
    }

    @Test fun levelThreeComesWithAChoiceOfTwo() {
        for (t in MoonData.buildings.filter { !it.isProject }) {
            for (lvl in Specs.LEVELS.filter { it <= t.maxLevel }) {
                val c = Specs.choices(t.id, lvl)
                assertEquals("${t.id} at level $lvl", 2, c.size)
                assertTrue("${t.id}: two the same", c[0] != c[1])
            }
            val ids = Specs.LEVELS.flatMap { Specs.choices(t.id, it) }.map { it.id }
            assertEquals("${t.id}: repeated ids", ids.size, ids.toSet().size)
        }
        assertTrue(MoonData.buildings.filter { it.isProject }.all { t -> Specs.LEVELS.all { Specs.choices(t.id, it).isEmpty() } })
    }

    @Test fun aSpecialisationChangesOnlyItsOwnBuilding() {
        val g = rich()
        val m = g.moon
        allTechs(m)
        m.place("drill")
        m.place("drill")
        val (a, b) = m.state.buildings.filter { it.type == "drill" }
        assertNull(m.upgrade(a))
        assertNull(m.upgrade(b))
        assertEquals(2, a.level)
        // Level 3 needs a pick, and only one of the two on offer.
        assertNotNull(m.upgrade(a))
        assertNotNull(m.upgrade(a, "arc_furnace")) // that's a smelter's
        assertEquals(2, a.level)
        assertNull(m.upgrade(a, "twin_augers"))
        assertNull(m.upgrade(b, "quiet_motor"))
        assertEquals(listOf("twin_augers"), a.specs)
        val plain = BuildingType.levelFactor(3) * (1 + m.typeBonus("drill")) * 0.6
        assertEquals(plain * 1.5, m.makes(a, Res.REGOLITH), 1e-9)
        assertEquals(plain, m.makes(b, Res.REGOLITH), 1e-9)
        assertEquals(m.powerUseOf(a) / 1.3 * 0.6, m.powerUseOf(b), 1e-9)
        // It's kept when the game is saved.
        val copy = GameState.fromJson(g.game.toJson())
        assertEquals(listOf("twin_augers"), copy.worlds.getValue("moon").buildings.first { it.id == a.id }.specs)
    }

    @Test fun levelTwoTakesComponentsAndLevelThreeARareMaterial() {
        val m = rich().moon
        allTechs(m)
        assertNull(m.place("drill"))
        val drill = m.first("drill")
        assertTrue(m.buildCost(MoonData.building("drill")).resources.keys.none { it == Res.COMPONENTS })
        assertTrue((m.upgradeCost(drill)!!.resources[Res.COMPONENTS] ?: 0.0) > 0)
        m.state.resources[Res.COMPONENTS] = 0.0
        assertNotNull(m.upgrade(drill))
        m.state.resources[Res.COMPONENTS] = 5000.0
        assertNull(m.upgrade(drill))
        // Bores are Extraction: level 3 takes titanium.
        val three = m.upgradeCost(drill)!!
        assertEquals(Res.TITANIUM, MoonData.building("drill").rare)
        assertTrue((three.resources[Res.TITANIUM] ?: 0.0) > 0)
        assertTrue(three.resources.keys.none { it == Res.LITHIUM || it == Res.PLATINUM })
        // Every category has its own rare material, and every building has one.
        assertEquals(setOf(Res.TITANIUM, Res.LITHIUM, Res.PLATINUM), Category.entries.map { it.rare }.toSet())
        for (t in MoonData.buildings.filter { !it.isProject }) assertTrue(t.id, t.rare.rarity == Rarity.RARE)
    }

    @Test fun anArgonTrapTriplesTheArgon() {
        val g = rich()
        val mars = g.settle("mars")
        allTechs(mars)
        mars.place("sabatier")
        val p = mars.first("sabatier")
        p.level = 2
        val fuel = mars.makes(p, Res.FUEL)
        val argon = mars.makes(p, Res.ARGON)
        assertNull(mars.upgrade(p, "argon_trap"))
        assertEquals(3, p.level)
        val grew = BuildingType.levelFactor(3) / BuildingType.levelFactor(2)
        assertEquals(fuel * grew, mars.makes(p, Res.FUEL), 1e-9)
        assertEquals(argon * grew * 3, mars.makes(p, Res.ARGON), 1e-9)
    }

    @Test fun theCircleGrowsWithExpansions() {
        val m = rich().moon
        assertNotNull(m.research(MoonData.tech("survey7"))) // needs Expansion I first
        assertNull(m.research(MoonData.tech("survey5")))
        assertEquals(3.5, m.state.radius, 1e-9)
        assertTrue(m.inBase(2.0, -2.0))
        assertFalse(m.inBase(3.0, -3.0))
        assertNull(m.research(MoonData.tech("survey7")))
        assertEquals(4.5, m.state.radius, 1e-9)
    }

    @Test fun footprintsCantOverlapOrStickOut() {
        val m = rich().moon
        allTechs(m)
        // Round footprints: a Solar Array is a circle of 0.5.
        assertNull(m.build("solar", 0.0, 0.0))
        val solar = m.first("solar")
        assertEquals(solar, m.buildingAt(0.3, 0.3))
        assertNull(m.buildingAt(0.4, 0.4))
        assertNotNull(m.build("drill", 0.8, 0.0)) // overlaps it (0.5 + 0.45 > 0.8)
        assertNull(m.build("drill", 1.0, 0.0))
        assertNotNull(m.build("solar", 0.0, -m.state.radius + 0.3)) // sticks out of the circle
        // A long building (the Mass Driver, 2.8 x 0.9) can be turned a quarter to fit.
        assertNotNull(m.build("mass_driver", 0.0, m.state.radius - 0.2)) // sticks out lying east-west
        assertNull(m.build("mass_driver", -3.0, 0.0, kotlin.math.PI / 2))
        val md = m.first("mass_driver")
        assertEquals(md, m.buildingAt(-3.0, 1.3))
        assertNull(m.buildingAt(-2.3, 0.0))
        // Moving it somewhere taken fails; somewhere free (and turned) works.
        assertNotNull(m.move(solar, 1.0, 0.0))
        assertNull(m.move(solar, 2.0, -2.0))
        assertEquals(2.0, m.first("solar").x, 1e-9)
    }

    @Test fun productionAndPower() {
        val g = rich()
        val m = g.moon
        m.state.resources[Res.REGOLITH] = 400.0
        listOf("drill", "solar", "smelt", "ice").forEach { m.research(MoonData.tech(it)) }
        assertNull(m.place("drill"))
        assertNull(m.place("smelter"))
        m.state.dayTime = Daylight.CYCLE_SECONDS / 4 // midday
        val before = m.state.resources.getValue(Res.METAL)
        g.tick(1.0, now)
        // No power at all yet: nothing runs.
        assertEquals(2, m.rates.switchedOff)
        repeat(2) { assertNull(m.place("solar")) }
        g.tick(1.0, now)
        assertEquals(0, m.rates.switchedOff) // two Solar Arrays cover the drill's 1.5 and the smelter's 4
        assertTrue(m.state.resources.getValue(Res.METAL) > before)
    }

    @Test fun buildingsGetAllTheirPowerOrNoneAndPriorityGoesFirst() {
        val g = rich()
        val m = g.moon
        m.state.resources[Res.REGOLITH] = 400.0
        listOf("drill", "solar", "smelt").forEach { assertNull(m.research(MoonData.tech(it))) }
        assertNull(m.place("smelter")) // 4 power
        assertNull(m.place("drill")) // 1.5 power
        assertNull(m.place("solar")) // 5 in full sun
        m.state.dayTime = Daylight.CYCLE_SECONDS / 4
        m.state.battery = 0.0
        m.first("solar").condition = 1.0
        val made = m.output(m.first("solar"))
        assertTrue(made in 4.0..5.4)
        g.tick(1.0, now)
        val smelter = m.first("smelter")
        val drill = m.first("drill")
        // The smelter (order 7) beats the drill (order 8) to the array's power; the drill gets none.
        assertTrue(m.isPowered(smelter))
        assertFalse(m.isPowered(drill))
        drill.priority = true
        m.state.battery = 0.0
        g.tick(1.0, now)
        assertTrue(m.isPowered(drill))
        assertFalse(m.isPowered(smelter)) // what's left isn't enough for the smelter
        assertEquals(1, m.rates.switchedOff)
    }

    @Test fun nightNeedsBatteries() {
        val g = rich()
        val m = g.moon
        m.state.resources[Res.REGOLITH] = 400.0
        listOf("drill", "solar", "smelt", "battery", "ice").forEach { m.research(MoonData.tech(it)) }
        assertNull(m.place("drill"))
        assertNull(m.place("solar"))
        m.state.dayTime = Daylight.CYCLE_SECONDS * 0.75 // middle of the night
        assertTrue(Daylight.isNight(m.state.dayTime))
        m.state.battery = 0.0
        g.tick(1.0, now)
        assertEquals(1, m.rates.switchedOff) // solar makes nothing at night
        assertNull(m.place("battery"))
        m.state.battery = 100.0
        g.tick(1.0, now)
        assertEquals(0, m.rates.switchedOff)
        assertTrue(m.state.battery < 100.0)
    }

    @Test fun storageCapsResources() {
        val g = rich()
        val m = g.moon
        listOf("drill", "solar").forEach { assertNull(m.research(MoonData.tech(it))) }
        assertNull(m.place("solar"))
        assertNull(m.place("drill"))
        m.state.dayTime = Daylight.CYCLE_SECONDS / 4
        m.state.resources[Res.REGOLITH] = m.storageCap() - 0.01
        g.tick(10.0, now)
        assertEquals(m.storageCap(), m.state.resources.getValue(Res.REGOLITH), 1e-9)
    }

    @Test fun overclockStacksToALimit() {
        val g = GameEngine(GameState.newGame())
        repeat(100) { g.addOverclock(now) }
        assertEquals(now + GameEngine.OVERCLOCK_MAX_MS, g.game.overclockUntil)
        assertTrue(g.overclocked(now + 1))
    }

    @Test fun aCrateEveryTenRightAnswersWithSomeOfEverything() {
        val g = GameEngine(GameState.newGame())
        repeat(9) { assertNull(g.countCorrect()) }
        val crate = g.countCorrect()!!
        assertTrue(listOf(Res.REGOLITH, Res.ICE, Res.WATER, Res.METAL).all { (crate[it] ?: 0.0) > 0 })
    }

    @Test fun labsSpeedUpTheirOwnWorldNotResearch() {
        val g = rich()
        val m = g.moon
        listOf("survey5", "depot", "survey7", "lab", "drill", "solar").forEach { assertNull(m.research(MoonData.tech(it))) }
        m.state.resources[Res.METAL] = 1000.0
        m.state.resources[Res.REGOLITH] = 1000.0
        assertNull(m.place("solar"))
        val before = m.globalBonus()
        assertNull(m.place("lab"))
        m.state.dayTime = Daylight.CYCLE_SECONDS / 4
        g.tick(0.1, now)
        assertEquals(before + 0.05, m.globalBonus(), 1e-9)
        // Research per answer never changes.
        assertEquals(10.0, g.earn(Research.PROOFS, 10.0), 1e-9)
    }

    @Test fun moveAndDemolish() {
        val m = rich().moon
        m.research(MoonData.tech("drill"))
        assertNull(m.build("drill", 1.0, 0.0))
        assertNull(m.move(m.first("drill"), -1.0, -1.0, 0.5))
        assertEquals(-1.0, m.first("drill").x, 1e-9)
        assertEquals(0.5, m.first("drill").angle, 1e-9)
        assertNull(m.demolish(m.first("drill")))
        assertTrue(m.state.buildings.isEmpty())
    }

    private fun q(tier: Tier = Tier.CORE, marks: Int = 0) = QuestionCard(
        "id", "p", "q?", emptyList(), -1, listOf("a"), null, false, tier = tier,
        points = List(marks) { com.scrollrevise.app.data.MarkPoint("p$it", listOf("k")) },
    )

    @Test fun rewardsFavourRealRevision() {
        val fresh = CardProgress()
        val due = CardProgress(box = 2, dueAt = now - 1)
        val notDue = CardProgress(box = 2, dueAt = now + 100_000)
        assertEquals(10, Rewards.forAnswer(q(), fresh, now, true))
        assertEquals(10, Rewards.forAnswer(q(), due, now, true))
        assertEquals(4, Rewards.forAnswer(q(), notDue, now, true))
        assertEquals(Rewards.WRONG, Rewards.forAnswer(q(), fresh, now, false))
        assertEquals(22, Rewards.forAnswer(q(Tier.STRETCH), fresh, now, true))
        assertEquals(Rewards.WRONG, Rewards.forMarks(q(marks = 3), fresh, now, 0))
        assertTrue(Rewards.forMarks(q(marks = 3), fresh, now, 3) > Rewards.forMarks(q(marks = 3), fresh, now, 1))
    }

    private fun mc() = QuestionCard("mc", "p", "q?", listOf("a", "b", "c", "d"), 0, emptyList(), null, false)

    @Test fun guessingEarnsNothing() {
        val fresh = CardProgress()
        // A wrong multiple choice answer is a failed guess: nothing. A real attempt at a typed one earns a little.
        assertEquals(0, Rewards.forAnswer(mc(), fresh, now, false))
        assertEquals(Rewards.WRONG, Rewards.forAnswer(q(), fresh, now, false))
        assertEquals(10, Rewards.forAnswer(mc(), fresh, now, true))
        // Multiple choice at about chance level (a quarter right) pays nothing until accuracy recovers.
        val chance = List(20) { it % 4 == 0 }
        assertTrue(Rewards.guessing(chance))
        assertEquals(0, Rewards.forAnswer(mc(), fresh, now, true, guessing = Rewards.guessing(chance)))
        // A student finding it hard (60% right) is not guessing; nor is anyone before there's enough to judge.
        assertFalse(Rewards.guessing(List(20) { it % 5 < 3 }))
        assertFalse(Rewards.guessing(List(5) { false }))
    }

    @Test fun aFreeSpotIsFoundUntilTheCircleIsFull() {
        val m = rich().moon
        m.research(MoonData.tech("drill"))
        Res.entries.forEach { m.state.resources[it] = 5000.0 }
        var n = 0
        while (m.place("drill") == null) n++
        // A 2.5 circle holds a handful of bores, no more.
        assertTrue("$n bores", n in 6..18)
        assertNull(m.freeSpot(MoonData.building("drill")))
        val drills = m.state.buildings
        for (a in drills) for (b in drills) if (a !== b) {
            assertFalse(Placement.overlaps(a.shape, a.x, a.y, a.angle, b.shape, b.x, b.y, b.angle))
        }
    }

    @Test fun onlyTheWorldsOwnBuildingsCanGoUp() {
        val g = rich()
        val mars = g.settle("mars")
        allTechs(mars)
        assertNotNull(mars.place("fission")) // no fission on Mars
        assertNotNull(mars.place("radiator")) // radiators are a Mercury thing
        assertNull(mars.place("fuel_cell"))
    }

    @Test fun maintenanceDronesFlyToTheMostWornBuildingAndMendItForMetal() {
        val g = rich()
        val m = g.moon
        allTechs(m)
        m.powered()
        assertNull(m.place("storage"))
        assertNull(m.place("drill"))
        assertNull(m.place("drone_bay"))
        assertEquals(1, m.state.drones.size) // a bay comes with one drone
        val d = m.state.drones.single()
        val bay = m.first("drone_bay")
        assertEquals(3, m.droneSlots(bay)) // 2 at level 1, plus 1 from Drone Swarms
        assertNull(m.buyDrone(bay))
        assertNull(m.buyDrone(bay))
        assertNotNull(m.buyDrone(bay)) // full
        while (m.state.drones.size > 1) m.state.drones.removeAt(1)
        // Only worn buildings get a visit, the most worn first.
        m.state.battery = m.batteryCap()
        g.tick(1.0, now)
        assertNull(d.target)
        val store = m.first("storage")
        val drill = m.first("drill")
        store.condition = 0.6
        drill.condition = 0.4
        g.tick(1.0, now)
        assertEquals(drill.id, d.target)
        assertEquals(false, m.pose(d)!!.working) // still flying there
        val metal = m.state.resources.getValue(Res.METAL)
        repeat(3600) { m.state.battery = m.batteryCap(); m.state.resources[Res.METAL] = 5000.0; g.tick(1.0, now) }
        assertTrue("drill ${drill.condition}", drill.condition > 0.9)
        assertTrue("then the store ${store.condition}", store.condition > 0.6)
        assertTrue(metal > 0)
    }

    @Test fun dronesStayHomeWhenTheirBayIsntWorking() {
        val g = rich()
        val m = g.moon
        allTechs(m)
        m.powered()
        assertNull(m.place("drill"))
        assertNull(m.place("drone_bay"))
        val d = m.state.drones.single()
        m.first("drill").condition = 0.3
        m.first("drone_bay").damaged = 100.0
        m.state.battery = m.batteryCap()
        g.tick(1.0, now)
        assertNull(d.target)
        m.first("drone_bay").damaged = 0.0
        m.state.battery = m.batteryCap()
        g.tick(1.0, now)
        g.tick(1.0, now)
        assertNotNull(d.target)
        assertTrue(d.t > 0)
        // Called home, it stays in until sent out again.
        m.recallDrones()
        g.tick(1.0, now)
        assertNull(d.target)
        assertEquals(1, m.dronesParked())
        m.sendDronesOut()
        g.tick(1.0, now)
        assertNotNull(d.target)
    }

    @Test fun fusionNeedsHelium() {
        val g = rich()
        val m = g.moon
        allTechs(m)
        m.state.resources[Res.HELIUM3] = 0.0
        assertNull(m.place("fusion"))
        repeat(3) { assertNull(m.place("ice_miner")) } // something to power (not Smelters: they give off helium-3)
        m.state.dayTime = Daylight.CYCLE_SECONDS * 0.75
        m.state.battery = 0.0
        g.tick(1.0, now)
        assertTrue(m.rates.powerMade < 1)
        m.state.resources[Res.HELIUM3] = 50.0
        m.state.battery = 0.0
        g.tick(1.0, now)
        assertTrue(m.rates.powerMade > 1)
        assertTrue(m.state.resources.getValue(Res.HELIUM3) < 50.0) // burned only what was needed
        assertTrue(m.state.resources.getValue(Res.HELIUM3) > 49.0)
    }

    @Test fun theMassDriverFinishesTheMoon() {
        val m = rich().moon
        allTechs(m)
        assertNull(m.place("mass_driver"))
        val md = m.first("mass_driver")
        assertEquals(Research.SPARKS, m.upgradeCost(md)!!.research) // stage 2 is Physics
        assertNull(m.upgrade(md))
        assertEquals(Research.BITS, m.upgradeCost(md)!!.research) // stage 3 is Computer Science
        assertFalse(m.state.capstoneDone)
        assertNull(m.upgrade(md))
        assertTrue(m.state.capstoneDone)
        assertNotNull(m.demolish(md))
    }

    // ---- other worlds, one at a time ----

    @Test fun worldsOpenOneAtATime() {
        val g = rich()
        val order = listOf("mercury", "venus", "mars", "ceres", "jupiter")
        assertTrue(order.none { g.isOpen(Worlds.get(it)) })
        g.moon.state.capstoneDone = true
        assertEquals(listOf("mercury"), order.filter { g.isOpen(Worlds.get(it)) })
        g.settle("mercury").state.capstoneDone = true
        assertEquals(listOf("mercury", "venus"), order.filter { g.isOpen(Worlds.get(it)) })
        g.settle("venus").state.capstoneDone = true
        assertEquals(listOf("mercury", "venus", "mars"), order.filter { g.isOpen(Worlds.get(it)) })
        // Ceres and the Jupiter system are coming soon: they never open in this version.
        g.settle("mars").state.capstoneDone = true
        g.settle("ceres").state.capstoneDone = true
        assertFalse(g.isOpen(Worlds.CERES))
        assertFalse(g.isOpen(Worlds.JUPITER))
        assertEquals(listOf("moon", "mercury", "venus", "mars"), Worlds.playable.map { it.id })
    }

    @Test fun aColonyRocketFoundsANewBaseAndBothKeepRunning() {
        val g = rich()
        val m = g.moon
        allTechs(m)
        m.state.capstoneDone = true
        val mercury = Worlds.MERCURY
        m.powered()
        assertNull(m.place("drill"))
        assertNotNull(g.foundProblem(mercury, m)) // no Launch Pad
        assertNull(m.place("launch_pad"))
        m.state.resources[Res.FUEL] = 10.0
        assertNotNull(g.found(mercury, m)) // not enough fuel
        m.state.resources[Res.FUEL] = 5000.0
        g.shutWindow("moon", "mercury")
        assertNotNull(g.found(mercury, m)) // the transfer window is shut
        g.openWindow("moon", "mercury")
        assertNull(g.found(mercury, m))
        assertNotNull(g.found(mercury, m)) // already on its way
        assertEquals(1, m.shipsInUse())
        val travel = Worlds.travelSeconds("moon", "mercury")
        repeat(travel.toInt() + 2) { g.tick(1.0, now) }
        assertTrue(g.founded("mercury"))
        assertEquals(0, m.shipsInUse())
        val me = g.world("mercury")
        assertTrue(me.state.buildings.isEmpty()) // a fresh plot
        assertTrue(me.state.resources.getValue(Res.METAL) >= 150.0) // half the metal came with it
        // Both run at once: the Moon keeps producing while you look at Mercury.
        g.game.active = "mercury"
        val moonBefore = m.state.resources.getValue(Res.REGOLITH)
        m.state.resources[Res.REGOLITH] = 0.0
        g.tick(10.0, now)
        assertTrue(m.state.resources.getValue(Res.REGOLITH) > 0.0)
        assertTrue(moonBefore >= 0.0)
    }

    @Test fun padRocketsTakeTurnsInTheOneBay() {
        val g = rich()
        val m = g.moon
        allTechs(m)
        val mars = g.settle("mars")
        allTechs(mars)
        assertNull(m.place("launch_pad"))
        assertNull(mars.place("landing_pad"))
        val pad = m.state.buildings.first { it.type == "launch_pad" }
        pad.level = 2
        assertEquals(1, PadShow.baysOf(pad)) // one bay, whatever the level
        assertNull(g.addRoute("moon", "mars", Res.METAL))
        assertNull(g.addRoute("moon", "mars", Res.WATER))
        // Both rockets set off together: the first rises out of the bay while the second waits its turn.
        val (r1, r2) = g.game.routes.sortedBy { it.id }
        r1.t = 2.0
        r2.t = 2.0
        var busy = PadShow.busy(g, m)
        assertEquals(1, busy.size)
        assertEquals("own${r1.id}", busy[0].key)
        assertEquals(PadShow.departure(2.0), busy[0].frame)
        // Once the first has gone, the second comes up.
        r1.t += PadShow.DEPART
        r2.t += PadShow.DEPART
        busy = PadShow.busy(g, m)
        assertEquals(1, busy.size)
        assertEquals("own${r2.id}", busy[0].key)
        assertEquals(PadShow.departure(2.0).rocketZ, busy[0].frame.rocketZ, 1e-9)
        // The landing on Mars has the bay to itself, doors opening and the lift rising to meet it.
        r1.t = g.routeTravel(r1) - 4.5
        r2.t = 0.0
        busy = PadShow.busy(g, mars)
        assertEquals(1, busy.size)
        assertEquals("visit${r1.id}", busy[0].key)
        assertTrue(busy[0].frame.doors > 0.99 && busy[0].frame.lift > PadShow.STOWED)
    }

    @Test fun cargoRoutesBurnFuelAndDeliver() {
        val g = rich()
        val m = g.moon
        allTechs(m)
        val mars = g.settle("mars")
        assertNotNull(g.addRoute("moon", "mars", Res.METAL)) // no rockets on the Moon
        assertNull(m.place("launch_pad"))
        assertTrue(g.addRoute("moon", "mars", Res.METAL)!!.contains("Landing Pad")) // nowhere for it to come down on Mars
        allTechs(mars)
        assertNull(mars.place("landing_pad"))
        assertNull(g.addRoute("moon", "mars", Res.METAL))
        assertNotNull(g.addRoute("moon", "mars", Res.WATER)) // the one rocket is busy
        m.state.resources[Res.FUEL] = 200.0
        m.state.resources[Res.METAL] = 500.0
        mars.state.resources[Res.METAL] = 0.0
        // Nothing launches while the Sun is between them.
        g.shutWindow("moon", "mars")
        g.tick(1.0, now)
        assertEquals(200.0, m.state.resources.getValue(Res.FUEL), 1e-6)
        assertNotNull(g.routeProblem(g.game.routes.single()))
        g.openWindow("moon", "mars")
        g.tick(1.0, now)
        // A full rocket burns more than an empty one.
        val fuel = Worlds.tripFuel("moon", "mars") + Worlds.cargoFuel("moon", "mars", Worlds.CARGO_PER_TRIP)
        assertTrue(fuel > Worlds.tripFuel("moon", "mars"))
        assertEquals(200.0 - fuel, m.state.resources.getValue(Res.FUEL), 1.0)
        assertEquals(500.0 - Worlds.CARGO_PER_TRIP, m.state.resources.getValue(Res.METAL), 1.0)
        repeat(Worlds.travelSeconds("moon", "mars").toInt() + 1) { g.tick(1.0, now) }
        assertEquals(Worlds.CARGO_PER_TRIP, mars.state.resources.getValue(Res.METAL), 1.0) // metal arrives whole
        // Without fuel for the next round trip, the rocket waits on the pad.
        m.state.resources[Res.FUEL] = 0.0
        repeat(Worlds.travelSeconds("moon", "mars").toInt() + 5) { g.tick(1.0, now) }
        assertNotNull(g.routeProblem(g.game.routes.single()))
    }

    @Test fun waterBoilsOffOnLongTrips() {
        val g = rich()
        val m = g.moon
        allTechs(m)
        val ce = g.settle("ceres")
        assertNull(m.place("launch_pad"))
        allTechs(ce)
        assertNull(ce.place("launch_pad")) // a Launch Pad takes landings too
        assertNull(g.addRoute("moon", "ceres", Res.WATER))
        m.state.resources[Res.FUEL] = 500.0
        m.state.resources[Res.WATER] = 120.0
        ce.state.resources[Res.WATER] = 0.0
        g.openWindow("moon", "ceres")
        // Watch the delivery itself (Ceres's own boil-off then takes over).
        val r = g.game.routes.single()
        g.tick(1.0, now)
        val carried = r.carrying
        assertEquals(carried * (1 - 2 * Worlds.TRANSIT_LOSS), g.delivered(r, carried), 1e-9) // two steps: 20% lost
    }

    @Test fun windowsOpenALittleOverHalfTheTime() {
        for ((a, b) in listOf("moon" to "mercury", "moon" to "mars", "mars" to "ceres", "ceres" to "jupiter")) {
            var open = 0
            val n = 20000
            for (i in 0 until n) if (Worlds.windowOpen(a, b, i * 37.0)) open++
            assertTrue("$a–$b open ${open.toDouble() / n}", open.toDouble() / n in 0.5..0.66)
        }
    }

    @Test fun beamsLoseMoreTheFurtherTheyGo() {
        assertTrue(Worlds.beamEfficiency("mercury", "moon") > Worlds.beamEfficiency("mercury", "mars"))
        assertTrue(Worlds.beamEfficiency("mercury", "mars") > Worlds.beamEfficiency("mercury", "jupiter"))
        assertEquals(0.2, Worlds.beamEfficiency("mercury", "jupiter"), 1e-9)
    }

    @Test fun powerBeamsFromMercuryToMars() {
        val g = rich()
        val me = g.settle("mercury")
        val mars = g.settle("mars")
        allTechs(me)
        allTechs(mars)
        assertNull(me.place("transmitter"))
        repeat(3) { i -> assertNull(me.place("solar")) }
        assertNull(mars.place("receiver"))
        val tx = me.first("transmitter")
        val rx = mars.first("receiver")
        assertNull(g.addBeam("mercury", tx, "mars", rx))
        assertNotNull(g.addBeam("mercury", tx, "mars", rx))
        g.openWindow("mercury", "mars", 100.0)
        me.state.dayTime = Worlds.MERCURY.light.cycleSeconds / 4
        g.tick(1.0, now)
        g.tick(1.0, now)
        assertTrue(me.isPowered(tx))
        val sent = me.demand(tx)
        assertEquals(20.0, sent, 1e-6)
        assertEquals(sent * g.beamEfficiency("mercury", "mars"), mars.output(rx), 1e-6)
        assertTrue(mars.rates.powerMade >= sent * g.beamEfficiency("mercury", "mars") - 1e-6)
        // Power that leaves Mercury doesn't heat it.
        assertEquals(0.0, me.workHeat(), 1e-9)
        // When the Sun gets between them, the beam stops: Mars is on its own.
        g.shutWindow("mercury", "mars")
        g.tick(1.0, now)
        g.tick(1.0, now)
        assertEquals(0.0, mars.output(rx), 1e-9)
        assertEquals(0.0, me.demand(tx), 1e-9)
    }

    private fun firstStorm() = generateSequence(0.0) { it + 1 }.first { Worlds.MARS.inStorm(it) }

    @Test fun stormsComeAboutAsOftenAsBeforeButNotLikeClockwork() {
        val def = Worlds.MARS
        val starts = ArrayList<Double>()
        var age = 0.0
        var was = false
        while (age < 200 * def.stormEvery) {
            val now = def.inStorm(age)
            if (now && !was) starts += age
            was = now
            age += 5
        }
        val gaps = starts.zipWithNext { a, b -> b - a }
        assertEquals(def.stormEvery, gaps.average(), def.stormEvery * 0.08)
        assertTrue(gaps.max() - gaps.min() > def.stormEvery * 0.5)
        // The forecast agrees with what happens.
        assertEquals(100.0, def.nextStormIn(starts[3] - 100), 5.0)
        assertEquals(0.0, def.nextStormIn(starts[3] + 1), 1e-9)
    }

    @Test fun aStormFrontCatchesDronesOutAndOpenArrays() {
        val g = rich()
        val mars = g.settle("mars")
        allTechs(mars)
        assertNull(mars.place("solar"))
        assertNull(mars.place("solar"))
        assertNull(mars.place("fuel_cell"))
        assertNull(mars.place("drone_bay"))
        val bay = mars.first("drone_bay")
        while (mars.state.drones.size < 2) assertNull(mars.buyDrone(bay))
        while (mars.state.drones.size > 2) mars.state.drones.removeAt(2)
        val (out, parked) = mars.state.drones
        // Two worn arrays: both drones go out to them.
        mars.state.buildings.filter { it.type == "solar" }.forEach { it.condition = 0.3 }
        mars.state.age = 10.0
        repeat(2) { mars.state.battery = mars.batteryCap(); g.tick(1.0, now) }
        assertEquals(2, mars.dronesOut())
        // Just before the front arrives: fold the arrays and call the drones home.
        mars.state.age = firstStorm() - 60
        mars.setFolded(true)
        mars.recallDrones()
        // ...but one is sent straight back out.
        mars.state.buildings.filter { it.type == "solar" }.forEach { it.condition = 1.0 }
        mars.first("fuel_cell").condition = 0.3
        parked.recalled = true
        out.recalled = false
        repeat(70) { Res.entries.forEach { r -> mars.state.resources[r] = 5000.0 }; mars.state.battery = mars.batteryCap(); g.tick(1.0, now) }
        assertTrue(Worlds.MARS.inStorm(mars.state.age))
        assertEquals(1.0, mars.state.fold, 1e-9)
        assertTrue(mars.state.buildings.filter { it.type == "solar" }.all { it.condition > 0.99 })
        assertEquals(0.0, mars.output(mars.first("solar")), 1e-9) // folded: no power
        assertTrue(out.hurt > 0)
        assertEquals(0.0, parked.hurt, 1e-9)
        assertEquals(1, mars.stormNews!!.drones)
        assertEquals(0, mars.stormNews!!.arrays)
        mars.sendDronesOut()
        assertEquals(0, mars.dronesParked())

        // Left open, the next front scours the arrays.
        mars.setFolded(false)
        mars.state.fold = 0.0
        val end = mars.state.age + Storms.leftIn(Worlds.MARS, mars.state.age)
        mars.state.age = end + 1
        mars.state.age += Worlds.MARS.nextStormIn(mars.state.age) - 2
        repeat(4) { g.tick(1.0, now) }
        assertEquals(mars.state.buildings.count { it.type == "solar" }, mars.stormNews!!.arrays)
        assertTrue(mars.state.buildings.filter { it.type == "solar" }.all { it.condition < 1 - GameEngine.STORM_SCOUR * 0.9 })
    }

    @Test fun marsDustStormsCutSolar() {
        val g = rich()
        val mars = g.settle("mars")
        allTechs(mars)
        mars.state.techs -= "ma_dust"
        assertNull(mars.place("solar"))
        val p = mars.first("solar")
        mars.state.dayTime = Worlds.MARS.light.cycleSeconds / 4
        mars.state.age = 10.0
        val clear = mars.output(p)
        val stormAge = firstStorm() + 10
        mars.state.age = stormAge
        assertTrue(Worlds.MARS.inStorm(mars.state.age))
        assertEquals(clear * Worlds.MARS.stormSolar, mars.output(p), 1e-9)
        // Storms come round on the world's own clock, so they really happen.
        mars.state.age = 0.0
        var stormy = 0
        repeat(2000) { g.tick(1.0, now); if (Worlds.MARS.inStorm(mars.state.age)) stormy++ }
        assertTrue(stormy in 250..460)
        mars.state.techs += "ma_dust"
        mars.state.dayTime = Worlds.MARS.light.cycleSeconds / 4
        mars.state.age = stormAge
        assertEquals(clear * 0.4, mars.output(p), 1e-9)
    }

    @Test fun theDataCoreCompilesOnlyWithPower() {
        val g = rich()
        val mars = g.settle("mars")
        allTechs(mars)
        assertNull(mars.place("data_core"))
        val core = mars.first("data_core")
        assertNotNull(mars.upgrade(core)) // still compiling stage 1
        // No power: it can't compile.
        mars.state.battery = 0.0
        mars.state.dayTime = Worlds.MARS.light.cycleSeconds * 0.75
        repeat(50) { g.tick(1.0, now) }
        assertTrue(mars.state.projectCompute < 25)
        // Fuel cells burning water keep it running.
        assertNull(mars.place("fuel_cell"))
        assertNull(mars.place("fuel_cell"))
        repeat(Worlds.MARS.light.cycleSeconds.toInt()) { mars.state.resources[Res.WATER] = 5000.0; g.tick(1.0, now) }
        assertTrue(mars.state.projectCompute > 0)
        repeat(1000) { mars.state.resources[Res.WATER] = 5000.0; g.tick(1.0, now) }
        assertEquals(0.0, mars.computeLeft(core), 1e-9)
        Res.entries.forEach { mars.state.resources[it] = 5000.0 }
        assertNull(mars.upgrade(core))
        assertEquals(0.0, mars.state.projectCompute, 1e-9)
    }

    // ---- Mercury's heat ----

    @Test fun mercuryOverheatsWithoutRadiators() {
        val g = rich()
        val me = g.settle("mercury")
        allTechs(me)
        repeat(3) { i -> assertNull(me.place("solar")) }
        repeat(6) { i -> assertNull(me.place("smelter")) }
        me.state.dayTime = 100.0
        repeat(60) { Res.entries.forEach { me.state.resources[it] = 3000.0 }; g.tick(1.0, now) }
        assertEquals(me.heatBuffer(), me.state.heat, 1e-6)
        assertTrue(me.rates.speed < 1.0)
        assertTrue(me.overheated())
        // Enough radiators shed it all, and the base gets back to full speed.
        repeat(4) { assertNull(me.place("radiator")) }
        repeat(120) { Res.entries.forEach { me.state.resources[it] = 3000.0 }; g.tick(1.0, now) }
        assertEquals(1.0, me.rates.speed, 1e-9)
        assertTrue(me.state.heat < me.heatBuffer())
    }

    @Test fun mercurySlowsDownRatherThanStopping() {
        val g = rich()
        val me = g.settle("mercury")
        allTechs(me)
        repeat(3) { i -> assertNull(me.place("solar")) }
        repeat(6) { i -> assertNull(me.place("smelter")) }
        me.state.dayTime = 100.0
        me.state.heat = me.heatBuffer()
        me.state.resources[Res.METAL] = 0.0
        me.state.resources[Res.REGOLITH] = 3000.0
        g.tick(1.0, now)
        val speed = me.rates.speed
        assertTrue(speed >= Worlds.MERCURY.heat!!.minSpeed - 1e-9 && speed < 1.0)
        assertTrue(me.state.resources.getValue(Res.METAL) > 0) // still making something
    }

    // ---- Ceres: boil-off and meteors ----

    @Test fun ceresBoilsOffWhatIsntInAVault() {
        val g = rich()
        val ce = g.settle("ceres")
        ce.state.resources[Res.WATER] = 1000.0
        ce.state.resources[Res.METAL] = 1000.0
        repeat(300) { g.tick(1.0, now) }
        assertEquals(500.0, ce.state.resources.getValue(Res.WATER), 2.0) // one half-life
        assertEquals(1000.0, ce.state.resources.getValue(Res.METAL), 1e-6) // metal doesn't boil
        // A vault keeps 150 safe; the rest still halves.
        allTechs(ce)
        ce.state.techs -= listOf("ce_shade", "ce_halflife")
        assertNull(ce.place("cryo_vault"))
        ce.state.resources[Res.WATER] = 1000.0
        repeat(300) { g.tick(1.0, now) }
        assertEquals(150.0 + 850.0 / 2, ce.state.resources.getValue(Res.WATER), 3.0)
        // Shaded Tanks double the half-life.
        ce.state.techs += "ce_shade"
        assertEquals(600.0, ce.halfLife()!!, 1e-9)
    }

    @Test fun turretChancesCombine() {
        val g = rich()
        val ce = g.settle("ceres")
        allTechs(ce)
        ce.state.techs -= "ce_tracking"
        ce.powered()
        assertNull(ce.place("defence"))
        g.tick(0.1, now)
        assertEquals(0.5, ce.defenceChance(), 1e-9)
        assertNull(ce.place("defence"))
        g.tick(0.1, now)
        assertEquals(0.75, ce.defenceChance(), 1e-9) // 1 - 0.5 x 0.5
        ce.state.techs += "ce_tracking"
        assertEquals(1 - 0.35 * 0.35, ce.defenceChance(), 1e-9)
    }

    private fun throughAShower(g: GameEngine, ce: WorldEngine) {
        val im = Worlds.CERES.impacts!!
        ce.state.age = im.everySeconds - im.showerSeconds - 1
        repeat(im.showerSeconds.toInt() + 2) { ce.state.battery = ce.batteryCap(); g.tick(1.0, now) }
    }

    @Test fun meteorsKnockBuildingsOutUntilRepaired() {
        val g = rich()
        val ce = g.settle("ceres")
        allTechs(ce)
        ce.state.techs -= "ce_repair"
        repeat(5) { assertNull(ce.place("storage")) }
        repeat(5) { assertNull(ce.place("drill")) }
        var hits = 0
        repeat(5) { throughAShower(g, ce); hits = ce.state.hits }
        assertTrue("rocks hit with no defences", hits > 0)
        assertEquals(0, ce.state.stopped)
        val knocked = ce.state.buildings.firstOrNull { it.damaged > 0 } ?: run {
            // Everything's been repaired already: knock one out by hand to check the rest.
            ce.first("drill").also { it.damaged = 100.0 }
        }
        assertFalse(ce.isWorking(knocked))
        assertEquals(0.0, ce.demand(knocked), 1e-9)
        assertNull(ce.repairNow(knocked))
        assertTrue(ce.isWorking(knocked) || !ce.isPowered(knocked))
        assertEquals(0.0, knocked.damaged, 1e-9)
        // Repairs happen on their own, too.
        knocked.damaged = 10.0
        repeat(11) { g.tick(1.0, now) }
        assertEquals(0.0, knocked.damaged, 1e-9)
    }

    @Test fun defencesShootRocksDownForMetal() {
        val g = rich()
        val ce = g.settle("ceres")
        allTechs(ce)
        repeat(5) { assertNull(ce.place("storage")) }
        assertNull(ce.place("defence"))
        assertNull(ce.place("defence"))
        ce.state.resources[Res.METAL] = 0.0
        repeat(6) { throughAShower(g, ce) }
        assertTrue(ce.state.stopped > ce.state.hits) // 88% are stopped
        assertTrue(ce.state.resources.getValue(Res.METAL) > 0)
    }

    // ---- the Dyson swarm ----

    private fun swarmReady(): GameEngine {
        val g = rich()
        val m = g.moon
        allTechs(m)
        repeat(3) { m.powered() }
        m.place("mass_driver")
        val md = m.first("mass_driver")
        m.upgrade(md)
        m.upgrade(md)
        assertTrue(m.state.capstoneDone)
        return g
    }

    private fun relay(job: RelayJob) = MoonData.project("relay").stages.first { it.job == job }

    @Test fun theRelaysOpenOnceTheMassDriverIsUpAndGoUpInOrder() {
        val g = swarmReady()
        val m = g.moon
        assertEquals("relay", g.currentProject()!!.id)
        val tracker = relay(RelayJob.ASTEROIDS)
        // The Asteroid Tracker first, then the Transfer Relay, then the Weather Relay.
        assertEquals(listOf(RelayJob.ASTEROIDS, RelayJob.TRANSFER, RelayJob.WEATHER), g.stagesLeft().map { it.job })
        assertEquals(tracker, g.nextStage())
        Res.entries.forEach { m.state.resources[it] = 5000.0 }
        assertTrue(g.startStage(relay(RelayJob.TRANSFER))!!.contains("comes first"))
        assertNull(g.startStage(tracker)) // no other world's great project needed: just the Mass Driver
        assertNotNull(g.startStage(tracker)) // already under way
        var seconds = 0
        while (g.game.stagesDone("relay") == 0 && seconds < 10_000) {
            Res.entries.forEach { m.state.resources[it] = 5000.0 }
            m.state.battery = m.batteryCap()
            g.tick(1.0, now)
            seconds++
        }
        assertEquals(1, g.game.stagesDone("relay"))
        assertTrue(g.game.hasRelay(RelayJob.ASTEROIDS))
        assertEquals(tracker.launches, g.game.launchesTotal)
        assertTrue(seconds <= tracker.launches * MoonData.LAUNCH_SECONDS + 5)
        assertEquals(relay(RelayJob.TRANSFER), g.nextStage())
        assertTrue(g.startStage(relay(RelayJob.WEATHER))!!.contains("comes first"))
        assertNull(g.startStage(relay(RelayJob.TRANSFER)))
    }

    @Test fun theRelaysStayShutUntilTheMassDriverIsFinished() {
        val g = rich()
        val m = g.moon
        allTechs(m)
        assertNull(m.place("mass_driver"))
        Res.entries.forEach { m.state.resources[it] = 5000.0 }
        assertFalse(g.projectOpen())
        assertTrue(g.startStage(relay(RelayJob.ASTEROIDS))!!.contains("Mass Driver"))
    }

    @Test fun eachRelayDoesItsOwnJobAndNeedsAnotherWorld() {
        val stages = MoonData.project("relay").stages
        assertEquals(3, stages.size)
        assertEquals(RelayJob.entries.toSet(), stages.mapNotNull { it.job }.toSet())
        // Carbon, silicon and argon each come from just one world, and each relay needs one of them.
        assertEquals("venus", Worlds.onlyMadeOn(Res.CARBON)?.id)
        assertEquals("mercury", Worlds.onlyMadeOn(Res.SILICON)?.id)
        assertEquals("mars", Worlds.onlyMadeOn(Res.ARGON)?.id)
        assertEquals(listOf("mercury", "venus", "mars"), stages.map { s -> s.payload.keys.firstNotNullOf { Worlds.onlyMadeOn(it)?.id } })
        // ...and is paid for in that world's subject.
        assertEquals(listOf(Research.SPARKS, Research.PROOFS, Research.BITS), stages.map { it.cost.research })
        assertTrue(Worlds.MOON.buildings.none { (MoonData.building(it).produces[Res.SILICON] ?: 0.0) > 0 })
    }

    @Test fun aRelayWaitsOnTheMoonForWhatAnotherWorldMakes() {
        val g = swarmReady()
        val m = g.moon
        g.game.stagesBuilt += relay(RelayJob.ASTEROIDS).id // the Tracker's up: the Transfer Relay is next
        val stage = relay(RelayJob.TRANSFER)
        assertTrue(Res.CARBON in stage.payload)
        Res.entries.forEach { m.state.resources[it] = 5000.0 }
        assertNull(g.startStage(stage))
        Res.entries.forEach { m.state.resources[it] = 5000.0 }
        m.state.resources[Res.CARBON] = 0.0
        repeat(120) {
            m.state.battery = m.batteryCap()
            g.tick(1.0, now)
        }
        assertEquals(0, g.game.projectLaunches)
        assertTrue(g.launchProblem()!!.contains("Venus makes carbon"))
        // Shipped in from Venus, it goes up.
        m.state.resources[Res.CARBON] = 500.0
        repeat(120) {
            m.state.battery = m.batteryCap()
            g.tick(1.0, now)
        }
        assertTrue(g.game.projectLaunches > 0)
    }

    // ---- the Asteroid Tracker and mining ----

    /** A rich game with the Tracker up, its first asteroid passing, and a Launch Pad (and fuel) on the Moon. */
    private fun withAsteroid(): Pair<GameEngine, Asteroid> {
        val g = rich()
        g.game.stagesBuilt += relay(RelayJob.ASTEROIDS).id
        var t = 0
        while (g.asteroidsNow().isEmpty() && t < 3600) { g.tick(1.0, now); t++ }
        val m = g.moon
        allTechs(m)
        assertNull(m.place("launch_pad"))
        m.state.resources[Res.FUEL] = 5000.0
        return g to g.asteroidsNow().single()
    }

    /** Send a rocket from the Moon to [a] and wait until it's there. */
    private fun GameEngine.reach(a: Asteroid): AsteroidRun {
        assertNull(sendRocket(a, moon))
        val run = runFor(a)!!
        repeat(run.travel.toInt() + 2) { tick(1.0, now) }
        assertEquals(RunState.WAITING, run.state)
        return run
    }

    @Test fun asteroidsAppearOnceTheTrackerIsUpAndAnyWorldCanSendARocket() {
        val g = rich()
        repeat(4 * 3600) { g.tick(1.0, now) }
        assertTrue(g.game.asteroids.isEmpty()) // nobody watching
        g.game.stagesBuilt += relay(RelayJob.ASTEROIDS).id
        var t = 0
        while (g.asteroidsNow().isEmpty() && t < 3600) { g.tick(1.0, now); t++ }
        assertEquals(GameEngine.FIRST_ASTEROID_SECONDS, t.toDouble(), 2.0)
        val a = g.asteroidsNow().single()
        assertFalse(g.kindKnown(a)) // only once a rocket gets there
        val m = g.moon
        assertNotNull(g.sendProblem(a, m)) // no Launch Pad
        allTechs(m)
        assertNull(m.place("launch_pad"))
        m.state.resources[Res.FUEL] = 0.0
        assertTrue(g.sendProblem(a, m)!!.contains("fuel"))
        m.state.resources[Res.FUEL] = 5000.0
        // A world further from where it passes takes longer (and burns more) to get there.
        val mars = g.settle("mars")
        val near = if (abs(Worlds.ringOf("moon") - a.ring) < abs(Worlds.ringOf("mars") - a.ring)) "moon" else "mars"
        val far = if (near == "moon") "mars" else "moon"
        assertTrue(g.asteroidTravel(a, near) <= g.asteroidTravel(a, far))
        assertTrue(g.asteroidFuel(a, near) <= g.asteroidFuel(a, far))
        val free = m.freeShips()
        assertNull(g.sendRocket(a, m))
        assertEquals(free - 1, m.freeShips())
        assertTrue(g.asteroidsNow().isEmpty()) // it's taken
        assertNotNull(g.sendRocket(a, mars))
        // The rocket gets there and waits, however long you take.
        val run = g.runFor(a)!!
        assertEquals(RunState.OUT, run.state)
        repeat(run.travel.toInt() + 2) { g.tick(1.0, now) }
        assertEquals(RunState.WAITING, run.state)
        repeat(3 * 3600) { g.tick(1.0, now) }
        assertEquals(listOf(run), g.waitingRuns())
    }

    @Test fun anAsteroidTooFarAwayIsGoneBeforeARocketGetsThere() {
        val g = rich()
        g.game.stagesBuilt += relay(RelayJob.ASTEROIDS).id
        val m = g.moon
        allTechs(m)
        assertNull(m.place("launch_pad"))
        val a = Asteroid(g.game.newId(), "Test", g.game.time, g.game.time + 100, ring = 3.5, angle = 0.0,
            kind = AsteroidKind.PHYSICOID, size = 1.0)
        g.game.asteroids += a
        assertTrue(g.sendProblem(a, m)!!.contains("gone before"))
    }

    @Test fun threeRightAnswersBreakItOpenAndItsLootGoesHome() {
        val (g, a) = withAsteroid()
        val m = g.moon
        val run = g.reach(a)
        val inside = g.asteroidLoot(run)
        // Plenty of the basics, maybe a rare, and a little of its kind's epic (only from asteroids).
        assertTrue(inside.getValue(Res.REGOLITH) > 100)
        assertTrue(inside.getValue(run.kind.epic) in 1.0..3.0)
        assertTrue(inside.keys.filter { it.rarity == Rarity.EPIC } == listOf(run.kind.epic))
        assertTrue(inside.keys.count { it.rarity == Rarity.RARE } <= 1)
        assertEquals(inside, g.asteroidLoot(run)) // the same every time
        Res.entries.forEach { m.state.resources[it] = 0.0 }
        val before = m.state.resources.toMap()
        val got = g.mine(run.id, allRight = true)!!
        for ((r, n) in got) assertEquals(n, m.state.resources.getValue(r) - before.getValue(r), 1e-6)
        assertEquals(inside.getValue(run.kind.epic), got.getValue(run.kind.epic), 1e-9)
        assertEquals(1, g.game.asteroidsMined)
        assertEquals(RunState.HOME, run.state)
        assertNull(g.mine(run.id, allRight = true)) // once only
        // The rocket flies home and is free again.
        val free = m.freeShips()
        repeat(run.travel.toInt() + 2) { g.tick(1.0, now) }
        assertTrue(g.game.asteroidRuns.isEmpty())
        assertEquals(free + 1, m.freeShips())
    }

    @Test fun oneWrongAnswerAndItGetsAwayWithNothing() {
        val (g, a) = withAsteroid()
        val m = g.moon
        val run = g.reach(a)
        val before = m.state.resources.toMap()
        assertNull(g.mine(run.id, allRight = false))
        assertEquals(before, m.state.resources.toMap())
        assertEquals(1, g.game.asteroidsEscaped)
        assertEquals(0, g.game.asteroidsMined)
        assertEquals(RunState.HOME, run.state)
    }

    @Test fun eachKindOfAsteroidIsInItsOwnSubjectAndHoldsItsOwnEpic() {
        assertEquals(Research.PROOFS, AsteroidKind.MATHSTEROID.research)
        assertEquals(Research.SPARKS, AsteroidKind.PHYSICOID.research)
        assertEquals(Research.BITS, AsteroidKind.COMPUTOID.research)
        assertEquals(setOf(Res.AXIOMITE, Res.QUANTIUM, Res.LOGICITE), AsteroidKind.entries.map { it.epic }.toSet())
        assertTrue(AsteroidKind.entries.all { it.epic.rarity == Rarity.EPIC })
        // Rares are three worlds' own materials and three made slowly anywhere; epics are only ever found in asteroids.
        assertEquals(setOf(Res.CARBON, Res.SILICON, Res.ARGON, Res.TITANIUM, Res.LITHIUM, Res.PLATINUM),
            Res.entries.filter { it.rarity == Rarity.RARE }.toSet())
        for (r in listOf(Res.TITANIUM, Res.LITHIUM, Res.PLATINUM)) assertNull(Worlds.onlyMadeOn(r))
        for (e in Res.entries.filter { it.rarity == Rarity.EPIC }) {
            assertTrue(MoonData.buildings.none { (it.produces[e] ?: 0.0) > 0 })
        }
    }

    @Test fun theUpgradedTrackerShowsKindsAndSpotsMoreOften() {
        val (g, a) = withAsteroid()
        val m = g.moon
        assertFalse(g.kindKnown(a))
        val epic = GameEngine.RELAY_UPGRADES.getValue("asteroid_tracker")
        m.state.resources[epic] = 0.0
        assertNotNull(g.upgradeRelay("asteroid_tracker")) // no epic yet
        m.state.resources[epic] = GameEngine.RELAY_UPGRADE_EPIC
        assertNull(g.upgradeRelay("asteroid_tracker"))
        assertEquals(0.0, m.state.resources.getValue(epic), 1e-9)
        assertTrue(g.kindKnown(a))
        assertNotNull(g.upgradeRelay("asteroid_tracker")) // once
        assertNotNull(g.upgradeRelay("weather_relay")) // not launched yet
        // Every relay is upgraded with a different epic.
        assertEquals(3, GameEngine.RELAY_UPGRADES.values.toSet().size)
        // Twice as many asteroids, give or take.
        val spotted = g.game.asteroidsSpotted
        repeat(12 * 3600) { g.tick(1.0, now) }
        assertTrue(g.game.asteroidsSpotted - spotted >= 12 * 3600 / 2100)
    }

    @Test fun theUpgradedWeatherRelayWarnsTwiceAsEarly() {
        val g = rich()
        assertEquals(GameEngine.WARN_SECONDS, g.warnSeconds(), 1e-9)
        g.game.stagesBuilt += "weather_relay"
        g.game.relayUpgrades += "weather_relay"
        assertEquals(2 * GameEngine.WARN_SECONDS, g.warnSeconds(), 1e-9)
    }

    // ---- epic materials: every building's final level ----

    @Test fun aBuildingsFinalLevelTakesEpicMaterialAndBringsItsAbility() {
        val g = rich()
        val m = g.moon
        allTechs(m)
        assertNull(m.place("drill"))
        val drill = m.first("drill")
        val type = MoonData.building("drill")
        while (drill.level + 1 < type.maxLevel) {
            assertFalse(m.isFinalStep(drill))
            Res.entries.forEach { m.state.resources[it] = 5000.0 }
            assertTrue(m.upgradeCost(drill)!!.resources.keys.none { it.rarity == Rarity.EPIC })
            assertNull(m.upgrade(drill, Specs.choices("drill", drill.level + 1).firstOrNull()?.id))
        }
        assertTrue(m.isFinalStep(drill))
        val cost = m.upgradeCost(drill)!!
        val epic = cost.research!!.epic
        assertEquals(GameEngine.FINAL_EPIC, cost.resources.getValue(epic), 1e-9)
        Res.entries.forEach { m.state.resources[it] = 5000.0 }
        m.state.resources[epic] = 0.0
        val pick = Specs.choices("drill", drill.level + 1).firstOrNull()?.id
        assertNotNull(m.upgrade(drill, pick)) // no epic
        m.state.resources[epic] = GameEngine.FINAL_EPIC
        assertNull(m.upgrade(drill, pick))
        assertEquals(type.maxLevel, drill.level)
        assertTrue(Specs.FINAL in drill.specs)
        assertNotNull(Specs.final("drill"))
    }

    @Test fun everyBuildingThatLevelsUpHasAFinalAbility() {
        for (t in MoonData.buildings) if (!t.isProject && t.maxLevel > 1) assertNotNull(t.id, Specs.final(t.id))
    }

    // ---- the Transfer Relay ----

    @Test fun throughTheTransferRelayIsAlwaysFurtherThanDirect() {
        val ids = Worlds.all.map { it.id }
        for (a in ids) for (b in ids) if (a != b) {
            assertTrue("$a to $b", Worlds.viaRelaySteps(a, b) >= Worlds.gap(a, b) + 1)
        }
        // Inner worlds are nearer the relay.
        assertTrue(Worlds.relaySteps("mercury") < Worlds.relaySteps("venus"))
        assertTrue(Worlds.relaySteps("moon") < Worlds.relaySteps("mars"))
    }

    @Test fun cargoGoesByTheTransferRelayWhenTheWindowIsShutButCostsMore() {
        val g = rich()
        val m = g.moon
        allTechs(m)
        assertNull(m.place("launch_pad"))
        val mars = g.settle("mars")
        allTechs(mars)
        assertNull(mars.place("landing_pad"))
        assertNull(g.addRoute("moon", "mars", Res.METAL))
        val r = g.game.routes.single()
        g.shutWindow("moon", "mars")
        m.state.resources[Res.FUEL] = 5000.0
        m.state.resources[Res.METAL] = 500.0
        g.tick(1.0, now)
        assertEquals(0.0, r.t, 1e-9) // waits for the window
        r.viaRelay = true
        g.tick(1.0, now)
        assertEquals(0.0, r.t, 1e-9) // no relay up yet
        assertTrue(g.routeProblem(r)!!.contains("window"))
        g.game.stagesBuilt += relay(RelayJob.TRANSFER).id
        val fuelBefore = m.state.resources.getValue(Res.FUEL)
        mars.state.resources[Res.METAL] = 0.0
        g.tick(1.0, now)
        assertTrue(r.t > 0)
        assertTrue(r.relayTrip)
        val burned = fuelBefore - m.state.resources.getValue(Res.FUEL)
        val direct = (Worlds.tripFuel("moon", "mars") + Worlds.cargoFuel("moon", "mars", r.carrying)) * g.fuelFactor()
        assertTrue(burned > direct * 2)
        val travel = g.routeTravel(r)
        assertEquals(Worlds.travelFor(Worlds.viaRelaySteps("moon", "mars")), travel, 1e-9)
        assertTrue(travel > Worlds.travelSeconds("moon", "mars"))
        repeat(travel.toInt() + 2) { g.tick(1.0, now) }
        assertTrue(mars.state.resources.getValue(Res.METAL) > 0)
    }

    @Test fun beamsBounceOffTheTransferRelayButLessArrives() {
        val g = rich()
        g.game.stagesBuilt += relay(RelayJob.TRANSFER).id
        val direct = g.beamEfficiency("mercury", "mars")
        val bounced = g.beamEfficiency("mercury", "mars", Worlds.viaRelaySteps("mercury", "mars"))
        assertTrue(bounced < direct)
        val b = Beam(1, "mercury", 2, "mars", 3)
        g.shutWindow("mercury", "mars")
        assertNull(g.beamSteps(b))
        b.viaRelay = true
        assertEquals(Worlds.viaRelaySteps("mercury", "mars"), g.beamSteps(b)!!, 1e-9)
        g.openWindow("mercury", "mars")
        assertEquals(Worlds.gap("mercury", "mars").toDouble(), g.beamSteps(b)!!, 1e-9) // direct when it can be
    }

    // ---- the Weather Relay ----

    @Test fun theWeatherRelayWarnsBeforeAStorm() {
        val g = rich()
        val mars = g.settle("mars")
        mars.state.age = firstStorm() - 300
        assertTrue(g.forecasts().isEmpty())
        g.game.stagesBuilt += relay(RelayJob.WEATHER).id
        val f = g.forecasts().single()
        assertEquals("mars", f.world)
        assertEquals(300.0, f.inSeconds, 1.0)
        assertTrue(f.lasts > 200)
    }

    @Test fun oldSavesKeepTheRelaysThatStillExist() {
        val g = rich()
        val o = org.json.JSONObject(g.game.toJson())
        o.remove("built")
        o.put("projects", org.json.JSONObject().put("relay", 4))
        o.put("projectActive", true)
        o.put("projectLaunches", 7)
        val before = g.game.research.getValue(Research.PROOFS)
        val copy = GameState.fromJson(o.toString())
        assertEquals(setOf("transfer_relay", "weather_relay"), copy.stagesBuilt)
        assertNull(copy.activeStage) // the 5th was one that's gone: refunded
        assertEquals(before + 840.0, copy.research.getValue(Research.PROOFS), 1e-9)
    }

    @Test fun aFullConverterStandsIdle() {
        val g = rich()
        val m = g.moon
        allTechs(m)
        m.place("smelter")
        m.place("fission")
        m.state.resources[Res.METAL] = m.storageCap()
        m.state.resources[Res.REGOLITH] = 100.0
        g.tick(1.0, now)
        // No regolith burned for metal it can't keep...
        assertTrue(m.state.resources.getValue(Res.REGOLITH) >= 100.0)
        // ...but with room for the metal, the smelter eats regolith.
        m.state.resources[Res.METAL] = 0.0
        m.state.resources[Res.REGOLITH] = 100.0
        g.tick(1.0, now)
        assertTrue(m.state.resources.getValue(Res.REGOLITH) < 100.0)
    }

    @Test fun theRelayNetworkIsTheWholeOfThisVersion() {
        val g = swarmReady()
        g.settle("mars").state.capstoneDone = true
        assertFalse(g.gameComplete())
        val relay = MoonData.project("relay")
        g.game.stagesBuilt += relay.stages.map { it.id }
        assertTrue(g.gameComplete())
        assertNull(g.currentProject()) // the rest are coming soon
        assertTrue(MoonData.systemProjects.filter { it.id != "relay" }.all { it.comingSoon })
        assertFalse(g.isOpen(Worlds.CERES))
    }

    @Test fun launchesWaitForMaterials() {
        val g = swarmReady()
        val m = g.moon
        g.settle("mars").state.capstoneDone = true
        assertNull(g.startStage(MoonData.project("relay").stages.first()))
        Res.entries.forEach { m.state.resources[it] = 0.0 }
        repeat(60) { g.tick(1.0, now) }
        assertEquals(0, g.game.projectLaunches)
        assertNotNull(g.launchProblem())
    }

    // ---- wear and repairs ----

    @Test fun buildingsWearDownAndCollapse() {
        val g = rich()
        val ju = g.settle("jupiter")
        allTechs(ju)
        assertNull(ju.place("drill"))
        val drill = ju.first("drill")
        drill.condition = 0.01
        repeat(3600) { g.tick(1.0, now) }
        assertTrue(ju.state.buildings.none { it.type == "drill" })
        assertEquals(1, ju.state.lost)
    }

    @Test fun theMoonIsGentleAndHarshWorldsArent() {
        val g = rich()
        val m = g.moon
        val ju = g.settle("jupiter")
        allTechs(m)
        allTechs(ju)
        assertNull(m.place("storage"))
        assertNull(ju.place("storage"))
        repeat(20 * 360) { Res.entries.forEach { r -> m.state.resources[r] = 3000.0; ju.state.resources[r] = 3000.0 }; g.tick(10.0, now) }
        // Twenty hours without a repair: the Moon's depot has a little wear; Jupiter's has worn away and collapsed.
        assertTrue(m.first("storage").condition > 0.85)
        assertTrue(ju.state.buildings.none { it.type == "storage" } || ju.first("storage").condition < 0.2)
    }

    @Test fun prefabricatedPartsCutMaterialsButNeverResearch() {
        val g = rich()
        val m = g.moon
        val lab = MoonData.building("lab")
        val before = m.buildCost(lab)
        g.moon.state.capstoneDone = true
        val u = SystemUpgrade.get("sys_prefab")
        repeat(5) { assertNull(g.buySystem(u)) }
        val after = m.buildCost(lab)
        assertEquals(before.amount, after.amount, 1e-9)
        val kept = 1 - 5 * u.materialSaving
        assertEquals(before.resources.getValue(Res.METAL) * kept, after.resources.getValue(Res.METAL), 1.0)
        assertEquals(before.resources.getValue(Res.REGOLITH) * kept, after.resources.getValue(Res.REGOLITH), 1.0)
        repeat(u.maxLevel - 5) { assertNull(g.buySystem(u)) }
        assertEquals(minOf(GameEngine.MAX_MATERIAL_SAVING, u.maxLevel * u.materialSaving), g.materialSaving(), 1e-9)
    }

    @Test fun nothingChangesWhatAnAnswerEarnsOrWhatResearchCosts() {
        val g = rich()
        val tech = g.moon.def.techs.first { g.moon.techAvailable(it) }
        val price = g.moon.techCost(tech).amount
        val worlds = SystemUpgrade.all.map { it.world }.distinct().associateWith { if (it == "moon") g.moon else g.settle(it) }
        worlds.values.forEach { it.state.capstoneDone = true }
        for (u in SystemUpgrade.all) repeat(u.maxLevel) { g.buySystem(u) }
        assertEquals(price, g.moon.techCost(tech).amount, 1e-9)
        assertEquals(15.0, g.earn(Research.SPARKS, 15.0), 1e-9)
    }

    @Test fun buildingsWearDownAndNothingIsPaidUntilYouRepair() {
        val g = rich()
        val ju = g.settle("jupiter")
        allTechs(ju)
        repeat(5) { assertNull(ju.place("storage")) }
        ju.state.resources[Res.METAL] = 500.0
        repeat(360) { g.tick(10.0, now) }
        // An hour of the world's wear, with nothing mended and no metal spent by itself.
        assertEquals(1 - Worlds.get("jupiter").wear, ju.first("storage").condition, 0.002)
        assertEquals(500.0, ju.state.resources.getValue(Res.METAL), 1e-6)
    }

    @Test fun aRepairIsNeverFreeAndOnlyOfferedOnceItsWorn() {
        val g = rich()
        val ju = g.settle("jupiter")
        allTechs(ju)
        assertNull(ju.place("storage"))
        val store = ju.first("storage")
        store.condition = 0.99
        assertFalse(ju.needsRepair(store))
        assertNotNull(ju.repairNow(store))
        store.condition = 0.949
        assertTrue(ju.needsRepair(store))
        val cost = ju.repairCost(store).resources.getValue(Res.METAL)
        assertTrue(cost >= 1.0)
        assertEquals(kotlin.math.ceil(0.051 * GameEngine.REPAIR_METAL * GameEngine.HAND_REPAIR), cost, 1e-9)
        val metal = ju.state.resources.getValue(Res.METAL)
        assertNull(ju.repairNow(store))
        assertEquals(metal - cost, ju.state.resources.getValue(Res.METAL), 1e-9)
    }

    @Test fun maintenanceDronesRepairForMetalAndHandRepairCostsDouble() {
        val g = rich()
        val ju = g.settle("jupiter")
        allTechs(ju)
        assertNull(ju.place("storage"))
        val store = ju.first("storage")
        store.condition = 0.5
        assertEquals(0.5 * GameEngine.REPAIR_METAL * GameEngine.HAND_REPAIR, ju.repairCost(store).resources.getValue(Res.METAL), 1.0)
        assertNull(ju.place("drone_bay"))
        var spent = 0.0
        repeat(360) {
            ju.state.battery = 1e5
            ju.state.resources[Res.METAL] = 3000.0
            g.tick(10.0, now)
            spent += 3000.0 - ju.state.resources.getValue(Res.METAL)
        }
        assertTrue("drones repaired it: ${store.condition}", store.condition > 0.9)
        assertTrue("for metal", spent > 0)
        store.condition = 0.4
        assertNull(ju.repairNow(store))
        assertEquals(1.0, store.condition, 1e-9)
    }

    @Test fun meteorsWearDownWhatTheyHit() {
        val g = rich()
        val ce = g.settle("ceres")
        allTechs(ce)
        repeat(5) { assertNull(ce.place("storage")) }
        throughAShower(g, ce)
        if (ce.state.hits > 0) assertTrue(ce.state.buildings.any { it.condition <= 1 - GameEngine.METEOR_WEAR + 1e-6 })
    }

    // ---- saving ----

    @Test fun everythingSurvivesSaving() {
        val g = rich()
        val m = g.moon
        allTechs(m)
        m.place("drone_bay", kotlin.math.PI / 2)
        m.state.drones.first().target = m.first("drone_bay").id
        m.state.drones.first().recalled = true
        m.place("launch_pad")
        m.first("drone_bay").priority = true
        val ce = g.settle("ceres")
        allTechs(ce)
        ce.place("drill")
        ce.first("drill").damaged = 33.0
        ce.state.age = 1234.0
        ce.state.hits = 3
        val me = g.settle("mercury")
        me.state.heat = 77.0
        g.addRoute("moon", "ceres", Res.WATER)
        g.game.flights += Flight(g.game.newId(), "moon", "mars", 40.0, mapOf(Res.METAL to 10.0))
        g.game.rewardedFacts += "fact1"
        g.game.stagesBuilt += listOf("asteroid_tracker", "weather_relay")
        g.game.launchesTotal = 62
        g.game.active = "ceres"
        val copy = GameState.fromJson(g.game.toJson())
        assertEquals(listOf("moon", "ceres", "mercury"), copy.worlds.keys.toList())
        assertEquals(m.state.buildings, copy.moon.buildings)
        assertEquals(m.state.drones, copy.moon.drones)
        assertEquals(m.state.radius, copy.moon.radius, 1e-9)
        assertEquals(ce.state.buildings, copy.worlds["ceres"]!!.buildings)
        assertEquals(1234.0, copy.worlds["ceres"]!!.age, 1e-9)
        assertEquals(3, copy.worlds["ceres"]!!.hits)
        assertEquals(ce.state.rng, copy.worlds["ceres"]!!.rng)
        assertEquals(77.0, copy.worlds["mercury"]!!.heat, 1e-9)
        assertEquals(g.game.routes, copy.routes)
        assertEquals(g.game.flights, copy.flights)
        assertEquals(g.game.research, copy.research)
        assertEquals(setOf("fact1"), copy.rewardedFacts)
        assertEquals(2, copy.stagesDone("relay"))
        assertEquals(62, copy.launchesTotal)
        assertEquals("ceres", copy.active)
    }

    @Test fun beamsSurviveSaving() {
        val g = rich()
        val me = g.settle("mercury")
        val mars = g.settle("mars")
        allTechs(me)
        allTechs(mars)
        me.place("transmitter")
        mars.place("receiver")
        g.addBeam("mercury", me.first("transmitter"), "mars", mars.first("receiver"))
        val copy = GameState.fromJson(g.game.toJson())
        assertEquals(g.game.beams, copy.beams)
    }

    @Test fun aSaveFromBeforeTheNewBasesStartsAFreshGame() {
        val old = """{"v":3,"research":{"BITS":12,"SPARKS":3,"PROOFS":7},"worlds":{"moon":{"resources":{"REGOLITH":55,"METAL":9},
            "buildings":[{"id":1,"type":"lander","x":0,"y":0,"level":2,"rot":false}],"drones":[],"techs":["drill"],"grid":5}},
            "nextId":3}"""
        val s = GameState.fromJson(old)
        assertEquals(listOf("moon"), s.worlds.keys.toList())
        assertTrue(s.moon.buildings.isEmpty())
        assertTrue(s.moon.techs.isEmpty())
        assertEquals(GameState.START_RESEARCH, s.research.getValue(Research.BITS), 1e-9)
        assertEquals(MoonData.START_RADIUS, s.moon.radius, 1e-9)
    }

    // ---- the Olympus Data Core's AI: charge from spare power, then fabricate ----

    /** Mars with an Olympus Data Core whose first [stages] stages have compiled. */
    private fun marsWithCore(g: GameEngine, stages: Int = 1): Pair<WorldEngine, Placed> {
        val mars = g.settle("mars")
        allTechs(mars)
        assertNull(mars.place("data_core"))
        repeat(4) { assertNull(mars.place("solar")) }
        mars.state.dayTime = Worlds.MARS.light.cycleSeconds / 4
        val core = mars.first("data_core")
        core.level = stages
        mars.state.projectCompute = 1e9
        if (stages >= 3) mars.state.capstoneDone = true
        Res.entries.forEach { mars.state.resources[it] = 0.0 }
        return mars to core
    }

    @Test fun aCompiledDataCoreDrawsNoPowerButACompilingOneDoes() {
        val g = rich()
        val (mars, core) = marsWithCore(g)
        assertEquals(0.0, mars.demand(core), 1e-9)
        core.level = 2
        mars.state.projectCompute = 0.0
        assertTrue(mars.demand(core) > 0)
        assertEquals(1, g.aiStages())
    }

    @Test fun theAiChargesFromSparePowerOnceTheBatteriesAreFull() {
        val g = rich()
        val (mars, _) = marsWithCore(g)
        mars.state.battery = 0.0
        g.tick(1.0, now)
        assertTrue("the batteries come first", mars.state.battery > 0)
        assertEquals(0.0, g.game.aiCharge, 1e-9)
        mars.state.battery = mars.batteryCap()
        g.tick(1.0, now)
        assertTrue("then the AI", g.game.aiCharge > 0)
        assertEquals(g.game.aiCharge, mars.aiIntake, 1e-6)
    }

    @Test fun withPowerFirstTheAiChargesBeforeTheBatteries() {
        val g = rich()
        val (mars, core) = marsWithCore(g)
        core.priority = true
        mars.state.battery = 0.0
        g.tick(1.0, now)
        assertTrue(g.game.aiCharge > 0)
        assertEquals(0.0, mars.state.battery, 1e-9)
    }

    @Test fun theAiDoesNotChargeWhileAStageCompiles() {
        val g = rich()
        val (mars, core) = marsWithCore(g)
        core.level = 2
        mars.state.projectCompute = 0.0
        mars.state.battery = mars.batteryCap()
        g.tick(1.0, now)
        assertEquals(0.0, g.game.aiCharge, 1e-9)
    }

    @Test fun aFullChargeFabricatesOneLoadAtAnyBase() {
        val g = rich()
        marsWithCore(g)
        val moon = g.moon
        moon.state.resources[Res.METAL] = 0.0
        assertNotNull("still charging", g.fabricate("moon", Res.METAL))
        g.game.aiCharge = GameEngine.AI_CHARGE
        assertTrue(g.aiReady())
        assertNull(g.fabricate("moon", Res.METAL))
        assertEquals(minOf(g.fabricateLoad(Res.METAL), moon.storageCap()), moon.state.resources.getValue(Res.METAL), 1e-6)
        assertEquals(0.0, g.game.aiCharge, 1e-9)
        assertNotNull("one load a charge", g.fabricate("moon", Res.METAL))
    }

    @Test fun onlyBasicMaterialsAndOnlyOnceTheFirstStageHasCompiled() {
        val g = rich()
        g.game.aiCharge = GameEngine.AI_CHARGE
        assertNotNull("no Data Core yet", g.fabricate("moon", Res.METAL))
        marsWithCore(g)
        for (r in listOf(Res.CARBON, Res.SILICON, Res.ARGON, Res.HELIUM3)) assertNotNull("$r is trade-only", g.fabricate("moon", r))
        assertNotNull("no base there", g.fabricate("venus", Res.METAL))
    }

    @Test fun loadsGrowWithEachStage() {
        val one = rich().also { marsWithCore(it, 1) }
        val three = rich().also { marsWithCore(it, 3) }
        assertEquals(2 * one.fabricateLoad(Res.METAL), three.fabricateLoad(Res.METAL), 1e-9)
    }

    @Test fun aMachineDrawsPowerAtTheSquareRootOfItsPace() {
        val g = rich()
        val moon = g.moon
        allTechs(moon)
        assertNull(moon.place("drill"))
        val drill = moon.state.buildings.last()
        val listed = -MoonData.building("drill").power * moon.powerUseFactor()
        assertEquals(listed * kotlin.math.sqrt(moon.rateOf(Res.REGOLITH)), moon.demand(drill), 1e-9)
    }
}
