package com.scrollrevise.app.detect

import org.junit.Assert.assertEquals
import org.junit.Test

class SwipeCounterTest {
    private val page = 2000
    private var clock = 0L

    /** Burst ends a couple of seconds after the previous one, like separate real swipes. */
    private fun SwipeCounter.end(): Int {
        clock += 2000
        return onBurstEnd(page, clock)
    }

    /** Simulates one swipe gesture: a series of (from, to) scroll events, then the pause. */
    private fun SwipeCounter.swipe(vararg positions: Pair<Int, Int>): Int {
        for ((f, t) in positions) onScroll(f, t, null, null)
        return end()
    }

    @Test fun countsEachSwipeToANewVideo() {
        val c = SwipeCounter()
        assertEquals(1, c.swipe(0 to 1, 0 to 1, 1 to 1)) // first swipe after opening Shorts
        assertEquals(1, c.swipe(1 to 2, 1 to 2, 2 to 2))
        assertEquals(1, c.swipe(2 to 3, 3 to 3))
    }

    @Test fun snapBackDoesNotCount() {
        val c = SwipeCounter()
        c.swipe(3 to 3)
        assertEquals(0, c.swipe(3 to 4, 3 to 4, 3 to 3))
    }

    @Test fun swipingBackUpCountsToo() {
        val c = SwipeCounter()
        c.swipe(5 to 5)
        assertEquals(1, c.swipe(4 to 5, 4 to 5, 4 to 4))
    }

    @Test fun holdingMidSwipeWaitsForItToSettle() {
        val c = SwipeCounter()
        c.swipe(3 to 3)
        assertEquals(0, c.swipe(3 to 4)) // finger still down, both visible
        assertEquals(1, c.swipe(3 to 4, 4 to 4))
    }

    @Test fun peekingLayoutUsesFirstVisible() {
        val c = SwipeCounter()
        assertEquals(1, c.swipe(0 to 1))
        assertEquals(1, c.swipe(1 to 2))
        assertEquals(0, c.swipe(1 to 2))
    }

    @Test fun fallsBackToScrollDistance() {
        val c = SwipeCounter()
        repeat(5) { c.onScroll(-1, -1, 0, 400) }
        assertEquals(1, c.end())
        c.onScroll(-1, -1, 0, 40)
        assertEquals("a single small nudge", 0, c.end())
    }

    /** YouTube 21.41 / Android 16 (log from a Galaxy S24 Ultra): moves, then jumps back, net 0. */
    @Test fun viewThatResetsAfterEachSwipeStillCounts() {
        val c = SwipeCounter()
        repeat(5) {
            c.onScroll(-1, -1, 0, 900); c.onScroll(-1, -1, 0, 1100); c.onScroll(-1, -1, 0, -2000)
            assertEquals(1, c.end())
        }
    }

    @Test fun noInformationCountsEveryBurst() {
        val c = SwipeCounter()
        c.onScroll(-1, -1, null, null)
        assertEquals(1, c.end())
        assertEquals("no scroll since", 0, c.end())
    }

    /** What YouTube Shorts actually sends on a Galaxy S24 Ultra / Android 16: no positions, 0 distance. */
    @Test fun zeroDistanceMeansNoInformation() {
        val c = SwipeCounter()
        repeat(3) {
            c.onScroll(-1, -1, 0, 0); c.onScroll(-1, -1, 0, 0); c.onScroll(-1, -1, 0, 0)
            assertEquals(1, c.end())
        }
    }

    @Test fun oneSlowSwipeSplitIntoTwoBurstsCountsOnce() {
        val c = SwipeCounter()
        c.onScroll(-1, -1, 0, 0)
        assertEquals(1, c.onBurstEnd(page, 10_000))
        c.onScroll(-1, -1, 0, 0)
        assertEquals(0, c.onBurstEnd(page, 10_400))
        c.onScroll(-1, -1, 0, 0)
        assertEquals("next real swipe", 1, c.onBurstEnd(page, 11_500))
    }

    @Test fun tailEventRightAfterASwipeIsNotASecondSwipe() {
        val c = SwipeCounter()
        repeat(3) { c.onScroll(-1, -1, 0, 0) }
        assertEquals(1, c.onBurstEnd(page, 50_000))
        c.onScroll(-1, -1, 0, 270)
        assertEquals(0, c.onBurstEnd(page, 50_300))
    }

    @Test fun sidewaysScrollsDontCount() {
        val c = SwipeCounter()
        repeat(4) { c.onScroll(-1, -1, 300, 5) }
        assertEquals(0, c.end())
        c.onScroll(2, 2, 0, 0); c.end()
        c.onScroll(3, 3, 400, 0)
        assertEquals("indices change but it moved sideways", 0, c.end())
    }
}
