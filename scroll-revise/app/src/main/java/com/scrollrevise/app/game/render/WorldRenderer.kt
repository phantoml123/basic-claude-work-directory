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
import com.google.android.filament.MaterialInstance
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
 * (with spinning bores and dishes, and solar panels that follow the Sun), the maintenance drones, meteors
 * and Mass Driver launches. The base is a circle of open ground; a building at (x, y) sits at world (x, 0, y), turned
 * by its angle (anticlockwise seen from above, so -angle about the vertical).
 *
 * Everything runs on the main thread, as the game does, so it reads the game directly each frame.
 */
class WorldRenderer(private val context: Context, private val surfaceView: SurfaceView) : Choreographer.FrameCallback {

    companion object {
        init {
            Utils.init()
        }

        /** Which model a building uses at each level: each of its four levels looks different. */
        fun modelFor(type: String, level: Int) = "${type}_$level"

        private const val FOV = 34.0
        /** How far a sun-tracking part may tilt beyond how it's modelled: _t<degrees> at the end of its name. */
        private val SUN_TILT = Regex("_t(\\d+)$")
        /** A power beam: how far it's drawn up into the sky, how fast its bursts of energy travel (tiles a second), and how high it climbs (degrees). */
        private const val BEAM_LENGTH = 75.0
        private const val BEAM_PULSE_SPEED = 9.0
        private const val BEAM_ELEVATION = 52.0
        /** How far each world is from the Sun (AU), for which way the others are in its sky. */
        private val ORBIT_RADIUS = mapOf("mercury" to 0.39, "venus" to 0.72, "moon" to 1.0, "mars" to 1.52, "ceres" to 2.77, "jupiter" to 5.2)
        /** How far solar panels and dishes are modelled leaning back from flat (degrees). */
        private const val SUN_LEAN = 20.0
        /** Dusk and dawn take the Sun this many degrees either side of the horizon. */
        private const val TWILIGHT = 6.0
        /** The ambient light's strength by night and by day (one light, faded between the two). */
        private const val AMBIENT_NIGHT = 13_000.0
        /** Which way the sky body (the Earth from the Moon) is from the base, for the light it shines on it at night. */
        private val SHINE_DIR = doubleArrayOf(-0.62, 0.12, -0.78).let { v -> val l = sqrt(v.sumOf { it * it }); DoubleArray(3) { v[it] / l } }
        /** How bright glowing parts stay at night: most buildings, and the lander (whose big ring would blaze). */
        private const val NIGHT_GLOW = 0.6f
        private const val LANDER_NIGHT_GLOW = 0.3f
        /** The camera's exposure (f/16, 1/125 s, ISO 100) as a multiplier: what unlit light has to be scaled by. */
        private const val EXPOSURE = 1.0 / (1.2 * 256 * 125)
        const val MIN_DISTANCE = 4.0
        const val MAX_DISTANCE = 30.0
        /** How far the orbit tilts, in degrees above the ground: from just above the horizon (to see the
         *  sky) to nearly straight down. */
        private const val PITCH_NEAR = 9.0
        private const val PITCH_FAR = 80.0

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
    /** How far above the ground the camera looks down, in degrees (dragged up and down). */
    var pitchDegrees = 38.0
    private val pitch: Double get() = pitchDegrees * PI / 180

    // ---- what's drawn ----
    /** A moving part: its entity, where it rests, and its name (which says how fast and how far it moves). */
    /** When the game last ticked (and handed over the world), for moving drones on smoothly between ticks. */
    private var lastShow = System.nanoTime()

    private class Pivot(val entity: Int, val base: FloatArray, val name: String = "")

    /** A robot arm's joints, the part it carries ([held]), and the poses that put its gripper on things ([reach]). */
    private class ArmRig(val base: Pivot, val elbow: Pivot?, val wrist: Pivot?, val held: Pivot?, val reach: ArmMoves.Reach?)
    private class Shown(
        val asset: FilamentAsset, val model: String, var x: Double, var y: Double, var angle: Double, val scale: Double,
        val born: Long, val spins: List<Pivot>, val suns: List<Pivot>,
        /** Moving parts: rollers, drums and pulleys (roll), pistons and plunging bits (bob), and arms (swing). */
        val rolls: List<Pivot> = emptyList(), val bobs: List<Pivot> = emptyList(), val swings: List<Pivot> = emptyList(),
        /** A rocket pad's bay doors and lifts, and its bays: bay number to (x, height, z, how far a door slides). */
        val doors: List<Pivot> = emptyList(), val lifts: List<Pivot> = emptyList(), val bays: Map<Int, DoubleArray> = emptyMap(),
        /** Robot arms: each one's turning base, elbow, wrist and the part in its gripper, and where it reaches. */
        val arms: List<ArmRig> = emptyList(),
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
    /** Rockets rising out of pads or coming down onto them: the asset and its exhaust, by what each is doing. */
    private val rockets = HashMap<String, Pair<FilamentAsset, List<Pivot>>>()

    /** A power beam leaving this world's Transmitter or arriving at its Receiver, and its parts. */
    private class BeamShow(val asset: FilamentAsset, val core: Int?, val glow: Int?, val pulses: List<Int>, val flare: Int?)
    private val beamShows = HashMap<Int, BeamShow>()
    /** The edge of the base's circle (scaled to its radius), and Venus's floating platform (likewise). */
    private var boundary: FilamentAsset? = null
    private var platform: FilamentAsset? = null
    private var shownRadius = -1.0
    /** Rings that puff out where a building has just levelled up: the asset and when it started. */
    private val levelUps = ArrayList<Pair<FilamentAsset, Double>>()
    private val levelSeen = HashMap<Int, Int>()
    private val effects = ArrayList<Effect>()
    private val flashes = ArrayList<Flash>()
    private var terrain: FilamentAsset? = null
    /** Venus's volumetric clouds (only there; null until their material is ready). */
    private var clouds: VenusClouds? = null
    private var sky: FilamentAsset? = null
    private var skyBody: FilamentAsset? = null
    private var sunDisc: FilamentAsset? = null
    /** A soft glow round the Sun, turned to face the camera every frame. */
    private var sunHalo: FilamentAsset? = null
    /** How lit the world is now, 0 (night) to 1 (day), eased through dusk and dawn. */
    private var daylightNow = 1.0
    /** The night dimming last applied to the buildings' glowing parts (-1: not yet). */
    private var glowLevel = -1f
    /** Each model's glowing materials and their colours as exported, so they can be dimmed at night. */
    private val emissives = HashMap<String, Map<String, FloatArray>>()
    private var selection: FilamentAsset? = null
    private var selectionRound: FilamentAsset? = null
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
            tintBoundary()
        }

    init {
        uiHelper.renderCallback = SurfaceCallback()
        uiHelper.attachTo(surfaceView)
        setupView()
        setupLights()
        selection = loadStatic("select", castShadows = false, receiveShadows = false)
        selection?.let { scene.removeEntities(it.entities) }
        selectionRound = loadStatic("select_round", castShadows = false, receiveShadows = false)
        selectionRound?.let { scene.removeEntities(it.entities) }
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
    private fun buildAmbient(
        up: FloatArray, down: FloatArray, f: Float, intensity: Float, tint: FloatArray? = null, shine: FloatArray? = null,
    ): IndirectLight {
        val u = FloatArray(3) { up[it] * f * (tint?.get(it) ?: 1f) }
        val d = FloatArray(3) { down[it] * f * (tint?.get(it) ?: 1f) }
        val horizon = FloatArray(3) { (u[it] + d[it]) / 2 * 1.05f }
        val sh = Ambient.irradianceSh { x, y, z ->
            val t = y.toFloat()
            // Light from the Earth's side of the sky (where it hangs: see update), falling off away from it.
            val toward = if (shine == null) 0f else max(0.0, x * SHINE_DIR[0] + y * SHINE_DIR[1] + z * SHINE_DIR[2]).pow(2).toFloat()
            FloatArray(3) { c ->
                (if (t >= 0) horizon[c] + (u[c] - horizon[c]) * t else horizon[c] + (d[c] - horizon[c]) * (-t)) +
                    (shine?.get(c) ?: 0f) * toward
            }
        }
        return IndirectLight.Builder().irradiance(3, sh).intensity(intensity).build(engine)
    }

    /** How much of the sky body's shine (Earthshine) the ambient light has in it now, 0 to 1 (-1: none built yet). */
    private var shineLevel = -1f
    /** The camera's sensitivity last set (ISO). */
    private var isoNow = 100.0

    /** Rebuild the ambient light with [level] of the world's [WorldLook.skyShine] in it (only when it's changed enough). */
    private fun updateShine(look: com.scrollrevise.app.game.WorldLook, level: Float) {
        val shine = look.skyShine ?: return
        val q = (level * 20).roundToInt() / 20f
        if (q == shineLevel) return
        shineLevel = q
        val old = dayLight
        dayLight = buildAmbient(look.ambientUp, look.ambientDown, 1f, look.ambientDay.toFloat(), shine = FloatArray(3) { shine[it] * q })
        if (scene.indirectLight === old) scene.indirectLight = dayLight
        old?.let(engine::destroyIndirectLight)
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
                        sx: Double = scale, sz: Double = scale, sy: Double = scale) {
        val c = cos(rotY).toFloat()
        val s = sin(rotY).toFloat()
        val kx = sx.toFloat()
        val ky = sy.toFloat()
        val kz = sz.toFloat()
        tm.setTransform(
            tm.getInstance(asset.root),
            floatArrayOf(c * kx, 0f, -s * kx, 0f, 0f, ky, 0f, 0f, s * kz, 0f, c * kz, 0f, x.toFloat(), y.toFloat(), z.toFloat(), 1f),
        )
    }

    /** Place a flat square (its local X–Z plane) at (x, y, z), [size] across, turned to face the camera. */
    private fun billboard(asset: FilamentAsset, x: Double, y: Double, z: Double, size: Double) {
        val e = eye()
        val n = normalize(doubleArrayOf(e[0] - x, e[1] - y, e[2] - z))
        val right = normalize(cross(doubleArrayOf(0.0, 1.0, 0.0), n))
        val up = cross(n, right)
        val k = size.toFloat()
        tm.setTransform(
            tm.getInstance(asset.root),
            floatArrayOf(
                (right[0] * k).toFloat(), (right[1] * k).toFloat(), (right[2] * k).toFloat(), 0f,
                (n[0] * k).toFloat(), (n[1] * k).toFloat(), (n[2] * k).toFloat(), 0f,
                (up[0] * k).toFloat(), (up[1] * k).toFloat(), (up[2] * k).toFloat(), 0f,
                x.toFloat(), y.toFloat(), z.toFloat(), 1f,
            ),
        )
    }

    /**
     * Glowing windows and lights are dimmed at night, so they don't blaze against the dark (the lander's big ring most
     * of all). Only redone when the light has changed enough, or a new building has appeared.
     */
    private fun dimGlows(daylight: Double) {
        val level = daylight.toFloat()
        if (glowLevel >= 0 && abs(level - glowLevel) < 0.02f) return
        glowLevel = level
        for (s in shown.values) {
            val glows = emissives.getOrPut(s.model) { readEmissives(s.model) }
            if (glows.isEmpty()) continue
            val f = if (s.model.startsWith("lander")) LANDER_NIGHT_GLOW + (1 - LANDER_NIGHT_GLOW) * level
            else NIGHT_GLOW + (1 - NIGHT_GLOW) * level
            for (e in s.asset.renderableEntities) {
                val ri = rm.getInstance(e)
                for (i in 0 until rm.getPrimitiveCount(ri)) {
                    val mi = rm.getMaterialInstanceAt(ri, i)
                    val c = glows[mi.name] ?: continue
                    mi.setParameter("emissiveFactor", c[0] * f, c[1] * f, c[2] * f)
                }
            }
        }
    }

    /** A model's materials that glow, and their glow colours, from the glTF inside its .glb file. */
    private fun readEmissives(model: String): Map<String, FloatArray> = runCatching {
        val b = buffer(model).duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val jsonLength = b.getInt(12)
        val bytes = ByteArray(jsonLength)
        b.position(20)
        b.get(bytes)
        val mats = org.json.JSONObject(String(bytes, Charsets.UTF_8)).optJSONArray("materials") ?: return@runCatching emptyMap()
        buildMap {
            for (i in 0 until mats.length()) {
                val m = mats.getJSONObject(i)
                val f = m.optJSONArray("emissiveFactor") ?: continue
                val c = FloatArray(3) { f.getDouble(it).toFloat() }
                if (c.any { it > 0.001f }) put(m.optString("name"), c)
            }
        }
    }.getOrDefault(emptyMap())

    /** Colour the footprint marker: blue-green where the building can go, red where it can't. */
    fun selectionOk(ok: Boolean) {
        val (r, g, b) = if (ok) Triple(0.35f, 0.95f, 1f) else Triple(1f, 0.28f, 0.28f)
        for (e in listOfNotNull(selection, selectionRound).flatMap { it.renderableEntities.toList() }) {
            val ri = rm.getInstance(e)
            for (i in 0 until rm.getPrimitiveCount(ri)) {
                val mi = rm.getMaterialInstanceAt(ri, i)
                mi.setParameter("baseColorFactor", r, g, b, 1f)
                mi.setParameter("emissiveFactor", r * 3f, g * 3f, b * 3f)
            }
        }
    }

    private fun pivots(asset: FilamentAsset, prefix: String): List<Pivot> =
        asset.named(prefix).map { (e, name) -> Pivot(e, tm.getTransform(tm.getInstance(e), FloatArray(16)), name) }

    /** Turns per second (in radians) for a spinning or rolling part, by what it is. */
    private fun spinSpeed(name: String): Double = when {
        // The Assembler's turntable turns slowly under the arms setting parts on it.
        "table" in name -> 0.5
        // A bore's spiral flutes have to turn fast to read as a screw winding into the ground: slowly, they look still.
        "bore" in name -> 10.0
        "string" in name -> 8.0
        "bit" in name -> 9.0
        "fan" in name || "rotor" in name || "vent" in name -> 7.0
        "beacon" in name -> 4.0
        "loom" in name || "pulley" in name -> 3.0
        "drum" in name -> 1.5
        "radar" in name || "scope" in name || "dome" in name || "dish" in name -> 0.9
        else -> 2.0
    }

    /** How far (in tiles) and how fast a part going up and down moves. */
    private fun bobStroke(name: String): Pair<Double, Double> = when {
        "bit" in name -> 0.07 to 1.6
        "crane" in name -> 0.12 to 0.8
        "piston" in name -> 0.05 to 3.0
        else -> 0.04 to 2.0
    }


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
        lastShow = System.nanoTime()
        if (w.def.id != worldId) loadWorld(w.def)
        syncBuildings(w)
    }

    private fun loadWorld(def: WorldDef) {
        worldId = def.id
        shown.values.forEach { destroy(it.asset) }
        shown.clear()
        drones.values.forEach(::destroy)
        drones.clear()
        rockets.values.forEach { destroy(it.first) }
        rockets.clear()
        beamShows.values.forEach { destroy(it.asset) }
        beamShows.clear()
        clearEffects()
        listOf(terrain, sky, skyBody, sunDisc, sunHalo, boundary, platform).forEach(::destroy)
        boundary = null; platform = null; shownRadius = -1.0
        ghost(null)
        levelSeen.clear()
        clouds?.destroy()
        clouds = null
        if (def.id == "venus") VenusClouds.prepare(context, engine)
        val look = def.look
        terrain = loadStatic(if (has(look.terrain)) look.terrain else "terrain", castShadows = false, receiveShadows = true)
        sky = loadStatic(if (has(look.sky)) look.sky else "sky", castShadows = false, receiveShadows = false)
        boundary = loadStatic("boundary", castShadows = false, receiveShadows = false)
        if (def.id == "venus") platform = loadStatic("venus_platform", castShadows = false, receiveShadows = true)
        skyLevel = -1f
        skyBody = look.skyBody?.let { if (has(it)) loadStatic(it, castShadows = false, receiveShadows = false) else null }
        sunDisc = loadStatic("sun", castShadows = false, receiveShadows = false)
        sunHalo = loadStatic("sun_halo", castShadows = false, receiveShadows = false)?.also { halo ->
            for (e in halo.renderableEntities) rm.setPriority(rm.getInstance(e), 6)
        }
        glowLevel = -1f
        scene.indirectLight = null
        listOfNotNull(dayLight, nightLight, stormLight).forEach(engine::destroyIndirectLight)
        dayLight = buildAmbient(look.ambientUp, look.ambientDown, 1f, look.ambientDay.toFloat())
        shineLevel = -1f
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
                current.x = p.x
                current.y = p.y
                current.angle = p.angle
                continue
            }
            current?.let { destroy(it.asset) }
            val asset = load(model) ?: continue
            shadows(asset, cast = true, receive = true)
            // A building that has just gone up a level gets a puff of dust round it as its new look springs up.
            val was = levelSeen[p.id]
            if (was != null && p.level > was) levelUp(p)
            levelSeen[p.id] = p.level
            val footprint = if (scale < 1.0) MoonData.building(p.type).shape.reach * scale else 1.0
            shown[p.id] = Shown(asset, model, p.x, p.y, p.angle, footprint, System.nanoTime(),
                pivots(asset, "spin_"), pivots(asset, "sun_"),
                rolls = pivots(asset, "roll_"), bobs = pivots(asset, "bob_"), swings = pivots(asset, "swing_"),
                doors = pivots(asset, "door_"), lifts = pivots(asset, "lift_"), bays = bays(asset), arms = arms(asset))
            glowLevel = -1f
        }
        shown.keys.filter { it !in alive }.forEach { id -> shown.remove(id)?.let { destroy(it.asset) } }

        // Drones.
        val flying = w.state.drones.map { it.id }.toSet()
        drones.keys.filter { it !in flying }.forEach { id -> drones.remove(id)?.let(::destroy) }
        for (d in w.state.drones) if (d.id !in drones) loadStatic("drone", castShadows = true, receiveShadows = false)?.let { drones[d.id] = it }

        levelSeen.keys.retainAll(alive)
        if (w.state.radius != shownRadius) {
            shownRadius = w.state.radius
            val r = shownRadius
            boundary?.let { setRoot(it, 0.0, 0.006, 0.0, sx = r, sz = r, sy = 1.0) }
            platform?.let { setRoot(it, 0.0, 0.0, 0.0, scale = r) }
        }
    }

    /** The edge of the base's circle shows up more strongly while you're placing something. */
    private fun tintBoundary() {
        val asset = boundary ?: return
        val (r, g, b, a) = if (placing) listOf(0.55f, 0.95f, 0.85f, 0.9f) else listOf(0.85f, 0.9f, 1f, 0.35f)
        for (e in asset.renderableEntities) {
            val ri = rm.getInstance(e)
            for (i in 0 until rm.getPrimitiveCount(ri)) rm.getMaterialInstanceAt(ri, i).setParameter("baseColorFactor", r, g, b, a)
        }
    }

    /** A soft ring of dust that puffs out from a building that's just levelled up. */
    private fun levelUp(p: com.scrollrevise.app.game.Placed) {
        val asset = loadStatic("levelup_ring", castShadows = false, receiveShadows = false) ?: return
        setRoot(asset, p.x, 0.05, p.y, scale = 0.01)
        levelUps += asset to lastFrame
        levelUpReach[asset] = MoonData.building(p.type).shape.reach to (p.x to p.y)
    }
    private val levelUpReach = HashMap<FilamentAsset, Pair<Double, Pair<Double, Double>>>()

    private fun updateLevelUps(t: Double) {
        val done = ArrayList<Pair<FilamentAsset, Double>>()
        for (lu in levelUps) {
            val (asset, born) = lu
            val u = (t - born) / 0.9
            val (reach, at) = levelUpReach[asset] ?: (1.0 to (0.0 to 0.0))
            if (u >= 1) {
                done += lu
                continue
            }
            val grow = 1 - (1 - u) * (1 - u)
            setRoot(asset, at.first, 0.05 + 0.25 * u, at.second, scale = reach * (0.6 + 1.2 * grow))
            val a = (0.8 * (1 - u)).toFloat()
            for (e in asset.renderableEntities) {
                val ri = rm.getInstance(e)
                for (i in 0 until rm.getPrimitiveCount(ri)) rm.getMaterialInstanceAt(ri, i).setParameter("baseColorFactor", 1f, 0.97f, 0.92f, a)
            }
        }
        done.forEach { destroy(it.first); levelUpReach.remove(it.first); levelUps.remove(it) }
    }

    // ---- the hologram of a building being placed ----

    /** Carries the hologram material ([holoMaterial]): never shown, only its material is borrowed. */
    private var holoSource: FilamentAsset? = null
    private var holoMaterial: MaterialInstance? = null
    /** The building being placed, as a hologram: a copy of its real model with every part in the hologram material. */
    private var ghost: FilamentAsset? = null
    private var ghostModel: String? = null
    /** Where it is: x, y, angle, scale. */
    private var ghostAt: DoubleArray? = null
    private var ghostOk = true

    /** The see-through, glowing material every part of a hologram is drawn in (from hologram.glb). */
    private fun hologramMaterial(): MaterialInstance? {
        holoMaterial?.let { return it }
        val src = load("hologram") ?: return null
        scene.removeEntities(src.entities)
        holoSource = src
        val e = src.renderableEntities.firstOrNull() ?: return null
        val ri = rm.getInstance(e)
        if (rm.getPrimitiveCount(ri) == 0) return null
        return rm.getMaterialInstanceAt(ri, 0).also { holoMaterial = it }
    }

    /**
     * Show a building of [type] at [level] as a hologram of its real model, standing on the ground at (x, y) turned by
     * [angle] as it would be built: blue-green where it can go ([ok]), red where it can't. A null [type] hides it.
     */
    fun ghost(type: String?, level: Int = 1, x: Double = 0.0, y: Double = 0.0, angle: Double = 0.0, ok: Boolean = true) {
        if (type == null) {
            destroy(ghost)
            ghost = null; ghostModel = null; ghostAt = null
            return
        }
        val mat = hologramMaterial() ?: return
        val (model, scale) = modelName(type, level)
        if (model != ghostModel) {
            destroy(ghost)
            ghost = load(model)?.also { asset ->
                shadows(asset, cast = false, receive = false)
                for (e in asset.renderableEntities) {
                    val ri = rm.getInstance(e)
                    for (i in 0 until rm.getPrimitiveCount(ri)) rm.setMaterialInstanceAt(ri, i, mat)
                }
            }
            ghostModel = model
        }
        val k = if (scale < 1.0) MoonData.building(type).shape.reach * scale else 1.0
        ghostAt = doubleArrayOf(x, y, angle, k)
        ghostOk = ok
    }

    /** The hologram shimmers gently (its glow breathes, and it hovers a hair off the ground). */
    private fun updateGhost(t: Double) {
        val g = ghost ?: return
        val at = ghostAt ?: return
        setRoot(g, at[0], 0.015, at[1], scale = at[3], rotY = -at[2])
        val mi = holoMaterial ?: return
        val pulse = (0.5 + 0.5 * sin(t * 3.4)).toFloat()
        val (r, gr, b) = if (ghostOk) Triple(0.35f, 0.92f, 1f) else Triple(1f, 0.3f, 0.28f)
        mi.setParameter("baseColorFactor", r, gr, b, 0.34f + 0.12f * pulse)
        val glow = 0.55f + 0.35f * pulse
        mi.setParameter("emissiveFactor", r * glow, gr * glow, b * glow)
    }

    /** Highlight a footprint: [shape] centred at (x, y), turned by [angle]; null to clear. */
    fun select(x: Double?, y: Double?, angle: Double = 0.0, shape: com.scrollrevise.app.game.Footprint? = null) {
        val next = if (x == null || y == null || shape == null) null
            else doubleArrayOf(x, y, angle, shape.a, shape.b, if (shape.round) 1.0 else 0.0)
        val wantRound = next?.get(5) == 1.0
        val sel = if (wantRound) selectionRound else selection
        val other = if (wantRound) selection else selectionRound
        if (selected != null) other?.let { if (selectedRound != wantRound) scene.removeEntities(it.entities) }
        if (next == null) {
            selection?.let { if (selected != null && !selectedRound) scene.removeEntities(it.entities) }
            selectionRound?.let { if (selected != null && selectedRound) scene.removeEntities(it.entities) }
        } else if (selected == null || selectedRound != wantRound) sel?.let { scene.addEntities(it.entities) }
        selected = next
        selectedRound = wantRound
    }
    private var selectedRound = false

    // ------------------------------------------------------------------------------------------
    // Camera and picking

    private fun eye(): DoubleArray {
        val d = distance
        return doubleArrayOf(targetX + d * cos(pitch) * sin(yaw), d * sin(pitch), targetZ + d * cos(pitch) * cos(yaw))
    }

    /** The point on the ground under a point on the screen (metres from the middle), or null if it's off the ground. */
    fun groundAt(sx: Float, sy: Float): Pair<Double, Double>? {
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
        return (e[0] + dir[0] * t) to (e[2] + dir[2] * t)
    }

    /**
     * Orbit round the base by a drag of [dx], [dy] pixels: across the screen turns half way round,
     * up tilts down towards the horizon and down looks from higher up. The camera always looks at
     * the middle of the base.
     */
    fun orbit(dx: Float, dy: Float) {
        yaw -= dx * PI / width.coerceAtLeast(1)
        pitchDegrees = (pitchDegrees + dy * 90.0 / height.coerceAtLeast(1)).coerceIn(PITCH_NEAR, PITCH_FAR)
    }

    fun zoom(factor: Float) {
        distance = (distance / factor).coerceIn(MIN_DISTANCE, MAX_DISTANCE)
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
        // Dusk and dawn are eased over the Sun's last few degrees, so the light fades rather than switching.
        val tw = ((gameElevation + TWILIGHT) / (2 * TWILIGHT)).coerceIn(0.0, 1.0)
        val daylight = tw * tw * (3 - 2 * tw)
        daylightNow = daylight
        val storm = def.inStorm(w.state.age)
        val strength = 0.5 + 0.5 * def.sunlight.pow(0.35)
        lm.setIntensity(li, (110_000 * strength * daylight * (if (storm) 0.35 else 1.0)).toFloat())
        // Low sun is warmer.
        val warm = (1 - ((daylight - 0.15) / 0.55).coerceIn(0.0, 1.0)).toFloat()
        val sc = def.look.sunColour
        lm.setColor(li, sc[0], sc[1] * (1 - 0.3f * warm), sc[2] * (1 - 0.55f * warm))
        // One ambient light, faded between its night and day strength (no sudden switch), with the Earthshine coming in
        // as the Sun goes (on the Moon).
        updateShine(def.look, (1 - daylight).toFloat())
        val ambient = if (storm) stormLight ?: dayLight else dayLight
        ambient?.intensity = (AMBIENT_NIGHT + (def.look.ambientDay - AMBIENT_NIGHT) * daylight).toFloat() * (if (storm) 0.9f else 1f)
        // The camera opens up a little at night, as eyes adjust to the dark: night is darker, not black.
        val iso = def.look.iso * (1 + (def.look.nightAdapt - 1) * (1 - daylight))
        if (abs(iso - isoNow) > 0.5) {
            isoNow = iso
            camera.setExposure(16f, 1f / 125f, iso.toFloat())
        }
        if (scene.indirectLight !== ambient) scene.indirectLight = ambient
        sunDisc?.let { setRoot(it, sx * 80, sy * 80, sz * 80, scale = def.look.sunScale) }
        sunHalo?.let { halo ->
            val fade = ((gameElevation + 4.0) / 8.0).coerceIn(0.0, 1.0).toFloat() * (if (storm) 0.35f else 1f)
            billboard(halo, sx * 78, sy * 78, sz * 78, def.look.sunScale * 9.0)
            for (ent in halo.renderableEntities) {
                val ri = rm.getInstance(ent)
                for (i in 0 until rm.getPrimitiveCount(ri)) {
                    val mi = rm.getMaterialInstanceAt(ri, i)
                    mi.setParameter("baseColorFactor", sc[0], sc[1] * (1 - 0.25f * warm), sc[2] * (1 - 0.5f * warm), fade)
                    mi.setParameter("emissiveFactor", sc[0] * fade, sc[1] * fade * (1 - 0.25f * warm), sc[2] * fade * (1 - 0.5f * warm))
                }
            }
        }
        dimGlows(daylight)
        if (def.id == "venus") {
            if (clouds == null) clouds = VenusClouds.create(context, engine, scene)
            clouds?.let { c ->
                // The same light as the buildings get, in the units an unlit material writes (after exposure).
                val exposure = EXPOSURE * isoNow / 100.0
                val sun = (110_000 * strength * daylight * exposure / PI).toFloat()
                val day = daylight > 0.3
                val sky = ((if (day) 34_000.0 else 13_000.0) * exposure).toFloat()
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

        // Buildings: pop in when new, then their moving parts move (only while they're working: a building without
        // moving parts stays still). Solar panels follow the Sun, and fold away for a dust storm.
        val sunAngle = atan2(-sz, sx)
        val byId = w.state.buildings.associateBy { it.id }
        for ((id, s) in shown) {
            val p = byId[id]
            val age = (now - s.born) / 1e9
            val pop = if (age >= 0.45) 1.0 else popCurve(age / 0.45)
            val knocked = p != null && p.damaged > 0
            val tilt = if (knocked) 0.06 * sin(t * 9) else 0.0
            // Working: not knocked out, and not off for lack of power most of the time (a building that's only now and
            // then short keeps moving rather than juddering).
            val working = p != null && p.damaged <= 0 && !w.mostlyUnpowered(p)
            setRoot(s.asset, s.x, tilt.coerceAtLeast(0.0), s.y, scale = pop * s.scale, rotY = -s.angle)
            if (working) {
                for ((i, pv) in s.spins.withIndex()) {
                    // A drill string also plunges a little as it turns, so it's plainly at work. (A bore's auger only
                    // turns: it's fixed to the drive in the housing above it, and plunging would pull it away.)
                    val plunge = if (drilling(pv.name)) -0.025 * (0.5 - 0.5 * cos(t * 3.2 + i)) else 0.0
                    // A crane slews to and fro between loads rather than going round and round; the Assembler's gantry
                    // traverses slowly over the turntable, its posts staying clear of the racks.
                    val angle = when {
                        "crane" in pv.name -> 1.1 * sin(t * 0.35 + i * 1.7)
                        "gantry" in pv.name -> 0.5 * sin(t * 0.3 + i)
                        else -> t * spinSpeed(pv.name) + i
                    }
                    applyRotation(pv, angle, dy = plunge.toFloat())
                }
                for ((k, arm) in s.arms.withIndex()) {
                    val reach = arm.reach
                    if (reach != null) {
                        // Fetch a part from its rack, carry it to the turntable, set it down and fit it, and back.
                        val p = ArmMoves.reachPose(t, k, reach)
                        applyRotation(arm.base, p[0])
                        arm.elbow?.let { rockPart(it, p[1]) }
                        arm.wrist?.let { rockPart(it, p[2]) }
                        arm.held?.let { scalePart(it, if (p[3] > 0.5) 1f else 0.0001f) }
                    } else {
                        val (yaw, elbow, wrist) = ArmMoves.pose(t, k)
                        applyRotation(arm.base, yaw)
                        arm.elbow?.let { rockPart(it, elbow) }
                        arm.wrist?.let { rockPart(it, wrist) }
                    }
                }
                for ((i, pv) in s.rolls.withIndex()) rollPart(pv, t * spinSpeed(pv.name) + i)
                // A steady stroke, each part a little out of step with the next.
                for ((i, pv) in s.bobs.withIndex()) {
                    val (depth, speed) = bobStroke(pv.name)
                    movePart(pv, (-depth * (0.5 - 0.5 * cos(t * speed + i * 1.3))).toFloat())
                }
                for ((i, pv) in s.swings.withIndex()) rockPart(pv, 0.35 * sin(t * 0.9 + i))
            }
            val fold = if (p?.type == "solar") w.state.fold else 0.0
            // Solar panels and mirror dishes face the Sun: they turn towards it (they lean towards the model's +Z, a
            // quarter turn round from the +X the angle points along) and tilt up to meet it, as far as their mount lets
            // them (_t<degrees> in the part's name), lying back as it sets.
            for (pv in s.suns) {
                val most = SUN_TILT.find(pv.name)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                val want = (90.0 - elevation * 180 / PI - SUN_LEAN).coerceIn(0.0, most) * daylight * (1 - fold)
                sunPart(pv, sunAngle + s.angle + PI / 2, want * PI / 180, (1 - 0.85 * fold).toFloat())
            }
        }

        // Drones fly their rounds: moved on by the time since the game last ticked, so they glide rather than jump.
        val ahead = ((System.nanoTime() - lastShow) / 1e9).coerceIn(0.0, 0.25) *
            (if (w.overclocked(System.currentTimeMillis())) com.scrollrevise.app.game.GameEngine.OVERCLOCK_FACTOR else 1.0)
        for (d in w.state.drones) {
            val asset = drones[d.id] ?: continue
            val pose = w.pose(d, ahead) ?: continue
            setRoot(asset, pose.x, pose.altitude + 0.03 * sin(t * 3 + d.id), pose.y, rotY = -pose.heading)
        }
        updatePads(w)
        updateBeams(w, t)

        selected?.let { sel ->
            val (x, y, angle) = Triple(sel[0], sel[1], sel[2])
            val wobble = 1.0 + 0.03 * sin(t * 4)
            val lift = 0.02 + 0.03 * sin(t * 4)
            if (sel[5] == 1.0) selectionRound?.let { setRoot(it, x, lift, y, scale = sel[3] * wobble) }
            else selection?.let { setRoot(it, x, lift, y, rotY = -angle, sx = sel[3] * wobble, sz = sel[4] * wobble, sy = wobble) }
        }

        updateGhost(t)
        updateLevelUps(t)
        updateEffects(w, t)
    }

    /** Meteors (Ceres) and Mass Driver payloads (the Moon, once the swarm is under way). */
    private fun updateEffects(w: WorldEngine, t: Double) {
        val st = w.state
        val k = st.radius * 0.7
        var n = 0
        while (st.hits > seenHits || st.stopped > seenStops) {
            val stoppedOne = st.stopped > seenStops
            if (stoppedOne) seenStops++ else seenHits++
            val target = if (stoppedOne) null else st.buildings.filter { it.damaged > 0 }.randomOrNull()
            val x = target?.x ?: ((n * 2.3 + t) % (2 * k) - k)
            val y = target?.y ?: ((n * 3.7 + t * 1.3) % (2 * k) - k)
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
                    effects += Effect(it, 2, t, driver.x, driver.y, -driver.angle)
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

    /** Turn a sun-tracking part to [yaw], then tilt it [tilt] further towards its lean; [squash] folds it across. */
    private fun sunPart(p: Pivot, yaw: Double, tilt: Double, squash: Float) {
        val c = cos(yaw).toFloat()
        val s = sin(yaw).toFloat()
        val ct = cos(tilt).toFloat()
        val st = sin(tilt).toFloat()
        val turn = floatArrayOf(c, 0f, -s, 0f, 0f, 1f, 0f, 0f, s, 0f, c, 0f, 0f, 0f, 0f, 1f)
        val lean = floatArrayOf(squash, 0f, 0f, 0f, 0f, ct, st, 0f, 0f, -st, ct, 0f, 0f, 0f, 0f, 1f)
        tm.setTransform(tm.getInstance(p.entity), multiply(p.base, multiply(turn, lean)))
    }

    /** A part that plunges as it turns: a drill string. */
    private fun drilling(name: String) = "string" in name

    /** Turn a part about its own upright axis; [squash] shrinks it across (Solar Arrays folding away); [dy] lifts it. */
    private fun applyRotation(p: Pivot, angle: Double, squash: Float = 1f, dy: Float = 0f) {
        val c = cos(angle).toFloat()
        val s = sin(angle).toFloat()
        val r = floatArrayOf(c * squash, 0f, -s * squash, 0f, 0f, 1f, 0f, 0f, s, 0f, c, 0f, 0f, dy, 0f, 1f)
        tm.setTransform(tm.getInstance(p.entity), multiply(p.base, r))
    }

    /**
     * Turn a part about its own lying-down axis, the model's X: a roller, drum or rotary kiln going round (the Titanium
     * Refinery's kilns lie along their pivot's X).
     */
    private fun rollPart(p: Pivot, angle: Double) {
        val c = cos(angle).toFloat()
        val s = sin(angle).toFloat()
        tm.setTransform(tm.getInstance(p.entity), multiply(p.base, floatArrayOf(1f, 0f, 0f, 0f, 0f, c, s, 0f, 0f, -s, c, 0f, 0f, 0f, 0f, 1f)))
    }

    /** Rock a part to and fro about the model's Y (which the glTF export makes Z): an arm swinging. */
    private fun rockPart(p: Pivot, angle: Double) {
        val c = cos(angle).toFloat()
        val s = sin(angle).toFloat()
        tm.setTransform(tm.getInstance(p.entity), multiply(p.base, floatArrayOf(c, s, 0f, 0f, -s, c, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)))
    }

    /**
     * Power beams: from a Transmitter here, a beam climbs into the sky towards the world it's sending to, energy
     * riding up it; at a Receiver here, the beam comes down out of the sky from the world sending it. Shown while
     * power is flowing (the transmitter working and the way open).
     */
    private fun updateBeams(w: WorldEngine, t: Double) {
        val sys = w.engine
        val game = sys.game
        val here = w.def.id
        val keep = HashSet<Int>()
        for (b in game.beams) {
            val sending = b.fromWorld == here
            if (!sending && b.toWorld != here) continue
            val end = shown[if (sending) b.transmitterId else b.receiverId] ?: continue
            val tx = game.worlds[b.fromWorld]?.buildings?.firstOrNull { it.id == b.transmitterId } ?: continue
            if (sys.beamSteps(b) == null || !sys.world(b.fromWorld).isWorking(tx)) continue
            val show = beamShows[b.id] ?: loadStatic("beam", castShadows = false, receiveShadows = false)?.let { a ->
                for (e in a.renderableEntities) rm.setPriority(rm.getInstance(e), 6)
                fun one(name: String) = a.named(name).firstOrNull()?.first
                BeamShow(a, one("beam_core"), one("beam_glow"), a.named("pulse_").map { it.first }, one("flare"))
                    .also { beamShows[b.id] = it }
            } ?: continue
            keep += b.id
            // From the top of the dish, towards the other world.
            val box = end.asset.boundingBox
            val top = (box.center[1] + box.halfExtent[1]) * end.scale - 0.02
            val d = skyToward(here, if (sending) b.toWorld else b.fromWorld, game.time)
            var xa = doubleArrayOf(d[2], 0.0, -d[0])
            val xl = sqrt(xa[0] * xa[0] + xa[2] * xa[2]).coerceAtLeast(1e-6)
            xa = doubleArrayOf(xa[0] / xl, 0.0, xa[2] / xl)
            val za = doubleArrayOf(xa[1] * d[2] - xa[2] * d[1], xa[2] * d[0] - xa[0] * d[2], xa[0] * d[1] - xa[1] * d[0])
            tm.setTransform(tm.getInstance(show.asset.root), floatArrayOf(
                xa[0].toFloat(), xa[1].toFloat(), xa[2].toFloat(), 0f,
                d[0].toFloat(), d[1].toFloat(), d[2].toFloat(), 0f,
                za[0].toFloat(), za[1].toFloat(), za[2].toFloat(), 0f,
                end.x.toFloat(), top.toFloat(), end.y.toFloat(), 1f,
            ))
            fun stretch(e: Int?, r: Double) = e?.let {
                tm.setTransform(tm.getInstance(it), floatArrayOf(r.toFloat(), 0f, 0f, 0f, 0f, BEAM_LENGTH.toFloat(), 0f, 0f, 0f, 0f, r.toFloat(), 0f, 0f, 0f, 0f, 1f))
            }
            val flicker = 1 + 0.08 * sin(t * 23 + b.id) + 0.05 * sin(t * 7.3)
            stretch(show.core, 0.028 * flicker)
            stretch(show.glow, 0.08 * (1 + 0.1 * sin(t * 4.1 + b.id)))
            // Bursts of energy every few seconds: going up from a transmitter, coming down into a receiver.
            for ((k, e) in show.pulses.withIndex()) {
                val u = ((t * BEAM_PULSE_SPEED / BEAM_LENGTH + k.toDouble() / show.pulses.size) % 1.0)
                val along = (if (sending) u else 1 - u) * BEAM_LENGTH
                tm.setTransform(tm.getInstance(e), floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, along.toFloat(), 0f, 1f))
            }
            show.flare?.let { e ->
                val k = (1 + 0.3 * sin(t * 9 + b.id)).toFloat()
                tm.setTransform(tm.getInstance(e), floatArrayOf(k, 0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 0f, 1f))
            }
        }
        beamShows.keys.filter { it !in keep }.forEach { id -> beamShows.remove(id)?.let { destroy(it.asset) } }
    }

    /**
     * Which way [other] is in [here]'s sky at game time [time]: the direction between them round the Sun (as on the
     * system map), raised well above the horizon so the beam is plain to see.
     */
    private fun skyToward(here: String, other: String, time: Double): DoubleArray {
        fun at(id: String): DoubleArray {
            val a = com.scrollrevise.app.game.Worlds.orbitAngle(id, time)
            val r = ORBIT_RADIUS[id] ?: 1.0
            return doubleArrayOf(r * cos(a), r * sin(a))
        }
        val p = at(here)
        val q = at(other)
        val az = atan2(q[1] - p[1], q[0] - p[0])
        val el = BEAM_ELEVATION * PI / 180
        return doubleArrayOf(cos(el) * cos(az), sin(el), cos(el) * sin(az))
    }

    /** A robot arm's three joints (arm_<k>, elbow_<k>, wrist_<k>), in order of k. */
    private fun arms(asset: FilamentAsset): List<ArmRig> {
        val elbows = pivots(asset, "elbow_").associateBy { it.name.removePrefix("elbow_") }
        val wrists = pivots(asset, "wrist_").associateBy { it.name.removePrefix("wrist_") }
        val held = pivots(asset, "held_").associateBy { it.name.removePrefix("held_") }
        return pivots(asset, "arm_").sortedBy { it.name }.map { a ->
            val k = a.name.removePrefix("arm_")
            ArmRig(a, elbows[k], wrists[k], held[k], ArmMoves.Reach.parse(runCatching { asset.getExtras(a.entity) }.getOrNull()))
        }
    }

    /** A pad's bays from its model: empties named bay_<k>_r<NN> at each shaft's middle (NN: how far a door slides, in hundredths). */
    private fun bays(asset: FilamentAsset): Map<Int, DoubleArray> = pivots(asset, "bay_").mapNotNull { p ->
        val parts = p.name.split('_')
        val k = parts.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
        val r = parts.getOrNull(2)?.removePrefix("r")?.toIntOrNull()?.div(100.0) ?: 0.2
        k to doubleArrayOf(p.base[12].toDouble(), p.base[13].toDouble(), p.base[14].toDouble(), r)
    }.toMap()

    /**
     * The rocket pads: bay doors sliding open and shut, and rockets rising out of their shafts and firing off, or
     * coming down, settling and sinking in, all worked out from the game ([com.scrollrevise.app.game.PadShow]).
     */
    private fun updatePads(w: WorldEngine) {
        val busy = com.scrollrevise.app.game.PadShow.busy(w.engine, w)
        val byPad = busy.groupBy { it.padId }
        for ((id, s) in shown) {
            if (s.doors.isEmpty()) continue
            val mine = byPad[id].orEmpty()
            for (pv in s.doors) {
                val parts = pv.name.split('_')
                val k = parts.getOrNull(1)?.toIntOrNull() ?: continue
                val side = if (parts.getOrNull(2) == "a") -1.0 else 1.0
                val open = mine.firstOrNull { it.bay == k }?.frame?.doors ?: 0.0
                slidePart(pv, (side * open * (s.bays[k]?.get(3) ?: 0.2)).toFloat())
            }
            // The lift in the shaft: carrying a rocket up or down, or waiting just under the doors.
            for (pv in s.lifts) {
                val k = pv.name.split('_').getOrNull(1)?.toIntOrNull() ?: continue
                val rest = com.scrollrevise.app.game.PadShow.LIFT_REST
                movePart(pv, ((mine.firstOrNull { it.bay == k }?.frame?.lift ?: rest) - rest).toFloat())
            }
        }
        val keep = HashSet<String>()
        for (b in busy) {
            val s = shown[b.padId] ?: continue
            val bay = s.bays[b.bay] ?: continue
            val f = b.frame
            if (f.rocketZ <= com.scrollrevise.app.game.PadShow.STOWED + 0.02) continue // still down the shaft
            val rocket = rockets[b.key] ?: loadStatic("rocket", castShadows = true, receiveShadows = false)?.let { a ->
                (a to pivots(a, "plume")).also { rockets[b.key] = it }
            } ?: continue
            keep += b.key
            // The bay in the world: the building's place and turn applied to where the bay is in its model.
            val rot = -s.angle
            val c = cos(rot)
            val sn = sin(rot)
            val wx = s.x + c * bay[0] + sn * bay[2]
            val wz = s.y - sn * bay[0] + c * bay[2]
            setRoot(rocket.first, wx, bay[1] + f.rocketZ, wz, rotY = rot)
            for (p in rocket.second) scalePart(p, if (f.thrust) 1f else 0.001f)
        }
        rockets.keys.filter { it !in keep }.forEach { k -> rockets.remove(k)?.let { destroy(it.first) } }
    }

    /** Slide a part along its own x (a pad's door opening). */
    private fun slidePart(p: Pivot, dx: Float) {
        tm.setTransform(tm.getInstance(p.entity), multiply(p.base, floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, dx, 0f, 0f, 1f)))
    }

    /** Grow or shrink a part about its own origin (a rocket's exhaust coming on or off). */
    private fun scalePart(p: Pivot, k: Float) {
        tm.setTransform(tm.getInstance(p.entity), multiply(p.base, floatArrayOf(k, 0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 0f, 1f)))
    }

    /** Move a part up or down from where it rests (a piston working, a drill bit plunging). */
    private fun movePart(p: Pivot, dy: Float) {
        tm.setTransform(tm.getInstance(p.entity), multiply(p.base, floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, dy, 0f, 1f)))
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

    /**
     * Free everything, in an order Filament accepts: every asset (and so every material instance) before the materials
     * they use, and the lights off the scene before they're destroyed. Anything left using a material when it's
     * destroyed makes Filament abort, closing the whole app.
     */
    fun destroy() {
        pause()
        uiHelper.detach()
        shown.values.forEach { destroy(it.asset) }
        shown.clear()
        drones.values.forEach(::destroy)
        drones.clear()
        rockets.values.forEach { destroy(it.first) }
        rockets.clear()
        beamShows.values.forEach { destroy(it.asset) }
        beamShows.clear()
        clearEffects()
        levelUps.forEach { destroy(it.first) }
        levelUps.clear()
        ghost(null)
        listOf(terrain, sky, skyBody, sunDisc, sunHalo, selection, selectionRound, boundary, platform, holoSource).forEach(::destroy)
        holoSource = null; holoMaterial = null
        terrain = null; sky = null; skyBody = null; sunDisc = null; sunHalo = null; selection = null; selectionRound = null
        boundary = null; platform = null
        clouds?.destroy()
        clouds = null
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
        listOfNotNull(dayLight, nightLight, stormLight).forEach(engine::destroyIndirectLight)
        dayLight = null; nightLight = null; stormLight = null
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

/**
 * The asset's parts whose names start with [prefix], with their names, in the model's order. (Filament's own
 * getEntitiesByPrefix always finds nothing on Android in this version: it counts the matches by asking for none, and
 * asking for none returns 0. So nothing that moved by its part names ever moved.)
 */
internal fun FilamentAsset.named(prefix: String): List<Pair<Int, String>> =
    entities.asList().mapNotNull { e -> getName(e)?.takeIf { it.startsWith(prefix) }?.let { e to it } }

/**
 * How a robot arm works (the Assembler's): it fetches a part from a rack beside it, carries it to the turntable and
 * sets it down, then fits it with a few small movements, and goes for the next, from the rack on the other side.
 * Each arm is a little behind the one before, so they never move together.
 */
internal object ArmMoves {
    /** (seconds into the round, turn towards the rack (0 the turntable, 1 the rack), elbow bend, wrist bend). */
    private val KEYS = arrayOf(
        doubleArrayOf(0.0, 0.0, 0.0, 0.0), doubleArrayOf(0.8, 0.0, -0.28, 0.12), doubleArrayOf(1.4, 0.0, 0.0, 0.0),
        doubleArrayOf(2.6, 1.0, 0.12, -0.1), doubleArrayOf(3.3, 1.0, -0.16, 0.08), doubleArrayOf(4.0, 1.0, 0.1, 0.0),
        doubleArrayOf(5.2, 0.0, 0.0, 0.0), doubleArrayOf(5.9, 0.0, -0.24, 0.1), doubleArrayOf(6.3, 0.0, -0.18, 0.2),
        doubleArrayOf(6.7, 0.0, -0.24, 0.1), doubleArrayOf(7.3, 0.0, 0.0, 0.0), doubleArrayOf(8.0, 0.0, 0.0, 0.0),
    )
    private const val ROUND = 8.0
    /** How far the arm turns to reach a rack (radians). */
    private const val SWING = 1.3

    /**
     * Where an arm reaches (from its model: tools/models/assembler_reach.py works them out): its (turn, elbow, wrist)
     * with its gripper down on the turntable and straight above it, and for each rack it fetches from, down on the rack's
     * top part and above it (six numbers).
     */
    class Reach(val table: DoubleArray, val tableUp: DoubleArray, val racks: List<DoubleArray>) {
        companion object {
            fun parse(extras: String?): Reach? = runCatching {
                val o = org.json.JSONObject(extras ?: return null)
                fun arr(a: org.json.JSONArray) = DoubleArray(a.length()) { a.getDouble(it) }
                val racks = o.getJSONArray("racks")
                Reach(arr(o.getJSONArray("table")), arr(o.getJSONArray("tableUp")), List(racks.length()) { arr(racks.getJSONArray(it)) })
            }.getOrNull()
        }
    }

    /** An arm's round with [Reach]: (seconds into it, where it is, whether it's holding a part). */
    private val REACH_KEYS = listOf(
        Triple(0.0, "tableUp", false), Triple(1.2, "rackUp", false), Triple(1.7, "rack", false), Triple(1.8, "rack", true),
        Triple(2.3, "rackUp", true), Triple(3.5, "tableUp", true), Triple(4.0, "table", true), Triple(4.35, "fitA", true),
        Triple(4.7, "fitB", true), Triple(5.0, "table", true), Triple(5.05, "table", false), Triple(5.5, "tableUp", false),
        Triple(8.0, "tableUp", false),
    )
    /** How far the wrist twists to and fro, fitting a part. */
    private const val FIT = 0.12

    /**
     * Arm [k] at time [t] with [reach]: (turn, elbow, wrist, 1 if holding a part). It lifts clear, swings to its rack
     * (taking its racks in turn), reaches down to the top part and takes it, lifts it out, swings back over the turntable,
     * sets it down on the work gear and fits it with a twist or two, lets go and lifts clear. Each arm is a little behind
     * the one before, so they never all move together.
     */
    fun reachPose(t: Double, k: Int, reach: Reach): DoubleArray {
        val tt = t + k * 2.3
        val n = kotlin.math.floor(tt / ROUND)
        val u = tt - n * ROUND
        val side = reach.racks.takeIf { it.isNotEmpty() }?.let { it[((n.toLong() + k) % it.size).toInt()] }
        fun at(where: String): DoubleArray = when {
            where == "rack" -> side?.copyOfRange(0, 3) ?: reach.table
            where == "rackUp" -> side?.copyOfRange(3, 6) ?: reach.tableUp
            where == "fitA" -> reach.table.copyOf().also { it[2] += FIT }
            where == "fitB" -> reach.table.copyOf().also { it[2] -= FIT }
            where == "table" -> reach.table
            else -> reach.tableUp
        }
        for (j in 0 until REACH_KEYS.size - 1) {
            val a = REACH_KEYS[j]
            val b = REACH_KEYS[j + 1]
            if (u <= b.first) {
                var x = (u - a.first) / (b.first - a.first)
                x = x * x * (3 - 2 * x)
                val pa = at(a.second)
                val pb = at(b.second)
                return doubleArrayOf(pa[0] + (pb[0] - pa[0]) * x, pa[1] + (pb[1] - pa[1]) * x, pa[2] + (pb[2] - pa[2]) * x, if (a.third) 1.0 else 0.0)
            }
        }
        return doubleArrayOf(reach.tableUp[0], reach.tableUp[1], reach.tableUp[2], 0.0)
    }

    /** Arm [k]'s (turn, elbow, wrist) at time [t] (seconds), for an arm without [Reach]. */
    fun pose(t: Double, k: Int): Triple<Double, Double, Double> {
        val tt = t + k * 2.3
        val n = kotlin.math.floor(tt / ROUND)
        val u = tt - n * ROUND
        val side = if ((n.toLong() + k) % 2 == 0L) 1.0 else -1.0
        for (j in 0 until KEYS.size - 1) {
            val a = KEYS[j]
            val b = KEYS[j + 1]
            if (u <= b[0]) {
                var x = (u - a[0]) / (b[0] - a[0])
                x = x * x * (3 - 2 * x)
                return Triple((a[1] + (b[1] - a[1]) * x) * SWING * side, a[2] + (b[2] - a[2]) * x, a[3] + (b[3] - a[3]) * x)
            }
        }
        return Triple(0.0, 0.0, 0.0)
    }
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
