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

        /**
         * A real pace to check the hours against: the tester's balance log (app 0.12.0) had 52 cards (36 answers, 16 new
         * facts) in 18.4 minutes of revising, about 5.5 hours into their revision. (Its timer then stopped after 90 s
         * without a touch and when the app went behind another one, so the real time was if anything a little more.)
         */
        const val REAL_SECONDS_PER_CARD = 18.4 * 60 / 52
        /** Where that was, in cards: 5.5 hours at that pace. */
        val REAL_AT = (5.5 * 3600 / REAL_SECONDS_PER_CARD).toInt()

        private fun words(t: String?) = t?.split(Regex("\\s+"))?.count { it.isNotBlank() } ?: 0

        /**
         * About how long a card takes, by what it is: reading at about 200 words a minute (a few seconds more for a
         * picture), then answering (a tap; a short typed answer, longer with the calculator; or about a sentence a mark
         * for a written answer, then the AI marking it), then the result, and the explanation when it was wrong.
         */
        fun seconds(s: CardLearner.Shown): Double = when (val c = s.card) {
            is InfoCard -> (4 + 0.3 * (words(c.title) + words(c.text)) + (if (c.image != null) 5 else 0)) * (if (s.firstTime) 1.0 else 0.6)
            is QuestionCard -> {
                val read = 3 + 0.3 * (words(c.prompt) + c.choices.sumOf { words(it) }) + (if (c.image != null) 4 else 0)
                val answer = when {
                    c.isMultipleChoice -> 3.0
                    c.isWritten -> 10 + 25.0 * c.marks
                    else -> 8.0 + (if (c.calculator) 20 else 0)
                }
                read + answer + 3 + (if (s.correct == false) 0.3 * words(c.explanation) else 0.0)
            }
        }

        fun kind(s: CardLearner.Shown): String = when (val c = s.card) {
            is InfoCard -> if (s.firstTime) "new facts" else "facts again"
            is QuestionCard -> when {
                c.isMultipleChoice -> "multiple choice"
                c.isWritten -> "written"
                c.calculator -> "typed, with the calculator"
                else -> "typed"
            }
        }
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
        // Each kind of card: how many, and the time they'd take (see [seconds]); and the time near [REAL_AT].
        val kinds = java.util.TreeMap<String, Pair<Int, Double>>()
        var modelSeconds = 0.0
        var nearReal = 0.0
        var nearRealCards = 0
        while (!done && learner.shown < 1_500_000) {
            val shown = learner.next() ?: break
            val t = seconds(shown)
            modelSeconds += t
            kinds[kind(shown)] = (kinds[kind(shown)] ?: (0 to 0.0)).let { (n, sec) -> n + 1 to sec + t }
            if (learner.shown in (REAL_AT - 200)..(REAL_AT + 200)) { nearReal += t; nearRealCards++ }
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
            val perCard = nearReal / nearRealCards
            val k = REAL_SECONDS_PER_CARD / perCard
            appendLine("- Time by kind of card (reading and answering; see `seconds`): " + kinds.entries.joinToString(", ") { (kd, v) ->
                "$kd ${v.first} (${Math.round(100.0 * v.first / total)}% of cards, ${Math.round(100 * v.second / modelSeconds)}% of the time, ${"%.0f".format(v.second / v.first)} s each)" })
            appendLine("- At that rate: ${"%.0f".format(modelSeconds / 3600)} hours (${"%.0f".format(modelSeconds / total)} s a card on average). " +
                "Near card $REAL_AT, where the tester measured ${"%.1f".format(REAL_SECONDS_PER_CARD)} s a card, it gives ${"%.1f".format(perCard)} s; " +
                "scaled to match: **${"%.0f".format(k * modelSeconds / 3600)} hours** (${"%.0f".format(k * modelSeconds / total)} s a card)")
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
