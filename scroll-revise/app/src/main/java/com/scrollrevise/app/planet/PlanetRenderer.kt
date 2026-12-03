package com.scrollrevise.app.planet

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceView
import com.google.android.filament.Box
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndexBuffer
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.ToneMapper
import com.google.android.filament.VertexBuffer
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.DisplayHelper
import com.google.android.filament.android.TextureHelper
import com.google.android.filament.android.UiHelper
import com.google.android.filament.filamat.MaterialBuilder
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.FilamentInstance
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.Utils
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Draws the Moon and the colony on it (docs/planet/01, 14): the whole globe from real NASA heights, and each outpost's
 * buildings standing on levelled ground, lit by the same Sun as the ground as it goes round through the lunar day.
 *
 * Two views:
 * - **Moon**: the whole globe; drag to turn it, pinch to zoom a little. Outposts, links and the survey are drawn on top
 *   by the screen.
 * - **Base**: an orbit camera round an outpost, like the old game's: drag to go round, pinch to zoom in and out. It
 *   moves across the site only when the game sends it (to a deposit, or following a building being placed). Flying
 *   between the two is animated.
 *
 * Ground tiles are built on background threads ([TileMesh.build]) and uploaded a few a frame, as before. Everything is
 * drawn relative to the camera (the camera sits at the origin) so nothing shakes on a 1,737 km Moon.
 *
 * Buildings are the models made by tools/models/export_planet.py: a near version (every triangle) and a far one,
 * sharing textures baked from the renders' materials (colour with the dust and grime, roughness and metal, and a normal
 * map), loaded compressed ([TexFile]). Each kind is loaded once and drawn as many times as it's built.
 */
/** What the game screen needs from the 3D view (an interface, so the screen can be drawn in tests without a GPU). */
interface MoonView3D {
    val mode: PlanetRenderer.Mode
    val flying: Boolean
    val ready: Boolean
    val status: String
    val baseOutpost: Int
    val base: BaseCam
    var placing: PlanetRenderer.Ghost?
    fun view(): GlobeView?
    fun pickGround(x: Float, y: Float): V3?
    fun panTo(at: V3)
    fun groundHeight(d: V3): Double
    /** Whether a building model has loaded (false while loading, or if it's missing). */
    fun hasModel(model: String): Boolean
}

class PlanetRenderer(private val context: Context, private val surfaceView: SurfaceView, val terrain: MoonTerrain) : MoonView3D {
    private val engine: Engine = Engine.create()
    private val renderer = engine.createRenderer()
    private val scene = engine.createScene()
    private val view = engine.createView()
    private val camEntity = EntityManager.get().create()
    private val fcam = engine.createCamera(camEntity)
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private val displayHelper = DisplayHelper(context)
    private var swapChain: SwapChain? = null
    private val choreographer = Choreographer.getInstance()
    private var width = 1
    private var height = 1
    private var running = false
    @Volatile private var destroyed = false

    override var status = "Loading the Moon…"; private set
    override var ready = false; private set
    private var material: Material? = null
    private var ghostMaterial: Material? = null
    private var colour: Texture? = null
    private var noise: Texture? = null
    private var indices: IndexBuffer? = null

    // ---- what to draw (set by the game screen)
    /** The game whose buildings are drawn and whose clock moves the Sun. */
    var colony: Colony? = null
    /** A building being placed: drawn as a hologram, green where it can go and red where it can't. */
    override var placing: Ghost? = null
    class Ghost(val spec: Spec, val at: V3, val heading: Double, val ok: Boolean)

    // ---- the ground
    private class Gpu(val key: TileKey, val origin: V3, val entity: Int, val vb: VertexBuffer, val mi: MaterialInstance, val gen: Int) {
        var inScene = false
        var lastUsed = 0L
    }
    private val gpu = HashMap<TileKey, Gpu>()
    private val pending: MutableSet<TileKey> = ConcurrentHashMap.newKeySet()
    private val built = ConcurrentLinkedQueue<TileMesh>()
    @Volatile private var wanted: Set<TileKey> = emptySet()
    private var lastShown: Set<TileKey> = emptySet()
    private val pool: ExecutorService = Executors.newFixedThreadPool(2) { r ->
        Thread(r, "planet-tiles").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 }
    }
    private var frameNo = 0L

    // ---- levelled ground under buildings
    private val padFor = HashMap<String, MoonTerrain.Pad>()
    /** Pads that changed, with the generation they changed in (tiles built before it, near them, are rebuilt). */
    private val padChanges = ArrayList<Pair<Int, MoonTerrain.Pad>>()

    // ---- light
    private val sun = EntityManager.get().create()
    private var ambient: IndirectLight? = null
    private var ambientLevel = -1f
    var sunDir = Sky.sunAt(0.0); private set
    /** 0 by day at the place in view, 1 at night (glows brighten, the fill light becomes Earthshine). */
    var darkness = 0.0; private set

    // ---- buildings
    private val materials = UbershaderProvider(engine)
    private val assetLoader = AssetLoader(engine, materials, EntityManager.get())
    private val resourceLoader = ResourceLoader(engine)
    private val kinds = HashMap<String, Kind>()
    private val shown = HashMap<Int, Shown>()
    private val ghostMi = HashMap<Int, MaterialInstance>()
    private var placingShown: Shown? = null
    private var placingModel = ""
    private val loadQueue = ConcurrentLinkedQueue<() -> Unit>()

    // ---- cameras
    enum class Mode { GLOBE, BASE }
    override var mode = Mode.GLOBE; private set
    val globe = GlobeCam()
    override val base = BaseCam { d -> terrain.height(d.x, d.y, d.z, 20.0) }
    private var flight: CamFlight? = null
    override val flying get() = flight != null
    /** The outpost the base view is round. */
    override var baseOutpost = 0; private set
    var eye = V3(0.0, 0.0, MoonTerrain.RADIUS * 3); private set
    var look = V3(0.0, 0.0, 0.0); private set
    var up = V3(0.0, 1.0, 0.0); private set

    var fps = 0.0; private set
    private var lastFrameNanos = 0L

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running || destroyed) return
            choreographer.postFrameCallback(this)
            try {
                frame(frameTimeNanos)
            } catch (e: Throwable) {
                Log.w(TAG, "Frame failed", e)
                status = "Drawing failed: ${e.javaClass.simpleName}: ${e.message}"
                running = false
            }
        }
    }

    init {
        uiHelper.renderCallback = SurfaceCallback()
        uiHelper.attachTo(surfaceView)
        view.scene = scene
        view.camera = fcam
        scene.skybox = Skybox.Builder().color(0f, 0f, 0f, 1f).build(engine)
        fcam.setExposure(1f)
        view.antiAliasing = View.AntiAliasing.FXAA
        view.colorGrading = ColorGrading.Builder().toneMapper(ToneMapper.Linear()).build(engine)
        view.setShadowType(View.ShadowType.PCF)
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.0f, 0.98f, 0.95f)
            .intensity(SUN_LUX)
            .direction(0f, -1f, 0f)
            .castShadows(true)
            .shadowOptions(LightManager.ShadowOptions().apply {
                mapSize = 2048
                shadowCascades = 3
                shadowFar = 2500f
                constantBias = 0.05f
                normalBias = 1.0f
            })
            .build(engine, sun)
        scene.addEntity(sun)
        setAmbient(0f)
        globe.frame = OrbitCamera.frameFor(Geology.dir(-35.0, 20.0))
        load()
    }

    // ------------------------------------------------------------------------------------------------------------
    // Loading

    private fun load() {
        val api = if (engine.backend == Engine.Backend.VULKAN) MaterialBuilder.TargetApi.VULKAN else MaterialBuilder.TargetApi.OPENGL
        thread(name = "planet-load") {
            try {
                status = "Preparing the ground…"
                val (pkg, ghostPkg) = compileMaterials(api)
                val bmp = context.assets.open("planet/moon_color.jpg").use { BitmapFactory.decodeStream(it) }
                val raw = context.assets.open("planet/noise.bin").use { it.readBytes() }
                val roots = ArrayList<TileMesh>()
                for (f in 0 until 6) {
                    val k0 = TileKey(f, 0, 0, 0)
                    roots += TileMesh.build(k0, terrain)
                    for (c in k0.children()) roots += TileMesh.build(c, terrain)
                }
                surfaceView.post {
                    if (destroyed) return@post
                    try {
                        finishLoading(pkg, ghostPkg, bmp, raw)
                        roots.forEach(::upload)
                        status = ""
                        ready = true
                    } catch (e: Throwable) {
                        Log.w(TAG, "Couldn't set up the planet", e)
                        status = "Couldn't set up the Moon: ${e.javaClass.simpleName}: ${e.message}"
                    }
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Couldn't load the Moon", e)
                status = "Couldn't load the Moon: ${e.javaClass.simpleName}: ${e.message}"
            }
        }
    }

    private fun compileMaterials(api: MaterialBuilder.TargetApi): Pair<ByteArray, ByteArray> {
        val ground = File(context.filesDir, "planet_ground_lit_${Integer.toHexString(GROUND.hashCode())}_${api.name}.filamat")
        val ghost = File(context.filesDir, "planet_ghost_${Integer.toHexString(GHOST.hashCode())}_${api.name}.filamat")
        if (ground.exists() && ghost.exists()) return ground.readBytes() to ghost.readBytes()
        try {
            MaterialBuilder.init()
            val g = MaterialBuilder()
                .name("planet_ground")
                .require(MaterialBuilder.VertexAttribute.UV0)
                .uniformParameter(MaterialBuilder.UniformType.FLOAT3, "eyeMod")
                .samplerParameter(MaterialBuilder.SamplerType.SAMPLER_2D, MaterialBuilder.SamplerFormat.FLOAT,
                    MaterialBuilder.ParameterPrecision.DEFAULT, "colour")
                .samplerParameter(MaterialBuilder.SamplerType.SAMPLER_3D, MaterialBuilder.SamplerFormat.FLOAT,
                    MaterialBuilder.ParameterPrecision.DEFAULT, "noise")
                .shading(MaterialBuilder.Shading.LIT)
                .culling(MaterialBuilder.CullingMode.BACK)
                .flipUV(false)
                .material(GROUND)
                .platform(MaterialBuilder.Platform.MOBILE)
                .targetApi(api)
                .optimization(MaterialBuilder.Optimization.PERFORMANCE)
                .build()
            check(g.isValid) { "the ground material didn't compile" }
            val h = MaterialBuilder()
                .name("planet_ghost")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
                .shading(MaterialBuilder.Shading.UNLIT)
                .blending(MaterialBuilder.BlendingMode.TRANSPARENT)
                .culling(MaterialBuilder.CullingMode.NONE)
                .depthWrite(false)
                .material(GHOST)
                .platform(MaterialBuilder.Platform.MOBILE)
                .targetApi(api)
                .optimization(MaterialBuilder.Optimization.PERFORMANCE)
                .build()
            check(h.isValid) { "the hologram material didn't compile" }
            fun bytes(p: com.google.android.filament.filamat.MaterialPackage): ByteArray {
                val buf = p.buffer
                return ByteArray(buf.remaining()).also { buf.get(it) }
            }
            val a = bytes(g)
            val b = bytes(h)
            for ((f, data) in listOf(ground to a, ghost to b)) {
                val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.writeBytes(data)
                tmp.renameTo(f)
            }
            return a to b
        } finally {
            runCatching { MaterialBuilder.shutdown() }
        }
    }

    private fun materialOf(pkg: ByteArray): Material {
        val payload = ByteBuffer.allocateDirect(pkg.size).order(ByteOrder.nativeOrder()).put(pkg)
        payload.flip()
        return Material.Builder().payload(payload, payload.remaining()).build(engine)
    }

    private fun finishLoading(pkg: ByteArray, ghostPkg: ByteArray, bmp: android.graphics.Bitmap, raw: ByteArray) {
        material = materialOf(pkg)
        ghostMaterial = materialOf(ghostPkg)
        val levels = 1 + (ln(max(bmp.width, bmp.height).toDouble()) / ln(2.0)).toInt()
        val tex = Texture.Builder().width(bmp.width).height(bmp.height).levels(levels)
            .sampler(Texture.Sampler.SAMPLER_2D).format(Texture.InternalFormat.SRGB8_A8)
            .usage(Texture.Usage.DEFAULT or Texture.Usage.GEN_MIPMAPPABLE).build(engine)
        TextureHelper.setBitmap(engine, tex, 0, bmp)
        tex.generateMipmaps(engine)
        val n = Texture.Builder().width(NOISE).height(NOISE).depth(NOISE).levels(1)
            .sampler(Texture.Sampler.SAMPLER_3D).format(Texture.InternalFormat.R8).build(engine)
        val data = ByteBuffer.allocateDirect(raw.size).put(raw)
        data.flip()
        n.setImage(engine, 0, 0, 0, 0, NOISE, NOISE, NOISE, Texture.PixelBufferDescriptor(data, Texture.Format.R, Texture.Type.UBYTE))
        val ib = IndexBuffer.Builder().indexCount(TileMesh.INDICES.size).bufferType(IndexBuffer.Builder.IndexType.USHORT).build(engine)
        val ibuf = ByteBuffer.allocateDirect(TileMesh.INDICES.size * 2).order(ByteOrder.nativeOrder())
        TileMesh.INDICES.forEach { ibuf.putShort(it) }
        ibuf.flip()
        ib.setBuffer(engine, ibuf)
        colour = tex
        noise = n
        indices = ib
    }

    // ------------------------------------------------------------------------------------------------------------
    // Ground tiles

    private fun upload(m: TileMesh) {
        pending.remove(m.key)
        if (gpu.containsKey(m.key) || destroyed) return
        val mat = material ?: return
        val ib = indices ?: return
        // built before a pad near it changed: build it again
        if (padChanges.any { (gen, p) -> gen > m.padGeneration && near(m.key, p) }) return
        val vb = VertexBuffer.Builder().vertexCount(m.vertexCount).bufferCount(3)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 1, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .attribute(VertexBuffer.VertexAttribute.UV0, 2, VertexBuffer.AttributeType.FLOAT2, 0, 8)
            .build(engine)
        vb.setBufferAt(engine, 0, direct(m.positions))
        vb.setBufferAt(engine, 1, direct(m.tangents))
        vb.setBufferAt(engine, 2, direct(m.uvs))
        val mi = mat.createInstance()
        val sampler = TextureSampler(TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.REPEAT)
        sampler.anisotropy = 4f
        mi.setParameter("colour", colour!!, sampler)
        mi.setParameter("noise", noise!!, TextureSampler(TextureSampler.MinFilter.LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.REPEAT))
        mi.setParameter("eyeMod", 0f, 0f, 0f)
        val e = EntityManager.get().create()
        val cx = (m.min[0] + m.max[0]) / 2
        val cy = (m.min[1] + m.max[1]) / 2
        val cz = (m.min[2] + m.max[2]) / 2
        RenderableManager.Builder(1)
            .boundingBox(Box(cx, cy, cz, (m.max[0] - m.min[0]) / 2 + 1f, (m.max[1] - m.min[1]) / 2 + 1f, (m.max[2] - m.min[2]) / 2 + 1f))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib, 0, TileMesh.INDICES.size)
            .material(0, mi)
            .castShadows(false)
            .receiveShadows(true)
            .build(engine, e)
        engine.transformManager.create(e)
        gpu[m.key] = Gpu(m.key, m.origin, e, vb, mi, m.padGeneration)
    }

    private fun near(k: TileKey, p: MoonTerrain.Pad) = k.level >= 5 && (k.centre - p.at).length() * MoonTerrain.RADIUS < k.size * 0.8 + p.reach

    private fun direct(a: FloatArray): ByteBuffer {
        val b = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder())
        b.asFloatBuffer().put(a)
        return b
    }

    private fun drop(g: Gpu) {
        if (g.inScene) scene.removeEntity(g.entity)
        engine.destroyEntity(g.entity)
        engine.transformManager.destroy(g.entity)
        EntityManager.get().destroy(g.entity)
        engine.destroyVertexBuffer(g.vb)
        engine.destroyMaterialInstance(g.mi)
    }

    private fun updateTiles() {
        val aspect = width.toDouble() / height
        val halfDiag = atan(tan(Math.toRadians(FOV / 2)) * sqrt(1 + aspect * aspect))
        val keys = TileSelector.select(eye, look - eye, halfDiag, { d -> terrain.height(d.x, d.y, d.z, 2000.0) })
        wanted = keys.toHashSet()
        val show = LinkedHashSet<TileKey>()
        val missing = ArrayList<TileKey>()
        for (k in keys) {
            if (gpu.containsKey(k)) { show += k; continue }
            missing += k
            var a = k.parent()
            while (a != null && !gpu.containsKey(a)) a = a.parent()
            if (a != null) show += a
            else for (s in lastShown) if (s.isWithin(k) && gpu.containsKey(s)) show += s
        }
        show.removeAll { s -> generateSequence(s.parent()) { it.parent() }.any { it in show } }
        missing.sortBy { it.level }
        for (k in missing) {
            if (pending.size >= MAX_PENDING) break
            if (!pending.add(k)) continue
            pool.execute {
                if (destroyed || k !in wanted) { pending.remove(k); return@execute }
                try { built.add(TileMesh.build(k, terrain)) } catch (e: Throwable) { pending.remove(k); Log.w(TAG, "tile $k", e) }
            }
        }
        var n = 0
        while (n < UPLOADS_PER_FRAME) {
            val m = built.poll() ?: break
            upload(m)
            n++
        }
        val tm = engine.transformManager
        val mat = FloatArray(16).also { it[0] = 1f; it[5] = 1f; it[10] = 1f; it[15] = 1f }
        fun wrap(a: Double) = (a - floor(a / PERIOD) * PERIOD).toFloat()
        val ex = wrap(eye.x)
        val ey = wrap(eye.y)
        val ez = wrap(eye.z)
        for (k in show) {
            val g = gpu[k] ?: continue
            g.lastUsed = frameNo
            val o = g.origin - eye
            mat[12] = o.x.toFloat(); mat[13] = o.y.toFloat(); mat[14] = o.z.toFloat()
            tm.setTransform(tm.getInstance(g.entity), mat)
            g.mi.setParameter("eyeMod", ex, ey, ez)
            if (!g.inScene) { scene.addEntity(g.entity); g.inScene = true }
        }
        for (g in gpu.values) if (g.inScene && g.key !in show) { scene.removeEntity(g.entity); g.inScene = false }
        lastShown = show
        if (gpu.size > MAX_TILES) {
            val old = gpu.values.filter { !it.inScene }.sortedBy { it.lastUsed }.take(gpu.size - MAX_TILES)
            for (g in old) { gpu.remove(g.key); drop(g) }
        }
    }

    /** Level the ground under every building, and rebuild the tiles round any that changed. */
    /**
     * The ground is levelled under every outpost's site (a round, flat area a little wider than the site, blending back into
     * the terrain), and under any building that stands outside one (from an older save).
     */
    private fun syncPads(c: Colony) {
        val r = c.siteRadius
        val want = HashMap<String, () -> MoonTerrain.Pad>()
        for (o in c.outposts) want["o${o.id}:$r:${o.ground}"] = { MoonTerrain.Pad(o.at.norm(), 0.0, 0.0, 0.0, 0.0, 0.0, o.ground, round = r + SITE_EDGE, fall = SITE_FALL) }
        for (b in c.buildings) {
            val o = c.outpost(b.outpost)
            if (o != null && Sky.metres(o.at, b.at) + b.spec.foot.radius <= r + SITE_EDGE) continue
            val f = b.spec.foot
            want["b${b.id}"] = { MoonTerrain.Pad(b.at.norm(), f.x0, f.x1, f.y0, f.y1, b.heading, b.ground) }
        }
        if (want.keys == padFor.keys) return
        val gen = terrain.padGeneration + 1
        for ((k, make) in want) if (k !in padFor) make().also { padFor[k] = it; padChanges += gen to it }
        for (k in padFor.keys.toList()) if (k !in want) padChanges += gen to padFor.remove(k)!!
        terrain.pads = padFor.values.toList()
        val recent = padChanges.filter { it.first == terrain.padGeneration }.map { it.second }
        for (g in gpu.values.toList()) if (recent.any { near(g.key, it) }) { gpu.remove(g.key); drop(g) }
        built.removeAll { m -> recent.any { near(m.key, it) } }
        if (padChanges.size > 400) padChanges.subList(0, padChanges.size - 400).clear()
    }

    // ------------------------------------------------------------------------------------------------------------
    // Buildings

    /** One kind of building's models and textures, loaded once. */
    private inner class Kind(val model: String) {
        var near: FilamentAsset? = null
        var far: FilamentAsset? = null
        var nearFirst: FilamentInstance? = null
        var farFirst: FilamentInstance? = null
        var textures: List<Texture>? = null
        var failed = false
        val ready get() = near != null && far != null
        val freeNear = ArrayDeque<FilamentInstance>()
        val freeFar = ArrayDeque<FilamentInstance>()
        val freeGhost = ArrayDeque<FilamentInstance>()

        fun take(lod: Int): FilamentInstance? {
            val asset = (if (lod == 0) near else far) ?: return null
            val pool = when (lod) { 0 -> freeNear; 1 -> freeFar; else -> freeGhost }
            pool.removeFirstOrNull()?.let { return it }
            val first = if (lod == 0) nearFirst else if (lod == 1) farFirst else null
            val inst = if (first != null) {
                if (lod == 0) nearFirst = null else farFirst = null
                first
            } else assetLoader.createInstance(asset) ?: return null
            if (lod == 2) ghostify(inst) else dress(inst, this)
            return inst
        }

        fun give(lod: Int, i: FilamentInstance) {
            scene.removeEntities(i.entities)
            when (lod) { 0 -> freeNear; 1 -> freeFar; else -> freeGhost }.addLast(i)
        }
    }

    /** A building on screen: its near, far and hologram versions (only one is in the scene at a time). */
    private class Shown(val kind: String) {
        var near: FilamentInstance? = null
        var far: FilamentInstance? = null
        var ghost: FilamentInstance? = null
        var showing = -1
        var tint = -1
        val glows = ArrayList<Pair<MaterialInstance, FloatArray>>()
    }

    private fun kind(model: String): Kind {
        kinds[model]?.let { return it }
        val k = Kind(model)
        kinds[model] = k
        thread(name = "planet-model-$model") {
            try {
                fun read(name: String): ByteBuffer {
                    val bytes = context.assets.open("planet/models/$name").use { it.readBytes() }
                    return ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.flip() }
                }
                val nearBuf = read("$model.glb")
                val farBuf = read("${model}_far.glb")
                val tex = listOf("base", "orm", "normal").map { n -> runCatching { TexFile.read(context.assets.open("planet/models/${model}_$n.tex")) }.getOrNull() }
                loadQueue += {
                    try {
                        val a = arrayOfNulls<FilamentInstance>(1)
                        val near = assetLoader.createInstancedAsset(nearBuf, a)!!
                        resourceLoader.loadResources(near)
                        val b = arrayOfNulls<FilamentInstance>(1)
                        val far = assetLoader.createInstancedAsset(farBuf, b)!!
                        resourceLoader.loadResources(far)
                        if (tex.all { it != null } && TexFile.supported(engine)) {
                            k.textures = listOf(tex[0]!!.upload(engine, srgb = true), tex[1]!!.upload(engine, srgb = false), tex[2]!!.upload(engine, srgb = false))
                        }
                        k.near = near
                        k.far = far
                        k.nearFirst = a[0]
                        k.farFirst = b[0]
                    } catch (e: Throwable) {
                        Log.w(TAG, "Couldn't load the $model model", e)
                        k.failed = true
                    }
                }
            } catch (e: Throwable) {
                Log.w(TAG, "No $model model", e)
                k.failed = true
            }
        }
        return k
    }

    /** Put the full baked textures on a building's material, and note its glowing parts. */
    private fun dress(inst: FilamentInstance, k: Kind) {
        val rm = engine.renderableManager
        for (e in inst.entities) {
            if (!rm.hasComponent(e)) continue
            val ri = rm.getInstance(e)
            rm.setCastShadows(ri, true)
            rm.setReceiveShadows(ri, true)
        }
        val t = k.textures ?: return
        val sampler = TextureSampler(TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.CLAMP_TO_EDGE)
        sampler.anisotropy = 8f
        for (mi in inst.materialInstances) {
            if (mi.name != "baked") continue
            val m = mi.material
            // (setting a parameter a material doesn't have stops the engine, so ask first)
            if (m.hasParameter("baseColorMap")) mi.setParameter("baseColorMap", t[0], sampler)
            if (m.hasParameter("metallicRoughnessMap")) mi.setParameter("metallicRoughnessMap", t[1], sampler)
            if (m.hasParameter("normalMap")) mi.setParameter("normalMap", t[2], sampler)
        }
    }

    /** Turn an instance into a hologram: every part drawn see-through in one colour, casting no shadow. */
    private fun ghostify(inst: FilamentInstance) {
        val rm = engine.renderableManager
        val mi = ghostTint(0)
        for (e in inst.entities) {
            if (!rm.hasComponent(e)) continue
            val ri = rm.getInstance(e)
            for (p in 0 until rm.getPrimitiveCount(ri)) rm.setMaterialInstanceAt(ri, p, mi)
            rm.setCastShadows(ri, false)
            rm.setReceiveShadows(ri, false)
        }
    }

    private fun setGhostTint(inst: FilamentInstance, tint: Int) {
        val rm = engine.renderableManager
        val mi = ghostTint(tint)
        for (e in inst.entities) {
            if (!rm.hasComponent(e)) continue
            val ri = rm.getInstance(e)
            for (p in 0 until rm.getPrimitiveCount(ri)) rm.setMaterialInstanceAt(ri, p, mi)
        }
    }

    /** Hologram colours: 0 being built (cyan), 1 can go here (green), 2 can't (red). */
    private fun ghostTint(tint: Int): MaterialInstance = ghostMi.getOrPut(tint) {
        val mi = ghostMaterial!!.createInstance()
        val (r, g, b) = when (tint) { 1 -> Triple(0.25f, 1.0f, 0.6f); 2 -> Triple(1.0f, 0.25f, 0.3f); else -> Triple(0.35f, 0.85f, 1.0f) }
        val a = 0.32f
        mi.setParameter("tint", r * a, g * a, b * a, a)
        mi
    }

    private val glowColours = mapOf(
        "p_frost" to floatArrayOf(0.55f, 1f, 0.9f), "p_backlight" to floatArrayOf(0.55f, 1f, 0.9f), "p_led" to floatArrayOf(1f, 0.96f, 0.9f),
        "p_red" to floatArrayOf(1f, 0.08f, 0.05f), "p_status" to floatArrayOf(0.2f, 1f, 0.75f), "p_downlight" to floatArrayOf(1f, 0.96f, 0.9f),
        "p_strip" to floatArrayOf(0.75f, 0.95f, 1f), "p_edge" to floatArrayOf(0.85f, 0.95f, 1f), "p_glow" to floatArrayOf(0.7f, 0.9f, 1f),
    )
    private var glowLevel = -1.0

    private fun noteGlows(s: Shown, inst: FilamentInstance) {
        for (mi in inst.materialInstances) glowColours[mi.name]?.let { s.glows += mi to it }
    }

    private fun place(inst: FilamentInstance, at: V3, ground: Double, heading: Double) {
        val d = at.norm()
        val (east, north) = Sky.frame(d)
        val c = cos(Math.toRadians(heading))
        val s = sin(Math.toRadians(heading))
        val e2 = east * c - north * s
        val n2 = east * s + north * c
        val o = d * (MoonTerrain.RADIUS + ground) - eye
        val m = floatArrayOf(
            e2.x.toFloat(), e2.y.toFloat(), e2.z.toFloat(), 0f,
            d.x.toFloat(), d.y.toFloat(), d.z.toFloat(), 0f,
            (-n2.x).toFloat(), (-n2.y).toFloat(), (-n2.z).toFloat(), 0f,
            o.x.toFloat(), o.y.toFloat(), o.z.toFloat(), 1f,
        )
        val tm = engine.transformManager
        tm.setTransform(tm.getInstance(inst.root), m)
    }

    /** Which version a building at [dist] metres should show: 0 near, 1 far, -1 none (too far to see). */
    private fun lodFor(dist: Double) = when {
        dist < NEAR_M -> 0
        dist < DRAW_M -> 1
        else -> -1
    }

    private fun updateBuildings() {
        while (true) (loadQueue.poll() ?: break).invoke()
        val c = colony
        val present = HashSet<Int>()
        if (c != null) for (b in c.buildings) {
            present += b.id
            val k = kind(b.spec.model)
            if (!k.ready) continue
            val s = shown.getOrPut(b.id) { Shown(b.spec.model) }
            val dist = (b.at * (MoonTerrain.RADIUS + b.ground) - eye).length()
            var want = lodFor(dist)
            if (want >= 0 && !b.done && b.state == BuildState.CONSTRUCTING) want = 2
            show(s, k, want, b.at, b.ground, b.heading, 0)
        }
        for (id in shown.keys.toList()) if (id !in present) {
            val s = shown.remove(id)!!
            kinds[s.kind]?.let { k -> hide(s, k) }
        }
        // the hologram of a building being placed
        val g = placing
        if (g == null || g.spec.model != placingModel) {
            placingShown?.let { s -> kinds[s.kind]?.let { hide(s, it) } }
            placingShown = null
            placingModel = g?.spec?.model ?: ""
        }
        if (g != null) {
            val k = kind(g.spec.model)
            if (k.ready) {
                val s = placingShown ?: Shown(g.spec.model).also { placingShown = it }
                val site = c?.outposts?.firstOrNull { Sky.metres(it.at, g.at) <= c.siteRadius + SITE_EDGE }
                val ground = site?.ground ?: terrain.height(g.at.x, g.at.y, g.at.z, 20.0)
                show(s, k, 2, g.at, ground, g.heading, if (g.ok) 1 else 2)
            }
        }
        // glows: dim by day, bright at night
        val level = GLOW_DAY + (GLOW_NIGHT - GLOW_DAY) * darkness
        if (kotlin.math.abs(level - glowLevel) > 0.02) {
            glowLevel = level
            for (s in shown.values) for ((mi, col) in s.glows) {
                if (mi.material.hasParameter("emissiveFactor")) mi.setParameter("emissiveFactor", col[0] * level.toFloat(), col[1] * level.toFloat(), col[2] * level.toFloat())
            }
        }
    }

    private fun show(s: Shown, k: Kind, want: Int, at: V3, ground: Double, heading: Double, tint: Int) {
        if (s.showing != want) {
            when (s.showing) {
                0 -> s.near?.let { scene.removeEntities(it.entities) }
                1 -> s.far?.let { scene.removeEntities(it.entities) }
                2 -> s.ghost?.let { scene.removeEntities(it.entities) }
            }
            val inst = when (want) {
                0 -> s.near ?: k.take(0)?.also { s.near = it; noteGlows(s, it); glowLevel = -1.0 }
                1 -> s.far ?: k.take(1)?.also { s.far = it; noteGlows(s, it); glowLevel = -1.0 }
                2 -> s.ghost ?: k.take(2)?.also { s.ghost = it }
                else -> null
            }
            inst?.let { scene.addEntities(it.entities) }
            s.showing = want
        }
        val inst = when (want) { 0 -> s.near; 1 -> s.far; 2 -> s.ghost; else -> null } ?: return
        if (want == 2 && s.tint != tint) { setGhostTint(inst, tint); s.tint = tint }
        place(inst, at, ground, heading)
    }

    private fun hide(s: Shown, k: Kind) {
        s.near?.let { k.give(0, it) }
        s.far?.let { k.give(1, it) }
        s.ghost?.let { k.give(2, it) }
        s.near = null; s.far = null; s.ghost = null
        s.showing = -1
    }

    // ------------------------------------------------------------------------------------------------------------
    // Light

    private fun setAmbient(dark: Float) {
        val q = (dark * 10).toInt() / 10f
        if (q == ambientLevel) return
        ambientLevel = q
        // a grey fill from the sunlit ground round about by day; Earthshine (a little blue) at night
        val r = 0.42f * (1 - q) + 0.22f * q
        val g = 0.42f * (1 - q) + 0.26f * q
        val b = 0.42f * (1 - q) + 0.34f * q
        val old = ambient
        ambient = IndirectLight.Builder().irradiance(1, floatArrayOf(r, g, b)).intensity(AMBIENT * (1 - q * 0.6f)).build(engine)
        scene.indirectLight = ambient
        old?.let(engine::destroyIndirectLight)
    }

    private fun updateLight() {
        colony?.let { sunDir = Sky.sunAt(it.time) }
        val s = sunDir
        val lm = engine.lightManager
        val li = lm.getInstance(sun)
        lm.setDirection(li, (-s.x).toFloat(), (-s.y).toFloat(), (-s.z).toFloat())
        // how dark it is where we're looking
        val t = (if (mode == Mode.BASE) base.target else eye).norm()
        val elev = Math.toDegrees(asin(t.dot(s).coerceIn(-1.0, 1.0)))
        darkness = MoonTerrain.smoothstep(2.0, -2.0, elev)
        // The fill light: from the whole Moon it's always the same (only Earthshine, so the night side is dark wherever you
        // look from); in a base, the sunlit ground round about by day. It eases between the two as the camera flies.
        val inBase = (mode == Mode.BASE && flight == null) || flight?.to == Mode.BASE
        val want = if (inBase) darkness else 1.0
        ambientNow += (want - ambientNow).coerceIn(-0.04, 0.04)
        setAmbient(ambientNow.toFloat())
    }
    private var ambientNow = 1.0

    // ------------------------------------------------------------------------------------------------------------
    // Cameras

    private fun updateCamera(now: Long) {
        val f = flight
        if (f != null) {
            val x = ((now - f.t0) / 1e9 / f.seconds).coerceIn(0.0, 1.0)
            val s = x * x * (3 - 2 * x)
            val (e, l, u) = f.at(s)
            eye = e; look = l; up = u
            if (x >= 1.0) {
                flight = null
                mode = f.to
            }
            return
        }
        when (mode) {
            Mode.GLOBE -> { globe.update(); eye = globe.eye; look = globe.look; up = globe.up }
            Mode.BASE -> { base.update(); eye = base.eye; look = base.look; up = base.up }
        }
    }

    private fun placeCamera() {
        val dir = (look - eye).norm()
        fcam.lookAt(0.0, 0.0, 0.0, dir.x, dir.y, dir.z, up.x, up.y, up.z)
        val r = eye.length()
        val ground = MoonTerrain.RADIUS + terrain.height(eye.x / r, eye.y / r, eye.z / r, 200.0)
        val above = max(1.0, r - ground)
        val near = (above * 0.12).coerceIn(0.3, 20_000.0)
        val R = MoonTerrain.RADIUS
        val horizon = sqrt(max(0.0, r * r - R * R)) + sqrt((R + 11_000.0) * (R + 11_000.0) - R * R)
        val far = max(horizon, (look - eye).length() * 2) + 1000.0
        fcam.setProjection(FOV, width.toDouble() / height, near, far, Camera.Fov.VERTICAL)
    }

    /** Fly down from the whole Moon into the base view round [o]. */
    fun enterBase(o: Outpost, siteRadius: Double) {
        base.centre = o.at.norm()
        base.target = o.at.norm()
        base.siteRadius = siteRadius
        base.dist = base.startDist
        base.pitch = BaseCam.START_PITCH
        base.update()
        baseOutpost = o.id
        flight = CamFlight(eye, look, up, base.eye, base.look, base.up, System.nanoTime(), 2.6, Mode.BASE)
    }

    /** Back up to the whole Moon, over where we were. */
    fun enterGlobe() {
        val t = (if (mode == Mode.BASE) base.target else eye).norm()
        globe.frame = OrbitCamera.frameFor(t)
        if (globe.altitude < GlobeCam.MIN_ALT) globe.altitude = GlobeCam.START_ALT
        globe.update()
        flight = CamFlight(eye, look, up, globe.eye, globe.look, globe.up, System.nanoTime(), 2.2, Mode.GLOBE)
    }

    /** In the Moon view, turn the globe to look straight down at [at]. */
    fun lookAt(at: V3) {
        if (mode != Mode.GLOBE || flight != null) return
        val from = globe.frame
        globe.frame = OrbitCamera.frameFor(at.norm())
        globe.update()
        val to = Triple(globe.eye, globe.look, globe.up)
        globe.frame = from
        globe.update()
        flight = CamFlight(globe.eye, globe.look, globe.up, to.first, to.second, to.third, System.nanoTime(), 1.2, Mode.GLOBE)
        globe.frame = OrbitCamera.frameFor(at.norm())
    }

    /** The base view stays on the site's middle (the whole site is always in reach), so there's nothing to slide to. */
    override fun panTo(at: V3) {}

    fun stopFlight() {
        val f = flight ?: return
        // finish where it was going, at once
        flight = null
        mode = f.to
    }

    fun drag(dx: Float, dy: Float) {
        if (flight != null) return
        when (mode) {
            Mode.GLOBE -> globe.drag(dx.toDouble(), dy.toDouble(), height.toDouble(), Math.toRadians(FOV))
            Mode.BASE -> base.orbit(dx.toDouble(), dy.toDouble(), width.toDouble(), height.toDouble())
        }
    }

    fun pinch(scale: Float) {
        if (flight != null) return
        when (mode) {
            Mode.GLOBE -> globe.altitude = (globe.altitude / scale).coerceIn(GlobeCam.MIN_ALT, GlobeCam.MAX_ALT)
            Mode.BASE -> base.zoom(scale.toDouble())
        }
    }

    fun twist(angle: Float) {
        if (flight != null || mode != Mode.BASE) return
        base.yaw += angle
    }

    /** This frame's camera, for drawing on top of the 3D view (null until the Moon has loaded). */
    override fun view(): GlobeView? = if (!ready) null else GlobeView(eye, look - eye, up, FOV, width.toFloat(), height.toFloat())

    /**
     * The ground under a screen point (a direction on the Moon), or null if it's sky. In the base view this follows the
     * real terrain, not just the round Moon.
     */
    override fun pickGround(x: Float, y: Float): V3? {
        val v = view() ?: return null
        if (mode == Mode.GLOBE) return v.pick(x, y)
        val dir = v.ray(x, y)
        val R = MoonTerrain.RADIUS
        fun above(t: Double): Double {
            val p = eye + dir * t
            val r = p.length()
            return r - (R + terrain.height(p.x / r, p.y / r, p.z / r, 20.0))
        }
        var t = 0.0
        var prev = above(0.0)
        if (prev < 0) return null
        while (t < 80_000.0) {
            val step = max(3.0, min(prev * 0.8, t * 0.03 + 5.0))
            val t2 = t + step
            val h = above(t2)
            if (h <= 0) {
                var lo = t
                var hi = t2
                repeat(14) {
                    val mid = (lo + hi) / 2
                    if (above(mid) > 0) lo = mid else hi = mid
                }
                return (eye + dir * hi).norm()
            }
            t = t2
            prev = h
        }
        return null
    }

    override fun groundHeight(d: V3) = terrain.height(d.x, d.y, d.z, 20.0)
    override fun hasModel(model: String) = kinds[model]?.ready == true

    // ------------------------------------------------------------------------------------------------------------
    // Frames

    private fun frame(frameTimeNanos: Long) {
        frameNo++
        if (lastFrameNanos != 0L) {
            val dt = (frameTimeNanos - lastFrameNanos) / 1e9
            if (dt > 0) fps = fps * 0.9 + (1 / dt) * 0.1
        }
        lastFrameNanos = frameTimeNanos
        if (ready) {
            colony?.let(::syncPads)
            updateCamera(System.nanoTime())
            updateLight()
            updateTiles()
            updateBuildings()
            placeCamera()
        }
        val sc = swapChain ?: return
        if (renderer.beginFrame(sc, frameTimeNanos)) {
            renderer.render(view)
            renderer.endFrame()
        }
    }

    fun resume() {
        if (running || destroyed) return
        running = true
        lastFrameNanos = 0L
        choreographer.postFrameCallback(frameCallback)
    }

    fun pause() {
        running = false
        choreographer.removeFrameCallback(frameCallback)
    }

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
        }
    }

    /** Free everything (material instances before their materials, the engine last). */
    fun destroy() {
        if (destroyed) return
        pause()
        destroyed = true
        pool.shutdownNow()
        uiHelper.detach()
        for (g in gpu.values) drop(g)
        gpu.clear()
        for (k in kinds.values) {
            k.near?.let(assetLoader::destroyAsset)
            k.far?.let(assetLoader::destroyAsset)
            k.textures?.forEach(engine::destroyTexture)
        }
        kinds.clear()
        resourceLoader.destroy()
        assetLoader.destroy()
        materials.destroyMaterials()
        materials.destroy()
        ghostMi.values.forEach(engine::destroyMaterialInstance)
        ghostMaterial?.let(engine::destroyMaterial)
        indices?.let { engine.destroyIndexBuffer(it) }
        material?.let { engine.destroyMaterial(it) }
        colour?.let { engine.destroyTexture(it) }
        noise?.let { engine.destroyTexture(it) }
        ambient?.let(engine::destroyIndirectLight)
        engine.destroyEntity(sun)
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(camEntity)
        EntityManager.get().destroy(camEntity)
        engine.destroy()
    }

    companion object {
        init {
            Utils.init()
        }

        private const val TAG = "PlanetRenderer"
        const val FOV = 45.0
        private const val NOISE = 128
        /** Fine detail repeats every PERIOD metres. */
        private const val PERIOD = 64.0
        private const val MAX_PENDING = 8
        private const val UPLOADS_PER_FRAME = 6
        private const val MAX_TILES = 900
        /** The Sun's light (lux, with the camera's exposure at 1): ground of 0.5 albedo comes out a bright grey. */
        private const val SUN_LUX = 4.5f
        private const val AMBIENT = 0.35f
        /** Windows, strips and beacons: how bright by day and at night. */
        private const val GLOW_DAY = 0.25
        private const val GLOW_NIGHT = 1.6
        /** Buildings closer than this show every triangle; out to [DRAW_M] the lighter version. */
        private const val NEAR_M = 700.0
        /** The levelled ground reaches this far past a site's edge, then blends back into the terrain over [SITE_FALL]. */
        const val SITE_EDGE = 60.0
        const val SITE_FALL = 220.0
        private const val DRAW_M = 30_000.0

        fun dirOf(lat: Double, lon: Double): V3 {
            val a = Math.toRadians(lat)
            val b = Math.toRadians(lon)
            return V3(cos(a) * sin(b), sin(a), cos(a) * cos(b))
        }

        /**
         * Lit ground: the Moon's colour map, with a little variation from tileable noise close to the camera so the ground
         * doesn't look flat when you're low over it. All positions are worked out in full precision (on a phone the
         * default is half precision, which can't hold a camera thousands of km out).
         */
        private val GROUND = """
            void material(inout MaterialInputs material) {
                prepareMaterial(material);
                vec3 albedo = texture(materialParams_colour, getUV0()).rgb;
                highp vec3 wp = getWorldPosition();
                highp float d = length(wp);
                float k = 1.0 - smoothstep(400.0, 4000.0, d);
                if (k > 0.0) {
                    highp vec3 p = wp + materialParams.eyeMod;
                    float a = texture(materialParams_noise, p / 16.0).r - 0.5;
                    float b = texture(materialParams_noise, p / 3.0).r - 0.5;
                    albedo *= 1.0 + k * (a * 0.35 + b * 0.2);
                }
                material.baseColor = vec4(albedo, 1.0);
                material.roughness = 1.0;
                material.metallic = 0.0;
                material.reflectance = 0.25;
            }
        """.trimIndent()

        /** A see-through hologram in one colour (premultiplied). */
        private val GHOST = """
            void material(inout MaterialInputs material) {
                prepareMaterial(material);
                material.baseColor = materialParams.tint;
            }
        """.trimIndent()
    }
}

/** The whole-Moon camera: looking straight down at the globe from [altitude], north up. */
class GlobeCam {
    var frame: Quat = OrbitCamera.frameFor(V3(0.0, -0.6, 0.8).norm())
    var altitude = START_ALT
    var eye = V3(0.0, 0.0, 0.0); private set
    var look = V3(0.0, 0.0, 0.0); private set
    var up = V3(0.0, 1.0, 0.0); private set
    val target get() = frame.rotate(V3(0.0, 0.0, 1.0))

    fun update() {
        val t = target
        eye = t * (MoonTerrain.RADIUS + altitude)
        look = V3(0.0, 0.0, 0.0)
        up = frame.rotate(V3(0.0, 1.0, 0.0))
    }

    /** One finger: the globe turns with it. */
    fun drag(dx: Double, dy: Double, height: Double, fovY: Double) {
        val mpp = 2 * tan(fovY / 2) * altitude / height
        val k = mpp / MoonTerrain.RADIUS
        // the ground under the finger follows it: right drags the view's middle left, down drags it up
        frame = (frame * Quat.axisAngle(V3(0.0, 1.0, 0.0), -dx * k) * Quat.axisAngle(V3(1.0, 0.0, 0.0), -dy * k)).norm()
    }

    companion object {
        const val MIN_ALT = 700_000.0
        const val MAX_ALT = 7_000_000.0
        const val START_ALT = 3_200_000.0
    }
}

/**
 * The base camera (like the old game's): it looks at a point on the ground from [dist] metres away, [pitch] above the
 * horizontal and facing [yaw] (clockwise from north). Drag to go round, pinch to zoom.
 */
class BaseCam(private val ground: (V3) -> Double) {
    var centre = V3(0.0, 0.0, 1.0)
    var target = V3(0.0, 0.0, 1.0)
    var siteRadius = Colony.SITE_M
    var yaw = 0.6
    var pitch = START_PITCH
    var dist = START_DIST
    var eye = V3(0.0, 0.0, 0.0); private set
    var look = V3(0.0, 0.0, 0.0); private set
    var up = V3(0.0, 1.0, 0.0); private set

    fun update() {
        val t = target.norm()
        val g = MoonTerrain.RADIUS + ground(t)
        val (east, north) = Sky.frame(t)
        val fwd = north * cos(yaw) + east * sin(yaw)
        look = t * g
        var e = look + (t * sin(pitch) - fwd * cos(pitch)) * dist
        // never in the ground
        val er = e.length()
        val floor = MoonTerrain.RADIUS + ground(e * (1 / er)) + 12.0
        if (er < floor) e = e * (floor / er)
        eye = e
        up = (t * cos(pitch) + fwd * sin(pitch)).norm()
    }

    fun orbit(dx: Double, dy: Double, width: Double, height: Double) {
        yaw += dx / width * PI
        pitch = (pitch + dy / height * PI * 0.5).coerceIn(MIN_PITCH, MAX_PITCH)
    }

    /**
     * How near and far the camera can go: the old game's range (4 to 30 of its units, starting at 10), scaled so the far end
     * shows the whole site. A bigger site lets you pull back a little further.
     */
    private val scale get() = siteRadius / Colony.SITE_M
    val minDist get() = MIN_DIST * scale
    val maxDist get() = MAX_DIST * scale
    val startDist get() = START_DIST * scale

    fun zoom(by: Double) { dist = (dist / by).coerceIn(minDist, maxDist) }

    companion object {
        const val MIN_DIST = 150.0
        const val MAX_DIST = 1_120.0
        const val START_DIST = 560.0
        val MIN_PITCH = Math.toRadians(9.0)
        val MAX_PITCH = Math.toRadians(80.0)
        val START_PITCH = Math.toRadians(38.0)
    }
}

/** An animated flight between two camera placements (eye, look-at point, up), arcing out and back for long ones. */
class CamFlight(
    private val e0: V3, private val l0: V3, private val u0: V3,
    private val e1: V3, private val l1: V3, private val u1: V3,
    val t0: Long, val seconds: Double, val to: PlanetRenderer.Mode,
) {
    fun at(s: Double): Triple<V3, V3, V3> {
        val R = MoonTerrain.RADIUS
        val a0 = max(1.0, e0.length() - R)
        val a1 = max(1.0, e1.length() - R)
        val d0 = e0.norm()
        val d1 = e1.norm()
        val ang = kotlin.math.acos(d0.dot(d1).coerceIn(-1.0, 1.0))
        val dir = if (ang < 1e-6) d0 else (d0 * (sin((1 - s) * ang) / sin(ang)) + d1 * (sin(s * ang) / sin(ang))).norm()
        // altitude: smooth in log space, lifted a little mid-way on long flights
        val lift = ang * R * 0.25 * sin(PI * s)
        val alt = exp(ln(a0) + (ln(a1) - ln(a0)) * s) + lift
        val eye = dir * (R + alt)
        val look = l0 + (l1 - l0) * s
        val up = (u0 * (1 - s) + u1 * s).let { if (it.length() < 1e-6) u1 else it.norm() }
        return Triple(eye, look, up)
    }
}
