package com.scrollrevise.app.game

import com.scrollrevise.app.data.CardProgress
import com.scrollrevise.app.data.QuestionCard
import com.scrollrevise.app.data.Tier
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * How much research an answer earns. Harder questions earn more; questions that are new or due earn
 * full rewards, and extra practice on ones that aren't due yet earns less, so the best way to
 * progress is to revise properly. Guessing earns nothing: an answer given (or a fact skipped past)
 * quicker than it could be read pays nothing, a wrong multiple choice answer pays nothing, and while
 * multiple choice answers are coming out at about chance level they pay nothing either. A genuine
 * attempt at a typed or written answer that's wrong still earns a little.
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

    /** Seconds a card has to be on screen before an answer counts: long enough to read it. */
    fun minSeconds(card: QuestionCard) = when {
        card.isWritten -> 10.0
        card.isMultipleChoice -> 4.0
        else -> 5.0
    }

    const val FACT_SECONDS = 3.0

    /** How many recent multiple choice answers the guessing check looks at, and the accuracy it needs. */
    const val GUESS_WINDOW = 20
    const val GUESS_MIN_ANSWERS = 12
    const val GUESS_ACCURACY = 0.4

    /** Multiple choice answers coming out at about chance level (a quarter right with four options): guessing. */
    fun guessing(recent: List<Boolean>) = recent.size >= GUESS_MIN_ANSWERS && recent.count { it } < GUESS_ACCURACY * recent.size

    /** A first read of a fact: nothing if it was skipped straight past. */
    fun forFact(seconds: Double): Int = if (seconds < FACT_SECONDS) 0 else FIRST_FACT

    /**
     * A multiple choice or typed answer, given [seconds] after the card appeared. [guessing] is true
     * while recent multiple choice answers are at about chance level.
     */
    fun forAnswer(card: QuestionCard, before: CardProgress, now: Long, correct: Boolean, seconds: Double = 60.0,
                  guessing: Boolean = false): Int {
        if (seconds < minSeconds(card)) return 0
        if (card.isMultipleChoice && (guessing || !correct)) return 0
        if (!correct) return WRONG
        val f = if (isPractice(before, now)) PRACTICE_FACTOR else 1.0
        return max(1, (base(card.tier) * f).roundToInt())
    }

    /** A written answer, by the marks it got (partly right still earns something per mark). */
    fun forMarks(card: QuestionCard, before: CardProgress, now: Long, marks: Int, seconds: Double = 60.0): Int {
        if (seconds < minSeconds(card)) return 0
        if (marks <= 0) return WRONG
        val f = if (isPractice(before, now)) PRACTICE_FACTOR else 1.0
        return max(1, (base(card.tier) * 0.7 * marks * f).roundToInt())
    }
}
