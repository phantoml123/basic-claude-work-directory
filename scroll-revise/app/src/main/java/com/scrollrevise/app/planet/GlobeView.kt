package com.scrollrevise.app.planet

import androidx.compose.ui.geometry.Offset
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * One frame's planet camera, for drawing on top of the globe and for working out what a tap hit: planet space (metres,
 * the Moon's centre at the origin) to screen pixels and back. Plain maths, so the overlay can be drawn and tested
 * without the 3D renderer.
 */
class GlobeView(val eye: V3, look: V3, up: V3, fovYDeg: Double, val width: Float, val height: Float) {
    private val f = look.norm()
    private val r = f.cross(up).norm()
    private val u = r.cross(f)
    private val focal = height / 2.0 / tan(Math.toRadians(fovYDeg) / 2)
    /** Height of the eye above the Moon's reference radius (m). */
    val altitude = eye.length() - R

    /** Where a point lands on the screen, or null if it's behind the camera. */
    fun project(p: V3): Offset? {
        val d = p - eye
        val z = d.dot(f)
        if (z < 1.0) return null
        return Offset((width / 2 + d.dot(r) / z * focal).toFloat(), (height / 2 - d.dot(u) / z * focal).toFloat())
    }

    /** Is a point on the ground on the side of the Moon facing the camera (not round the back)? */
    fun facing(p: V3): Boolean = p.norm().dot(eye - p) > 0

    /** Is a point above the ground (a satellite, a drone) in sight, not hidden behind the Moon? */
    fun inSight(p: V3): Boolean {
        val d = p - eye
        val len = d.length()
        val dir = d * (1 / len)
        val b = eye.dot(dir)
        val c = eye.dot(eye) - R * R
        val disc = b * b - c
        if (disc <= 0) return true
        val t = -b - sqrt(disc)
        return t <= 0 || t >= len
    }

    /** Screen pixels per kilometre on the ground at [p] (for sizing marks to the ground). */
    fun pxPerKm(p: V3): Float = (focal / max((p - eye).dot(f), 1.0) * 1000.0).toFloat()

    /** The direction a screen point looks along (a unit vector from the eye). */
    fun ray(x: Float, y: Float): V3 = (f + r * ((x - width / 2) / focal) + u * (-(y - height / 2) / focal)).norm()

    /** The direction (unit vector) of the ground under a screen point, or null if it misses the Moon. */
    fun pick(x: Float, y: Float): V3? {
        val dir = (f + r * ((x - width / 2) / focal) + u * (-(y - height / 2) / focal)).norm()
        val b = eye.dot(dir)
        val c = eye.dot(eye) - R * R
        val disc = b * b - c
        if (disc < 0) return null
        val t = -b - sqrt(disc)
        if (t < 0) return null
        return (eye + dir * t).norm()
    }

    /** The globe's outline on screen when it's all in view: centre and radius (pixels). */
    fun limb(): Pair<Offset, Float>? {
        val c = project(V3(0.0, 0.0, 0.0)) ?: return null
        val e = eye.length()
        if (e < R * 1.05) return null
        val w = eye.cross(if (kotlin.math.abs(eye.norm().y) < 0.9) V3(0.0, 1.0, 0.0) else V3(1.0, 0.0, 0.0)).norm()
        val k = R / e
        val edge = eye * (k * k) + w * (R * sqrt(1 - k * k))
        val p = project(edge) ?: return null
        return c to (p - c).getDistance()
    }

    /** Which way north is on the screen at the middle of the view (radians clockwise from straight up). */
    fun northAngle(): Float {
        val t = pick(width / 2, height / 2) ?: eye.norm()
        val east = V3(0.0, 1.0, 0.0).cross(t).let { if (it.length() < 1e-6) V3(1.0, 0.0, 0.0) else it.norm() }
        val north = t.cross(east)
        val a = project(t * R) ?: return 0f
        val b = project((t + north * 0.002).norm() * R) ?: return 0f
        return atan2((b.x - a.x).toDouble(), -(b.y - a.y).toDouble()).toFloat()
    }

    companion object {
        val R = MoonTerrain.RADIUS

        /** From the orbit camera, as the renderer places it. */
        fun of(cam: OrbitCamera, width: Float, height: Float, fovYDeg: Double = PlanetRenderer.FOV) =
            GlobeView(cam.eye, cam.lookAt - cam.eye, cam.up, fovYDeg, width, height)
    }
}
