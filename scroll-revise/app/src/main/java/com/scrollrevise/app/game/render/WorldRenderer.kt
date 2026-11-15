package com.scrollrevise.app.game.render

import android.content.Context
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceView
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
import com.google.android.filament.android.DisplayHelper
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.Utils
import com.scrollrevise.app.game.MoonData
import com.scrollrevise.app.game.WorldDef
import com.scrollrevise.app.game.WorldEngine
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Draws the world you're looking at in 3D with Filament: its ground and sky, the Sun moving through
 * its day, whatever hangs in its sky (Earth from the Moon, Jupiter from Callisto), every building
 * (with spinning drills and dishes, and solar panels that follow the Sun), the cargo drones, meteors
 * and Mass Driver launches. The gameplay is a flat grid; tile (x, y) sits at world (x, 0, y).
 *
 * Everything runs on the main thread, as the game does, so it reads the game directly each frame.
 */
class WorldRenderer(private val context: Context, private val surfaceView: SurfaceView) : Choreographer.FrameCallback {

    companion object {
        init {
            Utils.init()
        }

        /** Which model a building uses at each level: it changes look at levels 2 and 4. */
        fun modelFor(type: String, level: Int) = "${type}_${if (level >= 4) 3 else if (level >= 2) 2 else 1}"

        private const val FOV = 34.0
        /** The camera's exposure (f/16, 1/125 s, ISO 100) as a multiplier: what unlit light has to be scaled by. */
        private const val EXPOSURE = 1.0 / (1.2 * 256 * 125)
        const val MIN_DISTANCE = 4.0
        const val MAX_DISTANCE = 30.0
        /** Looking down steeply when zoomed out (to see the whole base), and lower when zoomed in, so you
         *  can see the horizon and the sky. */
        private const val PITCH_NEAR = 9.0
        private const val PITCH_FAR = 56.0

        private const val METEOR_SCALE = 0.6
        private const val FLASH_SECONDS = 0.7
        /** The fire colours as exported (linear): white-hot, orange and red. */
        private val FIRE_CORE = floatArrayOf(1f, 0.888f, 0.539f)
        private val FIRE_MID = floatArrayOf(1f, 0.352f, 0.051f)
        private val FIRE_OUTER = floatArrayOf(1f, 0.074f, 0.014f)
    }

    private val choreographer = Choreographer.getInstance()
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private val displayHelper = DisplayHelper(context)
    val engine: Engine = Engine.create()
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
    private val lm = engine.lightManager

    private val sun = EntityManager.get().create()
    private var dayLight: IndirectLight? = null
    private var nightLight: IndirectLight? = null
    private var stormLight: IndirectLight? = null
    private var running = false
    private var width = 1
    private var height = 1
    private val startNanos = System.nanoTime()

    // ---- camera (moved by gestures) ----
    var targetX = 0.0
    var targetZ = 0.0
    var distance = 10.0
    var yaw = PI / 4
    private val pitch: Double
        get() {
            val f = ((distance - MIN_DISTANCE) / (MAX_DISTANCE - MIN_DISTANCE)).coerceIn(0.0, 1.0)
            return (PITCH_NEAR + (PITCH_FAR - PITCH_NEAR) * sqrt(f)) * PI / 180
        }

    // ---- what's drawn ----
    private class Pivot(val entity: Int, val base: FloatArray)
    private class Shown(
        val asset: FilamentAsset, val model: String, var x: Double, var y: Double, var rotated: Boolean, val scale: Double,
        val born: Long, val spins: List<Pivot>, val suns: List<Pivot>,
    )

    /** A short-lived effect: a fireball falling (and maybe being shot down), or a payload launched. */
    private class Effect(
        val asset: FilamentAsset, val kind: Int, val born: Double, val x: Double, val y: Double, val dir: Double,
        val trail: FilamentAsset? = null,
    )

    /** A burst of fire where a meteor hit or was shot down: it swells and fades. */
    private class Flash(val asset: FilamentAsset, val born: Double, val x: Double, val y: Double, val z: Double, val size: Double)

    private val available: Set<String> by lazy {
        (context.assets.list("game/models") ?: emptyArray()).filter { it.endsWith(".glb") }.map { it.removeSuffix(".glb") }.toSet()
    }
    private val buffers = HashMap<String, ByteBuffer>()
    private val shown = HashMap<Int, Shown>()
    private val drones = HashMap<Int, FilamentAsset>()
    private val tiles = HashMap<Pair<Int, Int>, FilamentAsset>()
    private val effects = ArrayList<Effect>()
    private val flashes = ArrayList<Flash>()
    private var terrain: FilamentAsset? = null
    /** Venus's volumetric clouds (only there; null until their material is ready). */
    private var clouds: VenusClouds? = null
    private var sky: FilamentAsset? = null
    private var skyBody: FilamentAsset? = null
    private var sunDisc: FilamentAsset? = null
    private var selection: FilamentAsset? = null
    private var selected: DoubleArray? = null
    private var world: WorldEngine? = null
    private var worldId: String? = null
    private var seenHits = 0
    private var seenStops = 0
    private var seenLaunches = 0
    /** Slowly circle the base (behind the research terminal). */
    var orbiting = false
    private var lastFrame = 0.0
    var placing = false
        set(v) {
            field = v
            tintTiles()
        }

    init {
        uiHelper.renderCallback = SurfaceCallback()
        uiHelper.attachTo(surfaceView)
        setupView()
        setupLights()
        selection = loadStatic("select", castShadows = false, receiveShadows = false)
        selection?.let { scene.removeEntities(it.entities) }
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
            radius = 0.35f
            intensity = 1.1f
            quality = View.QualityLevel.MEDIUM
        }
        view.bloomOptions = view.bloomOptions.apply {
            enabled = true
            strength = 0.16f
            levels = 6
            resolution = 384
            threshold = true
        }
        view.dynamicResolutionOptions = view.dynamicResolutionOptions.apply {
            enabled = true
            minScale = 0.6f
            quality = View.QualityLevel.MEDIUM
        }
        view.setShadowType(View.ShadowType.DPCF)
        view.colorGrading = ColorGrading.Builder()
            .toneMapper(ToneMapper.Agx(ToneMapper.Agx.AgxLook.PUNCHY))
            .saturation(1.08f)
            .build(engine)
    }

    private fun setupLights() {
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.0f, 0.96f, 0.9f)
            .intensity(110_000f)
            .direction(-0.5f, -0.6f, -0.5f)
            .castShadows(true)
            .shadowOptions(LightManager.ShadowOptions().apply {
                mapSize = 2048
                shadowCascades = 2
                constantBias = 0.002f
                normalBias = 0.6f
            })
            .build(engine, sun)
        scene.addEntity(sun)
    }

    /**
     * Soft light from all around, as spherical harmonics: the world's sky colour from above and its
     * ground colour bouncing up. [f] dims it (night), and [tint] shifts it (a Martian dust storm).
     */
    private fun buildAmbient(up: FloatArray, down: FloatArray, f: Float, intensity: Float, tint: FloatArray? = null): IndirectLight {
        val u = FloatArray(3) { up[it] * f * (tint?.get(it) ?: 1f) }
        val d = FloatArray(3) { down[it] * f * (tint?.get(it) ?: 1f) }
        val horizon = FloatArray(3) { (u[it] + d[it]) / 2 * 1.05f }
        val sh = Ambient.irradianceSh { _, y, _ ->
            val t = y.toFloat()
            FloatArray(3) { c -> if (t >= 0) horizon[c] + (u[c] - horizon[c]) * t else horizon[c] + (d[c] - horizon[c]) * (-t) }
        }
        return IndirectLight.Builder().irradiance(3, sh).intensity(intensity).build(engine)
    }

    // ------------------------------------------------------------------------------------------
    // Assets

    private fun has(name: String) = name in available

    private fun buffer(name: String): ByteBuffer = buffers.getOrPut(name) {
        context.assets.open("game/models/$name.glb").use { input ->
            val bytes = input.readBytes()
            ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.rewind() }
        }
    }

    private fun load(name: String): FilamentAsset? {
        if (!has(name)) return null
        val asset = assetLoader.createAsset(buffer(name).duplicate()) ?: return null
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

    private fun loadStatic(name: String, castShadows: Boolean, receiveShadows: Boolean): FilamentAsset? =
        load(name)?.also { shadows(it, castShadows, receiveShadows) }

    private fun destroy(asset: FilamentAsset?) {
        asset ?: return
        scene.removeEntities(asset.entities)
        assetLoader.destroyAsset(asset)
    }

    private fun setRoot(asset: FilamentAsset, x: Double, y: Double, z: Double, scale: Double = 1.0, rotY: Double = 0.0,
                        sx: Double = scale, sz: Double = scale) {
        val c = cos(rotY).toFloat()
        val s = sin(rotY).toFloat()
        val kx = sx.toFloat()
        val ky = scale.toFloat()
        val kz = sz.toFloat()
        tm.setTransform(
            tm.getInstance(asset.root),
            floatArrayOf(c * kx, 0f, -s * kx, 0f, 0f, ky, 0f, 0f, s * kz, 0f, c * kz, 0f, x.toFloat(), y.toFloat(), z.toFloat(), 1f),
        )
    }

    private fun pivots(asset: FilamentAsset, prefix: String): List<Pivot> =
        asset.getEntitiesByPrefix(prefix).map { e -> Pivot(e, tm.getTransform(tm.getInstance(e), FloatArray(16))) }

    /**
     * The model for a building, falling back to a lower tier, or (while a model is still missing)
     * a stand-in crate scaled to its footprint.
     */
    private fun modelName(type: String, level: Int): Pair<String, Double> {
        val want = modelFor(type, level)
        if (has(want)) return want to 1.0
        for (tier in 3 downTo 1) if (has("${type}_$tier")) return "${type}_$tier" to 1.0
        return "storage_1" to 0.8
    }

    // ------------------------------------------------------------------------------------------
    // Following the game

    /** Show [w] (switching the ground, sky and light if it's a different world) and match its buildings. */
    fun show(w: WorldEngine) {
        world = w
        if (w.def.id != worldId) loadWorld(w.def)
        syncBuildings(w)
    }

    private fun loadWorld(def: WorldDef) {
        worldId = def.id
        shown.values.forEach { destroy(it.asset) }
        shown.clear()
        drones.values.forEach(::destroy)
        drones.clear()
        tiles.values.forEach(::destroy)
        tiles.clear()
        clearEffects()
        listOf(terrain, sky, skyBody, sunDisc).forEach(::destroy)
        clouds?.destroy()
        clouds = null
        if (def.id == "venus") VenusClouds.prepare(context, engine)
        val look = def.look
        terrain = loadStatic(if (has(look.terrain)) look.terrain else "terrain", castShadows = false, receiveShadows = true)
        sky = loadStatic(if (has(look.sky)) look.sky else "sky", castShadows = false, receiveShadows = false)
        skyLevel = -1f
        skyBody = look.skyBody?.let { if (has(it)) loadStatic(it, castShadows = false, receiveShadows = false) else null }
        sunDisc = loadStatic("sun", castShadows = false, receiveShadows = false)
        listOfNotNull(dayLight, nightLight, stormLight).forEach(engine::destroyIndirectLight)
        dayLight = buildAmbient(look.ambientUp, look.ambientDown, 1f, 34_000f)
        nightLight = buildAmbient(look.ambientUp, look.ambientDown, 0.5f, 26_000f)
        stormLight = if (def.stormEvery > 0) buildAmbient(look.ambientUp, look.ambientDown, 1.25f, 30_000f, floatArrayOf(1.15f, 0.8f, 0.55f)) else null
        val c = look.sunColour
        lm.setColor(lm.getInstance(sun), c[0], c[1], c[2])
        val w = world
        seenHits = w?.state?.hits ?: 0
        seenStops = w?.state?.stopped ?: 0
        targetX = 0.0
        targetZ = 0.0
    }

    private fun syncBuildings(w: WorldEngine) {
        val alive = HashSet<Int>()
        for (p in w.state.buildings) {
            alive += p.id
            val (model, scale) = modelName(p.type, p.level)
            val current = shown[p.id]
            if (current != null && current.model == model) {
                current.x = p.centreX
                current.y = p.centreY
                current.rotated = p.rotated
                continue
            }
            current?.let { destroy(it.asset) }
            val asset = load(model) ?: continue
            shadows(asset, cast = true, receive = true)
            val footprint = if (scale < 1.0) min(MoonData.building(p.type).w, MoonData.building(p.type).h) * scale else 1.0
            shown[p.id] = Shown(asset, model, p.centreX, p.centreY, p.rotated, footprint, System.nanoTime(),
                pivots(asset, "spin_"), pivots(asset, "sun_"))
        }
        shown.keys.filter { it !in alive }.forEach { id -> shown.remove(id)?.let { destroy(it.asset) } }

        // Drones.
        val flying = w.state.drones.map { it.id }.toSet()
        drones.keys.filter { it !in flying }.forEach { id -> drones.remove(id)?.let(::destroy) }
        for (d in w.state.drones) if (d.id !in drones) loadStatic("drone", castShadows = true, receiveShadows = false)?.let { drones[d.id] = it }

        // Outlines on the empty tiles of the grid.
        val k = w.state.gridSize / 2
        val occupied = w.state.buildings.flatMap { it.tiles() }.toSet()
        val wanted = HashSet<Pair<Int, Int>>()
        for (x in -k..k) for (y in -k..k) if ((x to y) !in occupied) wanted += x to y
        tiles.keys.filter { it !in wanted }.forEach { key -> tiles.remove(key)?.let(::destroy) }
        var added = false
        for (key in wanted) {
            if (key in tiles) continue
            val asset = loadStatic("tile", castShadows = false, receiveShadows = false) ?: continue
            setRoot(asset, key.first.toDouble(), 0.004, key.second.toDouble())
            tiles[key] = asset
            added = true
        }
        if (added) tintTiles()
    }

    private fun tintTiles() {
        val (r, g, b, a) = if (placing) listOf(0.35f, 0.95f, 0.65f, 0.8f) else listOf(0.85f, 0.9f, 1f, 0.22f)
        val glow = if (placing) 2.5f else 0.6f
        for (asset in tiles.values) {
            for (e in asset.renderableEntities) {
                val ri = rm.getInstance(e)
                for (i in 0 until rm.getPrimitiveCount(ri)) {
                    val mi = rm.getMaterialInstanceAt(ri, i)
                    mi.setParameter("baseColorFactor", r, g, b, a)
                    mi.setParameter("emissiveFactor", r * glow, g * glow, b * glow)
                }
            }
        }
    }

    /** Highlight a footprint: corner tile (x, y), [w] × [h] tiles; null to clear. */
    fun select(x: Int?, y: Int?, w: Int = 1, h: Int = 1) {
        val sel = selection ?: return
        val next = if (x == null || y == null) null else doubleArrayOf(x + (w - 1) / 2.0, y + (h - 1) / 2.0, w.toDouble(), h.toDouble())
        if (next == null && selected != null) scene.removeEntities(sel.entities)
        if (next != null && selected == null) scene.addEntities(sel.entities)
        selected = next
    }

    // ------------------------------------------------------------------------------------------
    // Camera and picking

    private fun eye(): DoubleArray {
        val d = distance
        return doubleArrayOf(targetX + d * cos(pitch) * sin(yaw), d * sin(pitch), targetZ + d * cos(pitch) * cos(yaw))
    }

    /** The grid tile under a point on the screen, or null if it's off the ground. */
    fun tileAt(sx: Float, sy: Float): Pair<Int, Int>? {
        val e = eye()
        val lift = lift()
        val f = normalize(doubleArrayOf(targetX - e[0], lift - e[1], targetZ - e[2]))
        val right = normalize(cross(f, doubleArrayOf(0.0, 1.0, 0.0)))
        val up = cross(right, f)
        val ndcX = 2.0 * sx / width - 1
        val ndcY = 1 - 2.0 * sy / height
        val th = tan(FOV / 2 * PI / 180)
        val aspect = width.toDouble() / height
        val dir = DoubleArray(3) { i -> f[i] + right[i] * ndcX * th * aspect + up[i] * ndcY * th }
        if (dir[1] >= -1e-6) return null
        val t = -e[1] / dir[1]
        return (e[0] + dir[0] * t).roundToInt() to (e[2] + dir[2] * t).roundToInt()
    }

    /** Drag the view by a number of pixels. */
    fun pan(dx: Float, dy: Float, limit: Double) {
        val worldPerPixel = 2 * distance * tan(FOV / 2 * PI / 180) / height
        val fx = -sin(yaw)
        val fz = -cos(yaw)
        val rx = cos(yaw)
        val rz = -sin(yaw)
        targetX = (targetX - (dx * rx - dy * fx / sin(pitch)) * worldPerPixel).coerceIn(-limit, limit)
        targetZ = (targetZ - (dx * rz - dy * fz / sin(pitch)) * worldPerPixel).coerceIn(-limit, limit)
    }

    fun zoom(factor: Float) {
        distance = (distance / factor).coerceIn(MIN_DISTANCE, MAX_DISTANCE)
    }

    fun rotate(radians: Float) {
        yaw += radians
    }

    /** Aim a little above the ground when zoomed in, so the horizon comes into view. */
    private fun lift() = (1 - (distance - MIN_DISTANCE) / (MAX_DISTANCE - MIN_DISTANCE)).coerceIn(0.0, 1.0) * 0.8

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
        update(t, frameTimeNanos)
        val sc = swapChain ?: return
        if (uiHelper.isReadyToRender && renderer.beginFrame(sc, frameTimeNanos)) {
            renderer.render(view)
            renderer.endFrame()
        }
    }

    private fun update(t: Double, now: Long) {
        if (orbiting) yaw += (t - lastFrame).coerceIn(0.0, 0.1) * 0.05
        lastFrame = t
        val e = eye()
        camera.lookAt(e[0], e[1], e[2], targetX, lift(), targetZ, 0.0, 1.0, 0.0)
        val w = world ?: return
        val def = w.def
        val dayTime = w.state.dayTime

        // The Sun: game time sets where it is; it's drawn a bit higher than it really would be so the
        // base is easy to see, and below the horizon at night.
        val gameElevation = def.light.elevation(dayTime)
        val elevation = (gameElevation * 2.2 + 2.0).coerceIn(-60.0, 70.0) * PI / 180
        val azimuth = def.light.azimuth(dayTime) * PI / 180
        val sx = cos(elevation) * cos(azimuth)
        val sy = sin(elevation)
        val sz = cos(elevation) * sin(azimuth)
        val li = lm.getInstance(sun)
        lm.setDirection(li, (-sx).toFloat(), (-sy).toFloat(), (-sz).toFloat())
        val daylight = ((gameElevation + 3.0) / 6.0).coerceIn(0.0, 1.0)
        val storm = def.inStorm(w.state.age)
        val strength = 0.5 + 0.5 * def.sunlight.pow(0.35)
        lm.setIntensity(li, (110_000 * strength * daylight * (if (storm) 0.35 else 1.0)).toFloat())
        scene.indirectLight = when {
            storm -> stormLight ?: dayLight
            daylight > 0.3 -> dayLight
            else -> nightLight
        }
        sunDisc?.let { setRoot(it, sx * 80, sy * 80, sz * 80, scale = def.look.sunScale) }
        if (def.id == "venus") {
            if (clouds == null) clouds = VenusClouds.create(context, engine, scene)
            clouds?.let { c ->
                // The same light as the buildings get, in the units an unlit material writes (after exposure).
                val sun = (110_000 * strength * daylight * EXPOSURE / PI).toFloat()
                val day = daylight > 0.3
                val sky = ((if (day) 34_000.0 else 13_000.0) * EXPOSURE).toFloat()
                val look = def.look
                c.update(
                    floatArrayOf(sx.toFloat(), sy.toFloat(), sz.toFloat()),
                    FloatArray(3) { look.sunColour[it] * sun },
                    FloatArray(3) { VenusClouds.SKY_TOP[it] * sky },
                    FloatArray(3) { VenusClouds.SKY_BOTTOM[it] * sky },
                    t,
                )
            }
        }
        // The sky is brightest by day and dimmer at night (a starry sky only a little; Mars's dusty sky a lot); dust storms dim it.
        val night = def.look.nightSky.toDouble()
        skyGlow(((night + (1 - night) * daylight) * (if (storm) 0.55 else 1.0)).toFloat())
        // Earth or Jupiter hangs low in the sky, slowly turning (all of it inside the sky dome).
        skyBody?.let {
            val s = def.look.skyBodyScale
            val far = min(70.0 + s * 2.5, 86.0 - s)
            setRoot(it, -0.62 * far, 0.03 * far + s * 0.5, -0.78 * far, scale = s, rotY = t * 0.02)
        }

        // Buildings: pop in when new, then animate their moving parts (only while they're working).
        val sunAngle = atan2(-sz, sx)
        val byId = w.state.buildings.associateBy { it.id }
        for ((id, s) in shown) {
            val p = byId[id]
            val age = (now - s.born) / 1e9
            val pop = if (age >= 0.45) 1.0 else popCurve(age / 0.45)
            val knocked = p != null && p.damaged > 0
            val tilt = if (knocked) 0.06 * sin(t * 9) else 0.0
            setRoot(s.asset, s.x, tilt.coerceAtLeast(0.0), s.y, scale = pop * s.scale, rotY = if (s.rotated) PI / 2 else 0.0)
            val working = p != null && w.isWorking(p)
            if (working) for ((i, pv) in s.spins.withIndex()) applyRotation(pv, t * (1.6 + 0.3 * i))
            for (pv in s.suns) applyRotation(pv, sunAngle - (if (s.rotated) PI / 2 else 0.0))
        }

        // Drones fly their rounds.
        for (d in w.state.drones) {
            val asset = drones[d.id] ?: continue
            val pose = w.pose(d) ?: continue
            setRoot(asset, pose.x, pose.altitude + 0.03 * sin(t * 3 + d.id), pose.y, rotY = -pose.heading)
        }

        selected?.let { (x, y, sw, sh) ->
            val wobble = 1.0 + 0.03 * sin(t * 4)
            selection?.let { setRoot(it, x, 0.02 + 0.03 * sin(t * 4), y, scale = wobble, sx = sw * wobble, sz = sh * wobble) }
        }

        updateEffects(w, t)
    }

    /** Meteors (Ceres) and Mass Driver payloads (the Moon, once the swarm is under way). */
    private fun updateEffects(w: WorldEngine, t: Double) {
        val st = w.state
        val k = st.gridSize / 2.0
        var n = 0
        while (st.hits > seenHits || st.stopped > seenStops) {
            val stoppedOne = st.stopped > seenStops
            if (stoppedOne) seenStops++ else seenHits++
            val target = if (stoppedOne) null else st.buildings.filter { it.damaged > 0 }.randomOrNull()
            val x = target?.centreX ?: ((n * 2.3 + t) % (2 * k) - k)
            val y = target?.centreY ?: ((n * 3.7 + t * 1.3) % (2 * k) - k)
            loadStatic("meteor", castShadows = false, receiveShadows = false)?.let {
                val trail = loadStatic("meteor_trail", castShadows = false, receiveShadows = false)?.also(::layerFire)
                effects += Effect(it, if (stoppedOne) 1 else 0, t, x, y, n * 1.3 + t, trail)
            }
            n++
        }
        val launches = w.sysLaunches()
        if (launches > seenLaunches) {
            if (seenLaunches > 0 || launches - seenLaunches < 3) {
                val driver = st.buildings.firstOrNull { it.type == "mass_driver" }
                if (driver != null) loadStatic("payload", castShadows = false, receiveShadows = false)?.let {
                    effects += Effect(it, 2, t, driver.centreX, driver.centreY, if (driver.rotated) PI / 2 else 0.0)
                }
            }
            seenLaunches = launches
        }
        val done = ArrayList<Effect>()
        for (fx in effects) {
            val age = t - fx.born
            when (fx.kind) {
                // A fireball streaks down onto a building and bursts on it.
                0 -> {
                    val u = age / 1.2
                    if (u >= 1) {
                        done += fx
                        flash(t, fx.x, 0.25, fx.y, 1.0)
                    } else fly(fx, fx.x + 9 * (1 - u) * cos(fx.dir), 14 * (1 - u), fx.y + 9 * (1 - u) * sin(fx.dir),
                        -9 * cos(fx.dir), -14.0, -9 * sin(fx.dir), age)
                }
                // A fireball is shot down high above the base: it bursts in the sky.
                1 -> {
                    val u = age / 1.0
                    if (u >= 0.6) {
                        done += fx
                        flash(t, fx.x + 3.6 * cos(fx.dir), 9.2, fx.y + 3.6 * sin(fx.dir), 1.4)
                    } else fly(fx, fx.x + 9 * (1 - u) * cos(fx.dir), 6 + 8 * (1 - u), fx.y + 9 * (1 - u) * sin(fx.dir),
                        -9 * cos(fx.dir), -8.0, -9 * sin(fx.dir), age)
                }
                // A payload flies off the end of the Mass Driver and up into the sky.
                else -> {
                    val u = age / 1.6
                    if (u >= 1) done += fx
                    else {
                        val along = 1.5 + 30 * u * u
                        setRoot(fx.asset, fx.x + along * cos(fx.dir), 0.4 + 18 * u * u, fx.y - along * sin(fx.dir), scale = 0.5, rotY = fx.dir)
                    }
                }
            }
        }
        done.forEach { destroy(it.asset); destroy(it.trail); effects.remove(it) }

        val burnt = ArrayList<Flash>()
        for (f in flashes) {
            val u = (t - f.born) / FLASH_SECONDS
            if (u >= 1) {
                burnt += f
                continue
            }
            val grow = 1 - (1 - u) * (1 - u)
            setRoot(f.asset, f.x, f.y, f.z, scale = f.size * (0.35 + 1.3 * grow))
            fadeFire(f.asset, ((1 - u) * (1 - u)).toFloat())
        }
        burnt.forEach { destroy(it.asset); flashes.remove(it) }
    }

    private var skyLevel = -1f

    private fun skyGlow(level: Float) {
        val asset = sky ?: return
        if (abs(level - skyLevel) < 0.01f) return
        skyLevel = level
        for (e in asset.renderableEntities) {
            val ri = rm.getInstance(e)
            for (i in 0 until rm.getPrimitiveCount(ri)) rm.getMaterialInstanceAt(ri, i).setParameter("emissiveFactor", level, level, level)
        }
    }

    private fun clearEffects() {
        effects.forEach { destroy(it.asset); destroy(it.trail) }
        effects.clear()
        flashes.forEach { destroy(it.asset) }
        flashes.clear()
    }

    /** Move a falling rock and its fiery tail, both pointing along the way it's flying. */
    private fun fly(fx: Effect, x: Double, y: Double, z: Double, vx: Double, vy: Double, vz: Double, age: Double) {
        setOriented(fx.asset, x, y, z, vx, vy, vz, METEOR_SCALE, roll = age * 7)
        // The tail flickers a little, like a flame.
        fx.trail?.let { setOriented(it, x, y, z, vx, vy, vz, METEOR_SCALE, stretch = 1 + 0.12 * sin(age * 37) + 0.05 * sin(age * 61)) }
    }

    private fun flash(t: Double, x: Double, y: Double, z: Double, size: Double) {
        val asset = loadStatic("fireball_flash", castShadows = false, receiveShadows = false) ?: return
        layerFire(asset)
        setRoot(asset, x, y, z, scale = size * 0.35)
        flashes += Flash(asset, t, x, y, z, size)
    }

    /** See-through fire draws outside in: the red glow first, the white-hot core last, on top. */
    private fun layerFire(asset: FilamentAsset) {
        for (e in asset.renderableEntities) {
            val name = asset.getName(e) ?: continue
            rm.setPriority(rm.getInstance(e), if ("core" in name) 7 else if ("mid" in name) 6 else 5)
        }
    }

    /** Fade a fire model: 1 is as exported, 0 is gone. */
    private fun fadeFire(asset: FilamentAsset, f: Float) {
        for (e in asset.renderableEntities) {
            val name = asset.getName(e) ?: continue
            val (c, a) = when {
                "core" in name -> FIRE_CORE to 0.95f
                "mid" in name -> FIRE_MID to 0.6f
                else -> FIRE_OUTER to 0.35f
            }
            val ri = rm.getInstance(e)
            for (i in 0 until rm.getPrimitiveCount(ri)) {
                val mi = rm.getMaterialInstanceAt(ri, i)
                mi.setParameter("baseColorFactor", c[0], c[1], c[2], a * f)
                mi.setParameter("emissiveFactor", c[0] * f, c[1] * f, c[2] * f)
            }
        }
    }

    /**
     * Place a model whose +X is "forward" so it points along (dx, dy, dz), keeping its top as near
     * to up as it can. [stretch] lengthens it along the way it points; [roll] turns it about that line.
     */
    private fun setOriented(asset: FilamentAsset, x: Double, y: Double, z: Double, dx: Double, dy: Double, dz: Double,
                            scale: Double, stretch: Double = 1.0, roll: Double = 0.0) {
        val f = normalize(doubleArrayOf(dx, dy, dz))
        val side0 = normalize(cross(f, doubleArrayOf(0.0, 1.0, 0.0)))
        val up0 = cross(side0, f)
        val c = cos(roll)
        val s = sin(roll)
        val up = DoubleArray(3) { up0[it] * c + side0[it] * s }
        val side = DoubleArray(3) { side0[it] * c - up0[it] * s }
        val a = scale * stretch
        tm.setTransform(
            tm.getInstance(asset.root),
            floatArrayOf(
                (f[0] * a).toFloat(), (f[1] * a).toFloat(), (f[2] * a).toFloat(), 0f,
                (up[0] * scale).toFloat(), (up[1] * scale).toFloat(), (up[2] * scale).toFloat(), 0f,
                (side[0] * scale).toFloat(), (side[1] * scale).toFloat(), (side[2] * scale).toFloat(), 0f,
                x.toFloat(), y.toFloat(), z.toFloat(), 1f,
            ),
        )
    }

    private fun popCurve(u: Double): Double {
        // A little overshoot, like something springing into place.
        val c = 1.70158 * 1.3
        val v = u - 1
        return max(0.01, 1 + (c + 1) * v * v * v + c * v * v)
    }

    private fun applyRotation(p: Pivot, angle: Double) {
        val c = cos(angle).toFloat()
        val s = sin(angle).toFloat()
        val r = floatArrayOf(c, 0f, -s, 0f, 0f, 1f, 0f, 0f, s, 0f, c, 0f, 0f, 0f, 0f, 1f)
        tm.setTransform(tm.getInstance(p.entity), multiply(p.base, r))
    }

    // ------------------------------------------------------------------------------------------
    // Surface and teardown

    private inner class SurfaceCallback : UiHelper.RendererCallback {
        override fun onNativeWindowChanged(surface: Surface) {
            swapChain?.let { engine.destroySwapChain(it) }
            swapChain = engine.createSwapChain(surface)
            surfaceView.display?.let { displayHelper.attach(renderer, it) }
        }

        override fun onDetachedFromSurface() {
            displayHelper.detach()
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
            camera.setProjection(FOV, width.toDouble() / height, 0.2, 600.0, Camera.Fov.VERTICAL)
        }
    }

    fun destroy() {
        pause()
        uiHelper.detach()
        shown.values.forEach { destroy(it.asset) }
        shown.clear()
        drones.values.forEach(::destroy)
        drones.clear()
        tiles.values.forEach(::destroy)
        tiles.clear()
        clearEffects()
        listOf(terrain, sky, skyBody, sunDisc, selection).forEach(::destroy)
        clouds?.destroy()
        clouds = null
        materials.destroyMaterials()
        materials.destroy()
        assetLoader.destroy()
        resourceLoader.destroy()
        engine.destroyEntity(sun)
        listOfNotNull(dayLight, nightLight, stormLight).forEach(engine::destroyIndirectLight)
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        engine.destroy()
    }
}

/** Mass Driver launches so far (the swarm's payloads), only counted on the Moon. */
private fun WorldEngine.sysLaunches(): Int = if (def.id == "moon") launchesSoFar() else 0

// ---- small vector helpers ----

private fun cross(a: DoubleArray, b: DoubleArray) =
    doubleArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])

private fun normalize(v: DoubleArray): DoubleArray {
    val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
    return doubleArrayOf(v[0] / l, v[1] / l, v[2] / l)
}

/** Column-major 4x4 multiply: a * b. */
internal fun multiply(a: FloatArray, b: FloatArray): FloatArray {
    val out = FloatArray(16)
    for (col in 0 until 4) for (row in 0 until 4) {
        var sum = 0f
        for (k in 0 until 4) sum += a[k * 4 + row] * b[col * 4 + k]
        out[col * 4 + row] = sum
    }
    return out
}

/** Spherical-harmonic ambient light from a function of direction. */
internal object Ambient {
    /**
     * Irradiance SH (3 bands, 9 RGB coefficients) in the form Filament wants: convolved with the
     * cosine lobe, divided by pi, with the basis constants folded in.
     */
    fun irradianceSh(radiance: (Double, Double, Double) -> FloatArray): FloatArray {
        val n = 4096
        val coeffs = Array(9) { DoubleArray(3) }
        val golden = PI * (3 - sqrt(5.0))
        for (i in 0 until n) {
            val y = 1 - 2.0 * (i + 0.5) / n
            val r = sqrt(1 - y * y)
            val phi = golden * i
            val x = cos(phi) * r
            val z = sin(phi) * r
            val basis = doubleArrayOf(
                0.282095, 0.488603 * y, 0.488603 * z, 0.488603 * x,
                1.092548 * x * y, 1.092548 * y * z, 0.315392 * (3 * z * z - 1), 1.092548 * x * z, 0.546274 * (x * x - y * y),
            )
            val c = radiance(x, y, z)
            for (k in 0 until 9) for (ch in 0 until 3) coeffs[k][ch] += c[ch] * basis[k] * 4 * PI / n
        }
        val band = doubleArrayOf(PI, 2 * PI / 3, 2 * PI / 3, 2 * PI / 3, PI / 4, PI / 4, PI / 4, PI / 4, PI / 4)
        val norm = doubleArrayOf(0.282095, 0.488603, 0.488603, 0.488603, 1.092548, 1.092548, 0.315392, 1.092548, 0.546274)
        val out = FloatArray(27)
        for (k in 0 until 9) for (ch in 0 until 3) out[k * 3 + ch] = (coeffs[k][ch] * band[k] / PI * norm[k]).toFloat()
        return out
    }
}
