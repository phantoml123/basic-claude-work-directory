package com.scrollrevise.app.data

import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Are there questions the scheduler never brings up, and do the reviews keep up? A student on the real cards (STUCK=1;
 * STUCK_ACC=0.75 for one who gets some wrong, STUCK_CARDS to stop early): every 10,000 cards, how many reviews are
 * waiting and how late, and at the end any question never mastered with why. Slow: run on its own.
 */
class StuckCardsTest {
    @Test fun everyQuestionCanBeMastered() {
        assumeTrue(System.getenv("STUCK") != null)
        val packs = CardLearner.realPacks()
        val acc = System.getenv("STUCK_ACC")?.toDouble()
        val learner = if (acc == null) CardLearner(packs, 1.0, always = true) else CardLearner(packs, acc)
        val maxCards = System.getenv("STUCK_CARDS")?.toInt() ?: Int.MAX_VALUE
        val qs = packs.flatMap { it.cards }.filterIsInstance<QuestionCard>()
        val perCard = 60_000.0 / 1.3
        var now = 1_700_000_000_000L
        var best = 0
        var since = 0
        var nextReport = 10_000
        while (!learner.complete() && since < 30_000 && learner.shown < maxCards) {
            val start = now
            var t = 0.0
            while (t < 25 * 60_000) { learner.next(now + t.toLong()); t += perCard }
            now = start + 12 * 3_600_000L
            if (learner.everMastered.size > best) { best = learner.everMastered.size; since = 0 } else since += 32
            if (learner.shown >= nextReport) {
                nextReport += 10_000
                val seen = qs.mapNotNull { learner.progress[it.id] }.filter { it.seen }
                val overdue = seen.filter { it.dueAt <= now }.map { (now - it.dueAt) / 86_400_000.0 }.sorted()
                println("BACKLOG at ${learner.shown} cards (${learner.shown / 78} h): ${seen.size} questions met, ${overdue.size} overdue " +
                    "(median ${"%.0f".format(overdue.getOrElse(overdue.size / 2) { 0.0 })} days, longest ${"%.0f".format(overdue.lastOrNull() ?: 0.0)} days), " +
                    "${learner.everMastered.size} mastered, ${learner.mastered()} in the mastered box")
            }
        }
        println("STUCK: ${learner.shown} cards shown, mastered ${learner.everMastered.size}, complete ${learner.complete()}")
        val byId = packs.flatMap { it.cards }.associateBy { it.id }
        for (pack in packs) {
            val unlocked = Scheduler.unlockedTiers(pack) { learner.progress[it.id] ?: CardProgress() }
            for ((i, c) in pack.cards.withIndex()) {
                val p = learner.progress[c.id] ?: CardProgress()
                val stuck = (c is QuestionCard && c.id !in learner.everMastered) || (c is InfoCard && !p.seen)
                if (!stuck) continue
                val info = (c as? QuestionCard)?.infoId?.let { byId[it] }
                println("STUCK ${c.javaClass.simpleName} ${c.id} pack ${pack.id} #$i tier ${(c as? QuestionCard)?.tier ?: (c as InfoCard).tier} unlocked $unlocked " +
                    "box ${p.box} seen ${p.seen} due in ${(p.dueAt - now) / 60_000} min, right ${p.correct} wrong ${p.wrong}; " +
                    "fact ${info?.id} (tier ${(info as? InfoCard)?.tier}, seen ${info?.let { learner.progress[it.id]?.seen }}, in pack ${info?.packId})" +
                    ((c as? QuestionCard)?.let { " written ${it.isWritten} mc ${it.isMultipleChoice}: ${it.prompt.take(70)}" } ?: " ${(c as InfoCard).title}"))
            }
        }
    }
}
