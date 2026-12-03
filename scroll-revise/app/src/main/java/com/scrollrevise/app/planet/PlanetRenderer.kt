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
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Draws the Moon from orbit down to the ground (docs/planet/01-globe-camera-terrain.md).
 *
 * Each frame the [TileSelector] picks the tiles the camera needs; missing ones are built on background threads
 * ([TileMesh.build]) and uploaded a few a frame. Until a tile is ready its nearest ready parent is drawn instead
 * (or, zooming out, the children that were already there), so the ground never has holes. Everything is drawn
 * relative to the camera (the camera sits at the origin and each tile is moved by its centre minus the eye, worked
 * out in double precision), so nothing shakes a few metres from the ground on a 1,737 km Moon.
 *
 * The terrain material is compiled on the phone the first time and kept in the app's files. It lights the ground
 * from the real data's slopes and adds fine bumps from a tileable noise near the camera, faded out with distance.
 */
class PlanetRenderer(private val context: Context, private val surfaceView: SurfaceView) {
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

    /** Set once the Moon's data and the material are loaded. */
    var terrain: MoonTerrain? = null; private set
    var camera: OrbitCamera? = null; private set
    var status = "Loading the Moon…"; private set
    private var material: Material? = null
    private var colour: Texture? = null
    private var noise: Texture? = null
    private var indices: IndexBuffer? = null

    private class Gpu(val key: TileKey, val origin: V3, val entity: Int, val vb: VertexBuffer, val mi: MaterialInstance) {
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

    /** What the screen shows: for the overlay. */
    var tilesShown = 0; private set
    var fps = 0.0; private set
    private var lastFrameNanos = 0L

    /** The Sun's direction (planet space): low over the south pole, as it really is there. */
    var sun = V3(sin(Math.toRadians(35.0)), sin(Math.toRadians(-1.2)), cos(Math.toRadians(35.0))).norm()

    // a smooth flight to somewhere: start/end frame and altitude, start time and length
    private var flight: Flight? = null
    private class Flight(val q0: Quat, val q1: Quat, val a0: Double, val a1: Double, val lift: Double, val t0: Long, val dur: Double)

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running || destroyed) return
            choreographer.postFrameCallback(this)
            try {
                frame(frameTimeNanos)
            } catch (e: Throwable) {
                // a test screen: show what went wrong rather than crash the app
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
        load()
    }

    // ------------------------------------------------------------------------------------------------------------
    // Loading

    private fun load() {
        val api = if (engine.backend == Engine.Backend.VULKAN) MaterialBuilder.TargetApi.VULKAN else MaterialBuilder.TargetApi.OPENGL
        thread(name = "planet-load") {
            try {
                val t = context.assets.open("planet/moon_global.bin").use { g ->
                    context.assets.open("planet/moon_south.bin").use { s -> MoonTerrain.load(g, s) }
                }
                status = "Preparing the ground…"
                val pkg = compileMaterial(api)
                val bmp = context.assets.open("planet/moon_color.jpg").use { BitmapFactory.decodeStream(it) }
                val raw = context.assets.open("game/venus_noise.bin").use { it.readBytes() }
                // the coarsest tiles first, so there's always something to draw
                val roots = ArrayList<TileMesh>()
                for (f in 0 until 6) {
                    val k0 = TileKey(f, 0, 0, 0)
                    roots += TileMesh.build(k0, t)
                    for (c in k0.children()) roots += TileMesh.build(c, t)
                }
                surfaceView.post {
                    if (destroyed) return@post
                    try {
                        finishLoading(t, pkg, bmp, raw)
                        roots.forEach(::upload)
                        status = ""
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

    private fun compileMaterial(api: MaterialBuilder.TargetApi): ByteArray {
        val file = File(context.filesDir, "planet_ground_${Integer.toHexString((VERTEX + FRAGMENT).hashCode())}.filamat")
        if (file.exists()) return file.readBytes()
        try {
            MaterialBuilder.init()
            val pkg = MaterialBuilder()
                .name("planet_ground")
                .require(MaterialBuilder.VertexAttribute.UV0)
                .require(MaterialBuilder.VertexAttribute.CUSTOM0)
                .variable(MaterialBuilder.Variable.CUSTOM0, "normalP")
                .variable(MaterialBuilder.Variable.CUSTOM1, "detailP")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT3, "sunDir")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT3, "sunColor")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT3, "originMod")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT, "bump")
                .samplerParameter(MaterialBuilder.SamplerType.SAMPLER_2D, MaterialBuilder.SamplerFormat.FLOAT,
                    MaterialBuilder.ParameterPrecision.DEFAULT, "colour")
                .samplerParameter(MaterialBuilder.SamplerType.SAMPLER_3D, MaterialBuilder.SamplerFormat.FLOAT,
                    MaterialBuilder.ParameterPrecision.DEFAULT, "noise")
                .shading(MaterialBuilder.Shading.UNLIT)
                .culling(MaterialBuilder.CullingMode.BACK)
                .flipUV(false)
                .materialVertex(VERTEX)
                .material(FRAGMENT)
                .platform(MaterialBuilder.Platform.MOBILE)
                .targetApi(api)
                .optimization(MaterialBuilder.Optimization.PERFORMANCE)
                .build()
            check(pkg.isValid) { "the ground material didn't compile" }
            val buf = pkg.buffer
            val bytes = ByteArray(buf.remaining())
            buf.get(bytes)
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeBytes(bytes)
            tmp.renameTo(file)
            return bytes
        } finally {
            runCatching { MaterialBuilder.shutdown() }
        }
    }

    private fun finishLoading(t: MoonTerrain, pkg: ByteArray, bmp: android.graphics.Bitmap, raw: ByteArray) {
        val payload = ByteBuffer.allocateDirect(pkg.size).order(ByteOrder.nativeOrder()).put(pkg)
        payload.flip()
        val m = Material.Builder().payload(payload, payload.remaining()).build(engine)
        val levels = 1 + (ln(max(bmp.width, bmp.height).toDouble()) / ln(2.0)).toInt()
        // (Filament only makes the smaller copies of a texture that's marked for it.)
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
        material = m
        colour = tex
        noise = n
        indices = ib
        terrain = t
        val cam = OrbitCamera { d -> t.height(d.x, d.y, d.z, 50.0) }
        cam.frame = OrbitCamera.frameFor(dirOf(-35.0, 20.0))
        cam.altitude = 3_800_000.0
        camera = cam
    }

    // ------------------------------------------------------------------------------------------------------------
    // Tiles

    private fun upload(m: TileMesh) {
        pending.remove(m.key)
        if (gpu.containsKey(m.key) || destroyed) return
        val mat = material ?: return
        val ib = indices ?: return
        val vb = VertexBuffer.Builder().vertexCount(m.vertexCount).bufferCount(3)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.UV0, 1, VertexBuffer.AttributeType.FLOAT2, 0, 8)
            .attribute(VertexBuffer.VertexAttribute.CUSTOM0, 2, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .build(engine)
        vb.setBufferAt(engine, 0, direct(m.positions))
        vb.setBufferAt(engine, 1, direct(m.uvs))
        vb.setBufferAt(engine, 2, direct(m.normals))
        val mi = mat.createInstance()
        val sampler = TextureSampler(TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.REPEAT)
        sampler.anisotropy = 4f
        mi.setParameter("colour", colour!!, sampler)
        mi.setParameter("noise", noise!!, TextureSampler(TextureSampler.MinFilter.LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.REPEAT))
        mi.setParameter("sunDir", sun.x.toFloat(), sun.y.toFloat(), sun.z.toFloat())
        mi.setParameter("sunColor", 2.4f, 2.36f, 2.3f)
        mi.setParameter("bump", 1f)
        fun wrap(a: Double) = (a - floor(a / PERIOD) * PERIOD).toFloat()
        mi.setParameter("originMod", wrap(m.origin.x), wrap(m.origin.y), wrap(m.origin.z))
        val e = EntityManager.get().create()
        val cx = (m.min[0] + m.max[0]) / 2
        val cy = (m.min[1] + m.max[1]) / 2
        val cz = (m.min[2] + m.max[2]) / 2
        RenderableManager.Builder(1)
            .boundingBox(Box(cx, cy, cz, (m.max[0] - m.min[0]) / 2 + 1f, (m.max[1] - m.min[1]) / 2 + 1f, (m.max[2] - m.min[2]) / 2 + 1f))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib, 0, TileMesh.INDICES.size)
            .material(0, mi)
            .castShadows(false)
            .receiveShadows(false)
            .build(engine, e)
        engine.transformManager.create(e)
        gpu[m.key] = Gpu(m.key, m.origin, e, vb, mi)
    }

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

    private fun updateTiles(cam: OrbitCamera, t: MoonTerrain) {
        val aspect = width.toDouble() / height
        val halfDiag = atan(tan(Math.toRadians(FOV / 2)) * sqrt(1 + aspect * aspect))
        val keys = TileSelector.select(cam.eye, cam.lookAt - cam.eye, halfDiag, { d -> t.height(d.x, d.y, d.z, 2000.0) })
        wanted = keys.toHashSet()
        // what to draw: each tile, or its nearest ready parent, or (zooming out) what was there before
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
        // ask for the missing ones, coarsest first
        missing.sortBy { it.level }
        for (k in missing) {
            if (pending.size >= MAX_PENDING) break
            if (!pending.add(k)) continue
            pool.execute {
                if (destroyed || k !in wanted) { pending.remove(k); return@execute }
                try { built.add(TileMesh.build(k, t)) } catch (e: Throwable) { pending.remove(k); Log.w(TAG, "tile $k", e) }
            }
        }
        // upload a few finished ones
        var n = 0
        while (n < UPLOADS_PER_FRAME) {
            val m = built.poll() ?: break
            upload(m)
            n++
        }
        // put the right ones in the scene, each moved relative to the eye
        val tm = engine.transformManager
        val eye = cam.eye
        val mat = FloatArray(16).also { it[0] = 1f; it[5] = 1f; it[10] = 1f; it[15] = 1f }
        for (k in show) {
            val g = gpu[k] ?: continue
            g.lastUsed = frameNo
            val o = g.origin - eye
            mat[12] = o.x.toFloat(); mat[13] = o.y.toFloat(); mat[14] = o.z.toFloat()
            tm.setTransform(tm.getInstance(g.entity), mat)
            if (!g.inScene) { scene.addEntity(g.entity); g.inScene = true }
        }
        for (g in gpu.values) if (g.inScene && g.key !in show) { scene.removeEntity(g.entity); g.inScene = false }
        lastShown = show
        tilesShown = show.size
        // forget the longest-unused tiles when there are too many
        if (gpu.size > MAX_TILES) {
            val old = gpu.values.filter { !it.inScene }.sortedBy { it.lastUsed }.take(gpu.size - MAX_TILES)
            for (g in old) { gpu.remove(g.key); drop(g) }
        }
    }

    private fun placeCamera(cam: OrbitCamera) {
        val look = (cam.lookAt - cam.eye).norm()
        val up = cam.up
        fcam.lookAt(0.0, 0.0, 0.0, look.x, look.y, look.z, up.x, up.y, up.z)
        val r = cam.eye.length()
        val ground = MoonTerrain.RADIUS + (terrain?.height(cam.eye.x / r, cam.eye.y / r, cam.eye.z / r, 200.0) ?: 0.0)
        val above = max(1.0, r - ground)
        val near = (above * 0.15).coerceIn(0.3, 20_000.0)
        val R = MoonTerrain.RADIUS
        val horizon = sqrt(max(0.0, r * r - R * R)) + sqrt((R + 11_000.0) * (R + 11_000.0) - R * R)
        val far = max(horizon, cam.viewDistance * 2) + 1000.0
        fcam.setProjection(FOV, width.toDouble() / height, near, far, Camera.Fov.VERTICAL)
    }

    // ------------------------------------------------------------------------------------------------------------
    // Frames, touch and flights

    private fun frame(frameTimeNanos: Long) {
        frameNo++
        if (lastFrameNanos != 0L) {
            val dt = (frameTimeNanos - lastFrameNanos) / 1e9
            if (dt > 0) fps = fps * 0.9 + (1 / dt) * 0.1
        }
        lastFrameNanos = frameTimeNanos
        val t = terrain
        val cam = camera
        if (t != null && cam != null) {
            fly(cam, frameTimeNanos)
            cam.update()
            updateTiles(cam, t)
            placeCamera(cam)
        }
        val sc = swapChain ?: return
        if (renderer.beginFrame(sc, frameTimeNanos)) {
            renderer.render(view)
            renderer.endFrame()
        }
    }

    private fun fly(cam: OrbitCamera, now: Long) {
        val f = flight ?: return
        val x = ((now - f.t0) / 1e9 / f.dur).coerceIn(0.0, 1.0)
        val s = x * x * (3 - 2 * x)
        cam.frame = Quat.slerp(f.q0, f.q1, s)
        cam.altitude = exp(ln(f.a0) + (ln(f.a1) - ln(f.a0)) * s + f.lift * sin(PI * s))
        if (x >= 1.0) flight = null
    }

    /** Fly smoothly to look at [lat], [lon] from [altitude] metres up. */
    fun flyTo(lat: Double, lon: Double, altitude: Double, seconds: Double = 4.0) {
        val cam = camera ?: return
        val q1 = OrbitCamera.frameFor(dirOf(lat, lon))
        val ang = kotlin.math.acos(cam.target.dot(dirOf(lat, lon)).coerceIn(-1.0, 1.0))
        val top = ang * MoonTerrain.RADIUS * 0.7
        val lift = max(0.0, ln(max(1.0, top / max(cam.altitude, altitude))))
        flight = Flight(cam.frame, q1, cam.altitude, altitude, lift, System.nanoTime(), seconds)
    }

    fun stopFlight() { flight = null }
    fun drag(dx: Float, dy: Float) { stopFlight(); camera?.drag(dx.toDouble(), dy.toDouble(), height.toDouble(), Math.toRadians(FOV)) }
    fun pinch(scale: Float) { stopFlight(); camera?.pinch(scale.toDouble(), null) }
    fun tilt(dy: Float) { stopFlight(); camera?.tilt(dy.toDouble(), height.toDouble()) }
    fun twist(angle: Float) { stopFlight(); camera?.twist(angle.toDouble()) }
    fun faceNorth() { camera?.faceNorth() }

    /** This frame's camera, for drawing on top of the globe (null until the Moon has loaded). */
    fun view(): GlobeView? = camera?.let { GlobeView.of(it, width.toFloat(), height.toFloat()) }

    /** Where the camera is looking, for the overlay: latitude, longitude, altitude. */
    fun where(): Triple<Double, Double, Double>? {
        val cam = camera ?: return null
        val (lat, lon) = CubeSphere.latLon(cam.target)
        return Triple(lat, lon, cam.altitude)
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

    /** Free everything (material instances before the material, the engine last). */
    fun destroy() {
        if (destroyed) return
        pause()
        destroyed = true
        pool.shutdownNow()
        uiHelper.detach()
        for (g in gpu.values) drop(g)
        gpu.clear()
        indices?.let { engine.destroyIndexBuffer(it) }
        material?.let { engine.destroyMaterial(it) }
        colour?.let { engine.destroyTexture(it) }
        noise?.let { engine.destroyTexture(it) }
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(camEntity)
        EntityManager.get().destroy(camEntity)
        engine.destroy()
    }

    companion object {
        init {
            // load Filament's native libraries before the first Engine is made (as WorldRenderer does)
            Utils.init()
        }

        private const val TAG = "PlanetRenderer"
        const val FOV = 45.0
        private const val NOISE = 128
        /** Fine detail repeats every PERIOD metres (a multiple of every detail size, so tiles join up). */
        private const val PERIOD = 64.0
        private const val MAX_PENDING = 8
        private const val UPLOADS_PER_FRAME = 6
        private const val MAX_TILES = 900

        fun dirOf(lat: Double, lon: Double): V3 {
            val a = Math.toRadians(lat)
            val b = Math.toRadians(lon)
            return V3(cos(a) * sin(b), sin(a), cos(a) * cos(b))
        }

        private val VERTEX = """
            void materialVertex(inout MaterialVertexInputs material) {
                material.normalP = vec4(getCustom0().xyz, 0.0);
                material.detailP = vec4(getPosition().xyz + materialParams.originMod, 0.0);
            }
        """.trimIndent()

        /**
         * Lighting for airless dusty ground: part Lambert, part Lommel-Seeliger (the Moon's flat, bright look),
         * with bumps from four sizes of tileable noise (8 m down to 12 cm) wherever they're big enough on screen.
         * The bumps tilt the normal using screen-space derivatives, so no tangents are needed.
         */
        private val FRAGMENT = """
            void material(inout MaterialInputs material) {
                prepareMaterial(material);
                vec3 n = normalize(variable_normalP.xyz);
                highp vec3 p = variable_detailP.xyz;
                float fw = max(length(fwidth(p)), 1e-4);
                float h = 0.0;
                float scale = 8.0;
                float amp = 0.5;
                for (int i = 0; i < 4; i++) {
                    float vis = 1.0 - smoothstep(scale * 0.04, scale * 0.2, fw);
                    h += vis * amp * (texture(materialParams_noise, p / scale).r - 0.5);
                    scale *= 0.25;
                    amp *= 0.3;
                }
                h *= materialParams.bump;
                vec3 dpdx = dFdx(p);
                vec3 dpdy = dFdy(p);
                float dhdx = dFdx(h);
                float dhdy = dFdy(h);
                vec3 r1 = cross(dpdy, n);
                vec3 r2 = cross(n, dpdx);
                float det = dot(dpdx, r1);
                vec3 grad = sign(det) * (dhdx * r1 + dhdy * r2);
                vec3 nb = normalize(abs(det) * n - grad);
                if (dot(nb, nb) < 0.5) nb = n;
                vec3 L = materialParams.sunDir;
                vec3 V = normalize(getWorldCameraPosition() - getWorldPosition());
                float mu0 = max(dot(nb, L), 0.0);
                float mu = max(dot(nb, V), 0.05);
                float lit = mix(mu0, 2.0 * mu0 / (mu0 + mu), 0.6);
                // the planet's own shadow: no light on the night side even where a slope faces the Sun
                lit *= smoothstep(-0.02, 0.03, dot(n, L));
                vec3 albedo = texture(materialParams_colour, getUV0()).rgb;
                albedo *= 0.9 + h * 0.6;
                material.baseColor = vec4(albedo * (materialParams.sunColor * lit + vec3(0.012, 0.014, 0.018)), 1.0);
            }
        """.trimIndent()
    }
}
