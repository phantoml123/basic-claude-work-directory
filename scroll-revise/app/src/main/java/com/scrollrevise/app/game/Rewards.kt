package com.scrollrevise.app.game

import com.scrollrevise.app.data.CardProgress
import com.scrollrevise.app.data.QuestionCard
import com.scrollrevise.app.data.Tier
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * How much research an answer earns. Harder questions earn more; questions that are new or due earn
 * full rewards, and extra practice on ones that aren't due yet earns less, so the best way to
 * progress is to revise properly. Taking your time never costs anything, but rushing does: a card
 * answered (or a fact skipped past) quicker than anyone could really read it earns less, so tapping
 * through guesses never beats revising. A wrong answer still earns a little.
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

    /** Seconds a card needs on screen for its full reward: enough to read it and think. */
    fun minSeconds(card: QuestionCard) = when {
        card.isWritten -> 20.0
        card.isMultipleChoice -> 8.0
        else -> 10.0
    }

    const val FACT_SECONDS = 5.0

    /**
     * The share of the reward earned in [seconds]: all of it given a fair look, falling off steeply when
     * rushed (so tapping through guesses earns about what honest revision does, never more).
     */
    fun effort(seconds: Double, needed: Double) = Math.pow((seconds / needed).coerceIn(0.0, 1.0), 1.5).coerceAtLeast(0.1)

    /** A first read of a fact, by how long it was on screen. */
    fun forFact(seconds: Double): Int = (FIRST_FACT * effort(seconds, FACT_SECONDS)).roundToInt()

    /** A multiple choice or typed answer, given [seconds] after the card appeared. */
    fun forAnswer(card: QuestionCard, before: CardProgress, now: Long, correct: Boolean, seconds: Double = 60.0): Int {
        val e = effort(seconds, minSeconds(card))
        if (!correct) return (WRONG * e).roundToInt()
        val f = if (isPractice(before, now)) PRACTICE_FACTOR else 1.0
        return max(1, (base(card.tier) * f * e).roundToInt())
    }

    /** A written answer, by the marks it got (partly right still earns something per mark). */
    fun forMarks(card: QuestionCard, before: CardProgress, now: Long, marks: Int, seconds: Double = 60.0): Int {
        val e = effort(seconds, minSeconds(card))
        if (marks <= 0) return (WRONG * e).roundToInt()
        val f = if (isPractice(before, now)) PRACTICE_FACTOR else 1.0
        return max(1, (base(card.tier) * 0.7 * marks * f * e).roundToInt())
    }
}
