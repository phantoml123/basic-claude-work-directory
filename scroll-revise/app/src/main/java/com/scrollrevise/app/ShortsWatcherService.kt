package com.scrollrevise.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.scrollrevise.app.detect.SwipeCounter

/**
 * Accessibility service that only listens to the YouTube app. It never reads text, it just looks
 * at scroll events and layout IDs to tell when you've swiped to a new Short, and every few Shorts
 * it opens [RevisionCardActivity] over the top (which also pauses the video).
 */
class ShortsWatcherService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val counter = SwipeCounter()
    private val burstEnd = Runnable { finishBurst() }

    // Cache: is this scrolling view the Shorts pager? (looking it up costs a bit, so remember it)
    private var lastNode: AccessibilityNodeInfo? = null
    private var lastNodeIsShorts = false
    private var lastNodeHeight = 0
    private var lastNodeLabel = ""
    private var lastNodeLenient = false

    private val graph by lazy { AppGraph.get(this) }

    override fun onServiceConnected() {
        super.onServiceConnected()
        LiveState.serviceConnected.value = true
    }

    override fun onUnbind(intent: Intent?): Boolean {
        LiveState.serviceConnected.value = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        LiveState.serviceConnected.value = false
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!graph.settings.enabled) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                // Opened a different screen/dialog: our idea of "which Short are we on" may be stale.
                counter.resetPosition()
                lastNode = null
            }
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> onScrolled(event)
        }
    }

    private fun onScrolled(event: AccessibilityEvent) {
        val node = event.source ?: return
        val lenient = graph.settings.lenientDetection
        if (node != lastNode || lenient != lastNodeLenient) {
            lastNode = node
            lastNodeLenient = lenient
            lastNodeIsShorts = classify(node)
            LiveState.lastScroll.value =
                "$lastNodeLabel → " + if (lastNodeIsShorts) "counting" else "ignored"
        }
        if (!lastNodeIsShorts) return

        val deltaY = if (Build.VERSION.SDK_INT >= 28 && event.scrollDeltaY != -1) event.scrollDeltaY else null
        counter.onScroll(event.fromIndex, event.toIndex, deltaY)
        handler.removeCallbacks(burstEnd)
        handler.postDelayed(burstEnd, QUIET_MS)
    }

    private fun finishBurst() {
        val newVideos = counter.onBurstEnd(lastNodeHeight)
        if (newVideos <= 0 || !graph.settings.enabled) return
        if (graph.onShortWatched()) showCard()
    }

    private fun showCard() {
        val intent = Intent(this, RevisionCardActivity::class.java)
            // NO_USER_ACTION: don't tell YouTube "the user left" (that can make it jump into picture-in-picture).
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        runCatching { startActivity(intent) }
    }

    /** Is this scrolling view the full-screen Shorts pager? */
    private fun classify(node: AccessibilityNodeInfo): Boolean {
        val bounds = Rect().also(node::getBoundsInScreen)
        lastNodeHeight = bounds.height()
        val screenHeight = resources.displayMetrics.heightPixels
        val tall = bounds.height() >= screenHeight * 0.7f
        lastNodeLabel = (node.viewIdResourceName?.substringAfter(":id/") ?: node.className?.toString()?.substringAfterLast('.') ?: "?") +
            if (tall) " (full screen)" else " (small)"

        if (!tall) return false
        if (lastNodeLenient) return true

        // 1. The pager itself, or one of its parents, has a Shorts-looking id ("reel_recycler" etc.).
        var n: AccessibilityNodeInfo? = node
        var depth = 0
        while (n != null && depth++ < 6) {
            val id = n.viewIdResourceName?.lowercase()
            if (id != null && looksLikeShortsContainer(id)) return true
            n = n.parent
        }

        // 2. Otherwise look for the Shorts player's own controls elsewhere on screen.
        val root = rootInActiveWindow ?: return false
        return containsShortsPlayer(root)
    }

    private fun looksLikeShortsContainer(id: String): Boolean {
        val name = id.substringAfter(":id/")
        return ("reel" in name || "shorts" in name) && "shelf" !in name
    }

    private fun containsShortsPlayer(root: AccessibilityNodeInfo): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_NODES_TO_SCAN) {
            val n = queue.removeFirst()
            visited++
            val id = n.viewIdResourceName?.substringAfter(":id/")?.lowercase()
            if (id != null && SHORTS_PLAYER_IDS.any { it in id }) return true
            for (i in 0 until n.childCount) n.getChild(i)?.let(queue::add)
        }
        return false
    }

    private companion object {
        /** How long the pager must be still before we decide where the swipe landed. */
        const val QUIET_MS = 350L
        const val MAX_NODES_TO_SCAN = 600
        val SHORTS_PLAYER_IDS = listOf(
            "reel_recycler", "reel_player", "reel_watch", "reel_time_bar", "reel_progress",
            "reel_dyn_remix", "reel_like", "reel_comment", "shorts_player",
        )
    }
}
