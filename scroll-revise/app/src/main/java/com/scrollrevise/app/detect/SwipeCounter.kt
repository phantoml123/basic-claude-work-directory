package com.scrollrevise.app.detect

import kotlin.math.abs
import kotlin.math.max

/**
 * Turns the stream of "the Shorts pager scrolled" events into "you moved on to a new video".
 *
 * One swipe produces a burst of scroll events. The service feeds every event to [onScroll] and
 * calls [onBurstEnd] once the pager has been still for a moment.
 *
 * Evidence, best first:
 *  - item positions (RecyclerView pagers report which item is showing): exact, and a swipe that
 *    snaps back to the same video doesn't count;
 *  - scroll distance: a big net movement is a swipe;
 *  - otherwise, any real burst counts as one swipe. YouTube's Shorts player (reel_player_underlay,
 *    YouTube 21.41 / Android 16) reports no positions and movements that add up to 0, because it
 *    jumps back once the next Short has loaded. That looks the same as a snap-back, so here a
 *    snap-back may occasionally be counted. Missing real swipes would be worse.
 *
 * Without positions, bursts that end very close together are treated as one swipe, so one slow
 * swipe that arrives in two pieces isn't counted twice.
 */
class SwipeCounter {
    private var committedIndex: Int? = null
    private var sawSingleItemLayout = false
    private var lastCountWithoutPositionsAt = Long.MIN_VALUE / 2

    private var burstActive = false
    private var events = 0
    private var lastFrom = -1
    private var lastTo = -1
    private var netDeltaX = 0
    private var netDeltaY = 0
    private var maxExcursionY = 0
    private var hasDelta = false

    /** @param deltaX/deltaY pixels moved by this event, or null if unknown. */
    fun onScroll(fromIndex: Int, toIndex: Int, deltaX: Int?, deltaY: Int?) {
        burstActive = true
        events++
        lastFrom = fromIndex
        lastTo = toIndex
        netDeltaX += deltaX ?: 0
        netDeltaY += deltaY ?: 0
        maxExcursionY = max(maxExcursionY, abs(netDeltaY))
        // Some apps always report 0: that tells us nothing, so only trust deltas once one isn't 0.
        if ((deltaX ?: 0) != 0 || (deltaY ?: 0) != 0) hasDelta = true
    }

    /**
     * @param nowMs current time (any clock that only goes forward).
     * @return how many new videos were reached in this burst (0 or 1).
     */
    fun onBurstEnd(pageHeightPx: Int, nowMs: Long): Int {
        if (!burstActive) return 0
        val n = events
        val dx = netDeltaX
        val dy = netDeltaY
        val excursion = maxExcursionY
        val deltaKnown = hasDelta
        burstActive = false
        events = 0
        netDeltaX = 0
        netDeltaY = 0
        maxExcursionY = 0
        hasDelta = false

        // Sideways scroll (e.g. a row of buttons): not a swipe to the next Short.
        if (deltaKnown && abs(dx) > max(abs(dy), excursion)) return 0

        if (lastFrom >= 0 && lastTo >= 0) {
            val settled: Int
            if (lastFrom == lastTo) {
                sawSingleItemLayout = true
                settled = lastFrom
            } else if (sawSingleItemLayout) {
                // Normally exactly one video fills the screen, so two visible = finger still down
                // mid-swipe. Wait for it to settle.
                return 0
            } else {
                // Layout that always peeks the next item: the first visible one is "current".
                settled = lastFrom
            }
            val previous = committedIndex
            committedIndex = settled
            return if (previous == null || previous != settled) 1 else 0
        }

        val page = if (pageHeightPx > 0) pageHeightPx else 2000
        val looksLikeSwipe = when {
            !deltaKnown -> true                         // no information at all
            abs(dy) >= page * 0.3 -> true               // moved a good way
            n >= 2 -> true                              // several events, ended back near 0 (see above)
            else -> excursion >= page * 0.15            // a single event: only if it moved a fair way
        }
        if (!looksLikeSwipe) return 0
        if (nowMs - lastCountWithoutPositionsAt < MIN_GAP_WITHOUT_POSITIONS_MS) return 0
        lastCountWithoutPositionsAt = nowMs
        return 1
    }

    /** Forget which video we were on (e.g. after leaving and re-entering Shorts). */
    fun resetPosition() {
        committedIndex = null
    }

    private companion object {
        /** Bursts ending closer together than this are treated as one swipe (when there are no positions). */
        const val MIN_GAP_WITHOUT_POSITIONS_MS = 600L
    }
}
