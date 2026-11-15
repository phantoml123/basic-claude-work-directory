package com.scrollrevise.app.game.render

import android.content.Context
import android.util.Log
import com.google.android.filament.Box
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndexBuffer
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.Scene
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.VertexBuffer
import com.google.android.filament.filamat.MaterialBuilder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

/**
 * Venus's clouds: a real volume rather than meshes. A box covering the cloud band below the city is
 * drawn with a shader that marches each pixel's view ray through it, reading a block of tileable 3D
 * noise (assets/game/venus_noise.bin), and lights the cloud with the Sun and the sky. Wispy near the
 * top, thickening into a solid floor below; it drifts slowly with the wind. The city's lift envelope
 * and the sister cities' are solid, so the cloud wraps round them.
 *
 * The same march, with the same numbers, is in tools/models/venus_clouds.py (for the scene previews):
 * keep the two in step. The material is compiled on the phone the first time (in the background) and
 * kept in the app's files after that.
 */
class VenusClouds private constructor(
    private val engine: Engine,
    private val scene: Scene,
    private val material: Material,
    private val noise: Texture,
) {
    private val instance: MaterialInstance = material.createInstance()
    private val entity = EntityManager.get().create()
    private val vertices: VertexBuffer
    private val indices: IndexBuffer

    init {
        // A box over the band, its top just below the deck and inside the sky dome. Faces wind
        // anticlockwise seen from outside, so only the side facing the camera (the top) is drawn.
        val x = HALF
        val corners = floatArrayOf(
            -x, BOTTOM, -x, x, BOTTOM, -x, x, BOTTOM, x, -x, BOTTOM, x,
            -x, TOP, -x, x, TOP, -x, x, TOP, x, -x, TOP, x,
        )
        val faces = shortArrayOf(
            4, 7, 6, 4, 6, 5,   // top (+y)
            0, 1, 2, 0, 2, 3,   // bottom (-y)
            0, 4, 5, 0, 5, 1,   // -z
            3, 2, 6, 3, 6, 7,   // +z
            0, 3, 7, 0, 7, 4,   // -x
            1, 5, 6, 1, 6, 2,   // +x
        )
        vertices = VertexBuffer.Builder().bufferCount(1).vertexCount(8)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .build(engine)
        vertices.setBufferAt(engine, 0, ByteBuffer.allocateDirect(corners.size * 4).order(ByteOrder.nativeOrder())
            .also { b -> corners.forEach { b.putFloat(it) }; b.flip() })
        indices = IndexBuffer.Builder().indexCount(faces.size).bufferType(IndexBuffer.Builder.IndexType.USHORT).build(engine)
        indices.setBuffer(engine, ByteBuffer.allocateDirect(faces.size * 2).order(ByteOrder.nativeOrder())
            .also { b -> faces.forEach { b.putShort(it) }; b.flip() })
        instance.setParameter("cloudNoise", noise,
            TextureSampler(TextureSampler.MinFilter.LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.REPEAT))
        instance.setParameter("band", BOTTOM, TOP, 0f, 0f)
        instance.setParameter("envelopes", MaterialInstance.FloatElement.FLOAT4, ENVELOPES, 0, ENVELOPES.size / 4)
        RenderableManager.Builder(1)
            .boundingBox(Box(0f, (BOTTOM + TOP) / 2, 0f, HALF, (TOP - BOTTOM) / 2, HALF))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vertices, indices)
            .material(0, instance)
            .castShadows(false)
            .receiveShadows(false)
            .culling(false)
            .build(engine, entity)
        scene.addEntity(entity)
    }

    /**
     * Each frame: [sun] points towards the Sun (unit vector), [sunLight] is its light on the clouds and
     * [skyTop], [skyBottom] the soft light from above and below (all already scaled for the camera's
     * exposure), and [time] in seconds makes the clouds drift.
     */
    fun update(sun: FloatArray, sunLight: FloatArray, skyTop: FloatArray, skyBottom: FloatArray, time: Double) {
        instance.setParameter("sunDir", sun[0], sun[1], sun[2])
        instance.setParameter("sunColor", sunLight[0], sunLight[1], sunLight[2])
        instance.setParameter("ambTop", skyTop[0], skyTop[1], skyTop[2])
        instance.setParameter("ambBottom", skyBottom[0], skyBottom[1], skyBottom[2])
        instance.setParameter("band", BOTTOM, TOP, (time % 100_000.0).toFloat(), 0f)
    }

    fun destroy() {
        scene.removeEntity(entity)
        engine.destroyEntity(entity)
        EntityManager.get().destroy(entity)
        engine.destroyVertexBuffer(vertices)
        engine.destroyIndexBuffer(indices)
        engine.destroyMaterialInstance(instance)
        engine.destroyMaterial(material)
        engine.destroyTexture(noise)
    }

    companion object {
        private const val TAG = "VenusClouds"
        const val BOTTOM = -14f
        const val TOP = -1.6f
        /** Half the box's width: its corners stay inside the sky dome (radius 90). */
        const val HALF = 60f
        private const val NOISE_SIZE = 128
        /** The light from the sky on the clouds, times the sky's brightness: cream from above, gold from the cloud below. */
        val SKY_TOP = floatArrayOf(1.0f, 0.93f, 0.82f)
        val SKY_BOTTOM = floatArrayOf(1.0f, 0.86f, 0.68f)

        /**
         * The solid envelopes the cloud wraps round (x, y, z, radius; each is 0.36 times as tall as it is
         * wide): the city's own, then the four sister cities' (positions from tools/models/venus.py).
         */
        private val ENVELOPES: FloatArray = run {
            val out = mutableListOf(0f, -3.75f, 0f, 8.6f)
            for ((ang, dist, z, s) in listOf(
                floatArrayOf(28f, 44f, -0.4f, 0.45f), floatArrayOf(115f, 52f, 0.3f, 0.55f),
                floatArrayOf(205f, 38f, -0.9f, 0.32f), floatArrayOf(300f, 48f, -0.2f, 0.4f),
            )) {
                val a = Math.toRadians(ang.toDouble())
                // Blender (x, y, z) is the game's (x, z, -y).
                out += listOf((dist * Math.cos(a)).toFloat(), z - (3.1f + 0.35f) * s, (-dist * Math.sin(a)).toFloat(), 8.6f * s)
            }
            out.toFloatArray()
        }

        private val SHADER = """
            // Venus's clouds (keep in step with tools/models/venus_clouds.py).
            float noiseAt(highp vec3 uvw) {
                return texture(materialParams_cloudNoise, uvw).r;
            }

            float bandHeight(highp float y) {
                return clamp((y - materialParams.band.x) / (materialParams.band.y - materialParams.band.x), 0.0, 1.0);
            }

            // [near] (1 close by, 0 far away) fades out the fine wisps with distance, so far clouds don't shimmer.
            float cloudDensity(highp vec3 p, float near) {
                highp float time = materialParams.band.z;
                // The big picture: long banks stretched along the wind, their tops at different heights, with
                // thinner stretches and clearings between them.
                float bank = noiseAt(p * vec3(1.0 / 170.0, 1.0 / 90.0, 1.0 / 65.0) + vec3(0.37, 0.11, 0.73)
                    + vec3(0.35, 0.0, 0.12) * (time / 170.0));
                bank = smoothstep(0.3, 0.72, bank);
                highp float top = materialParams.band.y - 8.0 * (1.0 - bank);
                float h = clamp((p.y - materialParams.band.x) / (top - materialParams.band.x), 0.0, 1.0001);
                float n = noiseAt(p * (1.0 / 26.0) + vec3(0.35, 0.0, 0.12) * (time / 26.0));
                float dn = noiseAt(p * (1.0 / 7.0) + vec3(0.6, 0.0, -0.22) * (time / 7.0));
                n = n - 0.35 * (1.0 - dn) * h * near;
                float cover = mix(0.3, 0.64, h) + 0.3 * (0.5 - bank);
                float d = clamp((n - cover) / (1.0 - cover), 0.0, 1.0);
                d *= (1.0 - smoothstep(0.8, 1.0, h)) * step(h, 1.0);
                return d * mix(2.2, 0.9, h) + 1.2 * (1.0 - smoothstep(0.0, 0.12, h));
            }

            highp float hitEnvelope(highp vec3 eye, highp vec3 dir, highp vec4 e) {
                highp vec3 r = vec3(e.w, e.w * 0.36, e.w);
                highp vec3 q = (eye - e.xyz) / r;
                highp vec3 v = dir / r;
                highp float a = dot(v, v);
                highp float b = 2.0 * dot(q, v);
                highp float c = dot(q, q) - 1.0;
                highp float disc = b * b - 4.0 * a * c;
                if (disc < 0.0) return 1.0e9;
                highp float t = (-b - sqrt(disc)) / (2.0 * a);
                return t > 0.0 ? t : 1.0e9;
            }

            void material(inout MaterialInputs material) {
                prepareMaterial(material);
                highp vec3 rel = getWorldPosition() - getWorldCameraPosition();
                highp vec3 dir = normalize(rel);
                highp vec3 eye = getUserWorldPosition() - rel;
                highp float dy = abs(dir.y) < 1.0e-5 ? -1.0e-5 : dir.y;
                highp float ta = (materialParams.band.y - eye.y) / dy;
                highp float tb = (materialParams.band.x - eye.y) / dy;
                highp float t0 = max(min(ta, tb), 0.0);
                highp float tEnd = max(ta, tb);
                for (int k = 0; k < 5; k++) {
                    tEnd = min(tEnd, hitEnvelope(eye, dir, materialParams.envelopes[k]));
                }
                // Beyond 70 units into the cloud a ray just sees the far haze.
                bool capped = t0 + 70.0 < tEnd;
                highp float t1 = min(tEnd, t0 + 70.0);
                vec3 col = vec3(0.0);
                float trans = 1.0;
                if (t1 > t0) {
                    highp float jit = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453);
                    highp float span = t1 - t0;
                    vec3 sunDir = materialParams.sunDir;
                    float glow = 0.55 + 0.9 * pow(max(dot(dir, sunDir), 0.0), 8.0);
                    for (int i = 0; i < 32; i++) {
                        if (trans < 0.02) break;
                        float a0 = pow((float(i) + jit) / 32.0, 1.5);
                        float a1 = min(pow((float(i) + 1.0 + jit) / 32.0, 1.5), 1.0);
                        highp float t = t0 + span * a0;
                        highp float dt = span * (a1 - a0);
                        highp vec3 p = eye + dir * t;
                        float near = 1.0 - smoothstep(15.0, 45.0, t);
                        float rho = cloudDensity(p, near);
                        if (rho <= 0.001) continue;
                        float h = bandHeight(p.y);
                        // Sunlight dimmed by the cloud towards the Sun; light bouncing inside keeps the shade bright.
                        float od = cloudDensity(p + sunDir * 1.2, near) * 1.2 + cloudDensity(p + sunDir * 3.5, near) * 2.3;
                        float tsun = max(exp(-0.5 * od), 0.35 * exp(-0.12 * od));
                        vec3 amb = mix(materialParams.ambBottom, materialParams.ambTop, h);
                        vec3 albedo = mix(vec3(1.0, 0.84, 0.74), vec3(1.0, 0.98, 0.95), h);
                        float deep = 0.5 + 0.5 * smoothstep(0.0, 0.85, h);   // less light gets down into the deep cloud
                        vec3 light = albedo * (materialParams.sunColor * (tsun * glow) + amb) * deep;
                        float a = 1.0 - exp(-0.55 * rho * dt);
                        col += trans * a * light;
                        trans *= 1.0 - a;
                    }
                    if (capped) {
                        col += trans * vec3(1.0, 0.98, 0.95) * (materialParams.sunColor * 0.55 + materialParams.ambTop);
                        trans = 0.0;
                    }
                    // Fade out towards the edge of the box (just inside the sky dome).
                    highp vec3 entry = eye + dir * t0;
                    float fade = 1.0 - smoothstep(46.0, 59.0, length(entry.xz));
                    col *= fade;
                    trans = 1.0 - (1.0 - trans) * fade;
                }
                material.baseColor = vec4(col, 1.0 - trans);
            }
        """.trimIndent()

        private fun cacheFile(context: Context) = File(context.filesDir, "venus_clouds_${Integer.toHexString(SHADER.hashCode())}.filamat")

        @Volatile private var compiling = false

        /** Compile the material in the background if it isn't cached yet (it takes a moment, once). */
        fun prepare(context: Context, engine: Engine) {
            val file = cacheFile(context)
            if (file.exists() || compiling) return
            compiling = true
            val api = if (engine.backend == Engine.Backend.VULKAN) MaterialBuilder.TargetApi.VULKAN else MaterialBuilder.TargetApi.OPENGL
            thread(name = "venus-clouds") {
                try {
                    MaterialBuilder.init()
                    val pkg = MaterialBuilder()
                        .name("venus_clouds")
                        .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "band")
                        .uniformParameter(MaterialBuilder.UniformType.FLOAT3, "sunDir")
                        .uniformParameter(MaterialBuilder.UniformType.FLOAT3, "sunColor")
                        .uniformParameter(MaterialBuilder.UniformType.FLOAT3, "ambTop")
                        .uniformParameter(MaterialBuilder.UniformType.FLOAT3, "ambBottom")
                        .uniformParameterArray(MaterialBuilder.UniformType.FLOAT4, 5, "envelopes")
                        .samplerParameter(MaterialBuilder.SamplerType.SAMPLER_3D, MaterialBuilder.SamplerFormat.FLOAT,
                            MaterialBuilder.ParameterPrecision.DEFAULT, "cloudNoise")
                        .shading(MaterialBuilder.Shading.UNLIT)
                        .blending(MaterialBuilder.BlendingMode.TRANSPARENT)
                        .depthWrite(false)
                        .culling(MaterialBuilder.CullingMode.BACK)
                        .material(SHADER)
                        .platform(MaterialBuilder.Platform.MOBILE)
                        .targetApi(api)
                        .optimization(MaterialBuilder.Optimization.PERFORMANCE)
                        .build()
                    if (pkg.isValid) {
                        val buf = pkg.buffer
                        val bytes = ByteArray(buf.remaining())
                        buf.get(bytes)
                        val tmp = File(file.parentFile, file.name + ".tmp")
                        tmp.writeBytes(bytes)
                        tmp.renameTo(file)
                    } else {
                        Log.w(TAG, "The cloud material didn't compile")
                    }
                } catch (e: Throwable) {
                    Log.w(TAG, "Couldn't compile the cloud material", e)
                } finally {
                    runCatching { MaterialBuilder.shutdown() }
                }
            }
        }

        /** The clouds, once the material is ready (null until then, or if anything goes wrong: no clouds, no crash). */
        fun create(context: Context, engine: Engine, scene: Scene): VenusClouds? {
            val file = cacheFile(context)
            if (!file.exists()) {
                prepare(context, engine)
                return null
            }
            return try {
                val bytes = file.readBytes()
                val payload = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes)
                payload.flip()
                val material = Material.Builder().payload(payload, payload.remaining()).build(engine)
                val raw = context.assets.open("game/venus_noise.bin").use { it.readBytes() }
                val noise = Texture.Builder().width(NOISE_SIZE).height(NOISE_SIZE).depth(NOISE_SIZE).levels(1)
                    .sampler(Texture.Sampler.SAMPLER_3D).format(Texture.InternalFormat.R8).build(engine)
                val data = ByteBuffer.allocateDirect(raw.size).put(raw)
                data.flip()
                noise.setImage(engine, 0, 0, 0, 0, NOISE_SIZE, NOISE_SIZE, NOISE_SIZE,
                    Texture.PixelBufferDescriptor(data, Texture.Format.R, Texture.Type.UBYTE))
                VenusClouds(engine, scene, material, noise)
            } catch (e: Throwable) {
                Log.w(TAG, "Couldn't make the clouds", e)
                file.delete()
                null
            }
        }
    }
}
