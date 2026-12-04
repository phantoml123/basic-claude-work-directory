package com.scrollrevise.app.data

import java.io.File
import kotlin.math.min
import kotlin.random.Random

/**
 * A simulated student working through the real cards with the real scheduler ([Scheduler], [Spacing]): what the app
 * would show next, read or answered, and the card's progress updated just as the app does it, on the card clock (cards
 * shown so far), as the app counts gaps. How likely an answer is to be right grows as a question moves up (the more
 * often you've got it right, the better you know it), centred on [accuracy].
 */
class CardLearner(
    val packs: List<Pack>, val accuracy: Double, seed: Int = 1, private val always: Boolean = false,
    /** Questions this student never gets right (one they can't do yet, or won't write out on a phone). */
    private val fails: (QuestionCard) -> Boolean = { false },
    reviewChance: Double = 0.5,
) {
    private val rng = Random(seed)
    private val scheduler = Scheduler(rng, reviewChance = reviewChance)
    val progress = HashMap<String, CardProgress>()
    private var lastShown: String? = null
    private val bySubject = packs.groupBy { it.subject }

    private val questions = packs.flatMap { it.cards }.filterIsInstance<QuestionCard>()
    private val subjectOfPack = packs.associate { it.id to it.subject }

    /** Each subject's recall scale, learnt from the answers as the app learns it (see [Knowledge.calibrated]). */
    val scales = HashMap<String, Double>()
    private val facts = packs.flatMap { it.cards }.filterIsInstance<InfoCard>()

    /** Cards shown so far: facts read (first time or again) and questions answered. It's also the card clock. */
    var shown = 0
        private set
    var answers = 0
        private set
    var right = 0
        private set

    /** What a card showing came to. [firstTime] for a fact read for the first time; [at] the card clock when it was shown. */
    class Shown(val card: Card, val before: CardProgress, val correct: Boolean?, val firstTime: Boolean, val at: Long)

    /**
     * The chance of getting a question right, by how well it's known: better with every time it's been got right (each
     * right answer strengthens the memory, and a slip doesn't wipe that out), from a little under [accuracy] the first
     * time.
     */
    fun chance(p: CardProgress) = if (always) 1.0 else (accuracy - 0.10 + 0.05 * min(p.correct, 9)).coerceIn(0.05, 0.97)

    /** Show the next card, of [subject] (or of any subject). */
    fun next(subject: String? = null): Shown? {
        val ps = if (subject == null) packs else bySubject[subject] ?: return null
        val now = shown.toLong()
        val card = scheduler.pick(ps, progress, now, lastShown, null) ?: return null
        lastShown = card.id
        shown++
        val before = progress[card.id] ?: CardProgress()
        return when (card) {
            is InfoCard -> {
                progress[card.id] = Spacing.infoSeen(before, now)
                Shown(card, before, null, !before.seen, now)
            }
            is QuestionCard -> {
                val correct = !fails(card) && rng.nextDouble() < chance(before)
                // The grades' memory estimate checked against the answer, as the app does.
                if (Knowledge.predictable(before)) {
                    val subject = subjectOfPack[card.packId].orEmpty()
                    val sc = scales[subject] ?: 1.0
                    scales[subject] = Knowledge.calibrated(sc, Knowledge.recall(before, now, sc), correct)
                }
                answers++
                if (correct) right++
                val after = Spacing.answered(before, correct, now).copy(variant = before.variant + 1)
                progress[card.id] = after
                if (Spacing.mastered(after)) everMastered += card.id
                Shown(card, before, correct, false, now)
            }
        }
    }

    /** Questions mastered, as the home screen counts them (a gap of [Spacing.MASTERED_GAP] cards or more). */
    fun mastered(subject: String? = null): Int = packs.filter { subject == null || it.subject == subject }.sumOf { it.stats(progress).mastered }

    /** How well [subject]'s questions are known now, as the app grades it (by marks, every tier). */
    fun standing(subject: String): Knowledge.Standing =
        Knowledge.standing(questions.filter { subjectOfPack[it.packId] == subject }, progress, shown.toLong()) { q ->
            scales[subjectOfPack[q.packId].orEmpty()] ?: 1.0
        }

    fun questionCount(subject: String? = null) = questions.count { subject == null || it.packId in (bySubject[subject]?.map { p -> p.id } ?: emptyList()) }

    /**
     * Questions that have reached mastery ([Spacing.mastered]) at some point. Mastered questions keep coming back for
     * review like any other, further and further apart, and drop back if got wrong, so with thousands of them a few are
     * always on their way back up: this counts each one once it has got there.
     */
    val everMastered = HashSet<String>()

    fun everMastered(subject: String?): Int =
        if (subject == null) everMastered.size else packs.filter { it.subject == subject }.sumOf { p -> p.cards.count { it.id in everMastered } }

    /** Every fact read and every question mastered (each at some point; they're all still reviewed). */
    fun complete(): Boolean = everMastered.size == questions.size && facts.all { progress[it.id]?.seen == true }

    companion object {
        /** The built-in packs, as the app has them. */
        fun realPacks(): List<Pack> {
            val dir = listOf(File("src/main/assets/packs"), File("app/src/main/assets/packs")).first { it.isDirectory }
            return dir.listFiles { f -> f.name.endsWith(".json") }!!.sortedBy { it.name }.map { PackParser.parse(it.readText(), builtIn = true) }
        }
    }
}
