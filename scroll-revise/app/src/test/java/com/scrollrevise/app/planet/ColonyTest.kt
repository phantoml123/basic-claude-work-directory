package com.scrollrevise.app.planet

import com.scrollrevise.app.game.Research
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The Moon game's rules (docs/planet), on the real terrain: the start at Shackleton, placing, power through the day,
 * production, surveying, outposts, links and automatic supply, research and saving. The last test plays the first
 * hours through as a player would, to check the pacing.
 */
class ColonyTest {
    companion object {
        private val dir = listOf(File("src/main/assets/planet"), File("app/src/main/assets/planet")).first { it.isDirectory }
        val terrain: MoonTerrain by lazy {
            File(dir, "moon_global.bin").inputStream().use { g -> File(dir, "moon_south.bin").inputStream().use { s -> MoonTerrain.load(g, s) } }
        }
        val ground = Ground { d, finest -> terrain.height(d.x, d.y, d.z, finest) }
    }

    private fun newGame(seed: Long = 7L) = Colony(seed, ground).also { it.start() }

    /** A spot near [o] that a building of this kind can go on (searching a ring outwards), or null. */
    private fun spotFor(c: Colony, spec: Spec, near: V3, from: Double = 60.0, to: Double = 600.0): V3? {
        var r = from
        while (r <= to) {
            for (k in 0 until 16) {
                val a = 2 * Math.PI * k / 16
                val p = Sky.offset(near, r * kotlin.math.cos(a), r * kotlin.math.sin(a))
                if (c.check(spec, p, 0.0).ok) return p
            }
            r *= 1.25
        }
        return null
    }

    @Test
    fun startsAtShackletonOnALitRim() {
        val c = newGame()
        val o = c.outposts.single()
        val (lat, _) = CubeSphere.latLon(o.at)
        assertTrue("near the south pole: $lat", lat < -89.0)
        val lit = c.sky.litShare(o.at)
        assertTrue("the rim should be lit most of the time: $lit", lit > 0.5)
        assertEquals(1, c.survey.signals.size)
        assertEquals(Focus.ICE, c.survey.signals[0].focus)
    }

    @Test
    fun theCraterFloorIsDark() {
        val c = newGame()
        val floor = Geology.dir(-89.67, 129.78)
        val lit = c.sky.litShare(floor)
        assertTrue("Shackleton's floor never sees the Sun: $lit", lit < 0.05)
    }

    @Test
    fun theMariaHaveDayAndNight() {
        val c = newGame()
        val tranq = Geology.dir(8.5, 31.4)
        val lit = c.sky.litShare(tranq)
        assertTrue("about half the time: $lit", lit in 0.4..0.6)
    }

    @Test
    fun placingFollowsTheRules() {
        val c = newGame()
        val o = c.outposts[0]
        assertEquals("Not researched yet", c.check(Specs.SMELTER, o.at, 0.0).why)
        assertEquals("Outside the outpost's site", c.check(Specs.SOLAR, Geology.dir(0.0, 0.0), 0.0).why)
        assertTrue(c.check(Specs.SOLAR, o.at, 0.0).why!!.startsWith("In the way"))
        val p = spotFor(c, Specs.SOLAR, o.at)
        assertNotNull("somewhere near the hub for a solar array", p)
        assertNull(c.place(Specs.SOLAR, p!!, 0.0))
        // an ice miner needs a deposit you've found
        assertTrue(c.check(Specs.ICE_MINER, o.at, 0.0).why!!.isNotEmpty())
    }

    @Test
    fun buildingsGoUpAndWork() {
        val c = newGame()
        val o = c.outposts[0]
        c.place(Specs.SOLAR, spotFor(c, Specs.SOLAR, o.at)!!, 0.0)
        c.place(Specs.BORE, spotFor(c, Specs.BORE, o.at)!!, 0.0)
        repeat(200) { c.tick(1.0) }
        val solar = c.buildings.first { it.spec == Specs.SOLAR }
        val bore = c.buildings.first { it.spec == Specs.BORE }
        assertTrue(solar.done && bore.done)
        val before = o.has(Mat.REGOLITH)
        repeat(100) { c.tick(1.0) }
        assertTrue("the bore lifts regolith: ${o.has(Mat.REGOLITH) - before}", o.has(Mat.REGOLITH) > before + 30)
    }

    @Test
    fun scanningTheMarkedSignalRevealsIce() {
        val c = newGame()
        val sig = c.survey.signals[0]
        assertNull(c.scan(sig))
        repeat(700) { c.tick(1.0) }
        assertTrue(sig.scanned)
        assertTrue("an ice deposit at Shackleton", sig.found.any { it.resource == Resource.ICE })
    }

    @Test
    fun researchCostsAndUnlocks() {
        val c = newGame()
        val t = Techs.get("r_water")
        c.research[Research.BITS] = 0.0
        assertNotNull(c.buy(t))
        c.earn(Research.BITS, t.cost.getValue(Research.BITS))
        assertNull(c.buy(t))
        assertTrue(c.unlocked(Specs.WATER_PLANT))
        assertEquals(0.0, c.research.getValue(Research.BITS), 1e-9)
    }

    @Test
    fun linksCarrySupplies() {
        val c = newGame()
        c.techs += listOf("l_road", "c_out3")
        for (r in Research.entries) c.earn(r, 500.0)
        val home = c.outposts[0]
        home.store[Mat.METAL] = 500.0
        home.store[Mat.FUEL] = 200.0
        // a second outpost 80 km away on flat ground
        var site: V3? = null
        for (k in 0 until 24) {
            val p = Sky.offset(home.at, 80_000 * kotlin.math.cos(k * 0.26), 80_000 * kotlin.math.sin(k * 0.26))
            if (c.foundCheck(p).ok) { site = p; break }
        }
        assertNotNull(site)
        assertNull(c.found(site!!))
        repeat(200) { c.tick(1.0) }
        val far = c.outposts[1]
        assertTrue(c.hub(far).done)
        assertNull(c.buildLink(LinkKind.ROAD, home, far))
        repeat(400) { c.tick(1.0) }
        assertTrue(c.links[0].built)
        // the new outpost wants metal for a building: it comes by road
        c.place(Specs.SOLAR, spotFor(c, Specs.SOLAR, far.at)!!, 0.0)
        far.store[Mat.METAL] = 0.0
        repeat(300) { c.tick(1.0) }
        assertTrue("the solar array at the new outpost got its metal", c.buildings.last().needs[Mat.METAL] == null)
    }

    @Test
    fun savesComeBackTheSame() {
        val c = newGame()
        val o = c.outposts[0]
        c.place(Specs.SOLAR, spotFor(c, Specs.SOLAR, o.at)!!, 0.0)
        c.scan(c.survey.signals[0])
        c.earn(Research.SPARKS, 33.0)
        repeat(50) { c.tick(1.0) }
        val json = ColonySave.toJson(c).toString()
        val back = ColonySave.fromJson(JSONObject(json), ground)
        assertEquals(json, ColonySave.toJson(back).toString())
        assertEquals(c.buildings.size, back.buildings.size)
        assertEquals(c.research.getValue(Research.SPARKS), back.research.getValue(Research.SPARKS), 1e-9)
    }

    /**
     * The first hours, played by a script that does what the plan says a player does (docs/planet/15): scan the ice,
     * solar on the rim, ice miner below, then water, smelter and the rest as research comes in (about 10 research a minute
     * in each subject, from Study). Checks the first mine runs inside half an hour and fuel is flowing within two.
     */
    @Test
    fun theFirstHoursPlayThrough() {
        val c = newGame()
        val o = c.outposts[0]
        var firstMine = -1.0
        var fuelAt = -1.0
        val plan = ArrayDeque(listOf("r_water", "r_smelt", "p_battery", "r_store", "r_fuel", "s_hangar", "s_launch", "r_asm"))
        fun tryBuild(spec: Spec, near: V3 = o.at, from: Double = 150.0) {
            if (c.buildings.count { it.spec == spec } >= 1 && spec != Specs.SOLAR) return
            spotFor(c, spec, near, from)?.let { c.place(spec, it, 0.0) }
        }
        c.scan(c.survey.signals[0])
        var t = 0
        while (t < 2 * 3600) {
            // Study: ten research a minute in each subject
            if (t % 60 == 0) for (r in Research.entries) c.earn(r, 10.0)
            plan.firstOrNull()?.let { id -> if (c.buy(Techs.get(id)) == null) plan.removeFirst() }
            if (t % 30 == 0) {
                if (c.buildings.count { it.spec == Specs.SOLAR } < 2 + t / 1800) spotFor(c, Specs.SOLAR, o.at)?.let { c.place(Specs.SOLAR, it, 0.0) }
                tryBuild(Specs.BORE)
                val ice = c.survey.revealedDeposits.firstOrNull { it.resource == Resource.ICE && Geology.km(it.centre, o.at) < it.radiusKm }
                if (ice != null && c.buildings.none { it.spec == Specs.ICE_MINER }) tryBuild(Specs.ICE_MINER, ice.centre, 50.0)
                if (c.unlocked(Specs.WATER_PLANT)) tryBuild(Specs.WATER_PLANT)
                if (c.unlocked(Specs.SMELTER)) tryBuild(Specs.SMELTER)
                if (c.unlocked(Specs.BATTERY)) tryBuild(Specs.BATTERY)
                if (c.unlocked(Specs.FUEL_REFINERY)) tryBuild(Specs.FUEL_REFINERY)
            }
            c.tick(1.0)
            t++
            if (firstMine < 0 && c.buildings.any { it.spec == Specs.ICE_MINER && it.done && it.working > 0 }) firstMine = c.time
            if (fuelAt < 0 && c.buildings.any { it.spec == Specs.FUEL_REFINERY && it.done && it.working > 0 }) fuelAt = c.time
        }
        for (spec in listOf(Specs.WATER_PLANT, Specs.SMELTER, Specs.SOLAR)) {
            val why = HashMap<String, Int>()
            for (k in 0 until 16) for (r in listOf(200.0, 600.0, 2000.0)) {
                val p = Sky.offset(o.at, r * kotlin.math.cos(k * 0.39), r * kotlin.math.sin(k * 0.39))
                val w = c.check(spec, p, 0.0).why ?: "ok"
                why[w] = (why[w] ?: 0) + 1
            }
            println("${spec.name}: $why")
        }
        println("first mine at ${firstMine / 60} min, fuel flowing at ${fuelAt / 60} min; store ${o.store}; power ${o.made}/${o.used}")
        for (b in c.buildings) println("  ${b.spec.name}: ${b.status}")
        assertTrue("the first mine should run within 30 minutes: ${firstMine / 60}", firstMine in 0.0..1800.0)
        assertTrue("fuel should flow within two hours: ${fuelAt / 60}", fuelAt in 0.0..7200.0)
    }
}
