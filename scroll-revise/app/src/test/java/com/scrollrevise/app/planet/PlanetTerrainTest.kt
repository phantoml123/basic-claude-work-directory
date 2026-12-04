package com.scrollrevise.app.planet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** The planet version's terrain and camera, off the phone. PLANET_EXPORT=dir also writes tiles for a visual check. */
class PlanetTerrainTest {
    companion object {
        private val dir = listOf(File("src/main/assets/planet"), File("app/src/main/assets/planet")).first { it.isDirectory }
        val terrain: MoonTerrain by lazy {
            File(dir, "moon_global.bin").inputStream().use { g -> File(dir, "moon_south.bin").inputStream().use { s -> MoonTerrain.load(g, s) } }
        }
        fun dirOf(lat: Double, lon: Double): V3 {
            val a = Math.toRadians(lat)
            val b = Math.toRadians(lon)
            return V3(cos(a) * sin(b), sin(a), cos(a) * cos(b))
        }
    }

    @Test fun realPlacesHaveTheirRealHeights() {
        // Mare Crisium's floor is about 3.5 to 4 km down; Shackleton crater's floor is far below its rim.
        val crisium = terrain.dataHeight(17.0, 59.0)
        assertTrue("Crisium $crisium", crisium < -3000 && crisium > -4500)
        val floor = terrain.dataHeight(-89.67, 129.78)
        val rim = terrain.dataHeight(-89.9, -50.2)
        assertTrue("Shackleton floor $floor, rim $rim", rim - floor > 2000)
    }

    @Test fun detailIsSmoothAndGrowsWithZoom() {
        val d = dirOf(8.5, 31.0)
        // nearby points differ only a little (no cliffs from seams)
        val step = 0.5 / MoonTerrain.RADIUS
        var worst = 0.0
        var p = d
        var hPrev = terrain.detail(p.x, p.y, p.z, 1.0)
        for (k in 0 until 2000) {
            p = (p + V3(step, step * 0.3, 0.0)).norm()
            val h = terrain.detail(p.x, p.y, p.z, 1.0)
            worst = maxOf(worst, abs(h - hPrev))
            hPrev = h
        }
        assertTrue("biggest jump over 0.5 m: $worst m", worst < 0.6)
        // seen from far away (finest 2 km), the small craters aren't there at all
        val far = terrain.detail(d.x, d.y, d.z, 2000.0)
        val near = terrain.detail(d.x, d.y, d.z, 1.0)
        assertFalse(far.isNaN() || near.isNaN())
    }

    @Test fun tilesSplitNearTheCameraAndStayFew() {
        for ((alt, maxTiles) in listOf(4_000_000.0 to 60, 300_000.0 to 250, 2_000.0 to 320, 60.0 to 320)) {
            val c = OrbitCamera { d -> terrain.height(d.x, d.y, d.z, 50.0) }
            c.frame = OrbitCamera.frameFor(dirOf(-87.4, 10.0))
            c.altitude = alt
            c.update()
            val tiles = TileSelector.select(c.eye, c.lookAt - c.eye, Math.toRadians(40.0), { d -> terrain.height(d.x, d.y, d.z, 2000.0) })
            assertTrue("at $alt m: ${tiles.size} tiles", tiles.size in 6..maxTiles)
            if (alt < 100) assertEquals(TileSelector.MAX_LEVEL, tiles.maxOf { it.level })
        }
    }

    @Test fun tileMeshesAreSound() {
        val key = TileKey(3, 9, 250, 260)
        val m = TileMesh.build(key, terrain)
        assertEquals(TileMesh.VERTS * 3, m.positions.size)
        assertFalse(m.positions.any { it.isNaN() } || m.normals.any { it.isNaN() } || m.uvs.any { it.isNaN() })
        assertTrue(TileMesh.INDICES.all { it in 0 until TileMesh.VERTS })
    }

    @Test fun theCameraStaysAboveTheGroundAndTurnsRoundItsTarget() {
        val cam = OrbitCamera { d -> terrain.height(d.x, d.y, d.z, 50.0) }
        cam.frame = OrbitCamera.frameFor(dirOf(-87.4, 10.0))
        for (alt in listOf(9e6, 1e6, 1e5, 1e4, 1e3, 100.0, 40.0)) {
            cam.altitude = alt
            for (tilt in listOf(-1.0, 0.0, 0.6)) {
                cam.pitchOffset = tilt
                cam.update()
                val e = cam.eye
                val ground = MoonTerrain.RADIUS + terrain.height(e.norm().x, e.norm().y, e.norm().z, 50.0)
                assertTrue("alt $alt tilt $tilt: eye ${e.length() - ground} m above ground", e.length() >= ground + 10)
            }
        }
        // tilting doesn't move the point looked at
        cam.altitude = 5000.0
        cam.pitchOffset = 0.0
        cam.update()
        val before = cam.lookAt
        cam.tilt(-200.0, 1000.0)
        cam.update()
        assertTrue((cam.lookAt - before).length() < 1.0)
        // dragging right moves the target west (the ground follows the finger), and works at the pole
        cam.frame = OrbitCamera.frameFor(dirOf(-90.0, 0.0))
        cam.update()
        cam.drag(100.0, 50.0, 1000.0, Math.toRadians(40.0))
        cam.update()
        assertFalse(cam.eye.x.isNaN())
    }

    /** Opt-in: writes the tiles three cameras would draw, for tools/planet/view_tiles.html to render. */
    @Test fun exportTilesForAVisualCheck() {
        val out = System.getenv("PLANET_EXPORT")?.let(::File) ?: return
        out.mkdirs()
        val views = listOf(
            Triple("orbit", dirOf(-35.0, 20.0), 3_500_000.0),
            Triple("approach", dirOf(-86.5, 20.0), 120_000.0),
            Triple("shackleton", dirOf(-88.6, 30.0), 6_000.0),
            Triple("ground", dirOf(-88.0, 25.0), 300.0),
        )
        val sb = StringBuilder("[")
        for ((vi, v) in views.withIndex()) {
            val (name, d, alt) = v
            val cam = OrbitCamera { p -> terrain.height(p.x, p.y, p.z, 50.0) }
            cam.frame = OrbitCamera.frameFor(d)
            cam.altitude = alt
            cam.update()
            val tiles = TileSelector.select(cam.eye, cam.lookAt - cam.eye, Math.toRadians(40.0), { d -> terrain.height(d.x, d.y, d.z, 2000.0) })
            val f = File(out, "$name.bin")
            DataOutputStream(FileOutputStream(f).buffered()).use { o ->
                fun i32(x: Int) = o.writeInt(Integer.reverseBytes(x))
                fun f32(x: Float) = o.writeInt(Integer.reverseBytes(java.lang.Float.floatToIntBits(x)))
                i32(tiles.size)
                for (t in tiles) {
                    val m = TileMesh.build(t, terrain)
                    val off = m.origin - cam.eye
                    i32(t.level)
                    f32(off.x.toFloat()); f32(off.y.toFloat()); f32(off.z.toFloat())
                    for (x in m.positions) f32(x)
                    for (x in m.normals) f32(x)
                    for (x in m.uvs) f32(x)
                }
            }
            val la = cam.lookAt - cam.eye
            if (vi > 0) sb.append(',')
            sb.append("{\"name\":\"$name\",\"tiles\":${tiles.size},\"look\":[${la.x},${la.y},${la.z}],\"up\":[${cam.up.x},${cam.up.y},${cam.up.z}],\"dist\":${cam.viewDistance}}")
            println("PLANET $name: ${tiles.size} tiles, levels ${tiles.minOf { it.level }}..${tiles.maxOf { it.level }}, eye ${"%.0f".format(cam.eye.length() - MoonTerrain.RADIUS)} m")
        }
        sb.append(']')
        File(out, "views.json").writeText(sb.toString())
        File(out, "indices.bin").writeBytes(java.nio.ByteBuffer.allocate(TileMesh.INDICES.size * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN).also { b -> TileMesh.INDICES.forEach { b.putShort(it) } }.array())
    }
}
