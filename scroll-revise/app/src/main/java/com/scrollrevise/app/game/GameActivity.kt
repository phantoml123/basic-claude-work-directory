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
        com.scrollrevise.app.GoalReminder.schedule(this)
        session = GameSession(this, graph)
        setContent {
            ScrollReviseTheme {
                GameScreen(
                    session = session,
                    graph = graph,
                    createRenderer = ::createRenderer,
                    renderer = { renderer },
                    onClose = ::backToMenu,
                )
            }
        }
    }

    /** Back to the home screen: there may be none under the game (opened on its own), so start it if not. */
    private fun backToMenu() {
        if (isTaskRoot) startActivity(android.content.Intent(this, com.scrollrevise.app.MainActivity::class.java))
        finish()
    }

    /** Called once the 3D view exists. Taps on the ground go to [onTap]. */
    @SuppressLint("ClickableViewAccessibility")
    private fun createRenderer(view: SurfaceView, onTap: (Pair<Double, Double>?) -> Unit): WorldRenderer {
        val r = WorldRenderer(this, view)
        renderer = r
        r.show(session.world)
        r.resume()
        val touch = Touch(r, onTap)
        view.setOnTouchListener { _, ev -> touch.onTouch(ev); true }
        return r
    }

    /** Drag with one finger to orbit round the base, pinch to zoom, tap to pick a building or a spot on the ground. */
    private inner class Touch(private val r: WorldRenderer, private val onTap: (Pair<Double, Double>?) -> Unit) {
        private val slop = ViewConfiguration.get(this@GameActivity).scaledTouchSlop
        private var lastX = 0f
        private var lastY = 0f
        private var downX = 0f
        private var downY = 0f
        private var moved = false
        private var multi = false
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
                MotionEvent.ACTION_POINTER_DOWN -> multi = true
                MotionEvent.ACTION_MOVE -> if (!multi && ev.pointerCount == 1) {
                    if (hypot(ev.x - downX, ev.y - downY) > slop) moved = true
                    if (moved) r.orbit(ev.x - lastX, ev.y - lastY)
                    lastX = ev.x; lastY = ev.y
                }
                MotionEvent.ACTION_UP -> if (!moved && !multi) onTap(r.groundAt(ev.x, ev.y))
            }
        }
    }

    private var paused = false

    override fun onResume() {
        super.onResume()
        renderer?.resume()
        // Back from another app: nothing happened meanwhile (time only passes while the game is open).
        if (paused) session.resume()
        paused = false
        // A study card (or an asteroid's question) still up: keep timing the revision.
        graph.clock.resume()
    }

    override fun onPause() {
        paused = true
        renderer?.pause()
        session.save()
        session.balanceLog.closing(session)
        graph.clock.pause()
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
