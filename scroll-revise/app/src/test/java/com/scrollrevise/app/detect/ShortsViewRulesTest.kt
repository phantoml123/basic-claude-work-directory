package com.scrollrevise.app.detect

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortsViewRulesTest {
    private fun counts(own: String?, ancestors: List<String> = emptyList(), pct: Int = 84, lenient: Boolean = false) =
        ShortsViewRules.judge(own, ancestors, pct, lenient).counts

    @Test fun shortsPagerCounts() {
        assertTrue(counts("reel_player_underlay")) // YouTube 21.41, Galaxy S24 Ultra
        assertTrue(counts("reel_recycler", listOf("reel_watch_fragment_root")))
        assertTrue("unnamed list inside a ViewPager2 called reel_…", counts(null, listOf("reel_pager")))
        assertTrue(
            "generic parent names can't switch off the known pager",
            counts("reel_player_underlay", listOf("player_panel", "menu_container", "sheet_host")),
        )
    }

    @Test fun commentsAndPanelsNeverCount() {
        // Even full-height, even inside the Shorts player, even in lenient mode.
        for (lenient in listOf(false, true)) {
            assertFalse(counts("results", listOf("engagement_panel_content", "reel_watch_fragment_root"), 95, lenient))
            assertFalse(counts("reel_comments_list", pct = 90, lenient = lenient))
            assertFalse(counts("recycler_view", listOf("bottom_sheet_container"), 80, lenient))
            assertFalse(counts("description_list", pct = 75, lenient = lenient))
            assertFalse(counts("live_chat_item_list", pct = 80, lenient = lenient))
        }
    }

    @Test fun smallViewsDontCount() {
        assertFalse(counts("reel_player_underlay", pct = 40))
        assertFalse(counts("chip_bar", pct = 6, lenient = true))
    }

    @Test fun normalModeNeedsAShortsName() {
        assertFalse("home feed", counts("results", listOf("browse_fragment"), 85))
        assertFalse("shorts shelf on the home page", counts("reel_shelf_items", pct = 85))
        assertFalse("a Shorts-named grandparent isn't enough", counts("results", listOf("container", "reel_watch_fragment_root"), 85))
    }

    @Test fun lenientCountsOtherBigScrolls() {
        assertTrue(counts("results", listOf("browse_fragment"), 85, lenient = true))
        assertTrue(counts(null, emptyList(), 90, lenient = true))
    }
}
