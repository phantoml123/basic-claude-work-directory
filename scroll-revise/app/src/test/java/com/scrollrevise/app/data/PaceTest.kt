package com.scrollrevise.app.data

import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * How fast a student gets on to new material (PACE=1; slow-ish, so opt-in): Maths only, from the start, a student who
 * gets most questions right but can never get one written proof (√2 is irrational) right. Over the first cards: how
 * many facts are taught, how the cards shown split up, and how often the one they can't do comes back.
 */
class PaceTest {
    @Test fun maths() {
        assumeTrue(System.getenv("PACE") != null)
        val packs = CardLearner.realPacks().filter { it.subject.startsWith("Maths") }
        for (rc in (System.getenv("PACE_RC") ?: "0.5").split(',').map { it.toDouble() }) for (acc in listOf(0.85, 0.7)) for (seed in 1..3) {
            val hard = { q: QuestionCard -> q.isWritten && q.prompt.contains("√2 is irrational") }
            val l = CardLearner(packs, acc, seed, fails = hard, reviewChance = rc)
            val counts = LinkedHashMap<Int, String>()
            var newFacts = 0; var againFacts = 0; var newQ = 0; var reviews = 0; var hardShown = 0; var firstHardAt = -1
            var lastHardAt = -1
            for (n in 1..600) {
                val s = l.next("Maths B MEI (H640)") ?: break
                when (val c = s.card) {
                    is InfoCard -> if (s.firstTime) newFacts++ else againFacts++
                    is QuestionCard -> {
                        if (s.before.seen) reviews++ else newQ++
                        if (hard(c)) { hardShown++; if (firstHardAt < 0) firstHardAt = n; lastHardAt = n }
                    }
                }
                if (n in listOf(100, 200, 300, 600)) counts[n] = "$newFacts new facts, $againFacts facts again, $newQ new questions, $reviews reviews"
            }
            println("PACE rc $rc acc $acc seed $seed: " + counts.entries.joinToString(" | ") { "${it.key}: ${it.value}" })
            println("PACE   the one they can't do: shown $hardShown times (first at card $firstHardAt, last at $lastHardAt)")
        }
    }
}
