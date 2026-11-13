package com.scrollrevise.app.game

import com.scrollrevise.app.data.CardProgress
import com.scrollrevise.app.data.QuestionCard
import com.scrollrevise.app.data.Tier
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * How much research an answer earns. Harder questions earn more; questions that are new or due earn
 * full rewards, and extra practice on ones that aren't due yet earns less, so the best way to
 * progress is to revise properly. Speed never matters, and a wrong answer still earns a little.
 */
object Rewards {
    /** Reading a fact for the first time. */
    const val FIRST_FACT = 3

    fun base(tier: Tier) = when (tier) {
        Tier.CORE -> 10
        Tier.EXAM -> 15
        Tier.STRETCH -> 22
    }

    /** Practice on a question that isn't due yet. */
    const val PRACTICE_FACTOR = 0.4
    const val WRONG = 2

    fun isPractice(before: CardProgress, now: Long) = before.seen && before.dueAt > now

    /** A multiple choice or typed answer. */
    fun forAnswer(card: QuestionCard, before: CardProgress, now: Long, correct: Boolean): Int {
        if (!correct) return WRONG
        val f = if (isPractice(before, now)) PRACTICE_FACTOR else 1.0
        return max(1, (base(card.tier) * f).roundToInt())
    }

    /** A written answer, by the marks it got (partly right still earns something per mark). */
    fun forMarks(card: QuestionCard, before: CardProgress, now: Long, marks: Int): Int {
        if (marks <= 0) return WRONG
        val f = if (isPractice(before, now)) PRACTICE_FACTOR else 1.0
        return max(1, (base(card.tier) * 0.7 * marks * f).roundToInt())
    }
}
