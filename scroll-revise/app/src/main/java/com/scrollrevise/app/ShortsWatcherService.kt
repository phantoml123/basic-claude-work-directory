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
import com.scrollrevise.app.detect.ShortsViewRules
import com.scrollrevise.app.detect.SwipeCounter
import com.scrollrevise.app.detect.WatcherStatus
import com.scrollrevise.app.detect.refreshSettings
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
    private val burstDys = ArrayList<Int>()
    private var burstStartedAt = 0L

    private var contentChanges = 0
    private var lastScreenLine = ""
    private var lastScreenLineAt = 0L

    override fun onCreate() {
        super.onCreate()
        DetectionLog.init(this)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        LiveState.serviceConnected.value = true
        WatcherStatus.started(this)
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
        // The settings are changed in the app's own process: pick up any change (cheap when there's none).
        refreshSettings(this)
        if (!graph.settings.enabled) return
        LiveState.youtubeEvents.value++
        WatcherStatus.heard(this, event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED)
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

        if (burstEvents == 0) burstStartedAt = SystemClock.uptimeMillis()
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
            if (burstDys.size < 12) burstDys += dy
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
            if (burstHasDelta) {
                append(" · moved x=$burstDx y=$burstDy")
                if (burstDys.isNotEmpty()) append(" [y: ${burstDys.joinToString(" ")}]")
            }
            append(" · ${SystemClock.uptimeMillis() - burstStartedAt - QUIET_MS}ms")
        }

        var cardDue = false
        val outcome = when {
            newVideos > 0 && graph.settings.enabled -> {
                cardDue = graph.onShortWatched()
                "COUNTED #${LiveState.shortsThisSession.value}" + if (cardDue) " → card" else ""
            }
            burstCountable -> "not counted (same Short, sideways, or too soon after the last one)"
            else -> "ignored: $burstReason"
        }
        DetectionLog.add("swipe: $views$details → $outcome${contentNote()}")
        LiveState.lastScroll.value = "$views → $outcome"
        WatcherStatus.swipe(this, "$views → $outcome", counted = newVideos > 0 && graph.settings.enabled)

        if (newVideos > 0 && !cardDue && graph.settings.toastOnCount) {
            val s = graph.settings
            val left = graph.counters.cardIn(s.every, s.spread)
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
        burstDys.clear()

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

    /**
     * Is this scrolling view the Shorts video pager? Comments, description and other panels never
     * count. In lenient mode any big up/down scroll in YouTube counts, apart from those panels.
     */
    private fun classify(node: AccessibilityNodeInfo?, lenient: Boolean): Verdict {
        val screenHeight = resources.displayMetrics.heightPixels.coerceAtLeast(1)
        if (node == null) {
            return Verdict(lenient, "unnamed view", "Android didn't say which view scrolled", screenHeight / 2)
        }

        val height = Rect().also(node::getBoundsInScreen).height()
        val percent = 100 * height / screenHeight
        val ownId = node.viewIdResourceName?.substringAfter(":id/")
        val label = "${ownId ?: shortName(node.className)} ($percent% of screen height)"

        val ancestors = ArrayList<String>()
        var parent = node.parent
        var depth = 0
        while (parent != null && depth++ < MAX_PARENTS) {
            parent.viewIdResourceName?.let { ancestors += it.substringAfter(":id/") }
            parent = parent.parent
        }

        val decision = ShortsViewRules.judge(ownId, ancestors, percent, lenient)
        return Verdict(decision.counts, label, decision.reason, max(height, screenHeight / 2))
    }

    private fun shortName(cls: CharSequence?): String = cls?.toString()?.substringAfterLast('.') ?: "?"

    private companion object {
        /** How long the pager must be still before we decide where the swipe landed. */
        const val QUIET_MS = 250L
        /** How far up the layout to look for "this is inside the comments panel". */
        const val MAX_PARENTS = 12
    }
}
