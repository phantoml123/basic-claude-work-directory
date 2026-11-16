package com.scrollrevise.app.detect

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class WatcherCountersTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test fun aCardComesEveryFewShorts() {
        val c = WatcherCounters(context)
        assertEquals(4, c.nextCardAfter(4, 0))
        assertFalse(c.countShort(4, 0, hasCards = true))
        assertFalse(c.countShort(4, 0, hasCards = true))
        assertEquals(2, c.cardIn(4, 0))
        assertFalse(c.countShort(4, 0, hasCards = true))
        assertTrue(c.countShort(4, 0, hasCards = true))
        assertEquals(0, c.videosSinceCard)
        assertEquals(4L, c.totalShorts)
        // No cards to show: keep counting, but no card.
        repeat(6) { assertFalse(c.countShort(4, 0, hasCards = false)) }
        assertEquals(10L, c.totalShorts)
    }

    @Test fun changingHowOftenRerollsTheGap() {
        val c = WatcherCounters(context)
        assertEquals(5, c.nextCardAfter(5, 0))
        assertEquals(9, c.nextCardAfter(9, 0))
    }

    @Test fun theOldNumbersComeAcross() {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
            .putLong("totalShorts", 42).putInt("videosSinceCard", 3).commit()
        val c = WatcherCounters(context)
        assertEquals(42L, c.totalShorts)
        assertEquals(3, c.videosSinceCard)
        c.reset()
        assertEquals(0L, WatcherCounters(context).totalShorts) // and a reset doesn't bring them back
    }

    @Test fun theStatusReachesTheApp() {
        WatcherStatus.started(context)
        WatcherStatus.heard(context, scroll = true)
        WatcherStatus.swipe(context, "pager → COUNTED #1", counted = true)
        val s = WatcherStatus.read(context)
        assertEquals(1, s.shorts)
        assertEquals("pager → COUNTED #1", s.lastSwipe)
        assertTrue(s.startedAt > 0)
    }
}
