package com.scrollrevise.app.game.ui

import com.scrollrevise.app.game.MoonData
import org.junit.Assert.assertTrue
import org.junit.Test

class ThumbsTest {
    /** The release build drops pictures nothing names, so every building's picture has to be in the table. */
    @Test fun everyBuildingHasItsPicture() {
        val missing = MoonData.buildings.map { it.id }.filter { buildingThumb(it) == null }
        assertTrue("no picture for $missing", missing.isEmpty())
    }
}
