package com.scrollrevise.app.data

import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** What the app remembers about one card. box 0 = not met yet. */
data class CardProgress(
    val box: Int = 0,
    val dueAt: Long = 0L,
    val correct: Int = 0,
    val wrong: Int = 0,
    val lastShownAt: Long = 0L,
    /** The last answer to this question was wrong (so its fact gets shown again first). */
    val lastWrong: Boolean = false,
    /** Which version of the question to show next (it moves on after every answer). */
    val variant: Int = 0,
) {
    val seen: Boolean get() = box > 0
}

/**
 * Simple Leitner-box spaced repetition: get a question right and it moves up a box and comes back
 * later; get it wrong and it drops to box 1 and comes back in a few minutes.
 */
object Leitner {
    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE
    private const val DAY = 24 * HOUR

    const val MAX_BOX = 6
    const val MASTERED_BOX = 4

    /** How long until a question in box N is due again. */
    val INTERVALS = longArrayOf(0, 10 * MINUTE, 1 * HOUR, 8 * HOUR, 1 * DAY, 3 * DAY, 7 * DAY)
    const val RETRY_AFTER_WRONG = 3 * MINUTE

    fun answered(p: CardProgress, correct: Boolean, now: Long): CardProgress =
        if (correct) {
            val box = min(p.box + 1, MAX_BOX)
            p.copy(box = box, dueAt = now + INTERVALS[box], correct = p.correct + 1, lastShownAt = now, lastWrong = false)
        } else {
            p.copy(box = 1, dueAt = now + RETRY_AFTER_WRONG, wrong = p.wrong + 1, lastShownAt = now, lastWrong = true)
        }

    fun infoSeen(p: CardProgress, now: Long): CardProgress =
        p.copy(box = max(p.box, 1), dueAt = now + DAY, lastShownAt = now)
}

/**
 * Picks the next card. Order of preference:
 *  1. a question you dodged last time (pressed Home instead of answering);
 *     then, if you got a question wrong, the fact it's about (again, before the question returns);
 *  2. the rest of the topic you're in the middle of: once a fact has been shown, its questions come
 *     next, before anything else (and if you've been away a while, the fact is shown again first);
 *  3. a mix of questions that are due for review and starting the next topic (packs are worked
 *     through in order, so a fact always comes before the questions about it);
 *  4. once everything has been seen and nothing is due: the question closest to being due, or now
 *     and then a fact as a refresher.
 */
class Scheduler(
    private val random: Random = Random.Default,
    private val reviewChance: Double = 0.5,
    private val refresherChance: Double = 0.25,
) {
    fun pick(
        packs: List<Pack>,
        progress: Map<String, CardProgress>,
        now: Long,
        lastShownId: String? = null,
        pendingId: String? = null,
    ): Card? {
        val all = packs.flatMap { it.cards }
        if (all.isEmpty()) return null
        val byId = all.associateBy { it.id }
        fun p(c: Card) = progress[c.id] ?: CardProgress()
        fun infoFor(q: QuestionCard) = q.infoId?.let { byId[it] } as? InfoCard
        // Never ask a question whose fact hasn't been shown (e.g. a review of a question answered
        // before its fact was rewritten): show the fact instead, and the question comes next.
        fun taught(c: Card): Card = (c as? QuestionCard)?.let { q -> infoFor(q)?.takeIf { !p(it).seen } } ?: c

        // Harder questions (and the facts that go with them) wait until the easier ones in their topic are known (see Tier).
        val unlocked = packs.associate { pack -> pack.id to unlockedTiers(pack, ::p) }
        fun available(c: Card) = when (c) {
            is QuestionCard -> c.tier in unlocked[c.packId].orEmpty()
            is InfoCard -> c.tier in unlocked[c.packId].orEmpty()
            else -> true
        }

        if (pendingId != null) byId[pendingId]?.let { return it }

        // Got a question wrong? Its fact comes back first, as a full card, before the question does.
        val relearn = all.asSequence()
            .filterIsInstance<QuestionCard>()
            .filter { p(it).lastWrong }
            .mapNotNull { q -> infoFor(q)?.takeIf { p(it).lastShownAt < p(q).lastShownAt }?.let { q to it } }
            .filter { (_, info) -> info.id != lastShownId }
            .minByOrNull { (q, _) -> p(q).lastShownAt }
        if (relearn != null) return relearn.second

        // Finish the current topic: a new question whose fact has already been shown.
        val inProgress = packs.mapNotNull { pack ->
            val next = pack.cards.firstOrNull { !p(it).seen && available(it) } as? QuestionCard ?: return@mapNotNull null
            val info = infoFor(next) ?: return@mapNotNull null
            if (p(info).seen) next to info else null
        }.maxByOrNull { (_, info) -> p(info).lastShownAt }
        if (inProgress != null) {
            val (question, info) = inProgress
            val longAgo = now - p(info).lastShownAt > INFO_REFRESH_MS
            return if (longAgo && info.id != lastShownId) info else question
        }

        val due = all.asSequence()
            .filterIsInstance<QuestionCard>()
            .filter { it.id != lastShownId && p(it).seen && p(it).dueAt <= now }
            .sortedBy { p(it).dueAt }
            .toList()

        // The next topic to start in each pack. If a pack's next card is a question whose fact
        // hasn't been shown (it points at a later card), show that fact first.
        val nextNewPerPack = packs.mapNotNull { pack ->
            when (val next = pack.cards.firstOrNull { !p(it).seen && available(it) }) {
                is QuestionCard -> infoFor(next)?.takeIf { !p(it).seen } ?: next
                else -> next
            }
        }
        // Mix subjects, but within a subject work through its topics in order (packs are listed in
        // spec order), so you're not starting ten topics at once. A subject split into components that
        // are learnt side by side (Computer Science's two papers) has a track for each, and the next
        // topic comes from whichever track is further behind, so both move on together.
        val packOf = packs.associateBy { it.id }
        val bySubject = nextNewPerPack.groupBy { card -> packOf.getValue(card.packId).subject }
        val nextNew = if (bySubject.isEmpty()) null else {
            val choices = bySubject.values.toList()[random.nextInt(bySubject.size)]
            val byTrack = choices.groupBy { card -> trackOf(packOf.getValue(card.packId)) }
            if (byTrack.size == 1) choices.first() else {
                // How far through a track you are: the share of its cards you've met (so the two papers move on fact by
                // fact together, rather than a whole topic of one before the other gets a turn).
                fun started(track: String): Double {
                    val inTrack = packs.filter { trackOf(it) == track }.flatMap { it.cards }
                    return inTrack.count { p(it).seen }.toDouble() / inTrack.size.coerceAtLeast(1)
                }
                byTrack.minBy { (track, _) -> started(track) }.value.first()
            }
        }

        if (due.isNotEmpty() && (nextNew == null || random.nextDouble() < reviewChance)) return taught(due.first())
        if (nextNew != null) return nextNew

        // Everything has been met and nothing is due yet: keep practising.
        val candidates = all.filter { available(it) }.let { open -> open.filter { it.id != lastShownId }.ifEmpty { open } }
        val infos = candidates.filterIsInstance<InfoCard>()
        val questions = candidates.filterIsInstance<QuestionCard>()
        if (infos.isNotEmpty() && (questions.isEmpty() || random.nextDouble() < refresherChance)) {
            return infos.minBy { p(it).lastShownAt }
        }
        // (Not always the one nearest due, which brings the same question back again and again: one of the five
        // seen longest ago, at random.)
        return taught(questions.sortedBy { p(it).lastShownAt }.take(5).let { it[random.nextInt(it.size)] })
    }

    companion object {
        /**
         * Up to [n] quick questions from [packs] for a short challenge (mining an asteroid): ones you can answer straight
         * off, so multiple choice or a typed answer, never a written one. Questions you've met before come first (those
         * due for review, then the rest, in a random order), then new ones whose fact you've read, and only then any
         * others. Harder tiers only once they've opened up, as usual. Each comes as its next version.
         */
        fun quickQuestions(
            packs: List<Pack>, progress: Map<String, CardProgress>, now: Long, n: Int = 3, random: Random = Random.Default,
        ): List<QuestionCard> {
            val all = packs.flatMap { it.cards }
            val byId = all.associateBy { it.id }
            fun p(c: Card) = progress[c.id] ?: CardProgress()
            val unlocked = packs.associate { pack -> pack.id to unlockedTiers(pack, ::p) }
            val questions = all.filterIsInstance<QuestionCard>().filter { !it.isWritten && it.tier in unlocked[it.packId].orEmpty() }
            fun taught(q: QuestionCard) = q.infoId?.let { byId[it] }?.let { p(it).seen } ?: true
            val met = questions.filter { p(it).seen }
            val due = met.filter { p(it).dueAt <= now }.shuffled(random)
            val later = met.filter { p(it).dueAt > now }.shuffled(random)
            val fresh = questions.filter { !p(it).seen && taught(it) }.shuffled(random)
            val rest = questions.filter { !p(it).seen && !taught(it) }
            return (due + later + fresh + rest).distinctBy { it.id }.take(n).map { it.withVariant(p(it).variant) }
        }

        /**
         * Which track of its subject a pack is in: Computer Science (H446) has one per component (paper 1,
         * computer systems, and paper 2, algorithms and programming), learnt side by side; every other
         * subject is one track, in specification order.
         */
        fun trackOf(pack: Pack): String = PARALLEL.find(pack.id)?.value ?: pack.subject

        private val PARALLEL = Regex("^h446-\\d")

        /** Come back to a half-finished topic after this long and you get the fact again first. */
        private const val INFO_REFRESH_MS = 60 * 60_000L

        /**
         * Which tiers of [pack]'s cards can come up: core always; exam once every core question has
         * been answered right at least once; stretch once every core and exam question has been.
         * (Spaced repetition keeps reviewing the easier ones alongside.)
         */
        fun unlockedTiers(pack: Pack, p: (Card) -> CardProgress): Set<Tier> {
            val questions = pack.cards.filterIsInstance<QuestionCard>()
            val core = questions.filter { it.tier == Tier.CORE }
            val exam = questions.filter { it.tier == Tier.EXAM }
            val tiers = mutableSetOf(Tier.CORE)
            if (core.all { p(it).correct > 0 }) tiers += Tier.EXAM else return tiers
            if (exam.all { p(it).correct > 0 }) tiers += Tier.STRETCH
            return tiers
        }
    }
}

object CardFrequency {
    /** How many videos until the next card: [every] ± [spread], never less than 1. */
    fun nextGap(every: Int, spread: Int, random: Random = Random.Default): Int {
        val s = max(0, spread)
        return max(1, every + random.nextInt(-s, s + 1))
    }
}

/** Per-pack progress shown on the home screen. */
data class PackStats(val total: Int, val seen: Int, val mastered: Int)

fun Pack.stats(progress: Map<String, CardProgress>): PackStats {
    var seen = 0
    var mastered = 0
    for (c in cards) {
        val p = progress[c.id] ?: continue
        if (p.seen) seen++
        if (c is QuestionCard && p.box >= Leitner.MASTERED_BOX) mastered++
    }
    return PackStats(cards.size, seen, mastered)
}
