package com.scrollrevise.app.planet

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.view.MotionEvent
import android.view.SurfaceView
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.scrollrevise.app.AppGraph
import com.scrollrevise.app.game.ui.GameText
import com.scrollrevise.app.game.ui.Ui
import com.scrollrevise.app.ui.ScrollReviseTheme
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * The game: colonising the Moon (docs/planet). Loads the Moon's real heights, then the game (or starts a new one at
 * Shackleton), and shows it in two views: the whole Moon, and the base view round an outpost.
 *
 * Time only passes on the Moon while this screen is open. Revision time counts only while a card is up in Study.
 */
class MoonActivity : ComponentActivity() {
    private val graph by lazy { AppGraph.get(this) }
    private var renderer: PlanetRenderer? = null
    private var session: MoonSession? = null
    private var loaded by mutableStateOf<Pair<MoonSession, PlanetRenderer>?>(null)
    private var failed by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        com.scrollrevise.app.GoalReminder.schedule(this)
        val sv = SurfaceView(this)
        setContent {
            ScrollReviseTheme {
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
                    AndroidView({ sv }, Modifier.fillMaxSize())
                    val l = loaded
                    val f = failed
                    when {
                        f != null -> Failed(f, ::finish)
                        l != null -> MoonScreen(l.first, l.second, graph, onExit = ::backToMenu)
                        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            GameText("Loading the Moon…", size = 16.sp, color = Ui.InkSoft)
                        }
                    }
                }
            }
        }
        thread(name = "moon-load") {
            try {
                val terrain = assets.open("planet/moon_global.bin").use { g -> assets.open("planet/moon_south.bin").use { s -> MoonTerrain.load(g, s) } }
                val s = MoonSession(this, graph, terrain)
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    try {
                        start(sv, s, terrain)
                    } catch (e: Throwable) {
                        android.util.Log.w("Moon", "Couldn't start", e)
                        failed = "${e.javaClass.simpleName}: ${e.message}"
                    }
                }
            } catch (e: Throwable) {
                android.util.Log.w("Moon", "Couldn't load", e)
                runOnUiThread { failed = "${e.javaClass.simpleName}: ${e.message}" }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun start(sv: SurfaceView, s: MoonSession, terrain: MoonTerrain) {
        val r = PlanetRenderer(this, sv, terrain)
        r.colony = s.colony
        renderer = r
        session = s
        s.nav = object : MoonNav {
            override val inBase get() = r.mode == PlanetRenderer.Mode.BASE
            override val baseOutpost get() = r.baseOutpost
            override fun enterBase(o: Outpost) { s.colony.focus = o.id; r.enterBase(o, s.colony.siteRadius) }
            override fun enterGlobe() = r.enterGlobe()
            override fun lookAt(at: V3) = r.lookAt(at)
            override fun panTo(at: V3) = r.panTo(at)
            override fun centre(): V3? = r.view()?.let { r.pickGround(it.width / 2, it.height / 2) }
        }
        // start looking at the whole Moon over the home base
        s.focusOutpost()?.let { r.globe.frame = OrbitCamera.frameFor(it.at) }
        sv.setOnTouchListener(Gestures(r, s, resources.displayMetrics.density))
        r.resume()
        loaded = s to r
    }

    /** Back to the home screen (start it if there isn't one under the game). */
    private fun backToMenu() {
        session?.let { runCatching { it.save() } }
        if (isTaskRoot) startActivity(android.content.Intent(this, com.scrollrevise.app.MainActivity::class.java))
        finish()
    }

    override fun onResume() {
        super.onResume()
        renderer?.resume()
        graph.clock.resume()
    }

    override fun onPause() {
        renderer?.pause()
        session?.let { runCatching { it.save() } }
        graph.clock.pause()
        super.onPause()
    }

    override fun onDestroy() {
        renderer?.destroy()
        renderer = null
        super.onDestroy()
    }
}

@Composable
private fun Failed(why: String, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black).safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("The Moon couldn't start on this phone.", color = androidx.compose.ui.graphics.Color(0xFFDCE8F2), fontSize = 16.sp)
        androidx.compose.foundation.text.selection.SelectionContainer {
            Text(why, color = androidx.compose.ui.graphics.Color(0xFF9FB0C0), fontSize = 13.sp)
        }
        Button(onClick = onClose, shape = RoundedCornerShape(12.dp)) { Text("Back") }
    }
}

/**
 * Touch on the 3D view. On the whole Moon: one finger turns the globe (or swings a new satellite's strip), two pinch to
 * zoom; a tap picks what's under it: an outpost (which flies down into its base), a survey mark or a link. In a base:
 * one finger goes round, two pinch to zoom; a tap picks a building. While placing, one finger on the hologram drags it
 * over the ground, and the view follows it when you let go.
 */
private class Gestures(private val r: PlanetRenderer, private val s: MoonSession, private val dp: Float) : View.OnTouchListener {
    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var downAt = 0L
    private var moved = false
    private var lastDist = 0f
    private var lastAngle = 0f
    private var lastMidX = 0f
    private var lastMidY = 0f
    private var two = false
    /** Dragging the hologram of a building being placed (one finger that started on it). */
    private var dragging = false

    /** Did a touch start on the hologram of the building being placed? */
    private fun grabbingGhost(x: Float, y: Float): Boolean {
        if (r.mode != PlanetRenderer.Mode.BASE || r.flying) return false
        val t = s.tool as? MoonSession.Tool.Place ?: return false
        val at = t.at ?: return false
        val v = r.view() ?: return false
        val p = at * (MoonTerrain.RADIUS + r.groundHeight(at) + 5.0)
        val q = v.project(p) ?: return false
        val reach = maxOf(60 * dp, v.pxPerKm(p) * t.spec.foot.radius.toFloat() / 1000f)
        return hypot(q.x - x, q.y - y) <= reach
    }

    private fun startTwo(e: MotionEvent) {
        lastDist = hypot(e.getX(1) - e.getX(0), e.getY(1) - e.getY(0))
        lastAngle = atan2(e.getY(1) - e.getY(0), e.getX(1) - e.getX(0))
        lastMidX = (e.getX(0) + e.getX(1)) / 2
        lastMidY = (e.getY(0) + e.getY(1)) / 2
        two = true
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouch(v: View, e: MotionEvent): Boolean {
        if (!r.ready) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = e.x; lastY = e.y; two = false
                downX = e.x; downY = e.y; downAt = e.eventTime; moved = false
                dragging = grabbingGhost(e.x, e.y)
            }
            MotionEvent.ACTION_POINTER_DOWN -> if (e.pointerCount >= 2) { startTwo(e); moved = true }
            MotionEvent.ACTION_POINTER_UP -> if (e.pointerCount == 2) {
                val keep = if (e.actionIndex == 0) 1 else 0
                lastX = e.getX(keep); lastY = e.getY(keep)
                two = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (e.pointerCount >= 2) {
                    if (!two) startTwo(e)
                    val d = hypot(e.getX(1) - e.getX(0), e.getY(1) - e.getY(0))
                    val a = atan2(e.getY(1) - e.getY(0), e.getX(1) - e.getX(0))
                    val mx = (e.getX(0) + e.getX(1)) / 2
                    val my = (e.getY(0) + e.getY(1)) / 2
                    if (lastDist > 10f && d > 10f) r.pinch(d / lastDist)
                    var da = a - lastAngle
                    if (da > Math.PI) da -= (2 * Math.PI).toFloat()
                    if (da < -Math.PI) da += (2 * Math.PI).toFloat()
                    r.twist(-da)
                    lastDist = d; lastAngle = a; lastMidX = mx; lastMidY = my
                } else if (!two) {
                    if (hypot(e.x - downX, e.y - downY) > 10 * dp) moved = true
                    if (moved) {
                        val view = r.view()
                        if (dragging) {
                            // the hologram follows the finger over the ground
                            r.pickGround(e.x, e.y)?.let { at -> (s.tool as? MoonSession.Tool.Place)?.let { t -> t.at = at; s.recheck() } }
                        } else if (s.lab.editing != null && view != null && r.mode == PlanetRenderer.Mode.GLOBE) {
                            val a = view.pick(lastX, lastY)
                            val b = view.pick(e.x, e.y)
                            if (a != null && b != null) s.lab.dragEdit(a, b)
                        } else r.drag(e.x - lastX, e.y - lastY)
                    }
                    lastX = e.x; lastY = e.y
                }
            }
            MotionEvent.ACTION_UP -> {
                if (dragging && moved) (s.tool as? MoonSession.Tool.Place)?.at?.let { r.panTo(it) }
                else if (!moved && !two && e.eventTime - downAt < 400) tap(e.x, e.y)
                two = false
                dragging = false
            }
            MotionEvent.ACTION_CANCEL -> two = false
        }
        return true
    }

    private fun tap(x: Float, y: Float) {
        val v = r.view() ?: return
        if (r.flying) return
        val c = s.colony
        if (r.mode == PlanetRenderer.Mode.GLOBE) {
            if (s.lab.editing != null || s.tool is MoonSession.Tool.Found) return
            // an outpost
            val o = c.outposts.mapNotNull { o ->
                val p = o.at * (MoonTerrain.RADIUS + 2000.0)
                if (!v.facing(p)) return@mapNotNull null
                v.project(p)?.let { q -> o to hypot(q.x - x, q.y - y) }
            }.filter { it.second < 30 * dp }.minByOrNull { it.second }?.first
            if (o != null) {
                if (s.tool is MoonSession.Tool.Join) { s.tapOutpostForLink(o); return }
                s.lab.select(null)
                s.pick(MoonSession.Pick.Out(o.id))
                s.nav?.enterBase(o)
                return
            }
            if (s.tool != null) return
            // the survey
            if (s.lab.layer == SurveyLab.Layer.SURVEY) {
                val hit = s.lab.hit(v, x, y, dp)
                if (hit != null) { s.pick(null); s.lab.select(hit); return }
            }
            // a link
            val link = c.links.mapNotNull { l ->
                val a = c.outpost(l.a)?.at ?: return@mapNotNull null
                val b = c.outpost(l.b)?.at ?: return@mapNotNull null
                val best = (0..40).mapNotNull { k ->
                    val t = k / 40.0
                    val ang = kotlin.math.acos(a.dot(b).coerceIn(-1.0, 1.0))
                    val p = if (ang < 1e-9) a else (a * (kotlin.math.sin((1 - t) * ang) / kotlin.math.sin(ang)) + b * (kotlin.math.sin(t * ang) / kotlin.math.sin(ang))).norm()
                    val q = p * MoonTerrain.RADIUS
                    if (!v.facing(q)) null else v.project(q)?.let { hypot(it.x - x, it.y - y) }
                }.minOrNull() ?: return@mapNotNull null
                l to best
            }.filter { it.second < 16 * dp }.minByOrNull { it.second }?.first
            if (link != null) { s.lab.select(null); s.pick(MoonSession.Pick.Lnk(link.id)); return }
            s.pick(null)
            s.lab.select(null)
        } else {
            if (s.tool != null) return
            val o = c.outpost(r.baseOutpost) ?: return
            val hit = c.buildingsAt(o).mapNotNull { b ->
                val p = b.at * (MoonTerrain.RADIUS + b.ground + 10.0)
                if (!v.facing(p)) return@mapNotNull null
                val q = v.project(p) ?: return@mapNotNull null
                val reach = maxOf(28 * dp, v.pxPerKm(p) * b.spec.foot.radius.toFloat() / 1000f * 0.8f)
                val d = hypot(q.x - x, q.y - y)
                if (d <= reach) b to d / reach else null
            }.minByOrNull { it.second }?.first
            if (hit != null) s.pick(MoonSession.Pick.Bld(hit.id)) else s.pick(null)
        }
    }
}

/** How far a number is from zero, for readouts. */
@Suppress("unused")
private fun absf(x: Float) = abs(x)
