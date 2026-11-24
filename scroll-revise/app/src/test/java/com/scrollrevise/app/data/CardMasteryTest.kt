package com.scrollrevise.app.data

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * How much revision it takes to get an A* in every subject, as the app grades it (see [Knowledge]: every question, core,
 * exam and stretch, by marks; memory, accuracy and practice), with the real cards and the real scheduler. Gaps are
 * counted in cards, so it's a number of cards whatever the daily pace; hours are those cards at the player's speed.
 * Also: the grades after [THIS_VERSION] cards (how far this version of the game takes the main player). Slow: run on
 * its own with MASTERY=1 (MASTERY_PLAYERS=main,keen,hard). Writes build/card-mastery.md.
 */
class CardMasteryTest {
    private class Player(val name: String, val cardsPerMinute: Double, val accuracy: Double)

    private companion object {
        /** About how many cards this version of the game takes the main player (docs/balance.md). */
        const val THIS_VERSION = 12_470
        val SUBJECTS = listOf("Computer Science (H446)", "Physics A (H556)", "Maths B MEI (H640)")
    }

    @Test fun cardsToAnAStarInEverySubject() {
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
        val out = StringBuilder("# Revising to an A* in every subject (real cards, real scheduler, the app's grades)\n\n")
        results.forEach { out.append(it.get()) }
        File("build").mkdirs()
        File("build/card-mastery.md").writeText(out.toString())
        println(out)
    }

    private fun run(packs: List<Pack>, pl: Player): String {
        val learner = CardLearner(packs, pl.accuracy)
        val checkpoints = ArrayList<String>()
        val backlog = ArrayList<Int>()
        var atThisVersion = ""
        fun hours(cards: Int) = cards / pl.cardsPerMinute / 60
        fun grades() = SUBJECTS.associateWith { learner.standing(it) }
        fun describe(g: Map<String, Knowledge.Standing>) =
            g.entries.joinToString(", ") { (s, st) -> "${s.substringBefore(" (")} ${st.grade.label} (${Math.round(st.knowledge * 100)}%)" }
        val questionIds = packs.flatMap { it.cards }.filterIsInstance<QuestionCard>().map { it.id }.toHashSet()
        var done = false
        while (!done && learner.shown < 1_500_000) {
            learner.next()
            if (learner.shown == THIS_VERSION) atThisVersion = describe(grades())
            if (learner.shown % 1000 == 0) {
                val g = grades()
                done = g.values.all { it.knowledge >= Grade.A_STAR.from }
                if (learner.shown % 10_000 == 0 || done) {
                    val now = learner.shown.toLong()
                    val due = learner.progress.count { (id, p) -> id in questionIds && p.seen && p.dueAt <= now }
                    backlog += due
                    checkpoints += "${learner.shown} cards (${"%.0f".format(hours(learner.shown))} h): ${describe(g)}; $due due"
                    println("${pl.name}: ${checkpoints.last()}")
                }
            }
        }
        val total = learner.shown
        // Where a third of the way gets you (the cards, at the same pace): replayed from scratch.
        val again = CardLearner(packs, pl.accuracy)
        repeat(total / 3) { again.next() }
        val atThird = SUBJECTS.associateWith { again.standing(it) }
        println("${pl.name} done: $total cards, ${"%.0f".format(hours(total))} h")
        return buildString {
            appendLine("## ${pl.name} (${pl.cardsPerMinute} cards a minute, about ${(pl.accuracy * 100).toInt()}% right at first)")
            appendLine()
            appendLine("- An A* in every subject after **$total cards** (${learner.answers} answers, ${"%.1f".format(100.0 * learner.right / learner.answers)}% right): " +
                "**${"%.0f".format(hours(total))} hours** of revision")
            appendLine("- A third of that: **${total / 3} cards, ${"%.0f".format(hours(total / 3))} hours**, where the grades are ${describe(atThird)}")
            appendLine("- After $THIS_VERSION cards (this version of the game, for the main player): $atThisVersion")
            appendLine("- How fast each subject is forgotten against the model (learnt from the answers): " +
                SUBJECTS.joinToString(", ") { "${it.substringBefore(" (")} ${"%.2f".format(learner.scales[it] ?: 1.0)}" })
            appendLine("- Reviews due along the way: at most ${backlog.maxOrNull()}, usually ${backlog.sorted().getOrNull(backlog.size / 2)}")
            appendLine("- Along the way: " + checkpoints.joinToString("; "))
            appendLine()
        }
    }
}
