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

    @Test fun sectionsAreGradedByMarksWithExamAndStretchCountingMore() {
        fun q(id: String, tier: Tier, marks: Int = 0) = QuestionCard(id, "p", "?", emptyList(), -1, listOf("a"), null, false,
            tier = tier, points = List(marks) { MarkPoint("point $it", listOf("x")) })
        // Two 1-mark core questions (weight 1 each), a 4-mark exam question (weight 8) and a 1-mark stretch one (weight 2).
        val qs = listOf(q("c1", Tier.CORE), q("c2", Tier.CORE), q("e1", Tier.EXAM, marks = 4), q("s1", Tier.STRETCH))
        val known = CardProgress(box = 7, gap = 3000, correct = 8, lastShownAt = now, recent = 1.0)
        val k = Knowledge.of(known, now)
        // Only the core known: a U, however well.
        val core = Knowledge.standing(qs, mapOf("c1" to known, "c2" to known), now) { 1.0 }
        assertEquals(12.0, core.weight, 1e-9)
        assertEquals(2.0 / 12 * k, core.knowledge, 1e-9)
        assertEquals(Grade.U, core.grade)
        // The exam question too: an A; an A* needs the stretch question as well.
        val exam = Knowledge.standing(qs, mapOf("c1" to known, "c2" to known, "e1" to known), now) { 1.0 }
        assertEquals(Grade.A, exam.grade)
        val all = Knowledge.standing(qs, qs.associate { it.id to known }, now) { 1.0 }
        assertEquals(Grade.A_STAR, all.grade)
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
