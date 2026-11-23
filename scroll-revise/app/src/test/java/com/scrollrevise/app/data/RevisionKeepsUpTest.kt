package com.scrollrevise.app.data

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The scheduler on real cards, at scale: a student (about 75% right, 1.3 cards a minute, 50 minutes a day) works through
 * the first few topics of every subject for four months. The reviews must keep up (never a big pile of them, never long
 * overdue), new topics must keep coming, and what's been met must get mastered.
 */
class RevisionKeepsUpTest {
    @Test fun reviewsKeepUpAndNewTopicsKeepComing() {
        val all = CardLearner.realPacks()
        val packs = all.groupBy { it.subject }.values.flatMap { it.take(4) }
        val questions = packs.flatMap { it.cards }.filterIsInstance<QuestionCard>()
        val learner = CardLearner(packs, 0.75)
        val perCard = 60_000.0 / 1.3
        val day = 86_400_000L
        var now = 1_700_000_000_000L
        val metByMonth = ArrayList<Int>()
        for (d in 1..120) {
            repeat(2) { s ->
                val start = now + s * day / 2
                var t = 0.0
                while (t < 25 * 60_000) {
                    learner.next(start + t.toLong())
                    t += perCard
                }
            }
            now += day
            val met = questions.mapNotNull { learner.progress[it.id] }.filter { it.seen }
            val overdue = met.filter { it.dueAt <= now }.map { (now - it.dueAt).toDouble() / day }.sorted()
            if (d > 14) {
                // Never more than a day's revision waiting at the start of a day (it does about 65 cards a day), and
                // reviews not long overdue: no pile-ups, even when a topic's harder questions open up all at once.
                assertTrue("day $d: ${overdue.size} reviews waiting", overdue.size <= 2 * Scheduler.BACKLOG + 20)
                assertTrue("day $d: reviews ${overdue.getOrElse(overdue.size / 2) { 0.0 }} days late", overdue.getOrElse(overdue.size / 2) { 0.0 } <= 2.0)
            }
            if (d % 30 == 0) metByMonth += met.size
        }
        // New topics keep coming every month, and nearly everything met has been mastered.
        assertTrue("questions met by month: $metByMonth", metByMonth.zipWithNext().all { (a, b) -> b > a })
        val met = questions.count { learner.progress[it.id]?.seen == true }
        assertTrue("mastered ${learner.everMastered.size} of $met met", learner.everMastered.size >= 0.9 * met)
    }
}
