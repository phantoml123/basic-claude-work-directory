package com.scrollrevise.app.data

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * How much revision it takes to master every card (every fact read, every question in box [Leitner.MASTERED_BOX] or
 * more, the home screen's "mastered"), with the real cards and the real scheduler, at the balance players' pace: two
 * 25-minute sessions a day. Slow (a few minutes): run on its own with MASTERY=1. Writes build/card-mastery.md.
 */
class CardMasteryTest {
    private class Player(val name: String, val cardsPerMinute: Double, val accuracy: Double)

    @Test fun cardsToMasterEverything() {
        assumeTrue("set MASTERY=1 to run", System.getenv("MASTERY") != null)
        val packs = CardLearner.realPacks()
        val players = (System.getenv("MASTERY_PLAYERS") ?: "main").split(",").map {
            when (it.trim()) {
                "keen" -> Player("Keen", 1.6, 0.9)
                "hard" -> Player("Finding it hard", 1.0, 0.6)
                else -> Player("Main", 1.3, 0.75)
            }
        }
        val out = StringBuilder("# Mastering every card (real cards, real scheduler)\n\n")
        for (pl in players) {
            val learner = CardLearner(packs, pl.accuracy)
            val perCard = 60_000.0 / pl.cardsPerMinute
            val session = 25 * 60_000L
            var now = 1_700_000_000_000L
            var sessions = 0
            val checkpoints = ArrayList<String>()
            var nextCheck = 0
            while (!learner.complete() && sessions < 20_000) {
                val start = now
                var t = 0.0
                while (t < session) {
                    learner.next(now + t.toLong())
                    t += perCard
                }
                now = start + 12 * 3_600_000L
                sessions++
                if (learner.shown >= nextCheck) {
                    nextCheck += 5000
                    checkpoints += "${learner.shown} cards (${"%.0f".format(learner.shown / pl.cardsPerMinute / 60)} h): " +
                        "mastered ${learner.everMastered.size} of ${learner.questionCount()} questions (${learner.mastered()} in the mastered box now)"
                    println("${pl.name}: ${checkpoints.last()}")
                }
            }
            val hours = learner.shown / pl.cardsPerMinute / 60
            out.appendLine("## ${pl.name} (${pl.cardsPerMinute} cards a minute, about ${(pl.accuracy * 100).toInt()}% right, two 25-minute sessions a day)")
            out.appendLine()
            out.appendLine("- Everything mastered after **${learner.shown} cards** (${learner.answers} answers, ${"%.1f".format(100.0 * learner.right / learner.answers)}% right): " +
                "**${"%.0f".format(hours)} hours** of revision over ${sessions / 2} days")
            out.appendLine("- A third of that: **${learner.shown / 3} cards, ${"%.0f".format(hours / 3)} hours**")
            for (s in listOf("Computer Science (H446)", "Physics A (H556)", "Maths B MEI (H640)")) {
                out.appendLine("  - $s: ${learner.everMastered(s)} of ${learner.questionCount(s)} questions mastered (${learner.mastered(s)} in the mastered box at the end)")
            }
            out.appendLine("- Along the way: " + checkpoints.joinToString("; "))
            out.appendLine()
        }
        File("build").mkdirs()
        File("build/card-mastery.md").writeText(out.toString())
        println(out)
    }
}
