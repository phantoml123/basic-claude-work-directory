package com.scrollrevise.app.game.render

import android.content.Context
import android.view.Choreographer
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Renderer
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.ToneMapper
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.Utils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

/**
 * The asteroid you're mining, in 3D, alone against the stars: drag to spin it (it keeps turning, slowing to a gentle drift).
 * Each right answer [fire]s a mining charge that flies in and lands on the side facing you, then rides round with the
 * rock. With every charge in, [detonate] makes them flash faster and faster, then blows the rock apart; a wrong answer
 * and it [escape]s, tumbling off into the dark with whatever charges it has.
 *
 * [kind] picks the rock ("math", "phys" or "comp") and [variant] which of its shapes (the same asteroid always looks the
 * same); [size] (about 0.7 to 1.6) makes it a little bigger or smaller. Everything runs on the main thread.
 */
class AsteroidRenderer(
    private val context: Context, private val textureView: TextureView, private val kind: String, size: Double,
    private val variant: Int = 0,
) : Choreographer.FrameCallback {

    companion object {
        private const val FOV = 34.0
        /** How many shapes each kind of asteroid comes in (asteroid_<kind>_<n>.glb, made by tools/models/asteroids_np.py). */
        const val SHAPES = 4
        /** About how far the rock reaches from its centre, in its own units (the models are about 2.5 across). */
        private const val ROCK_RADIUS = 1.15
        /** How much of the screen's width the rock spans (as half-widths of the view) at full size. */
        private const val HALF_WIDTH = 2.3
        private const val CHARGE_FLIGHT = 0.55
        private const val CHARGE_SCALE = 1.0
        private const val FUSE = 1.6
        private const val ESCAPE = 1.9
        private const val CHUNKS_FOR = 2.8
        private const val FLASH_SECONDS = 0.8
        /** The spin it settles to when left alone (radians a second, about the screen's upright axis). */
        private const val IDLE_SPIN = 0.18
        private val FIRE_CORE = floatArrayOf(1f, 0.888f, 0.539f)
        private val FIRE_MID = floatArrayOf(1f, 0.352f, 0.051f)
        private val FIRE_OUTER = floatArrayOf(1f, 0.074f, 0.014f)
        /** Each kind's colours for its explosion (linear, as tools/models/asteroids_np.py's KINDS): its subject's glow and its dust. */
        private val BLAST_GLOW = mapOf(
            "math" to floatArrayOf(0.434f, 0.150f, 1.000f), "phys" to floatArrayOf(1.000f, 0.195f, 0.023f), "comp" to floatArrayOf(0.061f, 0.745f, 1.000f),
        )
        private val BLAST_DUST = mapOf(
            "math" to floatArrayOf(0.431f, 0.395f, 0.458f), "phys" to floatArrayOf(0.413f, 0.361f, 0.327f), "comp" to floatArrayOf(0.355f, 0.369f, 0.402f),
        )
    }

    // Filament's native library, loaded here (not when the class is first touched) so a phone without it can carry on.
    init {
        Utils.init()
    }

    private val choreographer = Choreographer.getInstance()
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private val engine: Engine = Engine.create()
    private val renderer: Renderer = engine.createRenderer()
    private val scene = engine.createScene()
    private val view: View = engine.createView()
    private val cameraEntity = EntityManager.get().create()
    private val camera: Camera = engine.createCamera(cameraEntity)
    private var swapChain: SwapChain? = null
    private val materials = UbershaderProvider(engine)
    private val assetLoader = AssetLoader(engine, materials, EntityManager.get())
    private val resourceLoader = ResourceLoader(engine)
    private val tm = engine.transformManager
    private val rm = engine.renderableManager
    private val sun = EntityManager.get().create()
    private var ambient: IndirectLight? = null
    private var running = false
    private var width = 1
    private var height = 1
    private val startNanos = System.nanoTime()
    private var lastT = 0.0
    private val random = Random(System.nanoTime())

    /** How far the camera sits from the rock, set so the rock fits the screen's width. */
    private var distance = 15.0
    private val sizeScale = 0.85 + 0.25 * ((size - 0.7) / 0.9).coerceIn(0.0, 1.0)

    // ---- what's drawn ----
    private val buffers = HashMap<String, ByteBuffer>()
    private var sky: FilamentAsset? = null
    private var rock: FilamentAsset? = null
    private var chunks: FilamentAsset? = null
    /** Where charges can land: each spot's entity, and whether one already has. */
    private var spots: List<Int> = emptyList()
    private val used = HashSet<Int>()
    /** Where the rock's centre is and how big it's drawn, this frame (for charges flying round it). */
    private var rockCentre = doubleArrayOf(0.0, 0.0, 0.0)
    private var rockScale = 1.0

    private class Charge(val asset: FilamentAsset, val spot: Int, val born: Double, val from: DoubleArray, var landed: Boolean = false)
    private val charges = ArrayList<Charge>()
    private class Flash(val asset: FilamentAsset, val born: Double, val x: Double, val y: Double, val z: Double, val size: Double)
    private val flashes = ArrayList<Flash>()
    private class Piece(val entity: Int, val base: FloatArray, val dir: DoubleArray, val speed: Double, val axis: DoubleArray, val spin: Double)
    private var pieces: List<Piece> = emptyList()
    private var chunksBorn = 0.0
    /** The pieces' freshly broken faces (a brief warm glow at the bang). */
    private var fractureFaces: List<com.google.android.filament.MaterialInstance> = emptyList()
    /** The explosion: fireball, dust, shock ring, sparks and grit (see [Blast]). */
    private var blastAsset: FilamentAsset? = null
    private var blast: Blast? = null
    /** The charges' glowing ring as exported, so it can be made to flash. */
    private var ringGlow: FloatArray? = null

    // ---- the rock's turning (a rotation matrix, column-major) and its spin ----
    private var rotation = identity()
    private var spinX = 0.0
    private var spinY = IDLE_SPIN
    private var dragging = false
    private var lastX = 0f
    private var lastY = 0f
    private var lastMove = 0L

    // ---- where on the screen it sits (eased towards the targets) ----
    private var targetFrom = 0.5
    private var targetScale = 1.0
    private var screenFrom = 0.5
    private var scaleNow = 1.0

    // ---- the finale ----
    private enum class Stage { IDLE, FUSE, BLOWN, ESCAPING, GONE }
    private var stage = Stage.IDLE
    private var stageAt = 0.0
    private var onFinished: (() -> Unit)? = null
    private var escapeDrift = doubleArrayOf(0.0, 0.0)

    init {
        uiHelper.renderCallback = SurfaceCallback()
        uiHelper.attachTo(textureView)
        setupView()
        setupLights()
        sky = load("sky")?.also { asset ->
            shadows(asset, cast = false, receive = false)
            for (e in asset.renderableEntities) {
                val ri = rm.getInstance(e)
                for (i in 0 until rm.getPrimitiveCount(ri)) rm.getMaterialInstanceAt(ri, i).setParameter("emissiveFactor", 0.6f, 0.6f, 0.62f)
            }
        }
        rock = (load("asteroid_${kind}_${Math.floorMod(variant, SHAPES)}") ?: load("asteroid_${kind}_0"))?.also { asset ->
            shadows(asset, cast = true, receive = true)
            spots = asset.named("spot_").map { it.first }
        }
        ringGlow = readEmissive("mining_charge", "charge_ring")
        // Start at a random turn, so no two asteroids look quite the same.
        rotation = multiply(rotY(random.nextDouble() * 2 * PI), rotX(random.nextDouble() * 0.8 - 0.4))
    }

    // ------------------------------------------------------------------------------------------
    // What the screen asks for

    /** Sit the rock with its centre [fromTop] of the way down the screen, at [scale] of its full size (eased there). */
    fun place(fromTop: Double, scale: Double) {
        targetFrom = fromTop
        targetScale = scale
    }

    /** A right answer: a charge flies in and lands on the side facing you. */
    fun fire() {
        val r = rock ?: return
        if (stage != Stage.IDLE) return
        val asset = load("mining_charge") ?: return
        shadows(asset, cast = true, receive = false)
        val spot = pickSpot(r)
        used += spot
        // From just below the bottom of the screen, near the camera.
        val half = distance * tan(FOV / 2 * PI / 180)
        charges += Charge(asset, spot, lastT, doubleArrayOf(random.nextDouble(-1.0, 1.0) * half * 0.4, -half * 1.3, distance * 0.45))
        tm.setTransform(tm.getInstance(asset.root), scaleMatrix(0.001))
    }

    /** Every charge is in: they flash, faster and faster, then blow the rock apart. [onBlown] comes at the bang. */
    fun detonate(onBlown: () -> Unit) {
        if (stage != Stage.IDLE) return
        stage = Stage.FUSE
        stageAt = lastT
        onFinished = onBlown
    }

    /** A wrong answer: the rock gets away, tumbling off into the dark. [onGone] once it's out of sight. */
    fun escape(onGone: () -> Unit) {
        if (stage != Stage.IDLE) return
        stage = Stage.ESCAPING
        stageAt = lastT
        onFinished = onGone
        escapeDrift = doubleArrayOf(if (random.nextBoolean()) 1.0 else -1.0, random.nextDouble(0.2, 0.6))
        spinY += if (escapeDrift[0] > 0) 1.6 else -1.6
        spinX += 0.7
    }

    /** One finger drags the rock round; let go and it keeps spinning, slowing to a gentle drift. */
    fun touch(ev: MotionEvent): Boolean {
        // Once it's going, or gone, it's out of your hands.
        if (stage == Stage.ESCAPING || stage == Stage.BLOWN || stage == Stage.GONE) return true
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragging = true
                lastX = ev.x
                lastY = ev.y
                lastMove = ev.eventTime
                spinX = 0.0
                spinY = 0.0
            }
            MotionEvent.ACTION_MOVE -> if (dragging) {
                val k = 4.2 / max(width, 1)
                val ay = (ev.x - lastX) * k
                val ax = (ev.y - lastY) * k
                if (stage == Stage.IDLE || stage == Stage.FUSE) rotation = orthonormal(multiply(rotY(ay), multiply(rotX(ax), rotation)))
                val dt = ((ev.eventTime - lastMove) / 1000.0).coerceAtLeast(0.008)
                // How fast it's being turned, for when the finger lets go (smoothed a little).
                spinY = spinY * 0.4 + ay / dt * 0.6
                spinX = spinX * 0.4 + ax / dt * 0.6
                lastX = ev.x
                lastY = ev.y
                lastMove = ev.eventTime
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                // Held still before letting go: no fling.
                if (ev.eventTime - lastMove > 80) {
                    spinX = 0.0
                    spinY = 0.0
                }
                spinX = spinX.coerceIn(-8.0, 8.0)
                spinY = spinY.coerceIn(-8.0, 8.0)
            }
        }
        return true
    }

    // ------------------------------------------------------------------------------------------
    // Setup

    private fun setupView() {
        view.scene = scene
        view.camera = camera
        scene.skybox = Skybox.Builder().color(0.004f, 0.005f, 0.012f, 1f).build(engine)
        camera.setExposure(16f, 1f / 125f, 100f)
        view.antiAliasing = View.AntiAliasing.NONE
        view.multiSampleAntiAliasingOptions = view.multiSampleAntiAliasingOptions.apply {
            enabled = true
            sampleCount = 4
        }
        view.ambientOcclusionOptions = view.ambientOcclusionOptions.apply {
            enabled = true
            radius = 0.3f
            intensity = 1.0f
            quality = View.QualityLevel.MEDIUM
        }
        view.bloomOptions = view.bloomOptions.apply {
            enabled = true
            strength = 0.2f
            levels = 6
            resolution = 384
            threshold = true
        }
        view.setShadowType(View.ShadowType.DPCF)
        view.colorGrading = ColorGrading.Builder()
            .toneMapper(ToneMapper.Agx(ToneMapper.Agx.AgxLook.PUNCHY))
            .saturation(1.08f)
            .build(engine)
    }

    private fun setupLights() {
        // Sunlight from the upper left, a little in front.
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.0f, 0.96f, 0.9f)
            .intensity(100_000f)
            .direction(0.6f, -0.45f, -0.66f)
            .castShadows(true)
            .shadowOptions(LightManager.ShadowOptions().apply {
                mapSize = 1024
                constantBias = 0.002f
                normalBias = 0.5f
            })
            .build(engine, sun)
        scene.addEntity(sun)
        // A faint cool glow from all round (starlight and the far-off Sun's scatter), so the shadowed side isn't black.
        val up = floatArrayOf(0.30f, 0.34f, 0.46f)
        val down = floatArrayOf(0.16f, 0.15f, 0.18f)
        val sh = Ambient.irradianceSh { _, y, _ ->
            val t = y.toFloat()
            FloatArray(3) { c -> down[c] + (up[c] - down[c]) * (t * 0.5f + 0.5f) }
        }
        ambient = IndirectLight.Builder().irradiance(3, sh).intensity(26_000f).build(engine).also { scene.indirectLight = it }
    }

    // ------------------------------------------------------------------------------------------
    // Assets

    private fun buffer(name: String): ByteBuffer = buffers.getOrPut(name) {
        context.assets.open("game/models/$name.glb").use { input ->
            val bytes = input.readBytes()
            ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.rewind() }
        }
    }

    private fun load(name: String): FilamentAsset? {
        val asset = runCatching { assetLoader.createAsset(buffer(name).duplicate()) }.getOrNull() ?: return null
        resourceLoader.loadResources(asset)
        asset.releaseSourceData()
        scene.addEntities(asset.entities)
        return asset
    }

    private fun shadows(asset: FilamentAsset, cast: Boolean, receive: Boolean) {
        for (e in asset.renderableEntities) {
            val ri = rm.getInstance(e)
            rm.setCastShadows(ri, cast)
            rm.setReceiveShadows(ri, receive)
        }
    }

    private fun destroy(asset: FilamentAsset?) {
        asset ?: return
        scene.removeEntities(asset.entities)
        assetLoader.destroyAsset(asset)
    }

    /** A material's glow colour as exported, from the glTF inside a model's .glb file. */
    private fun readEmissive(model: String, material: String): FloatArray? = runCatching {
        val b = buffer(model).duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val bytes = ByteArray(b.getInt(12))
        b.position(20)
        b.get(bytes)
        val mats = org.json.JSONObject(String(bytes, Charsets.UTF_8)).getJSONArray("materials")
        (0 until mats.length()).map { mats.getJSONObject(it) }.firstOrNull { it.optString("name") == material }
            ?.optJSONArray("emissiveFactor")?.let { f -> FloatArray(3) { f.getDouble(it).toFloat() } }
    }.getOrNull()

    /** Light a charge's ring: [f] times its exported glow. */
    private fun glowRing(asset: FilamentAsset, f: Float) {
        val c = ringGlow ?: return
        for (e in asset.renderableEntities) {
            val ri = rm.getInstance(e)
            for (i in 0 until rm.getPrimitiveCount(ri)) {
                val mi = rm.getMaterialInstanceAt(ri, i)
                if (mi.name == "charge_ring") mi.setParameter("emissiveFactor", c[0] * f, c[1] * f, c[2] * f)
            }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Frames

    fun resume() {
        if (running) return
        running = true
        choreographer.postFrameCallback(this)
    }

    fun pause() {
        running = false
        choreographer.removeFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        choreographer.postFrameCallback(this)
        val t = (frameTimeNanos - startNanos) / 1e9
        val dt = (t - lastT).coerceIn(0.0, 0.1)
        lastT = t
        update(t, dt)
        val sc = swapChain ?: return
        if (uiHelper.isReadyToRender && renderer.beginFrame(sc, frameTimeNanos)) {
            renderer.render(view)
            renderer.endFrame()
        }
    }

    private fun update(t: Double, dt: Double) {
        // The view shakes with the bang, dying away in half a second.
        val jolt = if (stage == Stage.BLOWN || stage == Stage.GONE) ((1 - (t - chunksBorn) / 0.55).coerceIn(0.0, 1.0)).let { it * it } else 0.0
        val jx = jolt * distance * 0.03 * sin(t * 71)
        val jy = jolt * distance * 0.03 * sin(t * 53 + 1)
        camera.lookAt(jx, jy, distance, jx * 0.4, jy * 0.4, 0.0, 0.0, 1.0, 0.0)
        // Ease to where the screen wants the rock.
        val ease = 1 - exp(-dt * 5)
        screenFrom += (targetFrom - screenFrom) * ease
        scaleNow += (targetScale - scaleNow) * ease
        val half = distance * tan(FOV / 2 * PI / 180)
        var x = 0.0
        var y = (0.5 - screenFrom) * 2 * half
        var z = 0.0
        var scale = scaleNow * sizeScale

        // Its spin: kept up when let go, slowly settling back to a gentle drift.
        if (!dragging) {
            val settle = 1 - exp(-dt * (if (stage == Stage.ESCAPING) 0.0 else 1.1))
            spinX += (0.0 - spinX) * settle
            spinY += (IDLE_SPIN - spinY) * settle
            rotation = orthonormal(multiply(rotY(spinY * dt), multiply(rotX(spinX * dt), rotation)))
        }

        when (stage) {
            Stage.FUSE -> {
                // A shudder that builds up to the bang.
                val u = ((t - stageAt) / FUSE).coerceIn(0.0, 1.0)
                val shake = 0.05 * u * u
                x += shake * sin(t * 61)
                y += shake * sin(t * 47 + 1)
                if (u >= 1) blowUp(t, x, y, z, scale)
            }
            Stage.ESCAPING -> {
                val u = ((t - stageAt) / ESCAPE).coerceIn(0.0, 1.0)
                x += escapeDrift[0] * half * 0.9 * u * u
                y += escapeDrift[1] * half * u * u
                z -= 60 * u * u * u
                scale *= 1 - 0.3 * u
                if (u >= 1) {
                    stage = Stage.GONE
                    clearRock()
                    finish()
                }
            }
            else -> {}
        }

        rock?.let { tm.setTransform(tm.getInstance(it.root), compose(x, y, z, rotation, scale)) }
        rockCentre = doubleArrayOf(x, y, z)
        rockScale = scale
        updateCharges(t)
        updateChunks(t)
        updateFlashes(t)
        blast?.let { b ->
            if (!b.update(t - chunksBorn)) {
                destroy(blastAsset)
                blastAsset = null
                blast = null
            }
        }
    }

    private fun finish() {
        val f = onFinished
        onFinished = null
        f?.invoke()
    }

    /** The free spot most nearly facing the camera, away from the charges already in. */
    /**
     * Where the next charge goes: anywhere on the rock, not just the side facing you. The first lands on a spot picked at
     * random; each one after on the free spot furthest from those already taken (with a little chance in it), so they
     * spread right round it.
     */
    private fun pickSpot(r: FilamentAsset): Int {
        val free = spots.filter { it !in used }
        if (free.isEmpty()) return spots.firstOrNull() ?: r.root
        if (used.isEmpty()) return free[random.nextInt(free.size)]
        val m = FloatArray(16)
        fun at(s: Int): DoubleArray {
            tm.getWorldTransform(tm.getInstance(s), m)
            return doubleArrayOf(m[12].toDouble(), m[13].toDouble(), m[14].toDouble())
        }
        val taken = used.map(::at)
        return free.maxBy { s ->
            val p = at(s)
            taken.minOf { o -> (p[0] - o[0]) * (p[0] - o[0]) + (p[1] - o[1]) * (p[1] - o[1]) + (p[2] - o[2]) * (p[2] - o[2]) } *
                (0.85 + 0.3 * random.nextDouble())
        }
    }

    private fun updateCharges(t: Double) {
        val world = FloatArray(16)
        for ((i, c) in charges.withIndex()) {
            val age = t - c.born
            if (!c.landed) {
                val u = (age / CHARGE_FLIGHT).coerceIn(0.0, 1.0)
                tm.getWorldTransform(tm.getInstance(c.spot), world)
                // Fly in on a curve, speeding up, already turned to land feet first, coming down onto the spot along the
                // ground's outward direction. A spot round the back is reached by swinging out wide round the side of
                // the rock (never through it).
                val e = u * u * (2 - u)
                val target = doubleArrayOf(world[12].toDouble(), world[13].toDouble(), world[14].toDouble())
                val n = normalize(doubleArrayOf(world[4].toDouble(), world[5].toDouble(), world[6].toDouble()))
                val reach = ROCK_RADIUS * rockScale
                val behind = n[2] < 0.25
                var side = doubleArrayOf(target[0] - rockCentre[0], target[1] - rockCentre[1], 0.0)
                val sl = sqrt(side[0] * side[0] + side[1] * side[1])
                side = if (sl > 1e-3) doubleArrayOf(side[0] / sl, side[1] / sl, 0.0) else doubleArrayOf(1.0, 0.0, 0.0)
                val swing = if (behind) 2.1 else 0.5
                val c1 = DoubleArray(3) { k -> c.from[k] + side[k] * reach * swing + (if (k == 1) reach * 0.6 else 0.0) }
                val c2 = DoubleArray(3) { k -> target[k] + n[k] * reach * (if (behind) 1.5 else 0.9) + side[k] * reach * (if (behind) 0.8 else 0.0) }
                val a = (1 - e) * (1 - e) * (1 - e)
                val b = 3 * (1 - e) * (1 - e) * e
                val cc = 3 * (1 - e) * e * e
                val d = e * e * e
                var px = a * c.from[0] + b * c1[0] + cc * c2[0] + d * target[0]
                var py = a * c.from[1] + b * c1[1] + cc * c2[1] + d * target[1]
                var pz = a * c.from[2] + b * c1[2] + cc * c2[2] + d * target[2]
                // Never inside a shell round the rock until its final approach (then it settles straight down).
                val guard = 1 - ((e - 0.85) / 0.12).coerceIn(0.0, 1.0)
                val rx = px - rockCentre[0]
                val ry = py - rockCentre[1]
                val rz = pz - rockCentre[2]
                val r = sqrt(rx * rx + ry * ry + rz * rz)
                val shell = reach * 1.35
                if (guard > 0 && r < shell && r > 1e-6) {
                    val k = (r + (shell - r) * guard) / r
                    px = rockCentre[0] + rx * k
                    py = rockCentre[1] + ry * k
                    pz = rockCentre[2] + rz * k
                }
                val s = (CHARGE_SCALE * scaleNow * sizeScale * (0.6 + 0.4 * e)).toFloat()
                val m = world.copyOf()
                // Keep the spot's turn (without its scale) and size the charge itself.
                for (col in 0 until 3) {
                    val len = sqrt(m[col * 4] * m[col * 4] + m[col * 4 + 1] * m[col * 4 + 1] + m[col * 4 + 2] * m[col * 4 + 2]).coerceAtLeast(1e-6f)
                    for (row in 0 until 3) m[col * 4 + row] = m[col * 4 + row] / len * s
                }
                m[12] = px.toFloat(); m[13] = py.toFloat(); m[14] = pz.toFloat()
                tm.setTransform(tm.getInstance(c.asset.root), m)
                if (u >= 1) {
                    c.landed = true
                    // Stuck on: it rides round with the rock from now on.
                    tm.setParent(tm.getInstance(c.asset.root), tm.getInstance(c.spot))
                    tm.setTransform(tm.getInstance(c.asset.root), scaleMatrix(CHARGE_SCALE))
                    flash(t, world[12].toDouble(), world[13].toDouble(), world[14].toDouble(), 0.35 * scaleNow)
                }
                glowRing(c.asset, 1f)
            } else {
                val f = when (stage) {
                    // Faster and faster, brighter and brighter.
                    Stage.FUSE -> {
                        val u = ((t - stageAt) / FUSE).coerceIn(0.0, 1.0)
                        val rate = 3 + 14 * u * u
                        val on = 0.5 + 0.5 * sin((t - stageAt) * rate * 2 * PI + i)
                        (0.3 + (1.2 + 3 * u) * on).toFloat()
                    }
                    Stage.ESCAPING -> (0.4 * (1 - ((t - stageAt) / ESCAPE).coerceIn(0.0, 1.0))).toFloat()
                    // A slow, steady blink while it waits for the others.
                    else -> (0.55 + 0.45 * sin((t - c.born) * 4 + i)).toFloat()
                }
                glowRing(c.asset, f)
            }
        }
    }

    /** The bang: a big flash, the rock (and the charges) gone, and its pieces flung out from where it was. */
    private fun blowUp(t: Double, x: Double, y: Double, z: Double, scale: Double) {
        stage = Stage.BLOWN
        stageAt = t
        val turned = rotation.copyOf()
        clearRock()
        // A white-hot flash, then the fireball, dust, shock ring, sparks and grit.
        blastAsset = load("blast_$kind")?.also { asset ->
            shadows(asset, cast = false, receive = false)
            blast = Blast(asset, tm, rm, doubleArrayOf(x, y, z), ROCK_RADIUS * scale, BLAST_GLOW[kind] ?: BLAST_GLOW.getValue("math"),
                BLAST_DUST[kind] ?: BLAST_DUST.getValue("math"), random)
        }
        // The rock in pieces, just as it was, flung apart: the further out a piece was, the faster it goes (in space
        // nothing slows it), each tumbling its own way.
        chunks = (load("asteroid_chunks_${kind}_${Math.floorMod(variant, SHAPES)}") ?: load("asteroid_chunks_${kind}_0"))?.also { asset ->
            shadows(asset, cast = false, receive = false)
            tm.setTransform(tm.getInstance(asset.root), compose(x, y, z, turned, scale))
            pieces = asset.named("chunk_").map { (e, _) ->
                val base = tm.getTransform(tm.getInstance(e), FloatArray(16))
                val out = sqrt(base[12] * base[12] + base[13] * base[13] + base[14] * base[14].toDouble())
                val dir = normalize(doubleArrayOf(base[12] + random.nextDouble(-0.15, 0.15), base[13] + random.nextDouble(-0.15, 0.15),
                    base[14] + random.nextDouble(-0.15, 0.15)))
                Piece(e, base, dir, random.nextDouble(0.9, 1.5) * (0.45 + out), normalize(doubleArrayOf(random.nextDouble(-1.0, 1.0),
                    random.nextDouble(-1.0, 1.0), random.nextDouble(-1.0, 1.0))), random.nextDouble(1.0, 4.0))
            }
            fractureFaces = asset.renderableEntities.flatMap { e ->
                val ri = rm.getInstance(e)
                (0 until rm.getPrimitiveCount(ri)).map { rm.getMaterialInstanceAt(ri, it) }.filter { it.name.startsWith("fracture") }
            }.distinctBy { it.nativeObject }
        }
        chunksBorn = t
        finish()
    }

    private fun updateChunks(t: Double) {
        val asset = chunks ?: return
        val age = t - chunksBorn
        if (age > CHUNKS_FOR) {
            destroy(asset)
            chunks = null
            pieces = emptyList()
            stage = Stage.GONE
            return
        }
        val shrink = if (age < 2.0) 1.0 else (1 - (age - 2.0) / (CHUNKS_FOR - 2.0)).coerceAtLeast(0.001)
        // The broken faces glow for a moment from the blast's heat, then they're just fresh rock.
        val heat = ((1 - age / 0.4).coerceIn(0.0, 1.0)).let { it * it }.toFloat() * 0.5f
        for (mi in fractureFaces) mi.setParameter("emissiveFactor", heat, 0.3f * heat, 0.05f * heat)
        for (p in pieces) {
            // Kicked out hard by the blast, then carrying on at that speed (nothing in space to slow them), tumbling.
            val d = p.speed * (age + 0.25 * (1 - exp(-age * 10)))
            val m = multiply(p.base, axisAngle(p.axis, p.spin * age, shrink))
            m[12] = (p.base[12] + p.dir[0] * d).toFloat()
            m[13] = (p.base[13] + p.dir[1] * d).toFloat()
            m[14] = (p.base[14] + p.dir[2] * d).toFloat()
            tm.setTransform(tm.getInstance(p.entity), m)
        }
    }

    private fun clearRock() {
        charges.forEach { destroy(it.asset) }
        charges.clear()
        destroy(rock)
        rock = null
        spots = emptyList()
    }

    private fun flash(t: Double, x: Double, y: Double, z: Double, size: Double) {
        val asset = load("fireball_flash") ?: return
        shadows(asset, cast = false, receive = false)
        for (e in asset.renderableEntities) {
            val name = asset.getName(e) ?: continue
            rm.setPriority(rm.getInstance(e), if ("core" in name) 7 else if ("mid" in name) 6 else 5)
        }
        tm.setTransform(tm.getInstance(asset.root), compose(x, y, z, identity(), 0.001))
        flashes += Flash(asset, t, x, y, z, size)
    }

    private fun updateFlashes(t: Double) {
        val burnt = ArrayList<Flash>()
        for (f in flashes) {
            val u = (t - f.born) / FLASH_SECONDS
            if (u < 0) continue
            if (u >= 1) {
                burnt += f
                continue
            }
            val grow = 1 - (1 - u) * (1 - u)
            tm.setTransform(tm.getInstance(f.asset.root), compose(f.x, f.y, f.z, identity(), f.size * (0.35 + 1.3 * grow)))
            val fade = ((1 - u) * (1 - u)).toFloat()
            for (e in f.asset.renderableEntities) {
                val name = f.asset.getName(e) ?: continue
                val (c, a) = when {
                    "core" in name -> FIRE_CORE to 0.95f
                    "mid" in name -> FIRE_MID to 0.6f
                    else -> FIRE_OUTER to 0.35f
                }
                val ri = rm.getInstance(e)
                for (i in 0 until rm.getPrimitiveCount(ri)) {
                    val mi = rm.getMaterialInstanceAt(ri, i)
                    mi.setParameter("baseColorFactor", c[0], c[1], c[2], a * fade)
                    mi.setParameter("emissiveFactor", c[0] * fade, c[1] * fade, c[2] * fade)
                }
            }
        }
        burnt.forEach { destroy(it.asset); flashes.remove(it) }
    }

    // ------------------------------------------------------------------------------------------
    // Surface and teardown

    private inner class SurfaceCallback : UiHelper.RendererCallback {
        override fun onNativeWindowChanged(surface: Surface) {
            swapChain?.let { engine.destroySwapChain(it) }
            swapChain = engine.createSwapChain(surface)
        }

        override fun onDetachedFromSurface() {
            swapChain?.let {
                engine.destroySwapChain(it)
                engine.flushAndWait()
            }
            swapChain = null
        }

        override fun onResized(w: Int, h: Int) {
            width = max(1, w)
            height = max(1, h)
            view.viewport = Viewport(0, 0, width, height)
            val aspect = width.toDouble() / height
            // Far enough back that the rock fits across the screen (and up it, on a wide screen).
            val tanHalf = tan(FOV / 2 * PI / 180)
            distance = max(HALF_WIDTH / (tanHalf * min(aspect, 1.0)), 8.0)
            camera.setProjection(FOV, aspect, 0.5, 400.0, Camera.Fov.VERTICAL)
        }
    }

    /**
     * Free everything, in an order Filament accepts: every asset before the materials they use, and the light off the
     * scene before it's destroyed.
     */
    fun destroy() {
        pause()
        uiHelper.detach()
        charges.forEach { destroy(it.asset) }
        charges.clear()
        flashes.forEach { destroy(it.asset) }
        flashes.clear()
        listOf(chunks, rock, sky, blastAsset).forEach(::destroy)
        chunks = null; rock = null; sky = null; blastAsset = null; blast = null
        scene.indirectLight = null
        val skybox = scene.skybox
        scene.skybox = null
        skybox?.let(engine::destroySkybox)
        engine.flushAndWait()
        materials.destroyMaterials()
        materials.destroy()
        assetLoader.destroy()
        resourceLoader.destroy()
        engine.destroyEntity(sun)
        EntityManager.get().destroy(sun)
        ambient?.let(engine::destroyIndirectLight)
        ambient = null
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        engine.destroy()
    }
}

// ---- matrices (column-major, as Filament wants) ----

private fun identity() = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)

private fun scaleMatrix(s: Double): FloatArray {
    val k = s.toFloat()
    return floatArrayOf(k, 0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 0f, 1f)
}

/** Turn about the upright (Y) axis: positive moves the side facing the camera to the right. */
private fun rotY(a: Double): FloatArray {
    val c = cos(a).toFloat()
    val s = sin(a).toFloat()
    return floatArrayOf(c, 0f, -s, 0f, 0f, 1f, 0f, 0f, s, 0f, c, 0f, 0f, 0f, 0f, 1f)
}

/** Turn about the across (X) axis: positive moves the side facing the camera down. */
private fun rotX(a: Double): FloatArray {
    val c = cos(a).toFloat()
    val s = sin(a).toFloat()
    return floatArrayOf(1f, 0f, 0f, 0f, 0f, c, s, 0f, 0f, -s, c, 0f, 0f, 0f, 0f, 1f)
}

/** A turn of [angle] about [axis] (a unit vector), scaled by [scale]. */
private fun axisAngle(axis: DoubleArray, angle: Double, scale: Double): FloatArray {
    val (x, y, z) = Triple(axis[0], axis[1], axis[2])
    val c = cos(angle)
    val s = sin(angle)
    val t = 1 - c
    val k = scale
    return floatArrayOf(
        ((t * x * x + c) * k).toFloat(), ((t * x * y + s * z) * k).toFloat(), ((t * x * z - s * y) * k).toFloat(), 0f,
        ((t * x * y - s * z) * k).toFloat(), ((t * y * y + c) * k).toFloat(), ((t * y * z + s * x) * k).toFloat(), 0f,
        ((t * x * z + s * y) * k).toFloat(), ((t * y * z - s * x) * k).toFloat(), ((t * z * z + c) * k).toFloat(), 0f,
        0f, 0f, 0f, 1f,
    )
}

/** Moved to (x, y, z), turned by [r] (a rotation), and scaled by [s]. */
private fun compose(x: Double, y: Double, z: Double, r: FloatArray, s: Double): FloatArray {
    val k = s.toFloat()
    val m = FloatArray(16)
    for (i in 0 until 12) m[i] = r[i] * k
    m[3] = 0f; m[7] = 0f; m[11] = 0f
    m[12] = x.toFloat(); m[13] = y.toFloat(); m[14] = z.toFloat(); m[15] = 1f
    return m
}

/** Tidy a rotation that has drifted from many small turns (Gram–Schmidt on its columns). */
private fun orthonormal(m: FloatArray): FloatArray {
    val a = doubleArrayOf(m[0].toDouble(), m[1].toDouble(), m[2].toDouble())
    val b = doubleArrayOf(m[4].toDouble(), m[5].toDouble(), m[6].toDouble())
    val x = normalize(a)
    val d = b[0] * x[0] + b[1] * x[1] + b[2] * x[2]
    val y = normalize(doubleArrayOf(b[0] - d * x[0], b[1] - d * x[1], b[2] - d * x[2]))
    val z = doubleArrayOf(x[1] * y[2] - x[2] * y[1], x[2] * y[0] - x[0] * y[2], x[0] * y[1] - x[1] * y[0])
    return floatArrayOf(
        x[0].toFloat(), x[1].toFloat(), x[2].toFloat(), 0f,
        y[0].toFloat(), y[1].toFloat(), y[2].toFloat(), 0f,
        z[0].toFloat(), z[1].toFloat(), z[2].toFloat(), 0f,
        0f, 0f, 0f, 1f,
    )
}

private fun normalize(v: DoubleArray): DoubleArray {
    val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).coerceAtLeast(1e-9)
    return doubleArrayOf(v[0] / l, v[1] / l, v[2] / l)
}
