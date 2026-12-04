package com.scrollrevise.app.data

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The scheduler on real cards, at scale: a student (about 75% right) works through the first few topics of every
 * subject for 8,000 cards (about 100 hours). The reviews must keep up (never a big pile of them, never long overdue for
 * their gap), new topics must keep coming, and what's been met must get mastered.
 */
class RevisionKeepsUpTest {
    @Test fun reviewsKeepUpAndNewTopicsKeepComing() {
        val all = CardLearner.realPacks()
        val packs = all.groupBy { it.subject }.values.flatMap { it.take(4) }
        val questions = packs.flatMap { it.cards }.filterIsInstance<QuestionCard>()
        val learner = CardLearner(packs, 0.75)
        val metByStretch = ArrayList<Int>()
        // Checked every 65 cards (about a day of 50 minutes' revision).
        for (step in 1..123) {
            repeat(65) { learner.next() }
            val now = learner.shown.toLong()
            val met = questions.mapNotNull { learner.progress[it.id] }.filter { it.seen }
            val late = met.filter { it.dueAt <= now }.map { Spacing.overdue(it, now) }.sorted()
            if (step > 14) {
                // Never more than a day's revision waiting, and reviews not long overdue for their gap: no pile-ups,
                // even when a topic's harder questions open up all at once.
                assertTrue("at ${learner.shown} cards: ${late.size} reviews waiting", late.size <= 2 * Scheduler.BACKLOG + 20)
                val median = late.getOrElse(late.size / 2) { 0.0 }
                assertTrue("at ${learner.shown} cards: reviews ${"%.1f".format(median)} gaps late", median <= 1.0)
            }
            if (step % 30 == 0) metByStretch += met.size
        }
        // New topics keep coming, and nearly everything met has been mastered.
        assertTrue("questions met: $metByStretch", metByStretch.zipWithNext().all { (a, b) -> b > a })
        val met = questions.count { learner.progress[it.id]?.seen == true }
        assertTrue("mastered ${learner.everMastered.size} of $met met", learner.everMastered.size >= 0.9 * met)
    }
}
