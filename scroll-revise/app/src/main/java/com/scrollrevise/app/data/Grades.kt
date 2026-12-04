package com.scrollrevise.app.data

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * A grade, A* to U, from how much of something you know: the share of the marks you'd be expected to get (as an exam on
 * all of it would mark it). The boundaries go up in tens: 90% for an A*, 80% an A and so on down to 40% an E; below
 * that, U.
 */
enum class Grade(val label: String, val from: Double) {
    U("U", 0.0), E("E", 0.40), D("D", 0.50), C("C", 0.60), B("B", 0.70), A("A", 0.80), A_STAR("A*", 0.90);

    companion object {
        fun of(knowledge: Double): Grade = entries.last { knowledge >= it.from - 1e-9 }
    }
}

/**
 * After answering a question: the grade of the section (topic) it's in, how well that section is known (0 to 1), and how
 * many times you've answered this question and got it right.
 */
data class QuestionGrade(val section: String, val grade: Grade, val knowledge: Double, val answers: Int, val right: Int)

/**
 * How well you know a question (0 to 1, and as a grade). It has to be shown three ways, and it's the lowest of them:
 *
 *  - **Memory:** you'd still get it right [AHEAD] cards from now (several hours of other revision) without seeing it
 *    again, so something you read a minute ago doesn't count as known yet. Memory fades the way spaced repetition models
 *    it (FSRS's forgetting curve): a question with stability S (cards) is recalled with probability 1 / (1 + t / 9S)
 *    after t cards, 90% at t = S. Its stability is the gap it has reached (which the scheduler grows as you keep getting
 *    it right; see [Spacing]): a few cards while it's being learnt, thousands once it's known well, next to nothing just
 *    after you got it wrong. Every time a question you've met comes back, this estimate is checked against whether you
 *    got it right, and the stabilities for that subject are scaled to match ([calibrated]): if you forget faster than
 *    the model expects your grades come down to meet it, and if you remember better they go up.
 *  - **Accuracy:** how often you've got it right lately ([CardProgress.recent]: a running average, recent answers
 *    counting most), so a question you keep slipping on can't be an A* however recently you got it right.
 *  - **Practice:** enough answers to be sure ([PRACTICE]): one right answer can't make anything better than an E, and an
 *    A* takes at least six.
 *
 * A question you keep getting right is fully known by about its sixth answer at growing gaps; a slip, or leaving it too
 * long, brings it down.
 *
 * Grades are for sections (topics) and subjects, not single questions, and each tier is a rung of the ladder
 * ([TIER_SHARE]): the core questions are worth 62% of the grade, so knowing all the basics well is a C; the exam
 * questions are the next 23%, taking you from a C to an A; and the stretch questions the last 15%, from an A to an A*
 * (about half of them, on top of everything else, makes the 90% an A* needs). Within a tier it's the average of its
 * questions by marks (a 4-mark written question counts four times a 1-mark one), the ones you haven't met counting as
 * nothing. A section without one of the tiers shares that tier's part out among the others.
 */
object Knowledge {
    /** How far ahead (in cards) the memory part looks: about a week of revision at an hour a day. */
    const val AHEAD = 500L
    /** How quickly a subject's estimate follows your answers. */
    const val RATE = 0.05
    const val SCALE_MIN = 0.2
    const val SCALE_MAX = 5.0

    /** The most a question can count as known after this many answers: E, D, C, B, A, and A* from six. */
    val PRACTICE = doubleArrayOf(0.0, 0.45, 0.55, 0.65, 0.75, 0.85, 1.0)

    /** How long (in cards) [p] is expected to last between reviews: 0 if it's never been answered. */
    fun stability(p: CardProgress): Double = when {
        p.correct + p.wrong == 0 -> 0.0
        p.lastWrong -> Spacing.RETRY.toDouble()
        p.gap == 0L -> Spacing.STEP.toDouble()
        else -> p.gap.toDouble()
    }

    /** The chance of getting [p] right [ahead] cards after [now] (the card clock), with stabilities times [scale]. */
    fun recall(p: CardProgress, now: Long, scale: Double = 1.0, ahead: Long = 0L): Double {
        val s = stability(p) * scale
        if (s <= 0) return 0.0
        val t = max(0L, now - p.lastShownAt) + ahead
        return 1.0 / (1.0 + t / (9.0 * s))
    }

    fun answers(p: CardProgress) = p.correct + p.wrong

    /** How often it's been right lately (0 if never answered). */
    fun accuracy(p: CardProgress): Double = when {
        answers(p) == 0 -> 0.0
        p.recent >= 0 -> p.recent
        else -> p.correct.toDouble() / answers(p)
    }

    /** How well [p] is known, 0 to 1: the lowest of its memory, accuracy and practice. 0 for a question never answered. */
    fun of(p: CardProgress, now: Long, scale: Double = 1.0): Double =
        minOf(recall(p, now, scale, AHEAD), accuracy(p), PRACTICE[min(answers(p), PRACTICE.size - 1)])

    fun grade(p: CardProgress, now: Long, scale: Double = 1.0): Grade = Grade.of(of(p, now, scale))

    /**
     * Whether an answer to [p] tests the memory estimate: a review of a question that's been learnt (not one still being
     * learnt, a few cards after it was first read, which says little about how long it'll last, and not the retry after
     * getting it wrong).
     */
    fun predictable(p: CardProgress) = p.gap > 0 && !p.lastWrong

    /**
     * A subject's scale after an answer to a question whose chance of being right (by memory) was [predicted]: up when
     * it was right, down when it was wrong, by how surprising that was (the step that makes the estimates match your
     * answers in the long run).
     */
    fun calibrated(scale: Double, predicted: Double, correct: Boolean): Double {
        val y = if (correct) 1.0 else 0.0
        return (scale * exp(RATE * (y - predicted))).coerceIn(SCALE_MIN, SCALE_MAX)
    }

    /**
     * How much of a grade each tier is: the basics up to a C, the exam questions from there to an A, the stretch
     * questions from there to an A*.
     */
    val TIER_SHARE = mapOf(Tier.CORE to 0.62, Tier.EXAM to 0.23, Tier.STRETCH to 0.15)

    /** How many marks a question is worth (written questions their marks, the rest one). */
    fun marks(q: QuestionCard): Int = if (q.isWritten) max(1, q.marks) else 1

    /** How well some questions are known (0 to 1), and how many marks they're worth. */
    class Standing(val knowledge: Double, val weight: Double) {
        val grade: Grade get() = Grade.of(knowledge)
    }

    /** The average over [questions] by marks (the ones never answered counting as nothing), whatever their tier. */
    fun average(questions: List<QuestionCard>, progress: Map<String, CardProgress>, now: Long, scale: (QuestionCard) -> Double): Standing {
        var sum = 0.0
        var total = 0.0
        for (q in questions) {
            val m = marks(q).toDouble()
            total += m
            progress[q.id]?.let { sum += m * of(it, now, scale(q)) }
        }
        return Standing(if (total == 0.0) 0.0 else sum / total, total)
    }

    /** A section's or subject's standing: each tier's average, as its rung of the ladder ([TIER_SHARE]). */
    fun standing(questions: List<QuestionCard>, progress: Map<String, CardProgress>, now: Long, scale: (QuestionCard) -> Double): Standing {
        val byTier = questions.groupBy { it.tier }
        val present = TIER_SHARE.filterKeys { (byTier[it]?.size ?: 0) > 0 }
        val shares = present.values.sum()
        if (shares <= 0) return Standing(0.0, 0.0)
        var k = 0.0
        var weight = 0.0
        for ((tier, share) in present) {
            val st = average(byTier.getValue(tier), progress, now, scale)
            k += share / shares * st.knowledge
            weight += st.weight
        }
        return Standing(k, weight)
    }

    /** All of [packs]' questions, and split by tier (core, exam, stretch). */
    fun standings(packs: List<Pack>, progress: Map<String, CardProgress>, now: Long, scale: (QuestionCard) -> Double): Pair<Standing, Map<Tier, Standing>> {
        val qs = packs.flatMap { it.cards }.filterIsInstance<QuestionCard>()
        return standing(qs, progress, now, scale) to Tier.entries.associateWith { t -> average(qs.filter { it.tier == t }, progress, now, scale) }
    }
}
