package com.scrollrevise.app.planet

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The Sun over the Moon (docs/planet/06-power-heat.md): where it is at any moment of the game, and whether a spot on the
 * ground can see it, worked out from the real terrain round that spot.
 *
 * A lunar day (sunrise to sunrise) takes [DAY_SECONDS] of play. The Sun stays within a degree and a half of the equator,
 * so near the poles it skims the horizon all day long: what lights a spot there is whether the ground round it is lower
 * than the spot (a crater rim, lit most of the time) or higher (a crater floor, never lit). Elsewhere it's simply day,
 * then night.
 */
class Sky(private val ground: (V3) -> Double) {

    /** The direction of the Sun (from the Moon's centre) [t] seconds into the game. */
    fun sun(t: Double): V3 = sunAt(t)

    /**
     * The horizon round a spot: for each of [AZIMUTHS] directions (clockwise from north), how far above flat (radians)
     * the highest ground in that direction stands, out to [REACH_M].
     */
    fun horizon(at: V3): DoubleArray {
        val d = at.norm()
        val r0 = R + ground(d) + EYE_M
        val (east, north) = frame(d)
        val out = DoubleArray(AZIMUTHS)
        for (k in 0 until AZIMUTHS) {
            val az = 2 * PI * k / AZIMUTHS
            val dir = north * cos(az) + east * sin(az)
            var best = -PI / 2
            var s = 400.0
            while (s <= REACH_M) {
                val th = s / R
                val q = (d * cos(th) + dir * sin(th)).norm()
                val rq = R + ground(q)
                val up = rq * cos(th) - r0
                val across = rq * sin(th)
                val e = atan2(up, across)
                if (e > best) best = e
                s *= 1.18
            }
            out[k] = best
        }
        return out
    }

    /** How much of the Sun a spot with this [horizon] sees at [t]: 0 (none) to 1, softened over the Sun's own width. */
    fun light(at: V3, horizon: DoubleArray, t: Double): Double {
        val d = at.norm()
        val s = sun(t)
        val elev = asin(d.dot(s).coerceIn(-1.0, 1.0))
        val (east, north) = frame(d)
        var az = atan2(s.dot(east), s.dot(north))
        if (az < 0) az += 2 * PI
        val f = az / (2 * PI) * AZIMUTHS
        val i = f.toInt() % AZIMUTHS
        val j = (i + 1) % AZIMUTHS
        val w = f - f.toInt()
        val h = horizon[i] * (1 - w) + horizon[j] * w
        // the Sun is half a degree across: it comes up over the edge rather than all at once
        val x = (elev - h) / SUN_WIDTH + 0.5
        return x.coerceIn(0.0, 1.0)
    }

    /** The share of a whole lunar day a spot is lit (for the hologram's "lit 86%" and the cards). */
    fun litShare(at: V3, horizon: DoubleArray = horizon(at)): Double {
        var sum = 0.0
        val n = 96
        for (k in 0 until n) sum += light(at, horizon, DAY_SECONDS * k / n)
        return sum / n
    }

    companion object {
        const val R = MoonTerrain.RADIUS
        /** A whole lunar day and night: three hours of play (docs/planet/15-progression-balance.md). */
        const val DAY_SECONDS = 3 * 3600.0
        /** How far the Sun's path is from the equator (degrees, south): as the planet screen draws it. */
        const val SUBSOLAR_LAT = -1.2
        /** Where the Sun is overhead when a game starts (degrees east). */
        const val START_LON = 40.0
        const val AZIMUTHS = 48
        const val REACH_M = 60_000.0
        /** Solar arrays stand this high over the ground. */
        const val EYE_M = 8.0
        val SUN_WIDTH = Math.toRadians(0.53)

        fun sunAt(t: Double): V3 {
            // the Moon turns east, so the Sun moves west across its sky
            val lon = START_LON - 360.0 * t / DAY_SECONDS
            return Geology.dir(SUBSOLAR_LAT, lon)
        }

        /** East and north on the ground at a spot (unit vectors). */
        fun frame(d: V3): Pair<V3, V3> {
            val east = V3(0.0, 1.0, 0.0).cross(d).let { if (it.length() < 1e-9) V3(1.0, 0.0, 0.0) else it.norm() }
            val north = d.cross(east).norm()
            return east to north
        }

        /** Seconds until the light at a spot next changes between lit and dark (for "dusk in 41:20"), or null if it doesn't within a day. */
        fun untilChange(sky: Sky, at: V3, horizon: DoubleArray, t: Double): Double? {
            val now = sky.light(at, horizon, t) > 0.5
            var s = 30.0
            while (s <= DAY_SECONDS) {
                if ((sky.light(at, horizon, t + s) > 0.5) != now) return s
                s += 30.0
            }
            return null
        }

        /** Straight-line distance between two directions on the Moon's surface (m): close enough for a site. */
        fun metres(a: V3, b: V3) = (a - b).length() * R

        /** A spot [north] and [east] metres from [at] (small distances). */
        fun offset(at: V3, east: Double, north: Double): V3 {
            val (e, n) = frame(at)
            return (at + e * (east / R) + n * (north / R)).norm()
        }

        fun hypot(a: Double, b: Double) = sqrt(a * a + b * b)
        fun clamp01(x: Double) = max(0.0, minOf(1.0, x))
    }
}
