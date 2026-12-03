package com.scrollrevise.app.planet

import java.io.DataInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.InflaterInputStream
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * The Moon's surface height anywhere, in metres above (or below) its 1,737.4 km reference radius:
 *
 * - **Real data** for the shapes: NASA's LOLA laser-altimeter maps, a global grid (about 3.8 km between samples)
 *   and a sharp grid round the south pole (160 m), where the game starts.
 * - **Generated detail** below what the data shows: craters inside craters down to a few metres and gently rolling
 *   ground. It's the same everywhere you look from (a fixed seed), and it's only added where it can be seen: a tile
 *   asks for detail down to its own vertex spacing, so the closer you get, the more there is (level of detail).
 *
 * Plain Kotlin with no Android in it, so it's unit-tested and can be run off the phone.
 */
class MoonTerrain(private val global: Grid, private val south: PolarGrid?) {

    /** An equirectangular height grid: row 0 at 90°N, column 0 at 180°W, heights in metres. */
    class Grid(val width: Int, val height: Int, private val h: ShortArray, private val metresPerUnit: Float) {
        fun at(latDeg: Double, lonDeg: Double): Double {
            val fx = ((lonDeg + 180.0) / 360.0) * width - 0.5
            val fy = ((90.0 - latDeg) / 180.0) * height - 0.5
            val x0 = floor(fx).toInt()
            val y0 = floor(fy).toInt()
            val tx = fx - x0
            val ty = fy - y0
            fun v(x: Int, y: Int): Double {
                val xx = ((x % width) + width) % width
                val yy = min(height - 1, max(0, y))
                return h[yy * width + xx] * metresPerUnit.toDouble()
            }
            val a = v(x0, y0) * (1 - tx) + v(x0 + 1, y0) * tx
            val b = v(x0, y0 + 1) * (1 - tx) + v(x0 + 1, y0 + 1) * tx
            return a * (1 - ty) + b * ty
        }
    }

    /**
     * A polar stereographic grid round the south pole: [size]×[size] samples [pixel] metres apart, centred on the
     * pole, with the LOLA convention (x = 2R tan(π/4 + lat/2) sin lon, y = 2R tan(π/4 + lat/2) cos lon; row 0 at +y).
     */
    class PolarGrid(val size: Int, val pixel: Double, private val h: ShortArray, private val metresPerUnit: Float) {
        private val half = (size - 1) / 2.0
        /** The height there, or null outside the grid. */
        fun at(latDeg: Double, lonDeg: Double): Double? {
            val lat = Math.toRadians(latDeg)
            val lon = Math.toRadians(lonDeg)
            val rho = 2 * RADIUS * tan(PI / 4 + lat / 2)
            val x = rho * sin(lon)
            val y = rho * cos(lon)
            val fx = half + x / pixel
            val fy = half - y / pixel
            if (fx < 0 || fy < 0 || fx > size - 1.001 || fy > size - 1.001) return null
            val x0 = fx.toInt()
            val y0 = fy.toInt()
            val tx = fx - x0
            val ty = fy - y0
            fun v(xx: Int, yy: Int) = h[yy * size + xx] * metresPerUnit.toDouble()
            val a = v(x0, y0) * (1 - tx) + v(x0 + 1, y0) * tx
            val b = v(x0, y0 + 1) * (1 - tx) + v(x0 + 1, y0 + 1) * tx
            return a * (1 - ty) + b * ty
        }
        /** How far out from the pole the grid reaches (degrees of latitude from the pole). */
        val reachDeg: Double get() = Math.toDegrees(half * pixel / RADIUS)
    }

    /** Height from the data alone (metres). */
    fun dataHeight(latDeg: Double, lonDeg: Double): Double {
        val g = global.at(latDeg, lonDeg)
        val s = south ?: return g
        val fromPole = latDeg + 90.0
        val reach = s.reachDeg * 0.92
        if (fromPole > reach) return g
        val p = s.at(latDeg, lonDeg) ?: return g
        val w = smoothstep(reach, reach * 0.8, fromPole)
        return g * (1 - w) + p * w
    }

    /**
     * The height at the point on the unit sphere (x, y, z) (y is north), with generated detail down to features
     * about [finest] metres across.
     */
    fun height(x: Double, y: Double, z: Double, finest: Double): Double {
        val lat = Math.toDegrees(asin(y.coerceIn(-1.0, 1.0)))
        val lon = Math.toDegrees(atan2(x, z))
        val h = dataHeight(lat, lon) + detail(x, y, z, finest)
        val ps = pads
        if (ps.isEmpty()) return h
        return levelled(V3(x, y, z), h, ps)
    }

    /**
     * Ground levelled flat under each building (docs/planet/05: "a foundation the game fits to the slope"): inside the
     * footprint and a little round it the ground is at the pad's height, then it blends back over [PAD_FALL] metres.
     */
    class Pad(val at: V3, val x0: Double, val x1: Double, val y0: Double, val y1: Double, val heading: Double, val height: Double,
              /** A round pad of this radius instead (an outpost's site), blending back over [fall] metres. */
              val round: Double = 0.0, val fall: Double = PAD_FALL) {
        private val east: V3
        private val north: V3
        private val c = kotlin.math.cos(Math.toRadians(heading))
        private val s = kotlin.math.sin(Math.toRadians(heading))
        val reach = if (round > 0) round + fall
            else maxOf(kotlin.math.hypot(x0, y0), kotlin.math.hypot(x1, y1), kotlin.math.hypot(x0, y1), kotlin.math.hypot(x1, y0)) + PAD_MARGIN + fall

        init {
            val d = at.norm()
            val e = V3(0.0, 1.0, 0.0).cross(d).let { if (it.length() < 1e-9) V3(1.0, 0.0, 0.0) else it.norm() }
            east = e
            north = d.cross(e).norm()
        }

        /** 1 on the pad, falling to 0 at its edge (p a unit direction). */
        fun weight(p: V3): Double {
            val off = (p - at) * RADIUS
            if (off.dot(off) > reach * reach) return 0.0
            if (round > 0) return 1.0 - smoothstep(0.0, fall, kotlin.math.sqrt(off.dot(off)) - round)
            val e = off.dot(east)
            val n = off.dot(north)
            val x = e * c - n * s
            val y = e * s + n * c
            val dx = maxOf(x0 - PAD_MARGIN - x, 0.0, x - x1 - PAD_MARGIN)
            val dy = maxOf(y0 - PAD_MARGIN - y, 0.0, y - y1 - PAD_MARGIN)
            val d = kotlin.math.hypot(dx, dy)
            return 1.0 - smoothstep(0.0, fall, d)
        }
    }

    /** The pads the ground is levelled for (set when buildings are placed or removed). */
    @Volatile var pads: List<Pad> = emptyList()
        set(v) { field = v; padGeneration++ }
    @Volatile var padGeneration = 0; private set

    private fun levelled(d: V3, h: Double, ps: List<Pad>): Double {
        var out = h
        for (p in ps) {
            val w = p.weight(d)
            if (w > 0) out = out * (1 - w) + p.height * w
        }
        return out
    }

    /** Generated detail (metres): craters in sizes from a few kilometres down to [finest], and rolling ground. */
    fun detail(x: Double, y: Double, z: Double, finest: Double): Double {
        val px = x * RADIUS
        val py = y * RADIUS
        val pz = z * RADIUS
        var h = 0.0
        for ((i, layer) in LAYERS.withIndex()) {
            // A layer fades in once the tile's vertices are close enough to draw its craters (a few across each),
            // so detail grows in smoothly as you get closer.
            val fade = 1.0 - smoothstep(layer.cell * 0.05, layer.cell * 0.12, finest)
            if (fade <= 0.0) continue
            h += fade * craterLayer(px / layer.cell, py / layer.cell, pz / layer.cell, layer.density, i + 1) * layer.cell
        }
        // gently rolling ground: a few octaves of noise, the finer ones only as they become visible
        var amp = 6.0
        var wl = 900.0
        while (wl > finest * 3 && wl > 2.0) {
            h += amp * (Noise.value3(px / wl, py / wl, pz / wl) - 0.5)
            amp *= 0.45
            wl *= 0.5
        }
        return h
    }

    data class Layer(val cell: Double, val density: Double)

    companion object {
        const val RADIUS = 1737400.0
        const val PAD_MARGIN = 6.0
        const val PAD_FALL = 30.0

        /** Crater sizes (cell size in metres) and how often a cell has one: sparse, like the real ground. */
        val LAYERS = listOf(
            Layer(4200.0, 0.35), Layer(1400.0, 0.3), Layer(460.0, 0.22), Layer(150.0, 0.16),
            Layer(50.0, 0.12), Layer(16.0, 0.09), Layer(5.5, 0.07),
        )

        fun smoothstep(e0: Double, e1: Double, x: Double): Double {
            val t = ((x - e0) / (e1 - e0)).coerceIn(0.0, 1.0)
            return t * t * (3 - 2 * t)
        }

        /**
         * One size of crater, in units of its cell: each cell of a 3D grid holds a crater (with chance [density])
         * of random size, centred well inside the cell so it never crosses into the next. The profile is a real
         * crater's: a bowl below the ground rising to a low rim (0.15 of its depth), then a gentle outer slope.
         */
        fun craterLayer(x: Double, y: Double, z: Double, density: Double, seed: Int): Double {
            val ix = floor(x).toInt()
            val iy = floor(y).toInt()
            val iz = floor(z).toInt()
            val fx = x - ix
            val fy = y - iy
            val fz = z - iz
            val ox = if (fx < 0.5) -1 else 1
            val oy = if (fy < 0.5) -1 else 1
            val oz = if (fz < 0.5) -1 else 1
            var h = 0.0
            for (a in 0..1) for (b in 0..1) for (c in 0..1) {
                val cx = ix + a * ox
                val cy = iy + b * oy
                val cz = iz + c * oz
                if (Noise.hash(cx, cy, cz, seed * 7 + 1) > density) continue
                val r = 0.08 + 0.15 * Noise.hash(cx, cy, cz, seed * 7 + 2)            // radius: 0.08 .. 0.23 cells
                val ccx = cx + 0.3 + 0.4 * Noise.hash(cx, cy, cz, seed * 7 + 3)
                val ccy = cy + 0.3 + 0.4 * Noise.hash(cx, cy, cz, seed * 7 + 4)
                val ccz = cz + 0.3 + 0.4 * Noise.hash(cx, cy, cz, seed * 7 + 5)
                val dx = x - ccx
                val dy = y - ccy
                val dz = z - ccz
                val t = sqrt(dx * dx + dy * dy + dz * dz) / r
                if (t > 2.2) continue
                val depth = r * 0.4
                val shape = if (t < 1) 1.15 * t * t - 1.0 else 0.15 * exp(-4 * (t - 1))
                h += shape * depth
            }
            return h
        }

        /**
         * Read the Moon's data from the app's assets (written by tools/planet/prepare_moon.py): a header
         * ("LDEM", width, height, metres per unit) and zlib-compressed little-endian 16-bit heights.
         */
        fun load(global: InputStream, south: InputStream?): MoonTerrain {
            fun readGrid(s: InputStream): Triple<IntArray, Float, ShortArray> {
                val d = DataInputStream(s)
                val magic = ByteArray(4)
                d.readFully(magic)
                val hdr = ByteArray(16)
                d.readFully(hdr)
                val bb = ByteBuffer.wrap(hdr).order(ByteOrder.LITTLE_ENDIAN)
                val w = bb.int
                val hh = bb.int
                val scale = bb.float
                val extra = bb.float
                val raw = InflaterInputStream(d).readBytes()
                val shorts = ShortArray(w * hh)
                ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
                return Triple(intArrayOf(w, hh, java.lang.Float.floatToIntBits(extra)), scale, shorts)
            }
            val (gs, gscale, gdata) = readGrid(global)
            val g = Grid(gs[0], gs[1], gdata, gscale)
            val p = south?.let {
                val (ps, pscale, pdata) = readGrid(it)
                PolarGrid(ps[0], java.lang.Float.intBitsToFloat(ps[2]).toDouble(), pdata, pscale)
            }
            return MoonTerrain(g, p)
        }
    }
}

/** Small, fast, repeatable noise for the terrain (the same numbers on every phone). */
object Noise {
    /** A number in [0, 1) from integer coordinates and a seed. */
    fun hash(x: Int, y: Int, z: Int, seed: Int): Double {
        var h = x * 374761393 + y * 668265263 + z * 1440662683 + seed * 2246822519.toInt()
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h.toLong() and 0xffffffffL) / 4294967296.0
    }

    /** Smooth value noise in [0, 1]. */
    fun value3(x: Double, y: Double, z: Double): Double {
        val ix = floor(x).toInt()
        val iy = floor(y).toInt()
        val iz = floor(z).toInt()
        var fx = x - ix
        var fy = y - iy
        var fz = z - iz
        fx = fx * fx * (3 - 2 * fx)
        fy = fy * fy * (3 - 2 * fy)
        fz = fz * fz * (3 - 2 * fz)
        fun h(a: Int, b: Int, c: Int) = hash(ix + a, iy + b, iz + c, 99)
        fun l(a: Double, b: Double, t: Double) = a + (b - a) * t
        return l(
            l(l(h(0, 0, 0), h(1, 0, 0), fx), l(h(0, 1, 0), h(1, 1, 0), fx), fy),
            l(l(h(0, 0, 1), h(1, 0, 1), fx), l(h(0, 1, 1), h(1, 1, 1), fx), fy), fz,
        )
    }

}
