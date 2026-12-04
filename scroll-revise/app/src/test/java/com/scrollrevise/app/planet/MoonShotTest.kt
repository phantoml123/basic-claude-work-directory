package com.scrollrevise.app.planet

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.scrollrevise.app.game.Research
import com.scrollrevise.app.ui.shot
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.pow

/**
 * The game's screen (docs/planet/13-ui.md) drawn for real and saved to app/build/shots/ to look at: the whole Moon with
 * the outposts and survey, a base with buildings going up, placing a building, the cards, the build tray and research.
 * The 3D view can't run here, so the Moon behind is drawn the slow way (the globe) or left as a dark backdrop (a base).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class MoonShotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val terrain get() = ColonyTest.terrain

    /** A stand-in for the 3D view: a fixed camera, in one of the two views. */
    private inner class FakeView(override val mode: PlanetRenderer.Mode, val cam: (Float, Float) -> GlobeView, override val baseOutpost: Int = 0) : MoonView3D {
        override val flying = false
        override val ready = true
        override val status = ""
        override val base = BaseCam { d -> terrain.height(d.x, d.y, d.z, 20.0) }
        override var placing: PlanetRenderer.Ghost? = null
        var w = 1f
        var h = 1f
        override fun view() = cam(w, h)
        override fun pickGround(x: Float, y: Float): V3? = view().pick(x, y)
        override fun panTo(at: V3) {}
        override fun groundHeight(d: V3) = terrain.height(d.x, d.y, d.z, 20.0)
        override fun hasModel(model: String) = false
    }

    private fun lin(c: Int) = (c / 255.0).pow(2.2)

    private fun globe(v: GlobeView, step: Int): Bitmap {
        val w = (v.width / step).toInt()
        val h = (v.height / step).toInt()
        val px = IntArray(w * h)
        val sun = Sky.sunAt(0.0)
        for (y in 0 until h) for (x in 0 until w) {
            val d = v.pick(x * step + step / 2f, y * step + step / 2f)
            if (d == null) { px[y * w + x] = 0xFF000000.toInt(); continue }
            val lit = max(0.0, d.dot(sun)).pow(0.7)
            val (la, lo) = CubeSphere.latLon(d)
            val g = 0.08 + 0.12 * ((terrain.dataHeight(la, lo) + 6000) / 12000).coerceIn(0.0, 1.0)
            val c = ((g * (0.15 + 2.2 * lit)).coerceIn(0.0, 1.0).pow(1 / 2.2) * 255).toInt()
            px[y * w + x] = (0xFF shl 24) or (c shl 16) or (c shl 8) or c
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun show(s: MoonSession, view: FakeView, name: String, backdrop: Boolean = view.mode == PlanetRenderer.Mode.GLOBE) {
        rule.setContent {
            BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
                val d = LocalDensity.current
                view.w = with(d) { maxWidth.toPx() }
                view.h = with(d) { maxHeight.toPx() }
                val bg = remember(view.w, view.h) { if (backdrop) globe(view.view(), 3) else null }
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF05070A), Color(0xFF3A3B3E))))) {
                    if (bg != null) Image(bg.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                    MoonScreen(s, view, null, onExit = {}, live = false)
                }
            }
        }
        rule.mainClock.advanceTimeBy(600)
        rule.shot(name)
    }

    private fun session(): MoonSession {
        val s = MoonSession(rule.activity, null, terrain)
        s.nav = object : MoonNav {
            override val inBase = false
            override val baseOutpost = 0
            override fun enterBase(o: Outpost) {}
            override fun enterGlobe() {}
            override fun lookAt(at: V3) {}
            override fun panTo(at: V3) {}
            override fun centre(): V3? = null
        }
        return s
    }

    private fun globeCam(lat: Double, lon: Double, alt: Double): (Float, Float) -> GlobeView = { w, h ->
        val g = GlobeCam()
        g.frame = OrbitCamera.frameFor(Geology.dir(lat, lon))
        g.altitude = alt
        g.update()
        GlobeView(g.eye, g.look - g.eye, g.up, PlanetRenderer.FOV, w, h)
    }

    private fun baseCam(s: MoonSession, o: Outpost, dist: Double = 900.0): (Float, Float) -> GlobeView = { w, h ->
        val b = BaseCam { d -> terrain.height(d.x, d.y, d.z, 20.0) }
        b.centre = o.at
        b.target = o.at
        b.dist = dist
        b.update()
        GlobeView(b.eye, b.look - b.eye, b.up, PlanetRenderer.FOV, w, h)
    }

    /** A few buildings round the start, some finished and one going up. */
    private fun builtUp(s: MoonSession) {
        val c = s.colony
        val o = c.outposts[0]
        c.techs += listOf("r_water", "r_smelt", "p_battery", "s_hangar", "s_launch", "r_store")
        for (r in Research.entries) c.earn(r, 400.0)
        o.store[Mat.METAL] = 400.0
        o.store[Mat.REGOLITH] = 400.0
        c.scan(c.survey.signals[0])
        repeat(700) { c.tick(1.0) }
        for (spec in listOf(Specs.SOLAR, Specs.SOLAR, Specs.BORE, Specs.ICE_MINER, Specs.WATER_PLANT, Specs.SMELTER, Specs.BATTERY)) {
            s.freeSpot(spec, o.at)?.let { c.place(spec, it, 0.0) }
        }
        repeat(400) { c.tick(1.0) }
        o.supply[Mat.WATER] = Supply.KEEP
        for (r in Research.entries) c.earn(r, 37.0)
    }

    @Test fun theWholeMoon() {
        val s = session()
        val o = s.colony.outposts[0]
        builtUp(s)
        s.tick(0.1)
        show(s, FakeView(PlanetRenderer.Mode.GLOBE, globeCam(-62.0, 135.0, 3_000_000.0)), "moon-globe")
        assertTrue(o.capacity > 0)
    }

    @Test fun aBase() {
        val s = session()
        builtUp(s)
        val o = s.colony.outposts[0]
        s.tick(0.1)
        val b = s.colony.buildings.firstOrNull { it.spec == Specs.SMELTER } ?: s.colony.buildings.last()
        s.pick(MoonSession.Pick.Bld(b.id))
        show(s, FakeView(PlanetRenderer.Mode.BASE, baseCam(s, o), o.id), "moon-base-card")
    }

    @Test fun placing() {
        val s = session()
        builtUp(s)
        val o = s.colony.outposts[0]
        s.tool = MoonSession.Tool.Place(Specs.BATTERY)
        val view = FakeView(PlanetRenderer.Mode.BASE, baseCam(s, o), o.id)
        val t = s.tool as MoonSession.Tool.Place
        t.at = Sky.offset(o.at, 300.0, -200.0)
        t.check = s.colony.check(Specs.BATTERY, t.at!!, 0.0)
        show(s, view, "moon-placing")
    }

    @Test fun theOutpostSheet() {
        val s = session()
        builtUp(s)
        val o = s.colony.outposts[0]
        s.openOutpost(o)
        show(s, FakeView(PlanetRenderer.Mode.BASE, baseCam(s, o), o.id), "moon-outpost-sheet")
    }

    @Test fun theStores() {
        val s = session()
        builtUp(s)
        val c = s.colony
        c.techs += listOf("l_road")
        c.earn(Research.BITS, 200.0)
        val far = Sky.offset(c.outposts[0].at, 60_000.0, 30_000.0)
        c.outposts[0].store[Mat.FUEL] = 300.0
        c.found(far)
        repeat(300) { c.tick(1.0) }
        c.buildLink(LinkKind.ROAD, c.outposts[0], c.outposts[1])
        repeat(600) { c.tick(1.0) }
        s.sheet = MoonSession.Sheet.STORES
        show(s, FakeView(PlanetRenderer.Mode.GLOBE, globeCam(-62.0, 135.0, 3_000_000.0)), "moon-stores")
    }

    @Test fun theSurveyList() {
        val s = session()
        builtUp(s)
        s.sheet = MoonSession.Sheet.SURVEY
        show(s, FakeView(PlanetRenderer.Mode.GLOBE, globeCam(-62.0, 135.0, 3_000_000.0)), "moon-survey-list")
    }

    @Test fun theBuildTray() {
        val s = session()
        builtUp(s)
        s.sheet = MoonSession.Sheet.BUILD
        show(s, FakeView(PlanetRenderer.Mode.GLOBE, globeCam(-62.0, 135.0, 3_000_000.0)), "moon-build")
    }

    @Test fun research() {
        val s = session()
        builtUp(s)
        s.sheet = MoonSession.Sheet.RESEARCH
        show(s, FakeView(PlanetRenderer.Mode.GLOBE, globeCam(-62.0, 135.0, 3_000_000.0)), "moon-research")
    }

    @Test fun aSignal() {
        val s = session()
        s.lab.select(SurveyLab.Sel.Sig(s.colony.survey.signals[0].id))
        show(s, FakeView(PlanetRenderer.Mode.GLOBE, globeCam(-80.0, 130.0, 900_000.0)), "moon-signal")
    }
}
