package com.scrollrevise.app.game.render

import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.TransformManager
import com.google.android.filament.gltfio.FilamentAsset
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The explosion when a mined asteroid is blown apart (blast_<kind>.glb, made by tools/models/blast.py): a white-hot
 * flash, gone in a quarter of a second; a fireball that
 * blooms white-hot and cools through orange to a dull red as it swells; dust and smoke in the rock's colour billowing
 * out and thinning away; a shock ring in the subject's colour racing out; sparks streaking off; and small rocks and grit
 * flying out with the big pieces. All of it is placed round [centre] and sized by [radius] (the rock's, in the scene).
 * The sprites (fire, smoke, ring) are flat squares facing +Z, towards the camera, so the asset is never turned.
 *
 * [update] each frame with the time since the bang; it says false once it's all gone.
 */
internal class Blast(
    private val asset: FilamentAsset,
    private val tm: TransformManager,
    private val rm: RenderableManager,
    private val centre: DoubleArray,
    private val radius: Double,
    /** The subject's colour (linear RGB), for the ring and some of the sparks. */
    private val glow: FloatArray,
    /** The rock's dust colour (linear RGB). */
    private val dust: FloatArray,
    random: Random,
) {
    private class Sprite(val entity: Int, val delay: Double, val life: Double, val size: Double, val offset: DoubleArray,
                         val drift: Double, val roll: Double, val turn: Double, val material: MaterialInstance?)
    private class Flier(val entity: Int, val dir: DoubleArray, val speed: Double, val start: Double, val life: Double,
                        val size: Double, val length: Double, val axis: DoubleArray, val spin: Double)

    private val flash: Int?
    private val flashMaterial: MaterialInstance?
    private val fires: List<Sprite>
    private val smokes: List<Sprite>
    private val ring: Int?
    private val ringMaterial: MaterialInstance?
    private val sparks: List<Flier>
    private val bits: List<Flier>
    private val sparkMaterials = ArrayList<Pair<MaterialInstance, FloatArray>>()

    init {
        fun mat(e: Int): MaterialInstance? {
            val ri = rm.getInstance(e)
            return if (ri == 0 || rm.getPrimitiveCount(ri) == 0) null else rm.getMaterialInstanceAt(ri, 0)
        }
        fun unit(): DoubleArray {
            while (true) {
                val v = doubleArrayOf(random.nextDouble(-1.0, 1.0), random.nextDouble(-1.0, 1.0), random.nextDouble(-1.0, 1.0))
                val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
                if (l in 0.2..1.0) return doubleArrayOf(v[0] / l, v[1] / l, v[2] / l)
            }
        }
        flash = asset.named("flash").firstOrNull()?.first
        flashMaterial = flash?.let(::mat)
        fires = asset.named("fire_").mapIndexed { k, (e, _) ->
            val o = unit()
            Sprite(e, k * 0.03, random.nextDouble(0.9, 1.3), random.nextDouble(0.75, 1.05),
                doubleArrayOf(o[0] * random.nextDouble(0.1, 0.4), o[1] * random.nextDouble(0.1, 0.4), 0.35),
                0.0, random.nextDouble(0.0, 6.28), random.nextDouble(-0.6, 0.6), mat(e))
        }
        smokes = asset.named("smoke_").mapIndexed { k, (e, _) ->
            // Mostly out across the view (it's what you see of a cloud), a little towards or away from you.
            val o = unit()
            val flat = normalize3(doubleArrayOf(o[0], o[1], o[2] * 0.35))
            Sprite(e, 0.06 + k * 0.035, random.nextDouble(2.6, 3.4), random.nextDouble(0.8, 1.2), flat,
                random.nextDouble(0.35, 0.8), random.nextDouble(0.0, 6.28), random.nextDouble(-0.25, 0.25), mat(e))
        }
        val r = asset.named("ring").firstOrNull()?.first
        ring = r
        ringMaterial = r?.let(::mat)
        sparks = asset.named("spark_").map { (e, name) ->
            // (Each lookup gives a new handle on the same material: compare what they point at.)
            mat(e)?.let { mi -> if (sparkMaterials.none { it.first.nativeObject == mi.nativeObject }) sparkMaterials += mi to (if ("glow" in name) glow else HOT) }
            Flier(e, unit(), random.nextDouble(3.0, 8.0), 0.3, random.nextDouble(0.35, 0.85), 0.035,
                random.nextDouble(0.25, 0.6), DoubleArray(3), 0.0)
        }
        bits = asset.named("bit_").map { (e, _) ->
            Flier(e, unit(), random.nextDouble(1.2, 4.0), random.nextDouble(0.2, 0.8), 2.8, random.nextDouble(0.035, 0.11),
                0.0, unit(), random.nextDouble(3.0, 12.0))
        }
        for ((e, _) in asset.named("fire_") + asset.named("smoke_")) rm.setPriority(rm.getInstance(e), 5)
        ring?.let { rm.setPriority(rm.getInstance(it), 7) }
        flash?.let { rm.setPriority(rm.getInstance(it), 7) }
    }

    fun update(t: Double): Boolean {
        val r = radius
        flash?.let { e ->
            val u = t / FLASH_SECONDS
            if (u >= 1) hide(e) else {
                val size = r * (1.6 + 2.5 * u)
                place(e, centre[0], centre[1], centre[2] + 0.8 * r, 0.0, size, size)
                val f = ((1 - u) * (1 - u)).toFloat()
                flashMaterial?.setParameter("baseColorFactor", 1f, 0.97f, 0.9f, f)
                flashMaterial?.setParameter("emissiveFactor", f, 0.95f * f, 0.85f * f)
            }
        }
        for (f in fires) {
            val u = (t - f.delay) / f.life
            if (u < 0 || u >= 1) {
                hide(f.entity)
                continue
            }
            val grow = 1 - (1 - u).pow(3)
            val size = r * f.size * (0.45 + 1.5 * grow)
            val k = 1 + 1.2 * grow
            place(f.entity, centre[0] + f.offset[0] * r * k, centre[1] + f.offset[1] * r * k, centre[2] + f.offset[2] * r,
                f.roll + f.turn * t, size, size)
            val c = fireColour(u)
            val heat = (1 - u).pow(1.8).toFloat()
            f.material?.setParameter("baseColorFactor", c[0], c[1], c[2], (0.95 * (1 - u).pow(1.2)).toFloat())
            f.material?.setParameter("emissiveFactor", c[0] * heat, c[1] * heat, c[2] * heat)
        }
        for (s in smokes) {
            val age = t - s.delay
            val u = age / s.life
            if (u < 0 || u >= 1) {
                hide(s.entity)
                continue
            }
            val out = r * (0.4 + s.drift * age)
            val size = r * s.size * (0.8 + 1.6 * (1 - (1 - u) * (1 - u)))
            place(s.entity, centre[0] + s.offset[0] * out, centre[1] + s.offset[1] * out, centre[2] + s.offset[2] * out,
                s.roll + s.turn * t, size, size)
            // Lit orange by the fireball at first.
            val warm = (1 - t / 0.5).coerceIn(0.0, 1.0).toFloat()
            val c = FloatArray(3) { dust[it] * (1 - warm) + FIRE[2][it] * warm }
            val a = (0.55 * smooth(u / 0.1) * (1 - u).pow(1.5)).toFloat()
            s.material?.setParameter("baseColorFactor", c[0], c[1], c[2], a)
            val e = 0.35f * (1 - u).toFloat() + 2.5f * warm * warm
            s.material?.setParameter("emissiveFactor", c[0] * e, c[1] * e, c[2] * e)
        }
        ring?.let { e ->
            val u = t / RING_SECONDS
            if (u >= 1) hide(e) else {
                val size = r * (1.2 + 5.5 * (1 - (1 - u) * (1 - u)))
                place(e, centre[0], centre[1], centre[2] + 0.2 * r, 0.0, size, size * 0.62)
                val f = (1 - u).pow(1.5).toFloat()
                ringMaterial?.setParameter("baseColorFactor", glow[0], glow[1], glow[2], (0.85 * (1 - u) * (1 - u)).toFloat())
                ringMaterial?.setParameter("emissiveFactor", glow[0] * f, glow[1] * f, glow[2] * f)
            }
        }
        val sparkFade = (1 - t / 0.9).coerceIn(0.0, 1.0).pow(1.2).toFloat()
        for ((mi, c) in sparkMaterials) {
            mi.setParameter("baseColorFactor", c[0], c[1], c[2], sparkFade)
            mi.setParameter("emissiveFactor", c[0] * sparkFade, c[1] * sparkFade, c[2] * sparkFade)
        }
        for (s in sparks) {
            val u = t / s.life
            if (u >= 1) {
                hide(s.entity)
                continue
            }
            val len = r * s.length * sqrt(1 - u)
            val head = r * s.start + r * s.speed * t
            val tail = (head - len).coerceAtLeast(0.0)
            streak(s.entity, s.dir, tail, head - tail, r * s.size * (1 - u))
        }
        val shrink = if (t < 2.0) 1.0 else (1 - (t - 2.0) / 0.8).coerceAtLeast(0.0)
        for (b in bits) {
            if (shrink <= 0) {
                hide(b.entity)
                continue
            }
            val d = r * (b.start + b.speed * t)
            val m = spin(b.axis, b.spin * t, r * b.size * shrink)
            m[12] = (centre[0] + b.dir[0] * d).toFloat()
            m[13] = (centre[1] + b.dir[1] * d).toFloat()
            m[14] = (centre[2] + b.dir[2] * d).toFloat()
            tm.setTransform(tm.getInstance(b.entity), m)
        }
        return t < LASTS
    }

    private fun hide(e: Int) = tm.setTransform(tm.getInstance(e), floatArrayOf(1e-5f, 0f, 0f, 0f, 0f, 1e-5f, 0f, 0f, 0f, 0f, 1e-5f, 0f, 0f, 0f, 0f, 1f))

    /** A sprite at (x, y, z), turned [roll] about the view's axis, [w] by [h] across. */
    private fun place(e: Int, x: Double, y: Double, z: Double, roll: Double, w: Double, h: Double) {
        val c = cos(roll)
        val s = sin(roll)
        tm.setTransform(tm.getInstance(e), floatArrayOf(
            (c * w).toFloat(), (s * w).toFloat(), 0f, 0f,
            (-s * h).toFloat(), (c * h).toFloat(), 0f, 0f,
            0f, 0f, 1f, 0f,
            x.toFloat(), y.toFloat(), z.toFloat(), 1f,
        ))
    }

    /** A spark's streak (+Y in the model) laid along [dir] from [from] to [from] + [length] out of the centre. */
    private fun streak(e: Int, dir: DoubleArray, from: Double, length: Double, width: Double) {
        // Two directions square to dir, for the streak's width.
        val a = if (kotlin.math.abs(dir[0]) < 0.9) doubleArrayOf(1.0, 0.0, 0.0) else doubleArrayOf(0.0, 1.0, 0.0)
        val x = normalize3(cross(a, dir))
        val z = cross(x, dir)
        tm.setTransform(tm.getInstance(e), floatArrayOf(
            (x[0] * width).toFloat(), (x[1] * width).toFloat(), (x[2] * width).toFloat(), 0f,
            (dir[0] * length).toFloat(), (dir[1] * length).toFloat(), (dir[2] * length).toFloat(), 0f,
            (z[0] * width).toFloat(), (z[1] * width).toFloat(), (z[2] * width).toFloat(), 0f,
            (centre[0] + dir[0] * from).toFloat(), (centre[1] + dir[1] * from).toFloat(), (centre[2] + dir[2] * from).toFloat(), 1f,
        ))
    }

    private fun spin(axis: DoubleArray, angle: Double, scale: Double): FloatArray {
        val (x, y, z) = Triple(axis[0], axis[1], axis[2])
        val c = cos(angle)
        val s = sin(angle)
        val t = 1 - c
        return floatArrayOf(
            ((t * x * x + c) * scale).toFloat(), ((t * x * y + s * z) * scale).toFloat(), ((t * x * z - s * y) * scale).toFloat(), 0f,
            ((t * x * y - s * z) * scale).toFloat(), ((t * y * y + c) * scale).toFloat(), ((t * y * z + s * x) * scale).toFloat(), 0f,
            ((t * x * z + s * y) * scale).toFloat(), ((t * y * z - s * x) * scale).toFloat(), ((t * z * z + c) * scale).toFloat(), 0f,
            0f, 0f, 0f, 1f,
        )
    }

    companion object {
        /** How long it all takes to clear (the smoke last). */
        const val LASTS = 3.6
        private const val RING_SECONDS = 0.5
        private const val FLASH_SECONDS = 0.25
        private val HOT = floatArrayOf(1f, 0.75f, 0.4f)
        /** The fireball's colour as it cools: white-hot, yellow, orange, dull red, soot. */
        private val FIRE = arrayOf(
            floatArrayOf(1f, 0.95f, 0.85f), floatArrayOf(1f, 0.8f, 0.4f), floatArrayOf(1f, 0.45f, 0.12f),
            floatArrayOf(0.55f, 0.13f, 0.04f), floatArrayOf(0.1f, 0.05f, 0.04f),
        )
        private val FIRE_AT = doubleArrayOf(0.0, 0.12, 0.35, 0.7, 1.0)

        internal fun fireColour(u: Double): FloatArray {
            val i = (1 until FIRE_AT.size).first { u <= FIRE_AT[it] || it == FIRE_AT.size - 1 }
            val k = ((u - FIRE_AT[i - 1]) / (FIRE_AT[i] - FIRE_AT[i - 1])).coerceIn(0.0, 1.0).toFloat()
            return FloatArray(3) { FIRE[i - 1][it] * (1 - k) + FIRE[i][it] * k }
        }

        private fun smooth(x: Double): Double {
            val c = x.coerceIn(0.0, 1.0)
            return c * c * (3 - 2 * c)
        }

        private fun cross(a: DoubleArray, b: DoubleArray) =
            doubleArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])

        private fun normalize3(v: DoubleArray): DoubleArray {
            val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).coerceAtLeast(1e-9)
            return doubleArrayOf(v[0] / l, v[1] / l, v[2] / l)
        }
    }
}
