package com.scrollrevise.app.detect

import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.view.accessibility.AccessibilityManager
import com.scrollrevise.app.data.CardFrequency

/*
 * The Shorts counter (ShortsWatcherService) runs in its own process, ":watcher", so that a crash anywhere else in the
 * app (the game, the home screen) can't stop it: Android switches an accessibility service off when its app crashes,
 * and it stays off until you switch it on again in Settings. The two processes share only files:
 *  - the settings, which the counter only reads, reloading them whenever the app has changed them;
 *  - the counter's own numbers (Shorts counted, and how many more until the next card): [WatcherCounters];
 *  - what the home screen shows about it, a small status ([WatcherStatus]) and the detection log ([DetectionLog]).
 * MODE_MULTI_PROCESS makes Android re-read a preferences file that another process has changed.
 */

@Suppress("DEPRECATION")
private fun Context.shared(name: String): SharedPreferences = getSharedPreferences(name, Context.MODE_MULTI_PROCESS)

/** Re-read the settings file if the app has changed it (the counter calls this before it reads any setting). */
fun refreshSettings(context: Context) {
    context.shared("settings")
}

/** The counter's own numbers. Only the counter changes them (apart from a reset), so they live in their own file. */
class WatcherCounters(context: Context) {
    private val context = context.applicationContext
    private val prefs get() = context.shared("watcher")

    init {
        migrate()
    }

    val totalShorts: Long get() = prefs.getLong("totalShorts", 0)
    val videosSinceCard: Int get() = prefs.getInt("videosSinceCard", 0)

    /** Shorts between the last card and the next one: rolled at random each time, and again if the frequency changes. */
    fun nextCardAfter(every: Int, spread: Int): Int {
        val p = prefs
        val stamp = every * 1000 + spread
        val stored = p.getInt("nextCardAfter", -1)
        if (stored > 0 && p.getInt("frequency", -1) == stamp) return stored
        return CardFrequency.nextGap(every, spread).also { p.edit().putInt("nextCardAfter", it).putInt("frequency", stamp).commit() }
    }

    /** Shorts left until the next card. */
    fun cardIn(every: Int, spread: Int) = maxOf(1, nextCardAfter(every, spread) - videosSinceCard)

    /** One more Short watched: true if it's time for a card. */
    fun countShort(every: Int, spread: Int, hasCards: Boolean): Boolean {
        val target = nextCardAfter(every, spread)
        val seen = videosSinceCard + 1
        val due = seen >= target && hasCards
        prefs.edit().apply {
            putLong("totalShorts", totalShorts + 1)
            if (due) {
                putInt("videosSinceCard", 0)
                putInt("nextCardAfter", CardFrequency.nextGap(every, spread))
            } else {
                putInt("videosSinceCard", seen)
            }
        }.commit()
        return due
    }

    fun reset() {
        prefs.edit().clear().putBoolean("migrated", true).commit()
    }

    /** Bring the numbers across from before the counter had a process of its own (they were in the settings). */
    private fun migrate() {
        val p = prefs
        if (p.getBoolean("migrated", false)) return
        val old = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        p.edit().apply {
            putLong("totalShorts", old.getLong("totalShorts", 0))
            putInt("videosSinceCard", old.getInt("videosSinceCard", 0))
            putBoolean("migrated", true)
        }.commit()
    }
}

/** What the home screen shows about the counter: when it started, what it has heard, and its last swipe. */
object WatcherStatus {
    class Snapshot(val startedAt: Long, val events: Int, val scrolls: Int, val shorts: Int, val lastSwipe: String?)

    private var events = 0
    private var scrolls = 0
    private var shorts = 0
    private var lastSwipe: String? = null
    private var lastWrite = 0L

    /** The counter has just started (in its own process). */
    fun started(context: Context) {
        events = 0
        scrolls = 0
        shorts = 0
        lastSwipe = null
        context.shared("watcher_status").edit().clear().putLong("startedAt", System.currentTimeMillis()).commit()
    }

    fun heard(context: Context, scroll: Boolean) {
        events++
        if (scroll) scrolls++
        write(context, force = false)
    }

    fun swipe(context: Context, description: String, counted: Boolean) {
        lastSwipe = description
        if (counted) shorts++
        write(context, force = true)
    }

    val shortsThisSession get() = shorts

    /** Written at most once a second (events come thick and fast), and straight away after a swipe. */
    private fun write(context: Context, force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastWrite < 1000) return
        lastWrite = now
        context.shared("watcher_status").edit()
            .putInt("events", events).putInt("scrolls", scrolls).putInt("shorts", shorts)
            .putString("lastSwipe", lastSwipe).apply()
    }

    /** Read by the home screen (in the app's main process). */
    fun read(context: Context): Snapshot {
        val p = context.shared("watcher_status")
        return Snapshot(p.getLong("startedAt", 0), p.getInt("events", 0), p.getInt("scrolls", 0), p.getInt("shorts", 0),
            p.getString("lastSwipe", null))
    }
}

/**
 * Is the counter actually running? Android lists only the accessibility services it has started: one it has stopped
 * (after the app crashed) is missing even though it's still switched on in Settings.
 */
@SuppressLint("WrongConstant")
fun isWatcherRunning(context: Context): Boolean {
    val am = context.getSystemService(AccessibilityManager::class.java) ?: return false
    return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any {
        val si = it.resolveInfo?.serviceInfo
        si?.packageName == context.packageName && si.name.endsWith(".ShortsWatcherService")
    }
}
