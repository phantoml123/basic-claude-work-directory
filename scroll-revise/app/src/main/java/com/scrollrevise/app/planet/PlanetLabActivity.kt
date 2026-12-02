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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.scrollrevise.app.ui.ScrollReviseTheme
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * A test screen for the planet version's globe (docs/planet/16-build-plan.md, phase 0): the whole Moon from real
 * NASA heights, from orbit down to a few dozen metres, to try the camera and the terrain on a phone.
 *
 * One finger drags the ground; two fingers pinch to zoom, turn to rotate and slide up or down to tilt.
 */
class PlanetLabActivity : ComponentActivity() {
    private var planet: PlanetRenderer? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val sv = SurfaceView(this)
        val r = try {
            PlanetRenderer(this, sv)
        } catch (e: Throwable) {
            // a test screen: if the renderer can't start, say why instead of crashing the app
            android.util.Log.w("PlanetLab", "Couldn't start the renderer", e)
            setContent { ScrollReviseTheme { Failed("${e.javaClass.simpleName}: ${e.message}", onClose = ::finish) } }
            return
        }
        planet = r
        sv.setOnTouchListener(Gestures(r))
        setContent {
            ScrollReviseTheme {
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
                    AndroidView({ sv }, Modifier.fillMaxSize())
                    Overlay(r, onClose = ::finish)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        planet?.resume()
    }

    override fun onPause() {
        planet?.pause()
        super.onPause()
    }

    override fun onDestroy() {
        planet?.destroy()
        planet = null
        super.onDestroy()
    }
}

@Composable
private fun Failed(why: String, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black).safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("The planet test couldn't start on this phone.", color = androidx.compose.ui.graphics.Color(0xFFDCE8F2), fontSize = 16.sp)
        Text(why, color = androidx.compose.ui.graphics.Color(0xFF9FB0C0), fontSize = 13.sp)
        Button(onClick = onClose, shape = RoundedCornerShape(12.dp)) { Text("Back") }
    }
}

@Composable
private fun Overlay(r: PlanetRenderer, onClose: () -> Unit) {
    var info by remember { mutableStateOf("") }
    LaunchedEffect(r) {
        while (true) {
            val w = r.where()
            info = if (r.status.isNotEmpty() || w == null) r.status else {
                val (lat, lon, alt) = w
                val a = if (alt >= 10_000) "%,.0f km".format(alt / 1000) else "%,.0f m".format(alt)
                "%.2f°%s %.2f°%s   %s up\n%d tiles · %.0f fps".format(
                    abs(lat), if (lat < 0) "S" else "N", abs(lon), if (lon < 0) "W" else "E", a, r.tilesShown, r.fps,
                )
            }
            delay(250)
        }
    }
    val chip = ButtonDefaults.buttonColors(
        containerColor = androidx.compose.ui.graphics.Color(0xCC101418),
        contentColor = androidx.compose.ui.graphics.Color(0xFFDCE8F2),
    )
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
            Button(onClick = onClose, colors = chip, shape = RoundedCornerShape(12.dp)) { Text("Back") }
            Text(
                info, color = androidx.compose.ui.graphics.Color(0xFFDCE8F2), fontSize = 13.sp, lineHeight = 17.sp,
                modifier = Modifier.background(androidx.compose.ui.graphics.Color(0x99101418), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { r.flyTo(-35.0, 20.0, 3_800_000.0, 5.0) }, colors = chip, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) { Text("Orbit") }
            Button(onClick = { r.flyTo(-89.4, 140.0, 9_000.0, 6.0) }, colors = chip, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) { Text("Shackleton") }
            Button(onClick = { r.faceNorth() }, colors = chip, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) { Text("North") }
        }
    }
}

/** One finger drags; two pinch (zoom), turn (rotate) and slide up or down together (tilt). */
private class Gestures(private val r: PlanetRenderer) : View.OnTouchListener {
    private var lastX = 0f
    private var lastY = 0f
    private var lastDist = 0f
    private var lastAngle = 0f
    private var lastMidY = 0f
    private var two = false

    private fun startTwo(e: MotionEvent) {
        lastDist = hypot(e.getX(1) - e.getX(0), e.getY(1) - e.getY(0))
        lastAngle = atan2(e.getY(1) - e.getY(0), e.getX(1) - e.getX(0))
        lastMidY = (e.getY(0) + e.getY(1)) / 2
        two = true
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouch(v: View, e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = e.x; lastY = e.y; two = false
                r.stopFlight()
            }
            MotionEvent.ACTION_POINTER_DOWN -> if (e.pointerCount >= 2) startTwo(e)
            MotionEvent.ACTION_POINTER_UP -> {
                if (e.pointerCount == 2) {
                    val keep = if (e.actionIndex == 0) 1 else 0
                    lastX = e.getX(keep); lastY = e.getY(keep)
                    two = false
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (e.pointerCount >= 2) {
                    if (!two) startTwo(e)
                    val d = hypot(e.getX(1) - e.getX(0), e.getY(1) - e.getY(0))
                    val a = atan2(e.getY(1) - e.getY(0), e.getX(1) - e.getX(0))
                    val my = (e.getY(0) + e.getY(1)) / 2
                    if (lastDist > 10f && d > 10f) r.pinch(d / lastDist)
                    var da = a - lastAngle
                    if (da > Math.PI) da -= (2 * Math.PI).toFloat()
                    if (da < -Math.PI) da += (2 * Math.PI).toFloat()
                    r.twist(-da)
                    // slide together (fingers moving the same way, not pinching): tilt
                    if (abs(d - lastDist) < 6f) r.tilt(my - lastMidY)
                    lastDist = d; lastAngle = a; lastMidY = my
                } else if (!two) {
                    r.drag(e.x - lastX, e.y - lastY)
                    lastX = e.x; lastY = e.y
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> two = false
        }
        return true
    }
}
