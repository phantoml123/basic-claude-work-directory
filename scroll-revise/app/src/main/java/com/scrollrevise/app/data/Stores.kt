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
        set(v) = edit { putInt("every", v) }

    /** ...give or take this many. */
    var spread: Int
        get() = prefs.getInt("spread", 2)
        set(v) = edit { putInt("spread", v) }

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

    /** The system download that is fetching an AI model, or -1. */
    var modelDownloadId: Long
        get() = prefs.getLong("modelDownloadId", -1L)
        set(v) = edit { putLong("modelDownloadId", v) }

    /** Which AI model that download is for (a [com.scrollrevise.app.ai.ModelStore.Model] id; "" for the 27B, as before). */
    var modelDownloadFor: String
        get() = prefs.getString("modelDownloadFor", "") ?: ""
        set(v) = edit { putString("modelDownloadFor", v) }

    /** How many threads run the AI model, as the speed test found fastest on this phone (0: the fast cores). */
    var aiThreads: Int
        get() = prefs.getInt("aiThreads", 0)
        set(v) = edit { putInt("aiThreads", v) }

    /** The AI model chosen on the home screen (a [com.scrollrevise.app.ai.ModelStore.Model] id; "" for the default). */
    var aiModel: String
        get() = prefs.getString("aiModel", "") ?: ""
        set(v) = edit { putString("aiModel", v) }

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

    /** Last card shown, so the same one doesn't come up twice in a row. */
    var lastShownId: String?
        get() = prefs.getString("lastShownId", null)
        set(v) = edit { putString("lastShownId", v) }

    /** A question that was shown but not answered yet (it comes back next time). */
    var pendingId: String?
        get() = prefs.getString("pendingId", null)
        set(v) = edit { putString("pendingId", v) }

    /**
     * How fast you forget each subject, against what the grades assume (see [Knowledge]): learnt from your own answers.
     */
    fun recallScale(subject: String): Double =
        runCatching { JSONObject(prefs.getString("recallScales", "{}")!!).optDouble(subject, 1.0) }.getOrDefault(1.0)

    fun setRecallScale(subject: String, scale: Double) {
        val obj = runCatching { JSONObject(prefs.getString("recallScales", "{}")!!) }.getOrDefault(JSONObject())
        obj.put(subject, scale)
        prefs.edit().putString("recallScales", obj.toString()).apply()
    }

    /**
     * The card clock: how many cards have been shown (facts read and questions answered), which is what revision gaps
     * are counted in (see [Spacing]).
     */
    var cardClock: Long
        get() = prefs.getLong("cardClock", 0L)
        set(v) = edit { putLong("cardClock", v) }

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
        remove("lastShownId"); remove("pendingId"); remove("cardClock"); remove("recallScales")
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
        prefs.edit().clear().putBoolean(CARD_CLOCK, true).apply()
    }

    /**
     * Progress saved before revision gaps were counted in cards (times in milliseconds) is moved onto the card clock,
     * once. Returns the card clock to carry on from (about how many cards had been shown), or null if there was nothing
     * to move.
     */
    fun moveToCardClock(nowMs: Long = System.currentTimeMillis()): Long? {
        if (prefs.getBoolean(CARD_CLOCK, false)) return null
        val map = load()
        val clock = map.values.sumOf { (it.correct + it.wrong).toLong() } + map.values.count { it.seen && it.correct + it.wrong == 0 } + 1L
        val byRecent = map.entries.sortedByDescending { it.value.lastShownAt }.mapIndexed { i, e -> e.key to (i + 1L) }.toMap()
        val clockNow = maxOf(clock, map.size + 1L)
        for ((id, p) in map.entries.toList()) map[id] = Spacing.fromTimed(p, clockNow, nowMs, byRecent.getValue(id))
        save(map)
        prefs.edit().putBoolean(CARD_CLOCK, true).apply()
        return clockNow
    }

    private companion object {
        /** Set once progress is on the card clock. */
        const val CARD_CLOCK = "cardClock"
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
                    variant = a.optInt(6, 0), gap = a.optLong(7, 0L), ease = a.optDouble(8, Spacing.EASE_START),
                    recent = a.optDouble(9, Double.NaN).takeIf { !it.isNaN() }
                        ?: a.getInt(2).let { right -> val n = right + a.getInt(3); if (n == 0) -1.0 else right.toDouble() / n },
                    misses = a.optInt(10, if (a.optInt(5, 0) == 1) 1 else 0),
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
                    .put(if (p.lastWrong) 1 else 0).put(p.variant).put(p.gap).put(p.ease).put(p.recent).put(p.misses),
            )
        }
        prefs.edit().putString("json", obj.toString()).apply()
    }
}
