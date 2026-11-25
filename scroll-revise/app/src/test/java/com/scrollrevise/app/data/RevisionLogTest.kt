package com.scrollrevise.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class RevisionLogTest {
    private class MapStore : KeyValueStore {
        val map = HashMap<String, String>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: String) {
            map[key] = value
        }
        override fun keys() = map.keys.toSet()
    }

    private val zone = ZoneId.of("Europe/London")
    private val log = RevisionLog(MapStore()) { zone }
    private fun at(date: String, time: String) =
        java.time.LocalDateTime.parse("${date}T$time").atZone(zone).toInstant().toEpochMilli()

    private val cs = "Computer Science (H446)"
    private val physics = "Physics A (H556)"
    private val minute = 60_000L

    @Test fun addsTimePerDayAndSubject() {
        log.addTime(at("2026-11-13", "10:00"), at("2026-11-13", "10:15"), cs)
        log.addTime(at("2026-11-13", "18:00"), at("2026-11-13", "18:05"), physics)
        val d = log.day(LocalDate.parse("2026-11-13"))
        assertEquals(20 * minute, d.millis)
        assertEquals(15 * minute, d.bySubject[cs])
        assertEquals(5 * minute, d.bySubject[physics])
    }

    @Test fun timeOverMidnightIsSplitBetweenTheTwoDays() {
        log.addTime(at("2026-11-13", "23:50"), at("2026-11-14", "00:20"), cs)
        assertEquals(10 * minute, log.day(LocalDate.parse("2026-11-13")).millis)
        assertEquals(20 * minute, log.day(LocalDate.parse("2026-11-14")).millis)
    }

    @Test fun countsAnswersAndRegrades() {
        val t = at("2026-11-13", "09:00")
        log.addAnswer(t, correct = true)
        log.addAnswer(t, correct = false)
        log.changeAnswer(t, wasCorrect = false, nowCorrect = true)
        val d = log.day(LocalDate.parse("2026-11-13"))
        assertEquals(2, d.answered)
        assertEquals(2, d.correct)
    }

    @Test fun weekRunsMondayToSunday() {
        log.addTime(at("2026-11-10", "10:00"), at("2026-11-10", "10:30"), cs) // Tuesday
        val week = log.week(LocalDate.parse("2026-11-13")) // Friday
        assertEquals(LocalDate.parse("2026-11-09"), week.first().date)
        assertEquals(LocalDate.parse("2026-11-15"), week.last().date)
        assertEquals(30 * minute, week[1].millis)
    }

    @Test fun historyIsNewestFirstAndSkipsEmptyDays() {
        log.addTime(at("2026-11-01", "10:00"), at("2026-11-01", "10:10"), cs)
        log.addTime(at("2026-11-12", "10:00"), at("2026-11-12", "10:10"), cs)
        assertEquals(listOf("2026-11-12", "2026-11-01"), log.history().map { it.date.toString() })
    }

    @Test fun streakCountsDaysInARowEvenBeforeRevisingToday() {
        for (d in listOf("2026-11-10", "2026-11-11", "2026-11-12")) log.addTime(at(d, "10:00"), at(d, "10:05"), cs)
        assertEquals(3, log.streak(LocalDate.parse("2026-11-13"))) // nothing yet today: still 3
        log.addTime(at("2026-11-13", "08:00"), at("2026-11-13", "08:01"), cs)
        assertEquals(4, log.streak(LocalDate.parse("2026-11-13")))
        assertEquals(0, log.streak(LocalDate.parse("2026-11-20")))
    }

    @Test fun clockCountsActiveTimeAndStopsAfterBeingIdle() {
        var now = at("2026-11-13", "10:00")
        val clock = RevisionClock(log) { now }
        clock.start(cs)
        assertTrue(clock.isRunning)
        now += 60_000; clock.activity()
        now += 60_000; clock.activity() // 2 minutes, active throughout
        now += 10 * 60_000 // put the phone down for 10 minutes
        clock.activity() // only 90 s of that counts
        now += 30_000
        clock.stop()
        assertFalse(clock.isRunning)
        assertEquals(2 * minute + RevisionClock.IDLE_MS + 30_000, log.day(LocalDate.parse("2026-11-13")).millis)
    }

    @Test fun startingAnotherCardStopsTheLastOne() {
        var now = at("2026-11-13", "10:00")
        val clock = RevisionClock(log) { now }
        clock.start(cs)
        now += 30_000
        clock.start(physics)
        now += 45_000
        clock.stop()
        val d = log.day(LocalDate.parse("2026-11-13"))
        assertEquals(30_000L, d.bySubject[cs])
        assertEquals(45_000L, d.bySubject[physics])
    }

    @Test fun pausingTheAppAndComingBackCarriesOnTimingTheSameCard() {
        var now = at("2026-11-13", "10:00")
        val clock = RevisionClock(log) { now }
        clock.start(cs)
        now += 40_000
        clock.pause() // the screen went off, or another app came up
        now += 5 * minute
        clock.resume() // back to the same card: it counts again (but not the 5 minutes away)
        now += 20_000
        clock.stop()
        assertEquals(60_000L, log.day(LocalDate.parse("2026-11-13")).millis)
        // Closing the card for good while away: nothing to resume.
        clock.start(cs)
        clock.pause()
        clock.stop()
        clock.resume()
        assertFalse(clock.isRunning)
    }

    @Test fun timeOnTheCardUpNowShowsBeforeItGoesInTheLog() {
        var now = at("2026-11-13", "10:00")
        val clock = RevisionClock(log) { now }
        assertEquals(0L, clock.pending())
        clock.start(cs)
        now += 50_000
        assertEquals(50_000L, clock.pending())
        now += 10 * minute // idle: only up to the idle limit counts
        assertEquals(RevisionClock.IDLE_MS, clock.pending())
    }
}
