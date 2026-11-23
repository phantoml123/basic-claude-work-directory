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
        // MASTERY_MINUTES: minutes of revision a day, one or more (each in 25-minute sessions spread through the day).
        val minutes = (System.getenv("MASTERY_MINUTES") ?: "50").split(",").map { it.trim().toInt() }
        val jobs = players.flatMap { pl -> minutes.map { pl to it } }
        val pool = java.util.concurrent.Executors.newFixedThreadPool(jobs.size.coerceIn(1, 4))
        val results = jobs.map { (pl, perDay) -> pool.submit<String> { run(packs, pl, perDay) } }
        pool.shutdown()
        val out = StringBuilder("# Mastering every card (real cards, real scheduler)\n\n")
        results.forEach { out.append(it.get()) }
        File("build").mkdirs()
        File("build/card-mastery.md").writeText(out.toString())
        println(out)
    }

    private fun run(packs: List<Pack>, pl: Player, perDay: Int): String {
        val out = StringBuilder()
        run {
            val learner = CardLearner(packs, pl.accuracy)
            val perCard = 60_000.0 / pl.cardsPerMinute
            val sessionsPerDay = (perDay / 25).coerceAtLeast(1)
            val session = perDay / sessionsPerDay * 60_000L
            var now = 1_700_000_000_000L
            var sessions = 0
            val checkpoints = ArrayList<String>()
            val questionIds = packs.flatMap { it.cards }.filterIsInstance<QuestionCard>().map { it.id }.toHashSet()
            val backlog = ArrayList<Int>()
            var nextCheck = 0
            while (!learner.complete() && sessions < 20_000) {
                val start = now
                var t = 0.0
                while (t < session) {
                    learner.next(now + t.toLong())
                    t += perCard
                }
                now = start + 24 * 3_600_000L / sessionsPerDay
                sessions++
                if (learner.shown >= nextCheck) {
                    nextCheck += 5000
                    val met = learner.progress.entries.filter { (id, p) -> p.seen && id in questionIds }.map { it.value }
                    val overdue = met.filter { it.dueAt <= now }.map { (now - it.dueAt) / 86_400_000.0 }.sorted()
                    backlog += overdue.size
                    checkpoints += "${learner.shown} cards (${"%.0f".format(learner.shown / pl.cardsPerMinute / 60)} h): " +
                        "met ${met.size}, mastered ${learner.everMastered.size} of ${learner.questionCount()} (${learner.mastered()} in the mastered box now), " +
                        "${overdue.size} overdue (median ${"%.1f".format(overdue.getOrElse(overdue.size / 2) { 0.0 })} days)"
                    println("${pl.name} $perDay min/day: ${checkpoints.last()}")
                }
            }
            val hours = learner.shown / pl.cardsPerMinute / 60
            out.appendLine("## ${pl.name} (${pl.cardsPerMinute} cards a minute, about ${(pl.accuracy * 100).toInt()}% right, $perDay minutes a day)")
            out.appendLine()
            out.appendLine("- Everything mastered after **${learner.shown} cards** (${learner.answers} answers, ${"%.1f".format(100.0 * learner.right / learner.answers)}% right): " +
                "**${"%.0f".format(hours)} hours** of revision over ${sessions / sessionsPerDay} days")
            out.appendLine("- A third of that: **${learner.shown / 3} cards, ${"%.0f".format(hours / 3)} hours**")
            out.appendLine("- Reviews waiting (overdue) along the way: at most ${backlog.maxOrNull()}, usually ${backlog.sorted().getOrNull(backlog.size / 2)}")
            for (s in listOf("Computer Science (H446)", "Physics A (H556)", "Maths B MEI (H640)")) {
                out.appendLine("  - $s: ${learner.everMastered(s)} of ${learner.questionCount(s)} questions mastered (${learner.mastered(s)} in the mastered box at the end)")
            }
            out.appendLine("- Along the way: " + checkpoints.joinToString("; "))
            out.appendLine()
        }
        return out.toString()
    }
}
