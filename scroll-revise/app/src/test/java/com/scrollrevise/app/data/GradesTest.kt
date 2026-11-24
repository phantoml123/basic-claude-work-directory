package com.scrollrevise.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class GradesTest {
    private val now = 10_000L

    @Test fun boundariesGoUpInTens() {
        assertEquals(Grade.U, Grade.of(0.0))
        assertEquals(Grade.U, Grade.of(0.39))
        assertEquals(Grade.E, Grade.of(0.40))
        assertEquals(Grade.C, Grade.of(0.65))
        assertEquals(Grade.A, Grade.of(0.89))
        assertEquals(Grade.A_STAR, Grade.of(0.90))
        assertEquals(Grade.A_STAR, Grade.of(1.0))
    }

    @Test fun aQuestionClimbsTheGradesAsYouKeepGettingItRight() {
        var p = CardProgress()
        var t = now
        assertEquals(Grade.U, Knowledge.grade(p, t)) // never answered
        val grades = (1..7).map {
            p = Spacing.answered(p, true, t)
            t = p.dueAt
            Knowledge.grade(p, p.lastShownAt)
        }
        // Read a minute ago doesn't count yet; it climbs with each right answer at a growing gap, to an A* by the sixth.
        assertEquals(Grade.U, grades[0])
        assertTrue("grades $grades", grades.zipWithNext().all { (a, b) -> b >= a })
        assertTrue("grades $grades", grades[4] < Grade.A_STAR)
        assertEquals(Grade.A_STAR, grades[5])
    }

    @Test fun itTakesPracticeAndAccuracyNotJustMemory() {
        // Known for a long time (a big gap) but only answered twice: no better than a D.
        val twice = CardProgress(box = 6, gap = 3000, correct = 2, lastShownAt = now, recent = 1.0)
        assertEquals(Grade.D, Knowledge.grade(twice, now))
        // A big gap and plenty of answers, but often wrong lately: held down by its accuracy.
        val shaky = CardProgress(box = 6, gap = 3000, correct = 6, wrong = 4, lastShownAt = now, recent = 0.62)
        assertEquals(Grade.C, Knowledge.grade(shaky, now))
        // All three: an A*.
        val known = CardProgress(box = 7, gap = 3000, correct = 8, lastShownAt = now, recent = 1.0)
        assertEquals(Grade.A_STAR, Knowledge.grade(known, now))
    }

    @Test fun aSlipBringsItDownAndItFadesIfLeft() {
        val known = CardProgress(box = 7, gap = 3000, correct = 8, lastShownAt = now, recent = 1.0, dueAt = now + 3000)
        // Got wrong: right down until it's relearnt, then back up only as far as its accuracy allows.
        val slipped = Spacing.answered(known, false, now)
        assertEquals(Grade.U, Knowledge.grade(slipped, now))
        val relearnt = Spacing.answered(slipped, true, slipped.dueAt)
        assertTrue(Knowledge.grade(relearnt, relearnt.lastShownAt) < Grade.A_STAR)
        // Left alone for a long while (40,000 cards of other things), it fades.
        assertTrue(Knowledge.grade(known, now + 40_000) < Grade.A_STAR)
    }

    @Test fun aStarQuestionsStillComeBack() {
        var p = CardProgress(box = 9, gap = Spacing.MAX_GAP, ease = Spacing.EASE_MAX, correct = 12, recent = 1.0, dueAt = now)
        p = Spacing.answered(p, true, now)
        assertTrue(p.dueAt - now <= Spacing.MAX_GAP * (1 + Spacing.SPREAD))
        assertTrue(Spacing.MAX_GAP <= 25_000)
    }

    @Test fun theBasicsAreACExamQuestionsAnAAndStretchAnAStar() {
        fun q(id: String, tier: Tier, marks: Int = 0) = QuestionCard(id, "p", "?", emptyList(), -1, listOf("a"), null, false,
            tier = tier, points = List(marks) { MarkPoint("point $it", listOf("x")) })
        val qs = listOf(q("c1", Tier.CORE), q("c2", Tier.CORE), q("e1", Tier.EXAM, marks = 4), q("e2", Tier.EXAM),
            q("s1", Tier.STRETCH), q("s2", Tier.STRETCH))
        val known = CardProgress(box = 7, gap = 3000, correct = 8, lastShownAt = now, recent = 1.0)
        fun grade(ids: List<String>) = Knowledge.standing(qs, ids.associateWith { known }, now) { 1.0 }.grade
        assertEquals(Grade.U, grade(emptyList()))
        // All the basics, known well: a C.
        assertEquals(Grade.C, grade(listOf("c1", "c2")))
        // The exam questions too: an A (half of them by marks, the 4-mark one: a B).
        assertEquals(Grade.B, grade(listOf("c1", "c2", "e1")))
        assertEquals(Grade.A, grade(listOf("c1", "c2", "e1", "e2")))
        // An A* needs stretch questions as well (half of them is enough on top of everything else).
        assertEquals(Grade.A_STAR, grade(listOf("c1", "c2", "e1", "e2", "s1")))
        // A section without stretch questions shares their part out: core and exam can make an A*.
        val noStretch = qs.filter { it.tier != Tier.STRETCH }
        assertEquals(Grade.A_STAR, Knowledge.standing(noStretch, noStretch.associate { it.id to known }, now) { 1.0 }.grade)
        // Each tier's own average is by marks.
        assertEquals(4.0 / 5 * Knowledge.of(known, now), Knowledge.average(qs.filter { it.tier == Tier.EXAM }, mapOf("e1" to known), now) { 1.0 }.knowledge, 1e-9)
    }

    @Test fun theEstimateLearnsHowFastYouForget() {
        // A student who forgets three times as fast as the model assumes (a third of the stability): answering reviews at
        // their due times, the subject's scale settles near a third, and the estimates then match their answers.
        val rng = Random(4)
        var scale = 1.0
        var predictedSum = 0.0
        var rightSum = 0.0
        repeat(6000) { i ->
            val gap = listOf(25L, 62L, 155L, 387L, 967L)[i % 5]
            val p = CardProgress(box = 4, gap = gap, correct = 6, lastShownAt = 0, recent = 1.0)
            val t = (gap * rng.nextDouble(0.5, 1.5)).toLong()
            val trueChance = Knowledge.recall(p, t, 1.0 / 3)
            val predicted = Knowledge.recall(p, t, scale)
            val right = rng.nextDouble() < trueChance
            scale = Knowledge.calibrated(scale, predicted, right)
            if (i >= 4000) {
                predictedSum += predicted
                rightSum += if (right) 1.0 else 0.0
            }
        }
        assertEquals(1.0 / 3, scale, 0.12)
        assertTrue("predicted ${predictedSum / 2000} vs right ${rightSum / 2000}", abs(predictedSum - rightSum) / 2000 < 0.04)
    }
}
