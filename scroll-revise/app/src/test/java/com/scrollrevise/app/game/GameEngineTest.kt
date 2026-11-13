package com.scrollrevise.app.game

import com.scrollrevise.app.data.CardProgress
import com.scrollrevise.app.data.QuestionCard
import com.scrollrevise.app.data.Tier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameEngineTest {
    private val now = 1_000_000_000L

    private fun rich(): GameEngine {
        val e = GameEngine(GameState.newGame())
        Research.entries.forEach { e.addResearch(it, 10_000.0) }
        Res.entries.forEach { e.state.resources[it] = 100.0 }
        return e
    }

    @Test fun newBaseHasJustTheLander() {
        val s = GameState.newGame()
        assertEquals(listOf("lander"), s.buildings.map { it.type })
        assertEquals(3, s.gridSize)
    }

    @Test fun newBasesGetStarterResearch() {
        val s = GameState.newGame()
        assertTrue(Research.entries.all { s.research.getValue(it) == GameState.START_RESEARCH })
    }

    @Test fun buildingNeedsResearchSpaceAndMoney() {
        val e = GameEngine(GameState.newGame())
        Research.entries.forEach { e.state.research[it] = 0.0 }
        assertNotNull(e.build("drill", 1, 0)) // not researched
        e.addResearch(Research.SPARKS, 8.0)
        assertNull(e.research(MoonData.tech("drill")))
        assertEquals(0.0, e.state.research.getValue(Research.SPARKS), 1e-9)
        assertNotNull(e.build("drill", 1, 0)) // no Sparks left
        e.addResearch(Research.SPARKS, 10.0)
        assertNotNull(e.build("drill", 0, 0)) // the lander is there
        assertNotNull(e.build("drill", 2, 0)) // outside the 3 x 3 grid
        assertNull(e.build("drill", 1, 0))
        assertEquals(25.0, e.state.resources.getValue(Res.REGOLITH), 1e-9) // 40 - 15
    }

    @Test fun eachBuildingAndResearchCostsOneKindOfResearch() {
        (MoonData.buildings.map { it.cost } + MoonData.techs.map { it.cost }).forEach { c ->
            assertTrue(c.research != null || c.amount == 0.0)
        }
        // How much of each is needed over the whole game is checked by BalanceTest.
    }

    @Test fun upgradesCostMoreAndProduceMore() {
        val e = rich()
        e.research(MoonData.tech("drill"))
        e.build("drill", 1, 0)
        val drill = e.state.buildings.first { it.type == "drill" }
        val c2 = e.upgradeCost(drill)!!
        assertNull(e.upgrade(drill))
        val c3 = e.upgradeCost(drill)!!
        assertTrue(c3.amount > c2.amount)
        assertEquals(2, drill.level)
    }

    @Test fun gridGrowsWithSurveys() {
        val e = rich()
        assertNotNull(e.research(MoonData.tech("survey7"))) // needs the 5 x 5 survey first
        assertNull(e.research(MoonData.tech("survey5")))
        assertEquals(5, e.state.gridSize)
        assertTrue(e.inGrid(2, -2))
        assertNull(e.research(MoonData.tech("survey7")))
        assertEquals(7, e.state.gridSize)
    }

    @Test fun productionAndPower() {
        val e = rich()
        e.state.resources[Res.REGOLITH] = 400.0
        listOf("drill", "solar", "smelt", "ice").forEach { e.research(MoonData.tech(it)) }
        e.build("drill", 1, 0)
        e.build("smelter", -1, 0)
        e.build("ice_miner", -1, -1)
        e.state.dayTime = Daylight.CYCLE_SECONDS / 4 // midday
        val before = e.state.resources.getValue(Res.METAL)
        e.tick(1.0, now)
        // The lander makes 4 power; drill + smelter + ice miner want 5.5: short without solar.
        assertTrue(e.rates.powered < 0.99)
        e.build("solar", 0, 1)
        e.tick(1.0, now)
        assertEquals(1.0, e.rates.powered, 1e-6)
        assertTrue(e.state.resources.getValue(Res.METAL) > before)
    }

    @Test fun nightNeedsBatteries() {
        val e = rich()
        e.state.resources[Res.REGOLITH] = 400.0
        listOf("drill", "solar", "smelt", "battery", "ice").forEach { e.research(MoonData.tech(it)) }
        e.build("drill", 1, 0)
        e.build("solar", 0, 1)
        e.state.dayTime = Daylight.CYCLE_SECONDS * 0.75 // middle of the night
        assertTrue(Daylight.isNight(e.state.dayTime))
        e.state.battery = 0.0
        e.tick(1.0, now)
        assertEquals(1.0, e.rates.powered, 1e-6) // the lander's power covers one drill
        e.build("smelter", -1, 0)
        e.build("ice_miner", -1, -1)
        e.state.battery = 0.0
        e.tick(1.0, now)
        assertTrue(e.rates.powered < 1.0)
        e.build("battery", -1, 1)
        e.state.battery = 100.0
        e.tick(1.0, now)
        assertEquals(1.0, e.rates.powered, 1e-6)
        assertTrue(e.state.battery < 100.0)
    }

    @Test fun storageCapsResources() {
        val e = GameEngine(GameState.newGame())
        e.state.resources[Res.REGOLITH] = e.storageCap() - 0.01
        e.tick(10.0, now)
        assertEquals(e.storageCap(), e.state.resources.getValue(Res.REGOLITH), 1e-9)
    }

    @Test fun catchingUpIsHalfSpeedAndCappedAtTwoHours() {
        val a = GameEngine(GameState.newGame())
        val b = GameEngine(GameState.newGame())
        a.state.resources[Res.REGOLITH] = 0.0
        b.state.resources[Res.REGOLITH] = 0.0
        a.catchUp(200.0, now)
        repeat(100) { b.tick(1.0, now) } // 100 s at full speed = 200 s at half speed
        assertEquals(b.state.resources.getValue(Res.REGOLITH), a.state.resources.getValue(Res.REGOLITH), 0.5)
        val c = GameEngine(GameState.newGame())
        c.state.resources[Res.REGOLITH] = 0.0
        val gained = c.catchUp(10 * 3600.0, now)
        assertTrue((gained[Res.REGOLITH] ?: 0.0) <= 2 * 3600 * 0.25 * 0.5 + 1)
    }

    @Test fun overclockStacksToALimit() {
        val e = GameEngine(GameState.newGame())
        repeat(100) { e.addOverclock(now) }
        assertEquals(now + GameEngine.OVERCLOCK_MAX_MS, e.state.overclockUntil)
        assertTrue(e.overclocked(now + 1))
    }

    @Test fun aCrateEveryTenRightAnswers() {
        val e = GameEngine(GameState.newGame())
        repeat(9) { assertNull(e.countCorrect()) }
        assertNotNull(e.countCorrect())
    }

    @Test fun labsBoostResearch() {
        val e = rich()
        listOf("survey5", "depot", "survey7", "lab").forEach { assertNull(e.research(MoonData.tech(it))) }
        e.state.resources[Res.METAL] = 1000.0
        e.state.resources[Res.WATER] = 1000.0
        assertNull(e.build("lab", 1, 1))
        assertEquals(1.1, e.researchMultiplier(), 1e-9)
    }

    @Test fun saveAndLoad() {
        val e = rich()
        e.research(MoonData.tech("drill"))
        e.build("drill", 1, -1)
        e.state.rewardedFacts += "fact1"
        val copy = GameState.fromJson(e.state.toJson())
        assertEquals(e.state.buildings, copy.buildings)
        assertEquals(e.state.techs, copy.techs)
        assertEquals(e.state.research, copy.research)
        assertEquals(setOf("fact1"), copy.rewardedFacts)
    }

    @Test fun moveAndDemolish() {
        val e = rich()
        e.research(MoonData.tech("drill"))
        e.build("drill", 1, 0)
        val d = e.state.buildings.first { it.type == "drill" }
        assertNull(e.move(d, -1, -1))
        assertEquals(-1, e.state.buildings.first { it.type == "drill" }.x)
        assertNotNull(e.demolish(e.state.buildings.first { it.type == "lander" }))
        assertNull(e.demolish(e.state.buildings.first { it.type == "drill" }))
        assertEquals(1, e.state.buildings.size)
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

    private fun allTechs(e: GameEngine) {
        Res.entries.forEach { e.state.resources[it] = 5000.0 }
        var more = true
        while (more) {
            more = false
            for (t in MoonData.techs) if (e.techAvailable(t)) { assertNull(e.research(t)); more = true }
        }
    }

    @Test fun bigBuildingsTakeSeveralTilesAndCanTurn() {
        val e = rich()
        allTechs(e)
        Res.entries.forEach { e.state.resources[it] = 2000.0 }
        // 3 x 1 Mass Driver: not across the lander, fine beside it, and turned it's 1 x 3.
        assertNotNull(e.build("mass_driver", -1, 0))
        assertNull(e.build("mass_driver", 1, 2))
        val md = e.state.buildings.first { it.type == "mass_driver" }
        assertEquals(listOf(1 to 2, 2 to 2, 3 to 2), md.tiles())
        assertEquals(md, e.buildingAt(3, 2))
        assertNotNull(e.build("observatory", 2, 1)) // overlaps the Mass Driver
        assertNull(e.build("observatory", -3, -3))
        assertNotNull(e.build("drone_bay", 5, 0, rotated = false)) // off the grid edge (grid is 11 x 11: -5..5)
        assertNull(e.build("drone_bay", 5, -2, rotated = true))
        val bay = e.state.buildings.first { it.type == "drone_bay" }
        assertEquals(1, bay.w)
        assertEquals(2, bay.h)
        assertNotNull(e.move(md, -4, 4, rotated = true)) // would stick out of the grid
        assertNull(e.move(md, -4, 2, rotated = true))
        assertEquals(listOf(-4 to 2, -4 to 3, -4 to 4), e.state.buildings.first { it.type == "mass_driver" }.tiles())
    }

    @Test fun dronesFetchFromSitesAndRunOutOfSalvage() {
        val e = rich()
        allTechs(e)
        Res.entries.forEach { e.state.resources[it] = 500.0 }
        assertNull(e.build("drone_bay", 2, 0))
        assertEquals(1, e.state.drones.size) // a bay comes with one drone
        val d = e.state.drones.single()
        val bay = e.state.buildings.first { it.type == "drone_bay" }
        assertEquals(3, e.droneSlots(bay)) // 2 at level 1, plus 1 from Drone Swarms
        assertNull(e.buyDrone(bay))
        assertNull(e.buyDrone(bay))
        assertNotNull(e.buyDrone(bay)) // full
        e.setTarget(d, "probe")
        assertNull(d.target) // the probe needs an Observatory to find it
        e.setTarget(d, "flats")
        e.state.resources[Res.REGOLITH] = 0.0 // (500 is over the storage limit)
        val before = e.state.resources.getValue(Res.REGOLITH)
        val (_, total) = e.trip(d)!!
        e.tick(total + 0.1, now)
        assertTrue(e.state.resources.getValue(Res.REGOLITH) > before + e.load(MoonData.deposit("flats")) * 0.9)
        assertNotNull(e.pose(d))
        // With an Observatory, the crashed probe appears, and drones strip it.
        e.state.resources[Res.REGOLITH] = 150.0
        assertNull(e.build("observatory", -3, -3))
        e.setTarget(d, "probe")
        assertEquals("probe", d.target)
        repeat(4000) { e.tick(1.0, now) }
        assertTrue(e.exhausted(MoonData.deposit("probe")))
        assertNull(d.target)
    }

    @Test fun fusionNeedsHelium() {
        val e = rich()
        allTechs(e)
        Res.entries.forEach { e.state.resources[it] = 1000.0 }
        e.state.resources[Res.HELIUM3] = 0.0
        assertNull(e.build("fusion", -2, -2))
        e.state.dayTime = Daylight.CYCLE_SECONDS * 0.75
        e.tick(1.0, now)
        assertTrue(e.rates.powerMade < 10)
        e.state.resources[Res.HELIUM3] = 50.0
        e.tick(1.0, now)
        assertTrue(e.rates.powerMade > 40)
        assertTrue(e.state.resources.getValue(Res.HELIUM3) < 50.0)
    }

    @Test fun theMassDriverFinishesTheRegion() {
        val e = rich()
        allTechs(e)
        Res.entries.forEach { e.state.resources[it] = 5000.0 }
        assertNull(e.build("mass_driver", 1, 1))
        val md = e.state.buildings.first { it.type == "mass_driver" }
        assertEquals(Research.SPARKS, e.upgradeCost(md)!!.research) // stage 2 is Physics
        assertNull(e.upgrade(md))
        assertEquals(Research.BITS, e.upgradeCost(md)!!.research) // stage 3 is Computer Science
        assertTrue(!e.state.regionComplete)
        assertNull(e.upgrade(md))
        assertTrue(e.state.regionComplete)
        assertNotNull(e.demolish(md))
    }

    @Test fun cratesAlwaysHaveSomeOfEverything() {
        val e = GameEngine(GameState.newGame())
        repeat(9) { e.countCorrect() }
        val crate = e.countCorrect()!!
        assertTrue(listOf(Res.REGOLITH, Res.ICE, Res.WATER, Res.METAL).all { (crate[it] ?: 0.0) > 0 })
    }

    @Test fun dronesAndRotationSurviveSaving() {
        val e = rich()
        allTechs(e)
        Res.entries.forEach { e.state.resources[it] = 500.0 }
        e.build("drone_bay", 2, 0, rotated = true)
        e.state.drones.first().target = "ice_field"
        e.state.mined["probe"] = 12.0
        val copy = GameState.fromJson(e.state.toJson())
        assertEquals(e.state.buildings, copy.buildings)
        assertEquals(e.state.drones, copy.drones)
        assertEquals(12.0, copy.mined["probe"]!!, 1e-9)
    }
}
