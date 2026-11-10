package com.scrollrevise.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SchedulerTest {
    private fun info(n: Int) = InfoCard("p/i$n", "p", null, "info $n")
    private fun q(n: Int) = QuestionCard("p/q$n", "p", "q $n?", emptyList(), -1, listOf("a"), null, false)
    private val pack = Pack("p", "P", "", listOf(info(1), q(1), info(2), q(2)), builtIn = true)
    private val now = 1_000_000_000L

    @Test fun introducesNewCardsInOrder() {
        val s = Scheduler(Random(1))
        val progress = HashMap<String, CardProgress>()
        val shown = mutableListOf<String>()
        var last: String? = null
        repeat(4) {
            val c = s.pick(listOf(pack), progress, now, lastShownId = last)!!
            shown += c.id
            last = c.id
            progress[c.id] = if (c is QuestionCard) Leitner.answered(CardProgress(), true, now) else Leitner.infoSeen(CardProgress(), now)
        }
        assertEquals(listOf("p/i1", "p/q1", "p/i2", "p/q2"), shown)
    }

    @Test fun unansweredQuestionComesBackFirst() {
        val c = Scheduler(Random(1)).pick(listOf(pack), emptyMap(), now, lastShownId = "p/q2", pendingId = "p/q2")
        assertEquals("p/q2", c!!.id)
    }

    @Test fun dueReviewBeatsNewCardWhenReviewChanceIsOne() {
        val progress = mapOf("p/i1" to CardProgress(box = 1, dueAt = now + 99999), "p/q1" to CardProgress(box = 1, dueAt = now - 1))
        val c = Scheduler(Random(1), reviewChance = 1.0).pick(listOf(pack), progress, now)
        assertEquals("p/q1", c!!.id)
        val c2 = Scheduler(Random(1), reviewChance = 0.0).pick(listOf(pack), progress, now)
        assertEquals("p/i2", c2!!.id)
    }

    @Test fun neverTheSameCardTwiceInARowWhenThereIsChoice() {
        val seenAll = pack.cards.associate { it.id to CardProgress(box = 3, dueAt = now + 1000) }
        val s = Scheduler(Random(7))
        var last: String? = null
        repeat(50) {
            val c = s.pick(listOf(pack), seenAll, now, lastShownId = last)!!
            assertNotEquals(last, c.id)
            last = c.id
        }
    }

    @Test fun emptyPacksGiveNothing() {
        assertEquals(null, Scheduler().pick(emptyList(), emptyMap(), now))
    }

    @Test fun leitnerBoxes() {
        var p = CardProgress()
        p = Leitner.answered(p, true, now)
        assertEquals(1, p.box)
        assertEquals(now + Leitner.INTERVALS[1], p.dueAt)
        p = Leitner.answered(p, true, now)
        assertEquals(2, p.box)
        repeat(10) { p = Leitner.answered(p, true, now) }
        assertEquals(Leitner.MAX_BOX, p.box)
        p = Leitner.answered(p, false, now)
        assertEquals(1, p.box)
        assertEquals(now + Leitner.RETRY_AFTER_WRONG, p.dueAt)
        assertEquals(12, p.correct)
        assertEquals(1, p.wrong)
    }

    @Test fun cardFrequencyStaysInRange() {
        val r = Random(3)
        val gaps = (1..2000).map { CardFrequency.nextGap(5, 2, r) }
        assertEquals(3, gaps.min())
        assertEquals(7, gaps.max())
        assertTrue((1..2000).all { CardFrequency.nextGap(2, 5, r) >= 1 })
        assertEquals(4, CardFrequency.nextGap(4, 0, r))
    }

    @Test fun packStats() {
        val progress = mapOf("p/i1" to CardProgress(box = 1), "p/q1" to CardProgress(box = 5), "p/q2" to CardProgress(box = 1))
        assertEquals(PackStats(total = 4, seen = 3, mastered = 1), pack.stats(progress))
    }
}
