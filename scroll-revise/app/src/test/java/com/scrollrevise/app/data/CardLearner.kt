package com.scrollrevise.app.data

import java.io.File
import kotlin.random.Random

/**
 * A simulated student working through the real cards with the real scheduler ([Scheduler], [Leitner]): what the app
 * would show next, read or answered, and the card's progress updated just as the app does it. How likely an answer is
 * to be right grows as a question moves up the boxes (the more often you've got it right, the better you know it),
 * centred on [accuracy].
 */
class CardLearner(val packs: List<Pack>, val accuracy: Double, seed: Int = 1, private val always: Boolean = false) {
    private val rng = Random(seed)
    private val scheduler = Scheduler(rng)
    val progress = HashMap<String, CardProgress>()
    private var lastShown: String? = null
    private val bySubject = packs.groupBy { it.subject }

    private val questions = packs.flatMap { it.cards }.filterIsInstance<QuestionCard>()
    private val facts = packs.flatMap { it.cards }.filterIsInstance<InfoCard>()

    /** Cards shown so far: facts read (first time or again) and questions answered. */
    var shown = 0
        private set
    var answers = 0
        private set
    var right = 0
        private set

    /** What a card showing came to. [firstTime] for a fact read for the first time. */
    class Shown(val card: Card, val before: CardProgress, val correct: Boolean?, val firstTime: Boolean)

    /** The chance of getting a question right, by how well it's known (its box). */
    fun chance(p: CardProgress) = if (always) 1.0 else (accuracy - 0.10 + 0.05 * p.box).coerceIn(0.05, 0.97)

    /** Show the next card, of [subject] (or of any subject), at [now]. */
    fun next(now: Long, subject: String? = null): Shown? {
        val ps = if (subject == null) packs else bySubject[subject] ?: return null
        val card = scheduler.pick(ps, progress, now, lastShown, null) ?: return null
        lastShown = card.id
        shown++
        val before = progress[card.id] ?: CardProgress()
        return when (card) {
            is InfoCard -> {
                progress[card.id] = Leitner.infoSeen(before, now)
                Shown(card, before, null, !before.seen)
            }
            is QuestionCard -> {
                val correct = rng.nextDouble() < chance(before)
                answers++
                if (correct) right++
                val after = Leitner.answered(before, correct, now).copy(variant = before.variant + 1)
                progress[card.id] = after
                if (Leitner.mastered(after)) everMastered += card.id
                Shown(card, before, correct, false)
            }
        }
    }

    /** Questions mastered, as the home screen counts them (box [Leitner.MASTERED_BOX] or more). */
    fun mastered(subject: String? = null): Int = packs.filter { subject == null || it.subject == subject }.sumOf { it.stats(progress).mastered }

    fun questionCount(subject: String? = null) = questions.count { subject == null || it.packId in (bySubject[subject]?.map { p -> p.id } ?: emptyList()) }

    /**
     * Questions that have reached mastery (box [Leitner.MASTERED_BOX]) at some point. Mastered questions keep coming back
     * for review like any other (every week at the top box) and drop back if got wrong, so with thousands of them a few
     * are always on their way back up: this counts each one once it has got there.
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
