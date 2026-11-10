package com.scrollrevise.app.detect

import kotlin.math.abs

/**
 * Turns the stream of "the Shorts pager scrolled" events into "you moved on to a new video".
 *
 * One swipe produces a burst of scroll events. The service feeds every event to [onScroll] and
 * calls [onBurstEnd] once the pager has been still for a moment. We then decide whether the
 * pager actually landed on a different video (a half-swipe that snaps back doesn't count).
 *
 * Three levels of evidence, best first:
 *  - item positions (RecyclerView pagers report the first/last visible item),
 *  - scroll distance (Android 9+ reports how far each scroll moved),
 *  - nothing at all: assume every burst is one swipe. (YouTube's Shorts player on Samsung/Android 16
 *    does this: scroll events with no positions and a distance of 0.)
 */
class SwipeCounter {
    private var committedIndex: Int? = null
    private var sawSingleItemLayout = false

    private var burstActive = false
    private var lastFrom = -1
    private var lastTo = -1
    private var netDeltaX = 0
    private var netDeltaY = 0
    private var hasDelta = false

    private var lastBlindCountAt = Long.MIN_VALUE / 2

    /** @param deltaX/deltaY pixels moved by this event, or null if unknown. */
    fun onScroll(fromIndex: Int, toIndex: Int, deltaX: Int?, deltaY: Int?) {
        burstActive = true
        lastFrom = fromIndex
        lastTo = toIndex
        netDeltaX += deltaX ?: 0
        netDeltaY += deltaY ?: 0
        // Some apps always report 0: that tells us nothing, so only trust deltas once one isn't 0.
        if ((deltaX ?: 0) != 0 || (deltaY ?: 0) != 0) hasDelta = true
    }

    /**
     * @param nowMs current time, used so one slow swipe that arrives as two bursts isn't counted twice.
     * @return how many new videos were reached in this burst (0 or 1).
     */
    fun onBurstEnd(pageHeightPx: Int, nowMs: Long): Int {
        if (!burstActive) return 0
        burstActive = false
        val dx = netDeltaX
        val delta = netDeltaY
        val deltaKnown = hasDelta
        netDeltaX = 0
        netDeltaY = 0
        hasDelta = false

        // Sideways scroll (e.g. a row of buttons): not a swipe to the next Short.
        if (deltaKnown && abs(dx) > abs(delta)) return 0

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

        if (deltaKnown && pageHeightPx > 0) {
            return if (abs(delta) >= pageHeightPx * 0.3) 1 else 0
        }

        // No positions, no distance: every burst is a swipe, unless it came right after the last one.
        if (nowMs - lastBlindCountAt < MIN_GAP_WITHOUT_INFO_MS) return 0
        lastBlindCountAt = nowMs
        return 1
    }

    private companion object {
        /** Bursts ending closer together than this are treated as one swipe (when we have nothing else to go on). */
        const val MIN_GAP_WITHOUT_INFO_MS = 600L
    }

    /** Forget which video we were on (e.g. after leaving and re-entering Shorts). */
    fun resetPosition() {
        committedIndex = null
    }
}
