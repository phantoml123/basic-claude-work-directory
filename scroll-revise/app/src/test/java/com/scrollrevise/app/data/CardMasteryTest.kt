package com.scrollrevise.app.data

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * How much revision it takes to master every card (every fact read, every question mastered at some point, the home
 * screen's "mastered"), with the real cards and the real scheduler. Gaps are counted in cards, so it's a number of cards
 * whatever the daily pace; hours are those cards at the player's speed. Slow (a minute or two): run on its own with
 * MASTERY=1 (MASTERY_PLAYERS=main,keen,hard). Writes build/card-mastery.md.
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
        val pool = java.util.concurrent.Executors.newFixedThreadPool(players.size.coerceIn(1, 4))
        val results = players.map { pl -> pool.submit<String> { run(packs, pl) } }
        pool.shutdown()
        val out = StringBuilder("# Mastering every card (real cards, real scheduler, gaps counted in cards)\n\n")
        results.forEach { out.append(it.get()) }
        File("build").mkdirs()
        File("build/card-mastery.md").writeText(out.toString())
        println(out)
    }

    private fun run(packs: List<Pack>, pl: Player): String {
        val learner = CardLearner(packs, pl.accuracy)
        val questions = packs.flatMap { it.cards }.filterIsInstance<QuestionCard>()
        val ids = questions.map { it.id }.toHashSet()
        val checkpoints = ArrayList<String>()
        val backlog = ArrayList<Int>()
        var third = -1
        fun hours(cards: Int) = cards / pl.cardsPerMinute / 60
        while (!learner.complete() && learner.shown < 2_000_000) {
            learner.next()
            if (third < 0 && learner.everMastered.size * 3 >= questions.size) third = learner.shown
            if (learner.shown % 5000 == 0) {
                val now = learner.shown.toLong()
                val met = learner.progress.filter { (id, p) -> p.seen && id in ids }.values
                val overdue = met.count { it.dueAt <= now }
                backlog += overdue
                checkpoints += "${learner.shown} cards (${"%.0f".format(hours(learner.shown))} h): met ${met.size}, mastered " +
                    "${learner.everMastered.size} of ${questions.size} (${learner.mastered()} mastered now), $overdue due"
                println("${pl.name}: ${checkpoints.last()}")
            }
        }
        val total = learner.shown
        println("${pl.name} done: $total cards, ${"%.0f".format(hours(total))} h; a third of the questions mastered at $third cards")
        return buildString {
            appendLine("## ${pl.name} (${pl.cardsPerMinute} cards a minute, about ${(pl.accuracy * 100).toInt()}% right at first)")
            appendLine()
            appendLine("- Everything mastered after **$total cards** (${learner.answers} answers, ${"%.1f".format(100.0 * learner.right / learner.answers)}% right): " +
                "**${"%.0f".format(hours(total))} hours** of revision")
            appendLine("- A third of that: **${total / 3} cards, ${"%.0f".format(hours(total / 3))} hours**")
            appendLine("- A third of the questions mastered after $third cards (${"%.0f".format(hours(third))} hours)")
            appendLine("- Reviews due along the way: at most ${backlog.maxOrNull()}, usually ${backlog.sorted().getOrNull(backlog.size / 2)}")
            for (s in listOf("Computer Science (H446)", "Physics A (H556)", "Maths B MEI (H640)")) {
                appendLine("  - $s: ${learner.everMastered(s)} of ${learner.questionCount(s)} questions mastered (${learner.mastered(s)} mastered at the end)")
            }
            appendLine("- Along the way: " + checkpoints.joinToString("; "))
            appendLine()
        }
    }
}
