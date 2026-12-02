package com.scrollrevise.app.planet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The survey loop of docs/planet/02-surveying.md, run off the phone. */
class SurveyTest {
    private val shackleton = Geology.dir(-89.67, 129.78)

    @Test fun depositsFollowTheRealMoon() {
        val g = Geology.moon(7)
        val ice = g.deposits.filter { it.resource == Resource.ICE }
        assertTrue(ice.isNotEmpty() && ice.all { Geology.nearColdTrap(it.centre, 5.0) })
        val maria = g.deposits.filter { it.resource in setOf(Resource.ORE, Resource.HELIUM3, Resource.TITANIUM) }
        assertTrue(maria.size > 100)
        assertTrue("maria deposits outside the maria", maria.all { Geology.inMaria(it.centre) })
        // Shackleton, where you start, always has a decent ice deposit
        assertTrue(ice.any { Geology.km(it.centre, shackleton) < 15 && it.stars >= 3 })
        // each save is different
        val other = Geology.moon(8)
        assertNotEquals(g.deposits.map { it.centre }, other.deposits.map { it.centre })
        assertEquals(g.deposits.map { it.centre }, Geology.moon(7).deposits.map { it.centre })
    }

    @Test fun aStripCoversOnlyABandAndTakesAboutSeventeenMinutes() {
        val sv = Survey(Geology.moon(1))
        val s = sv.launch(90.0, 0.0, Focus.METALS)
        // a 300 km band is about 8.6% of the globe
        val rnd = Random(3)
        var inside = 0
        val n = 40_000
        repeat(n) {
            val z = rnd.nextDouble() * 2 - 1
            val t = rnd.nextDouble() * 2 * Math.PI
            val r = kotlin.math.sqrt(1 - z * z)
            if (sv.inStrip(s, V3(r * kotlin.math.cos(t), z, r * kotlin.math.sin(t)))) inside++
        }
        val share = inside.toDouble() / n
        assertTrue("strip covers $share", share in 0.075..0.098)
        // it fills in as it goes round, and is done after ~17 minutes
        val events = ArrayList<SurveyEvent>()
        var t = 0.0
        while (!s.done) { events += sv.advance(10.0); t += 10 }
        assertEquals(17 * 60.0, t, 15.0)
        assertTrue(events.last() is SurveyEvent.StripMapped)
        // signals only on the strip, only for what it was looking for (or something unusual)
        assertTrue(sv.signals.isNotEmpty())
        for (sig in sv.signals) {
            assertTrue(sig.unusual || sig.focus == Focus.METALS)
            assertTrue(kotlin.math.abs(sig.at.dot(s.normal)) < kotlin.math.sin((150.0 + 40) / Geology.R_KM))
        }
    }

    @Test fun aScanShowsExactlyWhatsThereAndADrillAddsAStar() {
        val g = Geology.moon(11)
        val sv = Survey(g)
        // the ice satellite over the south pole finds Shackleton's ice
        val s = sv.launch(90.0, 129.78, Focus.ICE)
        while (!s.done) sv.advance(30.0)
        val sig = sv.signals.minByOrNull { Geology.km(it.at, shackleton) }!!
        // no hangar yet: the drone can't reach
        assertEquals(Survey.Refusal.NoHangar, sv.scan(sig))
        sv.addHangar(Geology.dir(-89.4, 140.0))
        assertNull(sv.scan(sig))
        assertEquals(Survey.Refusal.AlreadyScanned, sv.scan(sig))
        var done: SurveyEvent.ScanDone? = null
        var t = 0.0
        while (done == null) { done = sv.advance(10.0).filterIsInstance<SurveyEvent.ScanDone>().firstOrNull(); t += 10 }
        assertTrue("scan took ${t / 60} min", t in 5 * 60.0..10 * 60.0 + 10)
        val dep = done.deposits.first { it.resource == Resource.ICE }
        assertTrue(dep.revealed)
        // the stars shown are the stars you get
        assertEquals(dep.stars, sv.mineStars(dep, dep.centre))
        assertNull(sv.drill(dep))
        var drilled: SurveyEvent.DrillDone? = null
        while (drilled == null) drilled = sv.advance(30.0).filterIsInstance<SurveyEvent.DrillDone>().firstOrNull()
        assertEquals(minOf(5, dep.stars + 1), sv.mineStars(dep, dep.sweetSpot))
        assertEquals(dep.stars, sv.mineStars(dep, Geology.dir(-80.0, 0.0)))
    }

    @Test fun deepDepositsNeedTheDeepScan() {
        val g = Geology.moon(5)
        val deep = g.deposits.first { it.deep && it.resource == Resource.ORE }
        val (lat, lon) = CubeSphere.latLon(deep.centre)
        val sv = Survey(g)
        val s = sv.launch(90.0, lon, Focus.METALS)
        while (!s.done) sv.advance(60.0)
        val before = sv.signals.size
        // with the upgrade, the same strip swept again shows more
        sv.upgrades = sv.upgrades.copy(deepScan = true)
        sv.refocus(s, Focus.METALS)
        while (!s.done) sv.advance(60.0)
        assertTrue("deep scan found nothing new near $lat,$lon", sv.signals.size > before)
    }

    @Test fun discoveriesAreUnusualSignalsAndAsteroidsHidePlatinum() {
        val g = Geology.moon(3)
        val rock = g.discoveries.first { it.kind == Oddity.ASTEROID_REMAINS }
        val (_, lon) = CubeSphere.latLon(rock.centre)
        val sv = Survey(g)
        val s = sv.launch(90.0, lon, Focus.HELIUM3)
        while (!s.done) sv.advance(60.0)
        val sig = sv.signals.first { it.unusual && Geology.km(it.at, rock.centre) < 40 }
        sv.addHangar(rock.centre)
        assertNull(sv.scan(sig))
        var scan: SurveyEvent.ScanDone? = null
        while (scan == null) scan = sv.advance(30.0).filterIsInstance<SurveyEvent.ScanDone>().firstOrNull()
        assertNotNull(scan.unusual)
        assertNull(sv.drill(rock))
        var dd: SurveyEvent.DrillDone? = null
        while (dd == null) dd = sv.advance(30.0).filterIsInstance<SurveyEvent.DrillDone>().firstOrNull()
        assertTrue(rock.identified)
        assertEquals(Resource.PLATINUM, dd.platinum?.resource)
    }

    @Test fun movingSatellitesKeepsFindingNewGround() {
        // A simple player: one metals satellite, moved to a fresh strip each time one finishes.
        val g = Geology.moon(21)
        val sv = Survey(g)
        val s = sv.launch(90.0, 0.0, Focus.METALS)
        var node = 0.0
        val perStrip = ArrayList<Int>()
        var last = 0
        repeat(8) {
            while (!s.done) sv.advance(30.0)
            perStrip += sv.signals.size - last
            last = sv.signals.size
            node += 22.5
            sv.move(s, 90.0, node)
            while (s.moving > 0) sv.advance(30.0)
        }
        println("signals per strip: $perStrip, fuel ${sv.fuelSpent}")
        assertTrue("strips found nothing new: $perStrip", perStrip.count { it > 0 } >= 6)
        // and plenty of the world is still unmapped
        val ore = g.deposits.filter { it.resource == Resource.ORE && !it.deep }
        val seen = sv.signals.count { !it.unusual }
        assertTrue(seen < ore.size + 45 + 14 + 36)
    }

    @Test fun pacing() {
        // From Shackleton with one ice satellite, then metals: when are the first useful deposits revealed?
        val g = Geology.moon(42)
        val sv = Survey(g)
        sv.addHangar(Geology.dir(-89.4, 140.0))
        val s = sv.launch(90.0, 129.78, Focus.ICE)
        var t = 0.0
        var firstIce = -1.0
        while (firstIce < 0 && t < 4 * 3600) {
            for (e in sv.advance(30.0)) if (e is SurveyEvent.ScanDone && e.deposits.any { it.resource == Resource.ICE }) firstIce = t
            sv.signals.filter { !it.scanned && !sv.scanning(it) }.maxByOrNull { it.strength }?.let { sv.scan(it) }
            t += 30
        }
        println("first ice deposit revealed after %.0f min".format(firstIce / 60))
        assertTrue(firstIce in 0.0..3600.0)
    }
}
