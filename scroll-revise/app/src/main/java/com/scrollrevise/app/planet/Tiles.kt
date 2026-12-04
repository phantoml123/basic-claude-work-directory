package com.scrollrevise.app.planet

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.math.tan

/** A point or direction in double precision (the Moon is 1,737 km across; floats aren't enough close up). */
data class V3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Double) = V3(x * s, y * s, z * s)
    fun dot(o: V3) = x * o.x + y * o.y + z * o.z
    fun cross(o: V3) = V3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun length() = sqrt(dot(this))
    fun norm(): V3 { val l = length(); return if (l > 0) this * (1 / l) else this }
}

/**
 * The globe as a cube whose faces are pushed out onto the sphere. Each face is a tree of square tiles: a tile
 * splits into four when the camera is close, so there's always about the same amount of detail on screen however
 * near or far you are.
 */
object CubeSphere {
    /** Each face's outward normal and two axes along it (a × b = n, so triangles wind outwards). */
    private val N = arrayOf(V3(1.0, 0.0, 0.0), V3(-1.0, 0.0, 0.0), V3(0.0, 1.0, 0.0), V3(0.0, -1.0, 0.0), V3(0.0, 0.0, 1.0), V3(0.0, 0.0, -1.0))
    private val A = arrayOf(V3(0.0, 1.0, 0.0), V3(0.0, 0.0, 1.0), V3(0.0, 0.0, 1.0), V3(1.0, 0.0, 0.0), V3(1.0, 0.0, 0.0), V3(0.0, 1.0, 0.0))
    private val B = arrayOf(V3(0.0, 0.0, 1.0), V3(0.0, 1.0, 0.0), V3(1.0, 0.0, 0.0), V3(0.0, 0.0, 1.0), V3(0.0, 1.0, 0.0), V3(1.0, 0.0, 0.0))

    /** The direction of face [f]'s point (u, v) in [-1, 1]² (warped so tiles are closer to equal in size). */
    fun dir(f: Int, u: Double, v: Double): V3 {
        val wu = tan(u * PI / 4)
        val wv = tan(v * PI / 4)
        return (N[f] + A[f] * wu + B[f] * wv).norm()
    }

    /** Latitude and longitude (degrees) of a direction (y is north; longitude 0 faces +z). */
    fun latLon(d: V3): Pair<Double, Double> = Math.toDegrees(asin(d.y.coerceIn(-1.0, 1.0))) to Math.toDegrees(atan2(d.x, d.z))
}

/** A tile: face, level (0 = the whole face) and position in the face's 2^level × 2^level grid. */
data class TileKey(val face: Int, val level: Int, val ix: Int, val iy: Int) {
    private val n get() = 1 shl level
    val u0 get() = -1.0 + 2.0 * ix / n
    val u1 get() = -1.0 + 2.0 * (ix + 1) / n
    val v0 get() = -1.0 + 2.0 * iy / n
    val v1 get() = -1.0 + 2.0 * (iy + 1) / n
    val centre: V3 get() = CubeSphere.dir(face, (u0 + u1) / 2, (v0 + v1) / 2)
    /** Roughly how wide it is, in metres on the ground. */
    val size: Double get() = PI / 2 * MoonTerrain.RADIUS / n * 1.15
    fun parent(): TileKey? = if (level == 0) null else TileKey(face, level - 1, ix shr 1, iy shr 1)
    /** True if this tile is [o] or lies inside it. */
    fun isWithin(o: TileKey) = face == o.face && level >= o.level &&
        (ix shr (level - o.level)) == o.ix && (iy shr (level - o.level)) == o.iy
    fun children() = listOf(
        TileKey(face, level + 1, ix * 2, iy * 2), TileKey(face, level + 1, ix * 2 + 1, iy * 2),
        TileKey(face, level + 1, ix * 2, iy * 2 + 1), TileKey(face, level + 1, ix * 2 + 1, iy * 2 + 1),
    )
}

/** Picks which tiles to draw for a camera, splitting near ones and dropping those beyond the horizon. */
object TileSelector {
    const val MAX_LEVEL = 16
    /** A tile splits when the camera is closer than this many tile-widths. */
    const val SPLIT = 1.6
    /** Heights can lift a tile above the horizon by this much. */
    private const val RELIEF = 5000.0

    /**
     * The tiles to draw for a camera at [camera], looking along [view] with a cone of [halfFov] radians (the
     * screen's diagonal); tiles behind it or beyond the horizon are left out.
     */
    fun select(
        camera: V3, view: V3? = null, halfFov: Double = Math.PI, heightAt: (V3) -> Double = { 0.0 },
        out: MutableList<TileKey> = ArrayList(),
    ): List<TileKey> {
        val v = view?.norm()
        for (f in 0 until 6) visit(TileKey(f, 0, 0, 0), camera, v, halfFov, heightAt, out)
        return out
    }

    private fun visit(t: TileKey, cam: V3, view: V3?, halfFov: Double, heightAt: (V3) -> Double, out: MutableList<TileKey>) {
        val R = MoonTerrain.RADIUS
        val c = t.centre
        val camR = cam.length()
        // beyond the horizon? (with the tile's own angular size and the relief as margin)
        val horizon = acos((R / max(camR, R + 1)).coerceIn(-1.0, 1.0)) + acos((R / (R + RELIEF)).coerceIn(-1.0, 1.0))
        val angle = acos((c.dot(cam) / camR).coerceIn(-1.0, 1.0))
        val half = t.size / R * 0.75
        if (angle - half > horizon && t.level > 0) return
        val toTile = c * (R + (if (t.level >= 3) heightAt(c) else 0.0)) - cam
        val dist = max(1.0, toTile.length() - t.size * 0.7)
        if (view != null && t.level > 0) {
            val off = acos((toTile.norm().dot(view)).coerceIn(-1.0, 1.0))
            val spread = kotlin.math.atan(t.size * 0.75 / max(1.0, toTile.length() - t.size * 0.75)).let { if (it < 0) Math.PI / 2 else it }
            if (off - spread > halfFov && toTile.length() > t.size) return
        }
        if (t.level < MAX_LEVEL && dist < t.size * SPLIT) {
            for (ch in t.children()) visit(ch, cam, view, halfFov, heightAt, out)
        } else {
            out += t
        }
    }
}

/**
 * A tile's mesh: positions relative to its own centre (floats are fine there), normals (and the same as the tangent
 * frames the lit ground material wants), map coordinates.
 */
class TileMesh(
    val key: TileKey,
    /** The tile's centre in planet space (metres, double precision). */
    val origin: V3,
    val positions: FloatArray,
    val normals: FloatArray,
    val uvs: FloatArray,
    /** Each vertex's lowest and highest point, for culling. */
    val min: FloatArray,
    val max: FloatArray,
) {
    val vertexCount get() = positions.size / 3
    /** Which levelled pads the ground was built with (see [MoonTerrain.padGeneration]). */
    var padGeneration = 0

    /** Each vertex's tangent frame as a quaternion (x, y, z, w) whose z axis is the normal, for a lit material. */
    val tangents: FloatArray by lazy {
        val out = FloatArray(vertexCount * 4)
        for (i in 0 until vertexCount) {
            val n = V3(normals[i * 3].toDouble(), normals[i * 3 + 1].toDouble(), normals[i * 3 + 2].toDouble()).norm()
            val ref = if (kotlin.math.abs(n.y) < 0.9) V3(0.0, 1.0, 0.0) else V3(1.0, 0.0, 0.0)
            val t = ref.cross(n).norm()
            val b = n.cross(t)
            var q = Quat.fromAxes(t, b, n)
            if (q.w < 0) q = Quat(-q.w, -q.x, -q.y, -q.z)
            out[i * 4] = q.x.toFloat(); out[i * 4 + 1] = q.y.toFloat(); out[i * 4 + 2] = q.z.toFloat()
            out[i * 4 + 3] = maxOf(q.w, 1e-4).toFloat()
        }
        out
    }

    companion object {
        /** Segments along each edge. */
        const val SEG = 32
        val GRID = SEG + 1
        /** Vertices: the grid, then a skirt round the edge (4 × GRID) hanging down to hide cracks. */
        val VERTS = GRID * GRID + 4 * GRID

        /** The triangle indices, the same for every tile (grid, then skirts), wound outwards. */
        val INDICES: ShortArray by lazy {
            val out = ArrayList<Short>()
            fun q(a: Int, b: Int, c: Int, d: Int) { out += listOf(a, b, c, a, c, d).map { it.toShort() } }
            for (j in 0 until SEG) for (i in 0 until SEG) {
                val a = j * GRID + i
                q(a, a + 1, a + 1 + GRID, a + GRID)
            }
            // skirts: edge k's vertex i in the grid, and its dropped copy
            val edges = edgeIndices()
            for (k in 0 until 4) for (i in 0 until SEG) {
                val g0 = edges[k][i]
                val g1 = edges[k][i + 1]
                val s0 = GRID * GRID + k * GRID + i
                val s1 = s0 + 1
                // wound to face away from the tile (bottom and right edges one way, top and left the other)
                if (k == 0 || k == 1) q(g0, s0, s1, g1) else q(g0, g1, s1, s0)
            }
            out.toShortArray()
        }

        /** The grid indices along each edge: bottom (j=0), right (i=SEG), top (j=SEG), left (i=0). */
        fun edgeIndices(): Array<IntArray> = arrayOf(
            IntArray(GRID) { it },
            IntArray(GRID) { it * GRID + SEG },
            IntArray(GRID) { SEG * GRID + it },
            IntArray(GRID) { it * GRID },
        )

        fun build(key: TileKey, terrain: MoonTerrain): TileMesh {
            val gen = terrain.padGeneration
            val R = MoonTerrain.RADIUS
            val spacing = key.size / SEG
            // heights on a grid one wider all round, for normals
            val g2 = GRID + 2
            val pts = arrayOfNulls<V3>(g2 * g2)
            for (j in -1..SEG + 1) for (i in -1..SEG + 1) {
                val u = key.u0 + (key.u1 - key.u0) * i / SEG
                val v = key.v0 + (key.v1 - key.v0) * j / SEG
                val d = CubeSphere.dir(key.face, u, v)
                val h = terrain.height(d.x, d.y, d.z, spacing)
                pts[(j + 1) * g2 + (i + 1)] = d * (R + h)
            }
            val c = CubeSphere.dir(key.face, (key.u0 + key.u1) / 2, (key.v0 + key.v1) / 2)
            val origin = pts[(SEG / 2 + 1) * g2 + (SEG / 2 + 1)]!!
            val pos = FloatArray(VERTS * 3)
            val nor = FloatArray(VERTS * 3)
            val uv = FloatArray(VERTS * 2)
            val lo = floatArrayOf(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE)
            val hi = floatArrayOf(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
            val (_, cLon) = CubeSphere.latLon(c)
            val cu = cLon / 360.0 + 0.5
            fun put(k: Int, p: V3, n: V3, d: V3) {
                val r = p - origin
                pos[k * 3] = r.x.toFloat(); pos[k * 3 + 1] = r.y.toFloat(); pos[k * 3 + 2] = r.z.toFloat()
                nor[k * 3] = n.x.toFloat(); nor[k * 3 + 1] = n.y.toFloat(); nor[k * 3 + 2] = n.z.toFloat()
                val (lat, lon) = CubeSphere.latLon(d)
                var u = lon / 360.0 + 0.5
                if (u - cu > 0.5) u -= 1.0 else if (u - cu < -0.5) u += 1.0
                uv[k * 2] = u.toFloat()
                uv[k * 2 + 1] = (0.5 - lat / 180.0).toFloat()
                for (a in 0..2) { lo[a] = minOf(lo[a], pos[k * 3 + a]); hi[a] = maxOf(hi[a], pos[k * 3 + a]) }
            }
            val normals = arrayOfNulls<V3>(GRID * GRID)
            for (j in 0..SEG) for (i in 0..SEG) {
                val p = pts[(j + 1) * g2 + (i + 1)]!!
                val du = pts[(j + 1) * g2 + (i + 2)]!! - pts[(j + 1) * g2 + i]!!
                val dv = pts[(j + 2) * g2 + (i + 1)]!! - pts[j * g2 + (i + 1)]!!
                var n = du.cross(dv).norm()
                if (n.dot(p) < 0) n = n * -1.0
                normals[j * GRID + i] = n
                put(j * GRID + i, p, n, p.norm())
            }
            // skirts: each edge vertex again, dropped towards the centre
            val drop = spacing * 3 + 30.0
            val edges = edgeIndices()
            for (k in 0 until 4) for (i in 0 until GRID) {
                val gi = edges[k][i]
                val p = pts[(gi / GRID + 1) * g2 + (gi % GRID + 1)]!!
                val d = p.norm()
                put(GRID * GRID + k * GRID + i, p - d * drop, normals[gi]!!, d)
            }
            return TileMesh(key, origin, pos, nor, uv, lo, hi).also { it.padGeneration = gen }
        }
    }
}
