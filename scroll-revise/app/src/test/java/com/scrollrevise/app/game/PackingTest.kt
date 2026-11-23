package com.scrollrevise.app.game

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/**
 * The balance simulator places buildings by area ([GameEngine.areaPlacement]): check the share of the circle it allows
 * ([GameEngine.packing]) matches what real placement manages, filling circles with a random mix of the Moon's buildings.
 */
class PackingTest {
    @Test fun areaPlacementFillsTheCircleLikeRealPlacement() {
        val ids = Worlds.get("moon").buildings.filter { val t = MoonData.building(it); !t.isProject && !t.unique }
        val rnd = java.util.Random(7)
        for (radius in listOf(2.5, 3.5, 4.5, 5.5, 6.5)) {
            val fills = (1..5).map {
                val placed = mutableListOf<Placed>()
                var misses = 0
                var id = 1
                while (misses < 25) {
                    val t = MoonData.building(ids[rnd.nextInt(ids.size)])
                    val spot = Placement.freeSpot(t.shape, radius, placed, 0.0)
                    if (spot == null) { misses++; continue }
                    placed += Placed(id++, t.id, spot.first, spot.second)
                }
                placed.sumOf { it.shape.area } / (PI * radius * radius)
            }
            val real = fills.average()
            assertTrue("radius $radius: real placement fills $real, area placement allows ${GameEngine.packing(radius)}",
                kotlin.math.abs(real - GameEngine.packing(radius)) < 0.05)
        }
    }
}
