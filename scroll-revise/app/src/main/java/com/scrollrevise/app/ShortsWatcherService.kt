package com.scrollrevise.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.scrollrevise.app.detect.DetectionLog
import com.scrollrevise.app.detect.SwipeCounter
import kotlin.math.max

/**
 * Accessibility service that only listens to the YouTube app. It never reads text: it looks at
 * scroll events, layout names and sizes to tell when you've swiped to a new Short, and every few
 * Shorts it opens [RevisionCardActivity] over the top (which also pauses the video).
 */
class ShortsWatcherService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val counter = SwipeCounter()
    private val burstEnd = Runnable { finishBurst() }
    private val graph by lazy { AppGraph.get(this) }

    /** What we decided about one scrolling view. */
    private class Verdict(val counts: Boolean, val label: String, val reason: String, val pageHeightPx: Int)

    // Deciding costs a little, so remember the answer for the view that's scrolling.
    private var cachedNode: AccessibilityNodeInfo? = null
    private var cachedLenient = false
    private var cachedVerdict: Verdict? = null
    private var countingNode: AccessibilityNodeInfo? = null

    // A "burst" is all the scroll events from one swipe.
    private var burstEvents = 0
    private val burstViews = LinkedHashMap<String, Int>()
    private var burstCountable = false
    private var burstReason = ""
    private var burstStartIdx: String? = null
    private var burstEndIdx: String? = null
    private var burstDx = 0
    private var burstDy = 0
    private var burstHasDelta = false
    private var burstPageHeight = 0

    private var contentChanges = 0
    private var lastScreenLine = ""
    private var lastScreenLineAt = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        LiveState.serviceConnected.value = true
        DetectionLog.add("Shorts counter started")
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
        LiveState.youtubeEvents.value++
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> contentChanges++
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> onScreenChanged(event)
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> onScrolled(event)
        }
    }

    private fun onScreenChanged(event: AccessibilityEvent) {
        // A different screen/dialog opened: our idea of "which Short are we on" may be stale.
        counter.resetPosition()
        cachedNode = null
        countingNode = null
        val line = "screen changed: ${shortName(event.className)}"
        val now = System.currentTimeMillis()
        if (line != lastScreenLine || now - lastScreenLineAt > 3000) {
            DetectionLog.add(line + contentNote())
            lastScreenLine = line
            lastScreenLineAt = now
        }
    }

    private fun onScrolled(event: AccessibilityEvent) {
        LiveState.scrollEvents.value++
        val node = event.source
        val lenient = graph.settings.lenientDetection
        val verdict = cachedVerdict.takeIf { node != null && node == cachedNode && lenient == cachedLenient }
            ?: classify(node, lenient).also {
                cachedNode = node
                cachedLenient = lenient
                cachedVerdict = it
            }

        burstEvents++
        burstViews[verdict.label] = (burstViews[verdict.label] ?: 0) + 1

        var dx: Int? = null
        var dy: Int? = null
        if (Build.VERSION.SDK_INT >= 28 && !(event.scrollDeltaX == -1 && event.scrollDeltaY == -1)) {
            dx = event.scrollDeltaX
            dy = event.scrollDeltaY
            burstDx += dx
            burstDy += dy
            burstHasDelta = true
        }

        if (verdict.counts) {
            if (node != null) {
                if (countingNode != null && node != countingNode) counter.resetPosition()
                countingNode = node
            }
            counter.onScroll(event.fromIndex, event.toIndex, dx, dy)
            burstCountable = true
            burstPageHeight = verdict.pageHeightPx
            val idx = if (event.fromIndex >= 0 || event.toIndex >= 0) "${event.fromIndex}-${event.toIndex}" else null
            if (burstStartIdx == null) burstStartIdx = idx
            burstEndIdx = idx
        } else if (burstReason.isEmpty()) {
            burstReason = verdict.reason
        }

        handler.removeCallbacks(burstEnd)
        handler.postDelayed(burstEnd, QUIET_MS)
    }

    private fun finishBurst() {
        val newVideos = if (burstCountable) counter.onBurstEnd(burstPageHeight, SystemClock.uptimeMillis()) else 0
        val views = burstViews.entries.take(3).joinToString(", ") { (k, v) -> if (v > 1) "$k ×$v" else k }
        val details = buildString {
            if (burstStartIdx != null) append(" · item $burstStartIdx → $burstEndIdx")
            if (burstHasDelta) append(" · moved x=$burstDx y=$burstDy")
        }

        var cardDue = false
        val outcome = when {
            newVideos > 0 && graph.settings.enabled -> {
                cardDue = graph.onShortWatched()
                "COUNTED #${LiveState.shortsThisSession.value}" + if (cardDue) " → card" else ""
            }
            burstCountable -> "not counted (same Short, or sideways)"
            else -> "ignored: $burstReason"
        }
        DetectionLog.add("swipe: $views$details → $outcome${contentNote()}")
        LiveState.lastScroll.value = "$views → $outcome"

        if (newVideos > 0 && !cardDue && graph.settings.toastOnCount) {
            val s = graph.settings
            val left = max(1, s.nextCardAfter - s.videosSinceCard)
            runCatching {
                Toast.makeText(this, "Short #${LiveState.shortsThisSession.value} counted · card in $left", Toast.LENGTH_SHORT).show()
            }
        }

        burstEvents = 0
        burstViews.clear()
        burstCountable = false
        burstReason = ""
        burstStartIdx = null
        burstEndIdx = null
        burstDx = 0
        burstDy = 0
        burstHasDelta = false

        if (cardDue) showCard()
    }

    private fun contentNote(): String {
        if (contentChanges == 0) return ""
        return " (+$contentChanges screen updates)".also { contentChanges = 0 }
    }

    private fun showCard() {
        val intent = Intent(this, RevisionCardActivity::class.java)
            // NO_USER_ACTION: don't tell YouTube "the user left" (that can make it jump into picture-in-picture).
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        runCatching { startActivity(intent) }.onFailure { DetectionLog.add("couldn't open the card: ${it.message}") }
    }

    /** Is this scrolling view the Shorts pager? In lenient mode: any up/down swipe in YouTube counts. */
    private fun classify(node: AccessibilityNodeInfo?, lenient: Boolean): Verdict {
        val screenHeight = resources.displayMetrics.heightPixels.coerceAtLeast(1)
        if (node == null) {
            if (lenient) return Verdict(true, "unnamed view", "", screenHeight / 2)
            val shorts = rootInActiveWindow?.let(::containsShortsPlayer) == true
            return Verdict(shorts, "unnamed view", "no Shorts player found on screen", screenHeight)
        }

        val height = Rect().also(node::getBoundsInScreen).height()
        val percent = 100 * height / screenHeight
        val name = node.viewIdResourceName?.substringAfter(":id/") ?: shortName(node.className)
        val label = "$name ($percent% of screen height)"
        val pageHeight = max(height, screenHeight / 2)

        if (lenient) return Verdict(true, label, "", pageHeight)

        // The pager itself, or one of its parents, has a Shorts-looking name ("reel_recycler" etc.).
        var n: AccessibilityNodeInfo? = node
        var depth = 0
        while (n != null && depth++ < 6) {
            val id = n.viewIdResourceName?.lowercase()
            if (id != null && looksLikeShortsContainer(id)) return Verdict(true, label, "", pageHeight)
            n = n.parent
        }

        if (percent < 50) return Verdict(false, label, "small view, not the Shorts player", pageHeight)

        // Otherwise look for the Shorts player's own controls elsewhere on screen.
        val root = rootInActiveWindow
        if (root != null && containsShortsPlayer(root)) return Verdict(true, label, "", pageHeight)
        return Verdict(false, label, "no Shorts player found on screen", pageHeight)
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

    private fun shortName(cls: CharSequence?): String = cls?.toString()?.substringAfterLast('.') ?: "?"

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
