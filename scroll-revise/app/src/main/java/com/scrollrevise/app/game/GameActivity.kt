package com.scrollrevise.app.game

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.SurfaceView
import android.view.ViewConfiguration
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.scrollrevise.app.AppGraph
import com.scrollrevise.app.game.render.WorldRenderer
import com.scrollrevise.app.game.ui.GameScreen
import com.scrollrevise.app.ui.ScrollReviseTheme
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * The base-building game. The world you're looking at is drawn in 3D by [WorldRenderer]; everything you tap on (menus, the
 * Study panel with its questions) is Compose on top. Revision time only counts while a card is on
 * screen in the Study panel, never while you're just playing.
 */
class GameActivity : ComponentActivity() {
    private val graph by lazy { AppGraph.get(this) }
    private lateinit var session: GameSession
    private var renderer: WorldRenderer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        session = GameSession(this, graph)
        setContent {
            ScrollReviseTheme {
                GameScreen(
                    session = session,
                    graph = graph,
                    createRenderer = ::createRenderer,
                    renderer = { renderer },
                    onClose = ::finish,
                )
            }
        }
    }

    /** Called once the 3D view exists. Taps on the ground go to [onTap]. */
    @SuppressLint("ClickableViewAccessibility")
    private fun createRenderer(view: SurfaceView, onTap: (Pair<Int, Int>?) -> Unit): WorldRenderer {
        val r = WorldRenderer(this, view)
        renderer = r
        r.show(session.world)
        r.resume()
        val touch = Touch(r, onTap)
        view.setOnTouchListener { _, ev -> touch.onTouch(ev); true }
        return r
    }

    /** Drag to move around, pinch to zoom, twist with two fingers to turn, tap to pick a tile. */
    private inner class Touch(private val r: WorldRenderer, private val onTap: (Pair<Int, Int>?) -> Unit) {
        private val slop = ViewConfiguration.get(this@GameActivity).scaledTouchSlop
        private var lastX = 0f
        private var lastY = 0f
        private var downX = 0f
        private var downY = 0f
        private var moved = false
        private var multi = false
        private var lastAngle = 0.0
        private val scale = ScaleGestureDetector(this@GameActivity, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                r.zoom(detector.scaleFactor)
                return true
            }
        })

        fun onTouch(ev: MotionEvent) {
            scale.onTouchEvent(ev)
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.x; downY = ev.y; lastX = ev.x; lastY = ev.y
                    moved = false; multi = false
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    multi = true
                    if (ev.pointerCount >= 2) lastAngle = angle(ev)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (ev.pointerCount >= 2) {
                        val a = angle(ev)
                        var d = a - lastAngle
                        if (d > Math.PI) d -= 2 * Math.PI
                        if (d < -Math.PI) d += 2 * Math.PI
                        r.rotate(-d.toFloat())
                        lastAngle = a
                        lastX = ev.getX(0); lastY = ev.getY(0)
                    } else if (!multi) {
                        if (hypot(ev.x - downX, ev.y - downY) > slop) moved = true
                        if (moved) r.pan(ev.x - lastX, ev.y - lastY, limit())
                        lastX = ev.x; lastY = ev.y
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved && !multi) onTap(r.tileAt(ev.x, ev.y))
            }
        }

        private fun angle(ev: MotionEvent) = atan2((ev.getY(1) - ev.getY(0)).toDouble(), (ev.getX(1) - ev.getX(0)).toDouble())
        private fun limit() = session.world.state.gridSize / 2 + 2.5
    }

    private var paused = false

    override fun onResume() {
        super.onResume()
        renderer?.resume()
        // Back from another app: the base ran at half speed meanwhile.
        if (paused) session.catchUp()
        paused = false
    }

    override fun onPause() {
        paused = true
        renderer?.pause()
        session.save()
        graph.clock.stop()
        super.onPause()
    }

    override fun onDestroy() {
        renderer?.destroy()
        renderer = null
        super.onDestroy()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        graph.clock.activity()
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        graph.clock.activity()
        return super.dispatchKeyEvent(event)
    }
}
