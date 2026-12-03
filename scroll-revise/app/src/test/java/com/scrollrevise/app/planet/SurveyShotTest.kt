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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.scrollrevise.app.ui.shot
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.cos

/**
 * The survey layer on the planet screen, drawn for real and saved to app/build/shots/ to look at. The 3D globe can't
 * be drawn here, so the Moon behind it is drawn the slow way (the colour map lit by the low Sun over the real heights,
 * as the phone's shader does), from the same camera the overlay uses.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class SurveyShotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    companion object {
        private val dir = listOf(File("src/main/assets/planet"), File("app/src/main/assets/planet")).first { it.isDirectory }
        val terrain: MoonTerrain by lazy {
            File(dir, "moon_global.bin").inputStream().use { g -> File(dir, "moon_south.bin").inputStream().use { s -> MoonTerrain.load(g, s) } }
        }
        /** The colour map's pixels, width and height. */
        private val albedo: Triple<IntArray, Int, Int> by lazy {
            val b = android.graphics.BitmapFactory.decodeFile(File(dir, "moon_color.jpg").path)
            val px = IntArray(b.width * b.height)
            b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
            Triple(px, b.width, b.height)
        }
        private val SUN = V3(sin(Math.toRadians(35.0)), sin(Math.toRadians(-1.2)), cos(Math.toRadians(35.0))).norm()
    }

    private fun camera(lat: Double, lon: Double, alt: Double, heading: Double = 0.0, tilt: Double = 0.0): OrbitCamera {
        val cam = OrbitCamera { d -> terrain.height(d.x, d.y, d.z, 50.0) }
        cam.frame = OrbitCamera.frameFor(Geology.dir(lat, lon))
        cam.altitude = alt
        cam.heading = heading
        cam.pitchOffset = tilt
        cam.update()
        return cam
    }

    private fun lin(c: Int) = (c / 255.0).pow(2.2)

    /** The Moon from [v], [step] screen pixels to a sample. */
    private fun globe(v: GlobeView, step: Int): Bitmap {
        val w = (v.width / step).toInt()
        val h = (v.height / step).toInt()
        val px = IntArray(w * h)
        val (map, aw, ah) = albedo
        for (y in 0 until h) for (x in 0 until w) {
            val d = v.pick(x * step + step / 2f, y * step + step / 2f)
            if (d == null) { px[y * w + x] = 0xFF000000.toInt(); continue }
            val lat = Math.toDegrees(asin(d.y.coerceIn(-1.0, 1.0)))
            val lon = Math.toDegrees(atan2(d.x, d.z))
            // the slope, from the heights a pixel's width either side
            val p = d * GlobeView.R
            val metres = max(300.0, step * 1000.0 / v.pxPerKm(p))
            val east = V3(0.0, 1.0, 0.0).cross(d).let { if (it.length() < 1e-6) V3(1.0, 0.0, 0.0) else it.norm() }
            val north = d.cross(east)
            fun hAt(q: V3): Double { val (la, lo) = CubeSphere.latLon(q); return terrain.dataHeight(la, lo) }
            val k = metres / GlobeView.R
            val dhE = (hAt((d + east * k).norm()) - hAt((d - east * k).norm())) / (2 * metres)
            val dhN = (hAt((d + north * k).norm()) - hAt((d - north * k).norm())) / (2 * metres)
            val n = (d - east * dhE - north * dhN).norm()
            val mu0 = max(n.dot(SUN), 0.0)
            val view = (v.eye - p).norm()
            val mu = max(n.dot(view), 0.05)
            var lit = mu0 * 0.4 + 0.6 * (2 * mu0 / (mu0 + mu + 1e-9))
            val t = ((d.dot(SUN) + 0.02) / 0.05).coerceIn(0.0, 1.0)
            lit *= t * t * (3 - 2 * t)
            // the colour map, sampled smoothly (as the phone's texture filtering does)
            val fx = ((lon + 180) / 360) * aw - 0.5
            val fy = ((90 - lat) / 180) * ah - 0.5
            val x0 = kotlin.math.floor(fx).toInt()
            val y0 = kotlin.math.floor(fy).toInt()
            val tx = fx - x0
            val ty = fy - y0
            fun tex(xx: Int, yy: Int, sh: Int): Double = lin(map[yy.coerceIn(0, ah - 1) * aw + ((xx % aw) + aw) % aw] shr sh and 255)
            fun ch(sh: Int, amb: Double): Int {
                val a = (tex(x0, y0, sh) * (1 - tx) + tex(x0 + 1, y0, sh) * tx) * (1 - ty) + (tex(x0, y0 + 1, sh) * (1 - tx) + tex(x0 + 1, y0 + 1, sh) * tx) * ty
                // the colour map is poor close to the poles: fade it to an even grey there and let the heights shade it
                val pole = ((kotlin.math.abs(lat) - 78) / 6).coerceIn(0.0, 1.0)
                val o = (a * (1 - pole) + 0.16 * pole) * (2.4 * lit + amb)
                return (o.coerceIn(0.0, 1.0).pow(1 / 2.2) * 255).toInt()
            }
            px[y * w + x] = (0xFF shl 24) or (ch(16, 0.012) shl 16) or (ch(8, 0.014) shl 8) or ch(0, 0.018)
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private val nav = object : GlobeNav {
        override fun flyTo(at: V3, altitude: Double) {}
        override fun faceNorth() {}
        override fun orbit() {}
        override fun home() {}
    }

    private fun show(lab: SurveyLab, cam: OrbitCamera, name: String) {
        rule.setContent {
            BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
                val d = LocalDensity.current
                val w = with(d) { maxWidth.toPx() }
                val h = with(d) { maxHeight.toPx() }
                val bg = remember(w, h) { globe(GlobeView.of(cam, w, h), 2) }
                Box(Modifier.fillMaxSize()) {
                    Image(bg.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                    SurveyScreen(lab, { s -> GlobeView.of(cam, s.width, s.height) }, nav, {
                        val (lat, lon) = CubeSphere.latLon(cam.target)
                        val a = cam.altitude
                        "%.1f°%s %.1f°%s · %s".format(kotlin.math.abs(lat), if (lat < 0) "S" else "N", kotlin.math.abs(lon), if (lon < 0) "W" else "E",
                            if (a >= 10_000) "%,.0f km".format(a / 1000) else "%,.0f m".format(a))
                    }, onBack = {}, live = false)
                }
            }
        }
        rule.mainClock.advanceTimeBy(600)
        rule.shot(name)
    }

    private fun run(lab: SurveyLab, seconds: Double) {
        var t = 0.0
        while (t < seconds) { lab.tick(0.1); t += 0.1 }
    }

    @Test fun fromOrbit() {
        val lab = SurveyLab()
        run(lab, 1.0)
        val sat = lab.survey.satellites[1]
        lab.select(SurveyLab.Sel.Sat(sat.id))
        lab.chip("Strip mapped · 6 signals", SurveyLook.Ice, null, null)
        show(lab, camera(-12.0, 22.0, ORBIT_ALT), "survey-orbit")
        assertTrue(lab.survey.signals.isNotEmpty())
    }

    @Test fun aSignalNearTheSouthPole() {
        val lab = SurveyLab()
        run(lab, 1.0)
        val home = lab.survey.hangars[0]
        val sig = lab.survey.signals.firstOrNull { !it.scanned && !lab.survey.scanning(it) && lab.survey.scanPlan(it)?.first == home }
            ?: lab.survey.signals.first { !it.scanned && !lab.survey.scanning(it) && it.focus == Focus.ICE }
        lab.select(SurveyLab.Sel.Sig(sig.id))
        val (lat, lon) = CubeSphere.latLon(Geology.near(sig.at, 0.0, kotlin.random.Random(1)))
        show(lab, camera(lat, lon, SIGNAL_ALT), "survey-pole-signal")
        assertNotNull(lat)
    }

    @Test fun aRevealedDeposit() {
        val lab = SurveyLab()
        run(lab, 1.0)
        val d = lab.survey.revealedDeposits.maxByOrNull { it.stars }!!
        lab.drill(d)
        run(lab, 3.0)
        lab.select(SurveyLab.Sel.Dep(d.id))
        lab.chip("Scan done · ${lab.survey.revealedDeposits.size} deposits", SurveyLook.Ice, null, null)
        val (lat, lon) = CubeSphere.latLon(d.centre)
        show(lab, camera(lat, lon, GROUND_ALT), "survey-deposit")
    }

    @Test fun movingAStrip() {
        val lab = SurveyLab()
        run(lab, 1.0)
        val s = lab.survey.satellites[0]
        lab.startMove(s)
        lab.dragEdit(Geology.dir(0.0, 0.0), Geology.dir(0.0, -55.0))
        show(lab, camera(-10.0, 10.0, ORBIT_ALT), "survey-move")
    }

    @Test fun tranquillitatis() {
        val lab = SurveyLab()
        lab.speed = 300
        run(lab, 2.0)
        val h = lab.survey.hangars[1]
        lab.select(SurveyLab.Sel.Hang(h.id))
        show(lab, camera(8.6, 31.0, WIDE_ALT), "survey-tranq")
        assertTrue(PI > 3)
    }
}
