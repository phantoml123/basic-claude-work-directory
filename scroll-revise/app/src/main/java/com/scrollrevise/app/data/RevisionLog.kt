package com.scrollrevise.app.data

import android.content.SharedPreferences
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** The little bit of storage the revision log needs (SharedPreferences in the app, a map in tests). */
interface KeyValueStore {
    fun get(key: String): String?
    fun put(key: String, value: String)
    fun keys(): Set<String>
}

class PrefsStore(private val prefs: SharedPreferences) : KeyValueStore {
    override fun get(key: String): String? = prefs.getString(key, null)
    override fun put(key: String, value: String) = prefs.edit().putString(key, value).apply()
    override fun keys(): Set<String> = prefs.all.keys
}

/**
 * How much revision you did each day: time spent on fact and question cards (in Shorts and in the
 * game's study panel, never the game itself), split by subject, plus questions answered and right.
 * Days run from local midnight to midnight. Kept forever: it's a few bytes a day.
 */
class RevisionLog(
    private val store: KeyValueStore,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {
    data class Day(
        val date: LocalDate,
        val millis: Long = 0,
        val bySubject: Map<String, Long> = emptyMap(),
        val answered: Int = 0,
        val correct: Int = 0,
    ) {
        val isEmpty get() = millis == 0L && answered == 0
    }

    /** Bumped on every change so screens can redraw. */
    @Volatile var version = 0
        private set

    private fun key(date: LocalDate) = "d:$date"

    fun day(date: LocalDate): Day {
        val json = store.get(key(date))?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return Day(date)
        val subjects = json.optJSONObject("s")
        val bySubject = buildMap { subjects?.keys()?.forEach { put(it, subjects.getLong(it)) } }
        return Day(date, json.optLong("ms"), bySubject, json.optInt("q"), json.optInt("c"))
    }

    private fun save(day: Day) {
        val subjects = JSONObject().apply { day.bySubject.forEach { (k, v) -> put(k, v) } }
        store.put(
            key(day.date),
            JSONObject().put("ms", day.millis).put("s", subjects).put("q", day.answered).put("c", day.correct).toString(),
        )
        version++
    }

    private fun dateOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone()).toLocalDate()

    private fun startOfDay(date: LocalDate): Long = date.atStartOfDay(zone()).toInstant().toEpochMilli()

    /** Adds revision time from [from] to [to] (epoch ms), splitting it at midnight if it crosses one. */
    fun addTime(from: Long, to: Long, subject: String) {
        var start = from
        while (start < to) {
            val date = dateOf(start)
            val end = minOf(to, startOfDay(date.plusDays(1)))
            val d = day(date)
            val ms = end - start
            save(d.copy(millis = d.millis + ms, bySubject = d.bySubject + (subject to (d.bySubject[subject] ?: 0L) + ms)))
            start = end
        }
    }

    fun addAnswer(at: Long, correct: Boolean) {
        val d = day(dateOf(at))
        save(d.copy(answered = d.answered + 1, correct = d.correct + if (correct) 1 else 0))
    }

    /** An answer given at [at] was re-marked (e.g. "I said this" or the AI found more marks). */
    fun changeAnswer(at: Long, wasCorrect: Boolean, nowCorrect: Boolean) {
        if (wasCorrect == nowCorrect) return
        val d = day(dateOf(at))
        save(d.copy(correct = (d.correct + if (nowCorrect) 1 else -1).coerceIn(0, d.answered)))
    }

    fun today(now: Long = System.currentTimeMillis()): Day = day(dateOf(now))

    /** Monday to Sunday of the week containing [date]. */
    fun week(date: LocalDate): List<Day> {
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return (0L until 7L).map { day(monday.plusDays(it)) }
    }

    /** Every day with some revision, newest first. */
    fun history(): List<Day> = store.keys()
        .filter { it.startsWith("d:") }
        .mapNotNull { runCatching { LocalDate.parse(it.removePrefix("d:")) }.getOrNull() }
        .sortedDescending()
        .map(::day)
        .filterNot { it.isEmpty }

    /** Days in a row with some revision, ending today (or yesterday, if you haven't revised yet today). */
    fun streak(today: LocalDate): Int {
        var date = if (day(today).isEmpty) today.minusDays(1) else today
        var n = 0
        while (!day(date).isEmpty) {
            n++
            date = date.minusDays(1)
        }
        return n
    }
}

/**
 * Times revision while a card is on screen. Time only counts while you're active: after
 * [IDLE_MS] with no touch (or typing: see [activity]) it stops counting until you touch the screen again, so leaving
 * the phone on a card doesn't add time.
 */
class RevisionClock(private val log: RevisionLog, private val now: () -> Long = System::currentTimeMillis) {
    private var subject: String? = null
    private var start = 0L
    private var last = 0L
    /** The card's subject while the app is behind another one (see [pause]). */
    private var pausedSubject: String? = null

    val isRunning get() = subject != null

    /** A card from [subject] is now on screen (stops timing any previous one). */
    fun start(subject: String) {
        stop()
        val t = now()
        this.subject = subject
        start = t
        last = t
    }

    /** Time on the card on screen so far that isn't in the log yet (it goes in when the card closes). */
    fun pending(): Long {
        if (subject == null) return 0L
        return (minOf(now(), last + IDLE_MS) - start).coerceAtLeast(0L)
    }

    /** You touched the screen, or typed (the on-screen keyboard's taps don't reach the app as touches). */
    fun activity() {
        val s = subject ?: return
        val t = now()
        if (t - last > IDLE_MS) {
            log.addTime(start, last + IDLE_MS, s)
            start = t
        }
        last = t
    }

    /** The app went behind another one (or the screen went off) with a card still up: [resume] picks it up again. */
    fun pause() {
        val s = subject
        stop()
        pausedSubject = s
    }

    /** Back in the app: carry on timing the card that was up when it [pause]d. */
    fun resume() {
        val s = pausedSubject ?: return
        pausedSubject = null
        if (subject == null) start(s)
    }

    /** The card closed or the app went to the background. */
    fun stop() {
        pausedSubject = null
        val s = subject ?: return
        val end = minOf(now(), last + IDLE_MS)
        if (end > start) log.addTime(start, end, s)
        subject = null
    }

    companion object {
        const val IDLE_MS = 90_000L
    }
}
