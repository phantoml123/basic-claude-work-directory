package com.scrollrevise.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** User settings plus a few counters. Everything lives in SharedPreferences on the phone. */
class Settings(private val prefs: SharedPreferences) {
    companion object {
        /** The daily goal goes up and down in quarter hours, up to six hours. */
        const val GOAL_STEP = 15
        const val GOAL_MAX = 6 * 60
    }


    private val _version = MutableStateFlow(0)
    /** Bumped on every change so the UI can redraw (also when the Quick Settings tile flips the switch). */
    val version: StateFlow<Int> = _version

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        _version.value++
    }

    /** Ask the UI to redraw (e.g. after progress or packs changed). */
    fun touch() {
        _version.value++
    }

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(v) = edit { putBoolean("enabled", v) }

    /** Show a card about every N videos... */
    var every: Int
        get() = prefs.getInt("every", 5)
        set(v) = edit { putInt("every", v); putInt("nextCardAfter", -1) }

    /** ...give or take this many. */
    var spread: Int
        get() = prefs.getInt("spread", 2)
        set(v) = edit { putInt("spread", v); putInt("nextCardAfter", -1) }

    /** Count any full-screen vertical swipe in YouTube, not just ones we can confirm are Shorts. */
    var lenientDetection: Boolean
        get() = prefs.getBoolean("lenient", false)
        set(v) = edit { putBoolean("lenient", v) }

    var disabledPacks: Set<String>
        get() = prefs.getStringSet("disabledPacks", emptySet())!!.toSet()
        set(v) = edit { putStringSet("disabledPacks", v) }

    /** Pop up a little message each time a Short is counted (for checking detection works). */
    /** Mark written answers with the on-device AI model too (once it has been downloaded). */
    var aiMarking: Boolean
        get() = prefs.getBoolean("aiMarking", true)
        set(v) = edit { putBoolean("aiMarking", v) }

    /** The system download that is fetching the AI model, or -1. */
    var modelDownloadId: Long
        get() = prefs.getLong("modelDownloadId", -1L)
        set(v) = edit { putLong("modelDownloadId", v) }

    /** How long you aim to revise each day, in minutes. */
    var dailyGoalMinutes: Int
        get() = prefs.getInt("dailyGoal", 120)
        set(v) = edit { putInt("dailyGoal", v.coerceIn(GOAL_STEP, GOAL_MAX)) }

    /** A small notification the day after a day you didn't reach your goal. */
    var goalReminder: Boolean
        get() = prefs.getBoolean("goalReminder", true)
        set(v) = edit { putBoolean("goalReminder", v) }

    /** Whether we've asked for permission to show notifications yet (only asked once). */
    var askedNotifications: Boolean
        get() = prefs.getBoolean("askedNotifications", false)
        set(v) = edit { putBoolean("askedNotifications", v) }

    /** The day (yyyy-mm-dd) the last goal reminder went out, so there's never more than one a day. */
    var lastGoalReminder: String
        get() = prefs.getString("lastGoalReminder", "")!!
        set(v) = edit { putString("lastGoalReminder", v) }

    var toastOnCount: Boolean
        get() = prefs.getBoolean("toastOnCount", false)
        set(v) = edit { putBoolean("toastOnCount", v) }

    // --- Card timing -------------------------------------------------------------------------

    var videosSinceCard: Int
        get() = prefs.getInt("videosSinceCard", 0)
        set(v) = edit { putInt("videosSinceCard", v) }

    /** Videos between the last card and the next one; rolled at random each time. */
    var nextCardAfter: Int
        get() {
            val stored = prefs.getInt("nextCardAfter", -1)
            if (stored > 0) return stored
            // Roll quietly (no redraw), since this can be read while the UI is drawing.
            return CardFrequency.nextGap(every, spread).also { prefs.edit().putInt("nextCardAfter", it).apply() }
        }
        set(v) = edit { putInt("nextCardAfter", v) }

    var totalShorts: Long
        get() = prefs.getLong("totalShorts", 0)
        set(v) = edit { putLong("totalShorts", v) }

    /** Last card shown, so the same one doesn't come up twice in a row. */
    var lastShownId: String?
        get() = prefs.getString("lastShownId", null)
        set(v) = edit { putString("lastShownId", v) }

    /** A question that was shown but not answered yet (it comes back next time). */
    var pendingId: String?
        get() = prefs.getString("pendingId", null)
        set(v) = edit { putString("pendingId", v) }

    // --- Stats -------------------------------------------------------------------------------

    val answered: Int get() = prefs.getInt("answered", 0)
    val correct: Int get() = prefs.getInt("correct", 0)
    val streak: Int get() = prefs.getInt("streak", 0)
    val bestStreak: Int get() = prefs.getInt("bestStreak", 0)

    fun recordAnswer(isCorrect: Boolean) {
        val newStreak = if (isCorrect) streak + 1 else 0
        edit {
            putInt("answered", answered + 1)
            putInt("correct", correct + if (isCorrect) 1 else 0)
            putInt("streak", newStreak)
            putInt("bestStreak", maxOf(bestStreak, newStreak))
        }
    }

    fun statsSnapshot(): IntArray = intArrayOf(answered, correct, streak, bestStreak)

    fun restoreStats(stats: IntArray) = edit {
        putInt("answered", stats[0]); putInt("correct", stats[1]); putInt("streak", stats[2]); putInt("bestStreak", stats[3])
    }

    fun resetStats() = edit {
        remove("answered"); remove("correct"); remove("streak"); remove("bestStreak")
        remove("lastShownId"); remove("pendingId")
    }
}

/** Spaced-repetition state for every card, stored as one small JSON blob. */
class ProgressStore(context: Context) {
    private val prefs = context.getSharedPreferences("progress", Context.MODE_PRIVATE)
    private var cache: MutableMap<String, CardProgress>? = null

    fun all(): Map<String, CardProgress> = load()

    operator fun get(id: String): CardProgress = load()[id] ?: CardProgress()

    fun update(id: String, transform: (CardProgress) -> CardProgress) {
        val map = load()
        map[id] = transform(map[id] ?: CardProgress())
        save(map)
    }

    fun clear() {
        cache = mutableMapOf()
        prefs.edit().clear().apply()
    }

    private fun load(): MutableMap<String, CardProgress> {
        cache?.let { return it }
        val map = HashMap<String, CardProgress>()
        runCatching {
            val obj = JSONObject(prefs.getString("json", "{}")!!)
            for (key in obj.keys()) {
                val a = obj.getJSONArray(key)
                map[key] = CardProgress(
                    box = a.getInt(0), dueAt = a.getLong(1), correct = a.getInt(2),
                    wrong = a.getInt(3), lastShownAt = a.getLong(4), lastWrong = a.optInt(5, 0) == 1,
                    variant = a.optInt(6, 0),
                )
            }
        }
        cache = map
        return map
    }

    private fun save(map: Map<String, CardProgress>) {
        val obj = JSONObject()
        for ((k, p) in map) {
            obj.put(
                k,
                JSONArray().put(p.box).put(p.dueAt).put(p.correct).put(p.wrong).put(p.lastShownAt)
                    .put(if (p.lastWrong) 1 else 0).put(p.variant),
            )
        }
        prefs.edit().putString("json", obj.toString()).apply()
    }
}
