package com.scrollrevise.app.planet

import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** A rotation in double precision. */
data class Quat(val w: Double, val x: Double, val y: Double, val z: Double) {
    operator fun times(q: Quat) = Quat(
        w * q.w - x * q.x - y * q.y - z * q.z,
        w * q.x + x * q.w + y * q.z - z * q.y,
        w * q.y - x * q.z + y * q.w + z * q.x,
        w * q.z + x * q.y - y * q.x + z * q.w,
    )
    fun rotate(v: V3): V3 {
        val u = V3(x, y, z)
        val t = u.cross(v) * 2.0
        return v + t * w + u.cross(t)
    }
    fun norm(): Quat { val l = sqrt(w * w + x * x + y * y + z * z); return Quat(w / l, x / l, y / l, z / l) }

    companion object {
        val IDENTITY = Quat(1.0, 0.0, 0.0, 0.0)
        fun axisAngle(axis: V3, angle: Double): Quat {
            val a = axis.norm()
            val s = sin(angle / 2)
            return Quat(cos(angle / 2), a.x * s, a.y * s, a.z * s)
        }
        /** The rotation taking local x, y, z to the given (orthonormal, right-handed) axes. */
        fun fromAxes(x: V3, y: V3, z: V3): Quat {
            val m00 = x.x; val m10 = x.y; val m20 = x.z
            val m01 = y.x; val m11 = y.y; val m21 = y.z
            val m02 = z.x; val m12 = z.y; val m22 = z.z
            val tr = m00 + m11 + m22
            return if (tr > 0) {
                val s = sqrt(tr + 1.0) * 2
                Quat(0.25 * s, (m21 - m12) / s, (m02 - m20) / s, (m10 - m01) / s)
            } else if (m00 > m11 && m00 > m22) {
                val s = sqrt(1.0 + m00 - m11 - m22) * 2
                Quat((m21 - m12) / s, 0.25 * s, (m01 + m10) / s, (m02 + m20) / s)
            } else if (m11 > m22) {
                val s = sqrt(1.0 + m11 - m00 - m22) * 2
                Quat((m02 - m20) / s, (m01 + m10) / s, 0.25 * s, (m12 + m21) / s)
            } else {
                val s = sqrt(1.0 + m22 - m00 - m11) * 2
                Quat((m10 - m01) / s, (m02 + m20) / s, (m12 + m21) / s, 0.25 * s)
            }.norm()
        }
        fun slerp(a: Quat, b0: Quat, t: Double): Quat {
            var b = b0
            var d = a.w * b.w + a.x * b.x + a.y * b.y + a.z * b.z
            if (d < 0) { b = Quat(-b.w, -b.x, -b.y, -b.z); d = -d }
            if (d > 0.9995) return Quat(a.w + (b.w - a.w) * t, a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t).norm()
            val th = acos(d)
            val s = sin(th)
            val wa = sin((1 - t) * th) / s
            val wb = sin(t * th) / s
            return Quat(a.w * wa + b.w * wb, a.x * wa + b.x * wb, a.y * wa + b.y * wb, a.z * wa + b.z * wb)
        }
    }
}

/**
 * The planet camera: one continuous camera from orbit down to the ground (docs/planet/01-globe-camera-terrain.md).
 *
 * It always looks at a point on the ground (the middle of the screen). It's placed from that point: how high
 * above it, how far tilted (pitch) and which way it faces (heading). Tilting turns it *around that point*, so the
 * ground you're looking at stays put. Far out, it looks at the middle of the globe; as it comes down it tilts
 * towards the horizon by itself; a two-finger drag can tilt it further or less. It never goes into the ground.
 *
 * Plain Kotlin (unit-tested); the renderer reads [eye], [lookAt] and [up] each frame.
 */
class OrbitCamera(private val groundHeight: (V3) -> Double) {
    /** Local frame at the target: x east-ish (screen right), y north-ish (screen up), z out of the ground. */
    var frame: Quat = frameFor(V3(0.0, -0.6, 0.8).norm())
    /** Height of the camera above the ground at the target, in metres. */
    var altitude = 4_000_000.0
        set(v) { field = v.coerceIn(MIN_ALT, MAX_ALT) }
    /** Extra tilt the player has added (radians), on top of the automatic tilt. */
    var pitchOffset = 0.0
    /** Turn about the target's up direction (radians). */
    var heading = 0.0

    val target: V3 get() = frame.rotate(V3(0.0, 0.0, 1.0))
    private val north: V3 get() = frame.rotate(V3(0.0, 1.0, 0.0))
    private val east: V3 get() = frame.rotate(V3(1.0, 0.0, 0.0))

    /** How "far out" the camera is: 1 in orbit (looking at the globe's middle), 0 near the ground. */
    val farness: Double get() = MoonTerrain.smoothstep(60_000.0, 1_500_000.0, altitude)
    /** The pitch actually used: 0 looking straight down, up to [MAX_PITCH] towards the horizon. */
    val pitch: Double get() = ((1 - farness) * AUTO_PITCH + pitchOffset * (1 - farness)).coerceIn(0.0, MAX_PITCH)

    var eye = V3(0.0, 0.0, 0.0); private set
    var lookAt = V3(0.0, 0.0, 0.0); private set
    var up = V3(0.0, 1.0, 0.0); private set

    /** Work out where the camera is. Call once a frame, after changing anything. */
    fun update() {
        val t = target
        val rg = MoonTerrain.RADIUS + groundHeight(t)
        val f = farness
        val hq = Quat.axisAngle(t, heading)
        val fw = hq.rotate(north)
        val p = pitch
        val ground = t * rg
        lookAt = ground * (1 - f)
        val back = t * cos(p) - fw * sin(p)
        var e = lookAt + back * (altitude + f * rg)
        // never below the ground (with a little clearance)
        val ed = e.norm()
        val floor = MoonTerrain.RADIUS + groundHeight(ed) + CLEARANCE
        if (e.length() < floor) e = ed * floor
        eye = e
        up = (t * sin(p) + fw * cos(p)).norm()
    }

    /** The distance from the eye to the point it looks at. */
    val viewDistance: Double get() = (eye - lookAt).length()

    /**
     * One finger dragged by (dx, dy) pixels on a screen [height] pixels tall with a vertical field of view [fovY]:
     * the ground moves with the finger.
     */
    fun drag(dx: Double, dy: Double, height: Double, fovY: Double) {
        val rg = MoonTerrain.RADIUS + groundHeight(target)
        val metresPerPixel = 2 * tan(fovY / 2) * min(viewDistance, altitude + rg * farness) / height
        val k = metresPerPixel / rg
        // turn the heading into the frame so screen directions match
        val hq = Quat.axisAngle(V3(0.0, 0.0, 1.0), heading)
        val ax = hq.rotate(V3(0.0, 1.0, 0.0))
        val ay = hq.rotate(V3(1.0, 0.0, 0.0))
        frame = (frame * Quat.axisAngle(ax, -dx * k) * Quat.axisAngle(ay, -dy * k / max(0.3, cos(pitch)))).norm()
    }

    /** Pinch: [scale] > 1 zooms in. The view moves a little towards [focus] (the ground under the fingers). */
    fun pinch(scale: Double, focus: V3?) {
        val before = altitude
        altitude = altitude / scale
        if (focus != null && scale > 1) {
            val t = target
            val f = focus.norm()
            val ang = acos(t.dot(f).coerceIn(-1.0, 1.0))
            if (ang > 1e-9) {
                val move = ang * (1 - altitude / before)
                val axis = t.cross(f).norm()
                val q = Quat.axisAngle(axis, move)
                frame = (q * frame).norm()
            }
        }
    }

    /** Two fingers dragged up or down by [dy] pixels: tilt more or less. */
    fun tilt(dy: Double, height: Double) {
        pitchOffset = (pitchOffset - dy / height * 1.6).coerceIn(-AUTO_PITCH, MAX_PITCH)
    }

    /** Two fingers turned by [angle] radians. */
    fun twist(angle: Double) { heading += angle }

    /** Face north again. */
    fun faceNorth() { heading = 0.0 }

    companion object {
        const val MIN_ALT = 40.0
        const val MAX_ALT = 9_000_000.0
        const val CLEARANCE = 15.0
        val AUTO_PITCH = Math.toRadians(62.0)
        val MAX_PITCH = Math.toRadians(80.0)

        /** A frame at [d] with y pointing north (any frame at the poles). */
        fun frameFor(d: V3): Quat {
            val z = d.norm()
            var x = V3(0.0, 1.0, 0.0).cross(z)
            if (x.length() < 1e-6) x = V3(1.0, 0.0, 0.0)
            x = x.norm()
            val y = z.cross(x)
            return Quat.fromAxes(x, y, z)
        }

        /** Altitude for a smooth, constant-feeling zoom when animating between two altitudes. */
        fun logLerp(a: Double, b: Double, t: Double) = exp(ln(a) + (ln(b) - ln(a)) * t)

    }
}
