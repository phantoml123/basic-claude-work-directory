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
import com.scrollrevise.app.game.Daylight
import com.scrollrevise.app.game.GameState
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Draws the moon base in 3D with Filament: the cratered ground, stars, Earth over the horizon, the
 * sun moving through the lunar day, and every building (with spinning drills and dishes and solar
 * panels that follow the sun). The gameplay is a flat grid; tile (x, y) sits at world (x, 0, y).
 */
class MoonRenderer(private val context: Context, private val surfaceView: SurfaceView) : Choreographer.FrameCallback {

    companion object {
        init {
            Utils.init()
        }

        /** Which model a building uses at each level: it changes look at levels 2 and 4. */
        fun modelFor(type: String, level: Int) = "${type}_${if (level >= 4) 3 else if (level >= 2) 2 else 1}"

        private const val FOV = 34.0
        const val MIN_DISTANCE = 4.0
        const val MAX_DISTANCE = 26.0
        /** Looking down steeply when zoomed out (to see the whole base), and lower when zoomed in,
         *  so you can see the horizon, Earth and the stars. */
        private const val PITCH_NEAR = 13.0
        private const val PITCH_FAR = 56.0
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
    private val dayLight: IndirectLight = buildAmbient(day = true)
    private val nightLight: IndirectLight = buildAmbient(day = false)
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
            return (PITCH_NEAR + (PITCH_FAR - PITCH_NEAR) * Math.sqrt(f)) * PI / 180
        }

    // ---- what's drawn ----
    private class Pivot(val entity: Int, val base: FloatArray)
    private class Shown(
        val asset: FilamentAsset, val model: String, var x: Int, var y: Int, val born: Long,
        val spins: List<Pivot>, val suns: List<Pivot>,
    )

    private val buffers = HashMap<String, ByteBuffer>()
    private val shown = HashMap<Int, Shown>()
    private val tiles = HashMap<Pair<Int, Int>, FilamentAsset>()
    private var terrain: FilamentAsset? = null
    private var sky: FilamentAsset? = null
    private var earth: FilamentAsset? = null
    private var sunDisc: FilamentAsset? = null
    private var selection: FilamentAsset? = null
    private var selected: Pair<Int, Int>? = null
    private var dayTime = 0.0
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
        terrain = loadStatic("terrain", castShadows = false, receiveShadows = true)
        sky = loadStatic("sky", castShadows = false, receiveShadows = false)
        earth = loadStatic("earth", castShadows = false, receiveShadows = false)
        sunDisc = loadStatic("sun", castShadows = false, receiveShadows = false)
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
        scene.indirectLight = dayLight
    }

    /**
     * Soft light from all around, as spherical harmonics: a cool glow from above (earthshine and
     * starlight, stylised) and grey light bouncing up off the regolith.
     */
    private fun buildAmbient(day: Boolean): IndirectLight {
        val up = if (day) floatArrayOf(0.42f, 0.47f, 0.62f) else floatArrayOf(0.2f, 0.26f, 0.42f)
        val horizon = if (day) floatArrayOf(0.34f, 0.34f, 0.37f) else floatArrayOf(0.14f, 0.16f, 0.22f)
        val down = if (day) floatArrayOf(0.27f, 0.26f, 0.25f) else floatArrayOf(0.08f, 0.08f, 0.1f)
        val sh = Ambient.irradianceSh { _, y, _ ->
            val t = y.toFloat()
            FloatArray(3) { c ->
                if (t >= 0) horizon[c] + (up[c] - horizon[c]) * t else horizon[c] + (down[c] - horizon[c]) * (-t)
            }
        }
        return IndirectLight.Builder().irradiance(3, sh).intensity(if (day) 34_000f else 26_000f).build(engine)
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

    private fun setRoot(asset: FilamentAsset, x: Double, y: Double, z: Double, scale: Double = 1.0, rotY: Double = 0.0) {
        val c = cos(rotY).toFloat() * scale.toFloat()
        val s = sin(rotY).toFloat() * scale.toFloat()
        val k = scale.toFloat()
        tm.setTransform(
            tm.getInstance(asset.root),
            floatArrayOf(c, 0f, -s, 0f, 0f, k, 0f, 0f, s, 0f, c, 0f, x.toFloat(), y.toFloat(), z.toFloat(), 1f),
        )
    }

    private fun pivots(asset: FilamentAsset, prefix: String): List<Pivot> =
        asset.getEntitiesByPrefix(prefix).map { e -> Pivot(e, tm.getTransform(tm.getInstance(e), FloatArray(16))) }

    /** Bring the drawn buildings and tiles in line with the game. */
    fun sync(state: GameState) {
        val alive = HashSet<Int>()
        for (p in state.buildings) {
            alive += p.id
            val model = modelFor(p.type, p.level)
            val current = shown[p.id]
            if (current != null && current.model == model) {
                current.x = p.x
                current.y = p.y
                continue
            }
            current?.let { remove(it) }
            val asset = load(model) ?: continue
            shadows(asset, cast = true, receive = true)
            shown[p.id] = Shown(asset, model, p.x, p.y, System.nanoTime(), pivots(asset, "spin_"), pivots(asset, "sun_"))
        }
        shown.keys.filter { it !in alive }.forEach { id -> shown.remove(id)?.let(::remove) }

        // Outlines on the empty tiles of the grid.
        val k = state.gridSize / 2
        val occupied = state.buildings.map { it.x to it.y }.toSet()
        val wanted = HashSet<Pair<Int, Int>>()
        for (x in -k..k) for (y in -k..k) if ((x to y) !in occupied) wanted += x to y
        tiles.keys.filter { it !in wanted }.forEach { key ->
            tiles.remove(key)?.let { scene.removeEntities(it.entities); assetLoader.destroyAsset(it) }
        }
        var added = false
        for (key in wanted) {
            if (key in tiles) continue
            val asset = load("tile") ?: continue
            shadows(asset, cast = false, receive = false)
            setRoot(asset, key.first.toDouble(), 0.004, key.second.toDouble())
            tiles[key] = asset
            added = true
        }
        if (added) tintTiles()
    }

    private fun remove(s: Shown) {
        scene.removeEntities(s.asset.entities)
        assetLoader.destroyAsset(s.asset)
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

    fun select(tile: Pair<Int, Int>?) {
        val sel = selection ?: return
        if (tile == null && selected != null) scene.removeEntities(sel.entities)
        if (tile != null && selected == null) scene.addEntities(sel.entities)
        selected = tile
    }

    fun setDayTime(t: Double) {
        dayTime = t
    }

    // ------------------------------------------------------------------------------------------
    // Camera and picking

    private fun eye(): DoubleArray {
        val d = distance
        return doubleArrayOf(
            targetX + d * cos(pitch) * sin(yaw),
            d * sin(pitch),
            targetZ + d * cos(pitch) * cos(yaw),
        )
    }

    /** The grid tile under a point on the screen, or null if it's off the ground. */
    fun tileAt(sx: Float, sy: Float): Pair<Int, Int>? {
        val e = eye()
        val f = normalize(doubleArrayOf(targetX - e[0], -e[1], targetZ - e[2]))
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
        val e = eye()
        // Aim a little above the ground when zoomed in, so the horizon comes into view.
        val lift = (1 - (distance - MIN_DISTANCE) / (MAX_DISTANCE - MIN_DISTANCE)).coerceIn(0.0, 1.0) * 0.8
        camera.lookAt(e[0], e[1], e[2], targetX, lift, targetZ, 0.0, 1.0, 0.0)

        // The sun: game time sets where it is; it's drawn a bit higher than the real pole sun so the
        // base is easy to see, and below the horizon at night.
        val gameElevation = Daylight.elevation(dayTime)
        val elevation = (gameElevation * 2.2 + 2.0) * PI / 180
        val azimuth = Daylight.azimuth(dayTime) * PI / 180
        val sx = cos(elevation) * cos(azimuth)
        val sy = sin(elevation)
        val sz = cos(elevation) * sin(azimuth)
        val li = lm.getInstance(sun)
        lm.setDirection(li, (-sx).toFloat(), (-sy).toFloat(), (-sz).toFloat())
        val daylight = ((gameElevation + 3.0) / 6.0).coerceIn(0.0, 1.0)
        lm.setIntensity(li, (110_000 * daylight).toFloat())
        scene.indirectLight = if (daylight > 0.3) dayLight else nightLight
        sunDisc?.let { setRoot(it, sx * 80, sy * 80, sz * 80, scale = 2.4) }
        // Earth sits low in the sky, slowly turning.
        earth?.let { setRoot(it, -52.0, 10.0, -64.0, scale = 4.0, rotY = t * 0.02) }

        // Buildings: pop in when new, then animate their moving parts.
        val sunAngle = atan2(-sz, sx)
        for (s in shown.values) {
            val age = (now - s.born) / 1e9
            val pop = if (age >= 0.45) 1.0 else popCurve(age / 0.45)
            setRoot(s.asset, s.x.toDouble(), 0.0, s.y.toDouble(), scale = pop)
            for ((i, p) in s.spins.withIndex()) applyRotation(p, t * (1.6 + 0.3 * i))
            for (p in s.suns) applyRotation(p, sunAngle)
        }
        selected?.let { (x, y) ->
            selection?.let { setRoot(it, x.toDouble(), 0.02 + 0.03 * sin(t * 4), y.toDouble(), scale = 1.0 + 0.03 * sin(t * 4)) }
        }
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
            camera.setProjection(FOV, width.toDouble() / height, 0.2, 400.0, Camera.Fov.VERTICAL)
        }
    }

    fun destroy() {
        pause()
        uiHelper.detach()
        shown.values.forEach(::remove)
        shown.clear()
        tiles.values.forEach { scene.removeEntities(it.entities); assetLoader.destroyAsset(it) }
        tiles.clear()
        listOfNotNull(terrain, sky, earth, sunDisc, selection).forEach { assetLoader.destroyAsset(it) }
        materials.destroyMaterials()
        materials.destroy()
        assetLoader.destroy()
        resourceLoader.destroy()
        engine.destroyEntity(sun)
        engine.destroyIndirectLight(dayLight)
        engine.destroyIndirectLight(nightLight)
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        engine.destroy()
    }
}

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
