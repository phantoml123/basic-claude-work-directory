package com.scrollrevise.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SchedulerTest {
    private fun info(n: Int) = InfoCard("p/i$n", "p", null, "info $n")
    private fun q(n: Int, pack: String = "p") =
        QuestionCard("$pack/q$n", pack, "q $n?", emptyList(), -1, listOf("a"), null, false, infoId = "$pack/i$n")
    private fun info(n: Int, pack: String) = InfoCard("$pack/i$n", pack, null, "info $n")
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

    @Test fun computerSciencesTwoPapersMoveOnTogether() {
        // Two topics from paper 1 and one from paper 2, listed in specification order.
        val cs = "Computer Science (H446)"
        fun topic(id: String) = Pack(id, id, "", listOf(info(1, id), q(1, id)), builtIn = true, subject = cs)
        val packs = listOf(topic("h446-1-1-1-a"), topic("h446-1-1-2-b"), topic("h446-2-1-1-c"))
        assertEquals("h446-1", Scheduler.trackOf(packs[0]))
        assertEquals("h446-2", Scheduler.trackOf(packs[2]))
        val s = Scheduler(Random(3))
        val progress = HashMap<String, CardProgress>()
        val started = mutableListOf<String>()
        var last: String? = null
        repeat(4) {
            val c = s.pick(packs, progress, now, lastShownId = last)!!
            if (c is InfoCard) started += c.packId
            last = c.id
            progress[c.id] = if (c is QuestionCard) Leitner.answered(CardProgress(), true, now) else Leitner.infoSeen(CardProgress(), now)
        }
        // After paper 1's first topic comes paper 2's, not paper 1's second.
        assertEquals(listOf("h446-1-1-1-a", "h446-2-1-1-c"), started)
        // Other subjects stay one track, in order.
        assertEquals("Physics A (H556)", Scheduler.trackOf(Pack("h556-1-1-x", "x", "", emptyList(), true, subject = "Physics A (H556)")))
    }

    @Test fun aBigPaperOneTopicDoesntHoldUpPaperTwo() {
        // Paper 1's topic has three facts: paper 2's first fact comes before paper 1's second, not after all three.
        val cs = "Computer Science (H446)"
        val big = Pack("h446-1-1-1-a", "a", "", listOf(info(1, "h446-1-1-1-a"), q(1, "h446-1-1-1-a"), info(2, "h446-1-1-1-a"),
            q(2, "h446-1-1-1-a"), info(3, "h446-1-1-1-a"), q(3, "h446-1-1-1-a")), builtIn = true, subject = cs)
        val two = Pack("h446-2-1-1-c", "c", "", listOf(info(1, "h446-2-1-1-c"), q(1, "h446-2-1-1-c"), info(2, "h446-2-1-1-c"),
            q(2, "h446-2-1-1-c")), builtIn = true, subject = cs)
        val s = Scheduler(Random(5), reviewChance = 0.0)
        val progress = HashMap<String, CardProgress>()
        val facts = mutableListOf<String>()
        var last: String? = null
        repeat(4) {
            val c = s.pick(listOf(big, two), progress, now, lastShownId = last)!!
            if (c is InfoCard) facts += c.id
            last = c.id
            progress[c.id] = if (c is QuestionCard) Leitner.answered(CardProgress(), true, now) else Leitner.infoSeen(CardProgress(), now)
        }
        assertEquals("h446-1-1-1-a/i1", facts[0])
        assertEquals("h446-2-1-1-c/i1", facts[1])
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

    @Test fun questionsComeStraightAfterTheirFactEvenWithOtherPacksAndReviews() {
        val a = Pack("a", "A", "", listOf(info(1, "a"), q(1, "a"), q(2, "a").copy(infoId = "a/i1"), info(3, "a")), true)
        val b = Pack("b", "B", "", listOf(info(1, "b"), q(1, "b")), true)
        val progress = mutableMapOf(
            "a/i1" to CardProgress(box = 1, lastShownAt = now - 60_000),
            "b/i1" to CardProgress(box = 1, lastShownAt = now - 600_000),
            "b/q1" to CardProgress(box = 1, dueAt = now - 1), // a review that's due
        )
        repeat(20) { seed ->
            val s = Scheduler(Random(seed), reviewChance = 1.0)
            assertEquals("a/q1", s.pick(listOf(a, b), progress, now, lastShownId = "a/i1")!!.id)
        }
        progress["a/q1"] = CardProgress(box = 1, dueAt = now + 600_000)
        assertEquals("second question on the same fact", "a/q2",
            Scheduler(Random(1), reviewChance = 1.0).pick(listOf(a, b), progress, now, lastShownId = "a/q1")!!.id)
    }

    @Test fun factIsShownAgainAfterALongBreak() {
        val progress = mapOf("p/i1" to CardProgress(box = 1, lastShownAt = now - 3 * 3_600_000L))
        val s = Scheduler(Random(1))
        assertEquals("p/i1", s.pick(listOf(pack), progress, now)!!.id)
        val fresh = mapOf("p/i1" to CardProgress(box = 1, lastShownAt = now - 60_000))
        assertEquals("p/q1", s.pick(listOf(pack), fresh, now)!!.id)
    }

    @Test fun reviewOfAQuestionWhoseFactWasNeverShownShowsTheFactFirst() {
        // q1 was answered (it's due for review) but its fact is new and unseen, e.g. after facts were rewritten.
        val progress = HashMap(mapOf("p/q1" to CardProgress(box = 2, dueAt = now - 1, lastShownAt = now - 5_000_000)))
        val s = Scheduler(Random(1), reviewChance = 1.0)
        val first = s.pick(listOf(pack), progress, now)!!
        assertEquals("p/i1", first.id)
        progress["p/i1"] = Leitner.infoSeen(CardProgress(), now)
        val second = s.pick(listOf(pack), progress, now + 1, lastShownId = "p/i1")!!
        assertEquals("p/q1", second.id)
    }

    @Test fun neverAsksAQuestionBeforeItsFact() {
        // Question first in the pack but "about" a later fact: the fact comes first.
        val odd = Pack("o", "O", "", listOf(q(2, "o"), info(2, "o")), true)
        assertEquals("o/i2", Scheduler(Random(1)).pick(listOf(odd), emptyMap(), now)!!.id)
    }

    @Test fun wrongAnswerBringsTheFactBackBeforeTheQuestion() {
        val a = Pack("a", "A", "", listOf(info(1, "a"), q(1, "a"), info(2, "a"), q(2, "a")), true)
        val b = Pack("b", "B", "", listOf(info(1, "b"), q(1, "b")), true)
        val progress = mutableMapOf(
            "a/i1" to Leitner.infoSeen(CardProgress(), now - 120_000),
            "b/i1" to Leitner.infoSeen(CardProgress(), now - 900_000),
            "b/q1" to CardProgress(box = 2, dueAt = now - 1, lastShownAt = now - 800_000), // review due
        )
        progress["a/q1"] = Leitner.answered(CardProgress(), correct = false, now = now - 60_000)
        assertTrue(progress.getValue("a/q1").lastWrong)

        // Next card: the fact again, whatever else is waiting.
        repeat(20) { seed ->
            val s = Scheduler(Random(seed), reviewChance = 1.0)
            assertEquals("a/i1", s.pick(listOf(a, b), progress, now, lastShownId = "a/q1")!!.id)
        }
        // Once it's been shown again it doesn't repeat, and the question waits until it's due.
        progress["a/i1"] = Leitner.infoSeen(progress.getValue("a/i1"), now)
        val next = Scheduler(Random(1), reviewChance = 0.0).pick(listOf(a, b), progress, now + 1000, lastShownId = "a/i1")!!
        assertNotEquals("a/i1", next.id)
        assertNotEquals("a/q1", next.id)
        val later = now + Leitner.RETRY_AFTER_WRONG
        assertEquals("question returns once due", "a/q1",
            Scheduler(Random(1), reviewChance = 1.0).pick(listOf(a), progress.filterKeys { it.startsWith("a/") }, later, lastShownId = "a/i2")!!.id)

        // Wrong again: the fact comes back again.
        progress["a/q1"] = Leitner.answered(progress.getValue("a/q1"), correct = false, now = later)
        assertEquals("a/i1", Scheduler(Random(1)).pick(listOf(a, b), progress, later + 1000, lastShownId = "a/q1")!!.id)

        // Right this time: no repeat of the fact.
        progress["a/i1"] = Leitner.infoSeen(progress.getValue("a/i1"), later + 2000)
        progress["a/q1"] = Leitner.answered(progress.getValue("a/q1"), correct = true, now = later + 3000)
        assertNotEquals("a/i1", Scheduler(Random(1)).pick(listOf(a, b), progress, later + 4000, lastShownId = "a/q1")!!.id)
    }

    @Test fun topicsInASubjectAreTakenInOrderWhileSubjectsAreMixed() {
        fun topic(id: String, subject: String) = Pack(id, id, "", listOf(info(1, id), q(1, id)), true, subject)
        val packs = listOf(topic("cs1", "CS"), topic("cs2", "CS"), topic("cs3", "CS"), topic("ph1", "Physics"), topic("ph2", "Physics"))
        val firstCards = (0 until 40).map { seed -> Scheduler(Random(seed)).pick(packs, emptyMap(), now)!!.id }.toSet()
        assertEquals(setOf("cs1/i1", "ph1/i1"), firstCards)
    }

    private fun tq(n: Int, tier: Tier) =
        QuestionCard("p/q$n", "p", "q $n?", emptyList(), -1, listOf("a"), null, false, infoId = "p/i1", tier = tier)

    @Test fun harderTiersWaitForTheEasierOnesInTheTopic() {
        val tiered = Pack("p", "P", "", listOf(info(1), tq(1, Tier.CORE), tq(2, Tier.EXAM), tq(3, Tier.STRETCH)), builtIn = true)
        val s = Scheduler(Random(1), reviewChance = 0.0, refresherChance = 0.0)
        val progress = HashMap<String, CardProgress>()
        progress["p/i1"] = Leitner.infoSeen(CardProgress(), now)
        // Only the core question is open at first, and nothing locked comes up even as extra practice.
        assertEquals("p/q1", s.pick(listOf(tiered), progress, now)!!.id)
        progress["p/q1"] = Leitner.answered(CardProgress(), false, now)
        assertNotEquals("p/q2", s.pick(listOf(tiered), progress, now, lastShownId = "p/i1")!!.id)
        // Get the core question right once: the exam one opens.
        progress["p/q1"] = Leitner.answered(CardProgress(), true, now)
        assertEquals("p/q2", s.pick(listOf(tiered), progress, now, lastShownId = "p/q1")!!.id)
        assertEquals(setOf(Tier.CORE, Tier.EXAM), Scheduler.unlockedTiers(tiered) { progress[it.id] ?: CardProgress() })
        // Stretch waits until the exam one has been answered right too.
        progress["p/q1"] = CardProgress(box = 3, correct = 3, dueAt = now + 1_000_000)
        progress["p/q2"] = CardProgress(box = 1, wrong = 1, dueAt = now + 1_000_000)
        assertTrue(Tier.STRETCH !in Scheduler.unlockedTiers(tiered) { progress[it.id] ?: CardProgress() })
        progress["p/q2"] = CardProgress(box = 1, correct = 1, dueAt = now + 1_000_000)
        assertEquals("p/q3", s.pick(listOf(tiered), progress, now, lastShownId = "p/q2")!!.id)
    }

    @Test fun stretchFactsOnlyComeWithTheStretchQuestions() {
        val stretchFact = InfoCard("p/i2", "p", "Extra", "The A* detail.", tier = Tier.STRETCH)
        val sq = QuestionCard("p/q3", "p", "hard?", emptyList(), -1, listOf("a"), null, false, infoId = "p/i2", tier = Tier.STRETCH)
        val pack = Pack("p", "P", "", listOf(info(1), tq(1, Tier.CORE), stretchFact, sq, tq(2, Tier.EXAM)), builtIn = true)
        val s = Scheduler(Random(1), reviewChance = 0.0, refresherChance = 0.0)
        val progress = HashMap<String, CardProgress>()
        progress["p/i1"] = Leitner.infoSeen(CardProgress(), now)
        progress["p/q1"] = Leitner.answered(CardProgress(), true, now)
        // The exam question comes before the stretch fact, even though the fact is earlier in the topic.
        assertEquals("p/q2", s.pick(listOf(pack), progress, now, lastShownId = "p/q1")!!.id)
        // While stretch is locked, the stretch fact never comes up, not even as a refresher.
        progress["p/q2"] = Leitner.answered(CardProgress(), false, now)
        val refresher = Scheduler(Random(1), reviewChance = 0.0, refresherChance = 1.0)
        repeat(20) { assertNotEquals("p/i2", refresher.pick(listOf(pack), progress, now + it * 1000L, lastShownId = "p/q2")!!.id) }
        // Exam question right: the stretch fact comes first, then its question.
        progress["p/q2"] = Leitner.answered(CardProgress(), true, now)
        assertEquals("p/i2", s.pick(listOf(pack), progress, now, lastShownId = "p/q2")!!.id)
        progress["p/i2"] = Leitner.infoSeen(CardProgress(), now)
        assertEquals("p/q3", s.pick(listOf(pack), progress, now, lastShownId = "p/i2")!!.id)
    }

    @Test fun tierNamesParse() {
        assertEquals(Tier.CORE, Tier.parse(null))
        assertEquals(Tier.EXAM, Tier.parse("Exam"))
        assertEquals(Tier.STRETCH, Tier.parse("stretch"))
        assertEquals(null, Tier.parse("hard"))
    }

    @Test fun quickQuestionsAreAnswerableStraightOffAndThoseYouveMetComeFirst() {
        val written = QuestionCard("p/w1", "p", "Explain.", emptyList(), -1, emptyList(), null, false, infoId = "p/i1",
            points = listOf(MarkPoint("a point", listOf("point"))))
        val cards = listOf(info(1), q(1), written, info(2), q(2), info(3), q(3), info(4), q(4))
        val p = Pack("p", "P", "", cards, builtIn = true)
        val met = mapOf(
            "p/i1" to CardProgress(box = 1), "p/i2" to CardProgress(box = 1), "p/i3" to CardProgress(box = 1),
            "p/q2" to CardProgress(box = 2, dueAt = now + 99_999, variant = 1),
            "p/q3" to CardProgress(box = 1, dueAt = now - 1),
            "p/w1" to CardProgress(box = 2, dueAt = now - 1),
        )
        repeat(20) { seed ->
            val picked = Scheduler.quickQuestions(listOf(p), met, now, 3, Random(seed))
            assertEquals(3, picked.size)
            assertTrue(picked.none { it.isWritten }) // never one you'd have to write out
            assertEquals(3, picked.map { it.id }.toSet().size)
            // The due one, then the other one you've met, then a new one whose fact you've read (not q4: its fact is unread).
            assertEquals(listOf("p/q3", "p/q2", "p/q1"), picked.map { it.id })
        }
        // Fewer than three to ask: as many as there are.
        val small = Pack("s", "S", "", listOf(info(1, "s"), q(1, "s")), builtIn = true)
        assertEquals(1, Scheduler.quickQuestions(listOf(small), emptyMap(), now, 3).size)
    }
}
