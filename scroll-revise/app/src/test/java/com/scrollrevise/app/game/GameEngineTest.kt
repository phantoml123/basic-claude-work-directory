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

    @Test fun buildingNeedsResearchSpaceAndMoney() {
        val e = GameEngine(GameState.newGame())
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
        // A typical finished base (every research, a few of each building at level 3) needs each
        // subject's research about equally.
        val typical = mapOf("lander" to 1, "drill" to 4, "solar" to 5, "battery" to 3, "ice_miner" to 3, "water_plant" to 3,
            "smelter" to 3, "lab" to 2, "comms_dish" to 1, "storage" to 3)
        val totals = Research.entries.associateWith { r ->
            MoonData.techs.filter { it.cost.research == r }.sumOf { it.cost.amount } +
                MoonData.buildings.filter { it.cost.research == r }.sumOf { b ->
                    val levels = minOf(3, b.maxLevel)
                    val first = if (b.id == "lander") 2 else 1
                    typical.getValue(b.id) * (first..levels).sumOf { b.upgradeCost(it).amount }
                }
        }
        assertTrue("research totals $totals", totals.values.max() / totals.values.min() < 1.3)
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
        assertNull(e.research(MoonData.tech("survey5")))
        assertEquals(5, e.state.gridSize)
        assertTrue(e.inGrid(2, -2))
        assertNotNull(e.research(MoonData.tech("survey7"))) // needs Logistics first
    }

    @Test fun productionAndPower() {
        val e = rich()
        listOf("drill", "solar", "smelt").forEach { e.research(MoonData.tech(it)) }
        e.build("drill", 1, 0)
        e.build("smelter", -1, 0)
        e.state.dayTime = Daylight.CYCLE_SECONDS / 4 // midday
        val before = e.state.resources.getValue(Res.METAL)
        e.tick(1.0, now)
        // Lander makes 2 power; drill + smelter want 4: running at half speed without solar.
        assertTrue(e.rates.powered < 0.99)
        e.build("solar", 0, 1)
        e.tick(1.0, now)
        assertEquals(1.0, e.rates.powered, 1e-6)
        assertTrue(e.state.resources.getValue(Res.METAL) > before)
    }

    @Test fun nightNeedsBatteries() {
        val e = rich()
        listOf("drill", "solar", "smelt", "battery").forEach { e.research(MoonData.tech(it)) }
        e.build("drill", 1, 0)
        e.build("solar", 0, 1)
        e.state.dayTime = Daylight.CYCLE_SECONDS * 0.75 // middle of the night
        assertTrue(Daylight.isNight(e.state.dayTime))
        e.state.battery = 0.0
        e.tick(1.0, now)
        assertEquals(1.0, e.rates.powered, 1e-6) // the lander's 2 power covers one drill
        e.build("smelter", -1, 0)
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
        assertTrue((gained[Res.REGOLITH] ?: 0.0) <= 2 * 3600 * 0.2 * 0.5 + 1)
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
}
