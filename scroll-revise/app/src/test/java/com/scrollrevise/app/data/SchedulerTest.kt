package com.scrollrevise.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class SchedulerTest {
    private fun info(n: Int) = InfoCard("p/i$n", "p", null, "info $n")
    private fun q(n: Int, pack: String = "p") =
        QuestionCard("$pack/q$n", pack, "q $n?", emptyList(), -1, listOf("a"), null, false, infoId = "$pack/i$n")
    private fun info(n: Int, pack: String) = InfoCard("$pack/i$n", pack, null, "info $n")
    private val pack = Pack("p", "P", "", listOf(info(1), q(1), info(2), q(2)), builtIn = true)
    /** The card clock (cards shown so far). */
    private val now = 10_000L

    private companion object {
        /** Long ago, in cards (well past [Scheduler.INFO_REFRESH]). */
        const val LONG = 500L
    }

    @Test fun introducesNewCardsInOrder() {
        val s = Scheduler(Random(1))
        val progress = HashMap<String, CardProgress>()
        val shown = mutableListOf<String>()
        var last: String? = null
        repeat(4) {
            val c = s.pick(listOf(pack), progress, now, lastShownId = last)!!
            shown += c.id
            last = c.id
            progress[c.id] = if (c is QuestionCard) Spacing.answered(CardProgress(), true, now) else Spacing.infoSeen(CardProgress(), now)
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
            progress[c.id] = if (c is QuestionCard) Spacing.answered(CardProgress(), true, now) else Spacing.infoSeen(CardProgress(), now)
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
            progress[c.id] = if (c is QuestionCard) Spacing.answered(CardProgress(), true, now) else Spacing.infoSeen(CardProgress(), now)
        }
        assertEquals("h446-1-1-1-a/i1", facts[0])
        assertEquals("h446-2-1-1-c/i1", facts[1])
    }

    @Test fun emptyPacksGiveNothing() {
        assertEquals(null, Scheduler().pick(emptyList(), emptyMap(), now))
    }

    @Test fun gapsAreCountedInCardsAndGrowByEase() {
        var p = CardProgress()
        var t = now
        // New, right first time: checked again a few cards later.
        p = Spacing.answered(p, true, t)
        assertEquals(1, p.box)
        assertEquals(t + Spacing.STEP, p.dueAt)
        // Right at the check: learnt, back after [Spacing.LEARNT] cards (give or take its spread).
        t = p.dueAt
        p = Spacing.answered(p, true, t)
        assertEquals(2, p.box)
        assertEquals(Spacing.LEARNT, p.gap)
        // Then each right answer when it's due multiplies the gap by its ease: 62, 155 cards, then (mastered, so a little
        // easier each time) 410, 1,148...
        val gaps = ArrayList<Long>()
        repeat(12) {
            t = p.dueAt
            p = Spacing.answered(p, true, t)
            gaps += p.gap
            assertTrue(abs((p.dueAt - t) - p.gap) <= Spacing.SPREAD * p.gap + 1)
        }
        assertEquals(listOf(62L, 155L, 410L, 1148L), gaps.take(4))
        assertEquals(Spacing.MAX_GAP, gaps.last())
        assertEquals(Spacing.EASE_MAX, p.ease, 1e-9)
        // Wrong: back in a few cards (after its fact), relearnt from half its gap, and a little less easy from now on.
        p = Spacing.answered(p, false, t)
        assertTrue(p.lastWrong)
        assertEquals(t + Spacing.RETRY, p.dueAt)
        assertEquals(Spacing.MAX_GAP / 2, p.gap)
        assertEquals(Spacing.EASE_MAX - Spacing.EASE_DROP, p.ease, 1e-9)
        assertEquals(14, p.correct)
        assertEquals(1, p.wrong)
    }

    @Test fun masteredAfterFourRightAnswersInARowAtGrowingGaps() {
        var p = CardProgress()
        var t = now
        val masteredAfter = (1..6).map {
            p = Spacing.answered(p, true, t)
            t = p.dueAt
            Spacing.mastered(p)
        }
        assertEquals(listOf(false, false, false, true, true, true), masteredAfter)
        // Got wrong: not mastered until it's right again.
        p = Spacing.answered(p, false, t)
        assertEquals(false, Spacing.mastered(p))
        p = Spacing.answered(p, true, p.dueAt)
        assertTrue(Spacing.mastered(p))
    }

    @Test fun aSlipOnAWellKnownQuestionIsRelearntNotStartedAgain() {
        // Known well (a gap of nearly a thousand cards), then got wrong.
        var p = CardProgress(box = 6, gap = 975, dueAt = now, correct = 8)
        p = Spacing.answered(p, false, now)
        assertTrue(p.lastWrong)
        assertEquals(487L, p.gap) // half its gap, not back to the start
        assertEquals(false, Spacing.mastered(p))
        // Right a few cards later (after its fact): it carries on from there, mastered again.
        val retry = p.dueAt
        p = Spacing.answered(p, true, retry)
        assertTrue(Spacing.mastered(p))
        assertTrue(abs((p.dueAt - retry) - 487) <= Spacing.SPREAD * 487 + 1)
        // Right again: on its way up, from its lower ease.
        p = Spacing.answered(p, true, p.dueAt)
        assertEquals((487 * (Spacing.EASE_START - Spacing.EASE_DROP + Spacing.EASE_GAIN)).toLong(), p.gap)
        // A question still being learnt starts its learning again, and its ease isn't touched.
        var young = Spacing.answered(CardProgress(box = 1, dueAt = now), false, now)
        assertEquals(0L, young.gap)
        assertEquals(Spacing.EASE_START, young.ease, 1e-9)
        young = Spacing.answered(young, true, young.dueAt)
        assertEquals(young.lastShownAt + Spacing.STEP, young.dueAt)
        young = Spacing.answered(young, true, young.dueAt)
        assertEquals(Spacing.LEARNT, young.gap)
    }

    @Test fun aQuestionThatKeepsSlippingComesBackMoreOften() {
        var p = CardProgress(box = 4, gap = 156, dueAt = now)
        repeat(10) {
            p = Spacing.answered(p, false, p.dueAt)
            p = Spacing.answered(p, true, p.dueAt)
        }
        assertEquals(Spacing.EASE_MIN, p.ease, 1e-9)
        assertEquals(Spacing.LEARNT, p.gap)
        // Its gap now grows slowly, so it's asked far more often than one that never slipped.
        p = Spacing.answered(p, true, p.dueAt)
        assertEquals((Spacing.LEARNT * Spacing.EASE_MIN).toLong(), p.gap)
    }

    @Test fun aTopicLearntTogetherComesBackSpreadOut() {
        // Sixty questions answered one after another, each moving on to a gap of about a thousand cards.
        val due = (0 until 60).map { i ->
            val at = now + i
            Spacing.answered(CardProgress(box = 5, gap = 390, dueAt = at), true, at).dueAt - at
        }
        // Each comes back about 1,033 cards later, give or take [SPREAD], and the same answer always gives the same gap...
        assertTrue(due.all { abs(it - 1033.0) <= Spacing.SPREAD * 1033 + 1 })
        assertEquals(due[7], Spacing.answered(CardProgress(box = 5, gap = 390, dueAt = now), true, now + 7).dueAt - (now + 7))
        // ...but spread out, not all back together, and not later on average.
        assertTrue("spread over ${due.max() - due.min()} cards", due.max() - due.min() > 150)
        assertEquals(1033.0, due.average(), 0.04 * 1033)
        // The quick checks while it's being learnt aren't varied.
        assertEquals(Spacing.STEP, Spacing.spread(Spacing.STEP, now + 3))
    }

    @Test fun aRightAnswerBeforeItsDueDoesntMoveItOn() {
        val p = Spacing.answered(CardProgress(), true, now) // due in a few cards
        val early = Spacing.answered(p, true, now + 1)
        assertEquals(1, early.box)
        assertEquals(p.dueAt, early.dueAt)
        assertEquals(2, early.correct)
        val onTime = Spacing.answered(early, true, p.dueAt)
        assertEquals(2, onTime.box)
        // A wrong answer counts whenever it comes.
        val wrongEarly = Spacing.answered(onTime, false, onTime.dueAt - 10)
        assertEquals(1, wrongEarly.box)
        assertTrue(wrongEarly.lastWrong)
    }

    @Test fun progressSavedWithTimesMovesOntoTheCardClock() {
        val nowMs = 1_700_000_000_000L
        val day = 86_400_000L
        val clock = 5_000L
        // Box 4 (a day's gap), half way through it: mastered, a gap of 155 cards, half of it left.
        val known = Spacing.fromTimed(CardProgress(box = 4, dueAt = nowMs + day / 2, correct = 4, lastShownAt = nowMs - day / 2), clock, nowMs, 3)
        assertEquals(155L, known.gap)
        assertTrue(Spacing.mastered(known))
        assertEquals(clock + 77, known.dueAt)
        assertEquals(clock - 3, known.lastShownAt)
        // Still being learnt (box 2): learning, due straight away if it was overdue.
        val young = Spacing.fromTimed(CardProgress(box = 2, dueAt = nowMs - 1000, wrong = 2, lastShownAt = nowMs - 3_600_000), clock, nowMs, 1)
        assertEquals(0L, young.gap)
        assertEquals(1, young.box)
        assertEquals(clock, young.dueAt)
        assertEquals(Spacing.EASE_START - 0.3, young.ease, 1e-9) // got wrong twice: a little less easy
        // Four months' gap (box 10): the longest gap in cards. Not met: still not met.
        assertEquals(Spacing.MAX_GAP, Spacing.fromTimed(CardProgress(box = 10, dueAt = nowMs), clock, nowMs, 2).gap)
        assertEquals(false, Spacing.fromTimed(CardProgress(), clock, nowMs, 9).seen)
    }

    @Test fun newTopicsGiveWayAsReviewsPileUp() {
        val big = Pack("p", "P", "", (1..80).flatMap { listOf(info(it), q(it)) }, builtIn = true)
        // The first [n] topics met, read long ago, and their questions due; new topics still to come.
        fun withDue(n: Int) = HashMap<String, CardProgress>().apply {
            for (i in 1..n) {
                put("p/i$i", CardProgress(box = 1, dueAt = now, lastShownAt = now - LONG))
                put("p/q$i", CardProgress(box = 3, gap = 62, dueAt = now - 10, lastShownAt = now - LONG))
            }
        }
        fun newShare(n: Int) = (0 until 400).count { seed -> Scheduler(Random(seed)).pick(listOf(big), withDue(n), now) is InfoCard } / 400.0
        // None due: the next topic. A few: a new topic now and then. As many as [Scheduler.BACKLOG] or more: reviews only.
        assertEquals(1.0, newShare(0), 1e-9)
        assertTrue(newShare(5) in 0.3..0.5)
        assertTrue(newShare(20) < newShare(5))
        assertEquals(0.0, newShare(Scheduler.BACKLOG), 1e-9)
        assertEquals(0.0, newShare(Scheduler.BACKLOG + 10), 1e-9)
    }

    @Test fun theMostAtRiskReviewComesFirst() {
        // One known well and 2,000 cards past its 20,000-card gap; one got wrong 30 cards ago (a three-card gap), its
        // fact already shown again.
        val progress = mapOf(
            "p/i1" to CardProgress(box = 1, dueAt = now, lastShownAt = now - 4 * LONG),
            "p/q1" to CardProgress(box = 10, gap = Spacing.MAX_GAP, dueAt = now - 2000, lastShownAt = now - 4 * LONG),
            "p/q2" to CardProgress(box = 1, dueAt = now - 27, lastShownAt = now - 30, lastWrong = true),
            "p/i2" to CardProgress(box = 1, dueAt = now, lastShownAt = now - 29),
        )
        assertEquals("p/q2", Scheduler(Random(1), reviewChance = 1.0).pick(listOf(pack), progress, now)!!.id)
        // Two equally late (by 200 cards): the one on the shorter gap is the more at risk.
        val late = mapOf(
            "p/i1" to CardProgress(box = 1, dueAt = now, lastShownAt = now - 4 * LONG),
            "p/q1" to CardProgress(box = 6, gap = 975, dueAt = now - 200, lastShownAt = now - 3 * LONG),
            "p/i2" to CardProgress(box = 1, dueAt = now, lastShownAt = now - 4 * LONG),
            "p/q2" to CardProgress(box = 4, gap = 156, dueAt = now - 200, lastShownAt = now - LONG),
        )
        assertEquals("p/q2", Scheduler(Random(1), reviewChance = 1.0).pick(listOf(pack), late, now)!!.id)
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
        val progress = mapOf("p/i1" to CardProgress(box = 1), "p/q1" to CardProgress(box = 5, gap = 390), "p/q2" to CardProgress(box = 2, gap = 25))
        assertEquals(PackStats(total = 4, seen = 3, mastered = 1), pack.stats(progress))
        // Just got wrong: not mastered until it's right again.
        assertEquals(0, pack.stats(progress + ("p/q1" to CardProgress(box = 1, gap = 195, lastWrong = true))).mastered)
    }

    @Test fun questionsComeStraightAfterTheirFactEvenWithOtherPacksAndReviews() {
        val a = Pack("a", "A", "", listOf(info(1, "a"), q(1, "a"), q(2, "a").copy(infoId = "a/i1"), info(3, "a")), true)
        val b = Pack("b", "B", "", listOf(info(1, "b"), q(1, "b")), true)
        val progress = mutableMapOf(
            "a/i1" to CardProgress(box = 1, lastShownAt = now - 1),
            "b/i1" to CardProgress(box = 1, lastShownAt = now - 10),
            "b/q1" to CardProgress(box = 1, dueAt = now - 1), // a review that's due
        )
        repeat(20) { seed ->
            val s = Scheduler(Random(seed), reviewChance = 1.0)
            assertEquals("a/q1", s.pick(listOf(a, b), progress, now, lastShownId = "a/i1")!!.id)
        }
        progress["a/q1"] = CardProgress(box = 1, dueAt = now + 10)
        assertEquals("second question on the same fact", "a/q2",
            Scheduler(Random(1), reviewChance = 1.0).pick(listOf(a, b), progress, now, lastShownId = "a/q1")!!.id)
    }

    @Test fun factIsShownAgainAfterALongBreak() {
        val progress = mapOf("p/i1" to CardProgress(box = 1, lastShownAt = now - Scheduler.INFO_REFRESH - 1))
        val s = Scheduler(Random(1))
        assertEquals("p/i1", s.pick(listOf(pack), progress, now)!!.id)
        val fresh = mapOf("p/i1" to CardProgress(box = 1, lastShownAt = now - 1))
        assertEquals("p/q1", s.pick(listOf(pack), fresh, now)!!.id)
    }

    @Test fun reviewOfAQuestionWhoseFactWasNeverShownShowsTheFactFirst() {
        // q1 was answered (it's due for review) but its fact is new and unseen, e.g. after facts were rewritten.
        val progress = HashMap(mapOf("p/q1" to CardProgress(box = 2, dueAt = now - 1, lastShownAt = now - 100)))
        val s = Scheduler(Random(1), reviewChance = 1.0)
        val first = s.pick(listOf(pack), progress, now)!!
        assertEquals("p/i1", first.id)
        progress["p/i1"] = Spacing.infoSeen(CardProgress(), now)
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
            "a/i1" to Spacing.infoSeen(CardProgress(), now - 40),
            "b/i1" to Spacing.infoSeen(CardProgress(), now - 15),
            "b/q1" to CardProgress(box = 2, dueAt = now - 1, lastShownAt = now - 13), // review due
        )
        // Wrong, and its fact was read a while ago: the fact comes next, whatever else is waiting.
        progress["a/q1"] = Spacing.answered(CardProgress(), correct = false, now = now - 1)
        assertTrue(progress.getValue("a/q1").lastWrong)
        repeat(20) { seed ->
            val s = Scheduler(Random(seed), reviewChance = 1.0)
            assertEquals("a/i1", s.pick(listOf(a, b), progress, now, lastShownId = "a/q1")!!.id)
        }
        // Once it's been shown again it doesn't repeat, and the question waits until it's due.
        progress["a/i1"] = Spacing.infoSeen(progress.getValue("a/i1"), now)
        val next = Scheduler(Random(1), reviewChance = 0.0).pick(listOf(a, b), progress, now + 1, lastShownId = "a/i1")!!
        assertNotEquals("a/i1", next.id)
        assertNotEquals("a/q1", next.id)
        val later = now + Spacing.RETRY
        assertEquals("question returns once due", "a/q1",
            Scheduler(Random(1), reviewChance = 1.0).pick(listOf(a), progress.filterKeys { it.startsWith("a/") }, later, lastShownId = "a/i2")!!.id)

        // Wrong again, just after reading the fact: the answer screen shows the fact, so it isn't shown again as a card.
        progress["a/q1"] = Spacing.answered(progress.getValue("a/q1"), correct = false, now = later)
        repeat(20) { seed ->
            assertNotEquals("a/i1", Scheduler(Random(seed)).pick(listOf(a, b), progress, later + 1, lastShownId = "a/q1")!!.id)
        }

        // Right this time: no repeat of the fact.
        progress["a/q1"] = Spacing.answered(progress.getValue("a/q1"), correct = true, now = later + 9)
        assertNotEquals("a/i1", Scheduler(Random(1)).pick(listOf(a, b), progress, later + 10, lastShownId = "a/q1")!!.id)
    }

    @Test fun aQuestionGotWrongAgainAndAgainWaitsLongerEachTime() {
        // One they can't do yet comes back after 3, 9, 27 and then every 40 cards: not every few cards, nor only rarely.
        var p = CardProgress()
        var t = 100L
        val waits = ArrayList<Long>()
        repeat(6) {
            p = Spacing.answered(p, correct = false, now = t)
            waits += p.dueAt - t
            t = p.dueAt
        }
        assertEquals(listOf(3L, 9L, 27L, 40L, 40L, 40L), waits)
        // Right at last: the next slip starts again from 3.
        p = Spacing.answered(p, correct = true, now = t)
        assertEquals(0, p.misses)
        assertEquals(Spacing.RETRY, Spacing.answered(p, correct = false, now = t + 5).dueAt - (t + 5))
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
        progress["p/i1"] = Spacing.infoSeen(CardProgress(), now)
        // Only the core question is open at first, and nothing locked comes up even as extra practice.
        assertEquals("p/q1", s.pick(listOf(tiered), progress, now)!!.id)
        progress["p/q1"] = Spacing.answered(CardProgress(), false, now)
        assertNotEquals("p/q2", s.pick(listOf(tiered), progress, now, lastShownId = "p/i1")!!.id)
        // Get the core question right once: the exam one opens.
        progress["p/q1"] = Spacing.answered(CardProgress(), true, now)
        assertEquals("p/q2", s.pick(listOf(tiered), progress, now, lastShownId = "p/q1")!!.id)
        assertEquals(setOf(Tier.CORE, Tier.EXAM), Scheduler.unlockedTiers(tiered) { progress[it.id] ?: CardProgress() })
        // Stretch waits until the exam one has been answered right too.
        progress["p/q1"] = CardProgress(box = 3, correct = 3, dueAt = now + 1_000_000)
        progress["p/q2"] = CardProgress(box = 1, wrong = 1, dueAt = now + 1_000_000)
        assertTrue(Tier.STRETCH !in Scheduler.unlockedTiers(tiered) { progress[it.id] ?: CardProgress() })
        progress["p/q2"] = CardProgress(box = 1, correct = 1, dueAt = now + 1_000_000)
        assertEquals("p/q3", s.pick(listOf(tiered), progress, now, lastShownId = "p/q2")!!.id)
    }

    @Test fun aHarderTierOpeningLaterIsANewTopicThatWaitsBehindTheReviews() {
        // A topic read a while ago (1,500 cards), its core question known by now: its two exam questions have opened up.
        val tiered = Pack("p", "P", "", listOf(info(1), tq(1, Tier.CORE), tq(2, Tier.EXAM), tq(4, Tier.EXAM)), builtIn = true)
        val other = Pack("b", "B", "", (1..40).flatMap { listOf(info(it, "b"), q(it, "b")) }, builtIn = true)
        val progress = HashMap<String, CardProgress>()
        progress["p/i1"] = CardProgress(box = 1, dueAt = now, lastShownAt = now - 3 * LONG)
        progress["p/q1"] = CardProgress(box = 5, gap = 390, correct = 3, dueAt = now + 200, lastShownAt = now - 3 * LONG)
        for (i in 1..40) {
            progress["b/i$i"] = CardProgress(box = 1, dueAt = now, lastShownAt = now - 5 * LONG)
            progress["b/q$i"] = CardProgress(box = 5, gap = 390, correct = 2, dueAt = now - 100, lastShownAt = now - 4 * LONG)
        }
        // More reviews waiting than [Scheduler.BACKLOG]: they come first, the opened-up questions don't jump the queue.
        val s = Scheduler(Random(1))
        repeat(20) { k ->
            val c = s.pick(listOf(tiered, other), progress, now + k)!!
            assertTrue("${c.id} came before the reviews", c.id.startsWith("b/q"))
        }
        // Nothing waiting: it comes as a new topic, its fact again first (read long ago), then the new questions.
        for (i in 1..40) progress["b/q$i"] = CardProgress(box = 5, gap = 390, correct = 3, dueAt = now + 300, lastShownAt = now)
        assertEquals("p/i1", s.pick(listOf(tiered, other), progress, now)!!.id)
        progress["p/i1"] = Spacing.infoSeen(progress.getValue("p/i1"), now)
        assertEquals("p/q2", s.pick(listOf(tiered, other), progress, now + 1, lastShownId = "p/i1")!!.id)
    }

    @Test fun stretchFactsOnlyComeWithTheStretchQuestions() {
        val stretchFact = InfoCard("p/i2", "p", "Extra", "The A* detail.", tier = Tier.STRETCH)
        val sq = QuestionCard("p/q3", "p", "hard?", emptyList(), -1, listOf("a"), null, false, infoId = "p/i2", tier = Tier.STRETCH)
        val pack = Pack("p", "P", "", listOf(info(1), tq(1, Tier.CORE), stretchFact, sq, tq(2, Tier.EXAM)), builtIn = true)
        val s = Scheduler(Random(1), reviewChance = 0.0, refresherChance = 0.0)
        val progress = HashMap<String, CardProgress>()
        progress["p/i1"] = Spacing.infoSeen(CardProgress(), now)
        progress["p/q1"] = Spacing.answered(CardProgress(), true, now)
        // The exam question comes before the stretch fact, even though the fact is earlier in the topic.
        assertEquals("p/q2", s.pick(listOf(pack), progress, now, lastShownId = "p/q1")!!.id)
        // While stretch is locked, the stretch fact never comes up, not even as a refresher.
        progress["p/q2"] = Spacing.answered(CardProgress(), false, now)
        val refresher = Scheduler(Random(1), reviewChance = 0.0, refresherChance = 1.0)
        repeat(20) { assertNotEquals("p/i2", refresher.pick(listOf(pack), progress, now + it, lastShownId = "p/q2")!!.id) }
        // Exam question right: the stretch fact comes first, then its question.
        progress["p/q2"] = Spacing.answered(CardProgress(), true, now)
        assertEquals("p/i2", s.pick(listOf(pack), progress, now, lastShownId = "p/q2")!!.id)
        progress["p/i2"] = Spacing.infoSeen(CardProgress(), now)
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
