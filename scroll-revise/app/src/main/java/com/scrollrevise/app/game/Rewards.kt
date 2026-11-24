package com.scrollrevise.app.game

import com.scrollrevise.app.data.CardProgress
import com.scrollrevise.app.data.QuestionCard
import com.scrollrevise.app.data.Tier
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * How much research an answer earns. Harder questions earn more; questions that are new or due earn
 * full rewards, and extra practice on ones that aren't due yet earns less, so the best way to
 * progress is to revise properly. Guessing earns nothing: a wrong multiple choice answer pays nothing,
 * and while multiple choice answers are coming out at about chance level they pay nothing either. There
 * is no timer: an answer counts however quickly it comes. A genuine attempt at a typed or written answer
 * that's wrong still earns a little.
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

    /** Practice: answered before it was due ([now] is the card clock, as [CardProgress.dueAt] is). */
    fun isPractice(before: CardProgress, now: Long) = before.seen && before.dueAt > now

    /** How many recent multiple choice answers the guessing check looks at, and the accuracy it needs. */
    const val GUESS_WINDOW = 20
    const val GUESS_MIN_ANSWERS = 12
    const val GUESS_ACCURACY = 0.4

    /** Multiple choice answers coming out at about chance level (a quarter right with four options): guessing. */
    fun guessing(recent: List<Boolean>) = recent.size >= GUESS_MIN_ANSWERS && recent.count { it } < GUESS_ACCURACY * recent.size

    /**
     * A multiple choice or typed answer. [guessing] is true while recent multiple choice answers are at
     * about chance level.
     */
    fun forAnswer(card: QuestionCard, before: CardProgress, now: Long, correct: Boolean, guessing: Boolean = false): Int {
        if (card.isMultipleChoice && (guessing || !correct)) return 0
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
