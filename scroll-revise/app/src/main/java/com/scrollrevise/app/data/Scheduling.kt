package com.scrollrevise.app.data

import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * What the app remembers about one card. Times are on the card clock: how many cards had been shown (facts read and
 * questions answered, everywhere in the app) at that moment, so gaps are counted in cards, not hours or days.
 */
data class CardProgress(
    /** 0 = not met yet; 1 = being learnt (or relearnt); then one more for each right answer at its gap after that. */
    val box: Int = 0,
    /** When it's next due, on the card clock. */
    val dueAt: Long = 0L,
    val correct: Int = 0,
    val wrong: Int = 0,
    /** When it was last shown, on the card clock. */
    val lastShownAt: Long = 0L,
    /** The last answer to this question was wrong (so its fact gets shown again first). */
    val lastWrong: Boolean = false,
    /** Which version of the question to show next (it moves on after every answer). */
    val variant: Int = 0,
    /** Its gap once it's learnt, in cards (0 while it's still being learnt for the first time). */
    val gap: Long = 0L,
    /** How fast its gap grows with each right answer (lower for questions often got wrong). */
    val ease: Double = Spacing.EASE_START,
    /** How often it's been right lately: a running average of its answers (1 right, 0 wrong), each new one counting
     *  for [Spacing.RECENT_WEIGHT]; -1 before it's been answered. */
    val recent: Double = -1.0,
    /** Wrong answers in a row (0 once it's right): each one puts the next try further off ([Spacing.retryGap]). */
    val misses: Int = 0,
) {
    val seen: Boolean get() = box > 0
}

/**
 * Spaced repetition counted in cards, after Anki: the gap before a question comes back is how many other cards are shown
 * in between, not how long, so it's the same however much or little you revise in a day, and a day off doesn't pile up
 * reviews.
 *
 * A new question (after its fact): right, and it comes back [STEP] cards later to check it stuck; right again and it's
 * learnt, back after [LEARNT] cards; then each right answer when it's due multiplies its gap by its ease (2.5 to start),
 * so a question you know climbs away fast: 25, 62, 155 cards. Mastered once its gap reaches [MASTERED_GAP]: four right
 * answers in a row at growing gaps, with nothing wrong since. Mastered questions keep coming back, further and further
 * apart, and each time one is right again it gets a little easier ([EASE_GAIN]), the way Anki's "easy" does, so what
 * you know well takes up less of your revision (410, 1,148, 3,386, 10,497 cards), but never stops coming back:
 * [MAX_GAP] at most. (How well you know each question, as a grade, is [Knowledge].)
 *
 * Get one wrong and you relearn it: the question comes back [RETRY] cards later, and if you keep getting it wrong, a
 * little later each time ([retryGap]: 3, 9, 27, 81 cards), so one you can't do yet doesn't crowd out everything else.
 * Its fact comes back first if it's been a while since you read it (the answer screen shows it anyway). A slip on a
 * question you knew doesn't throw that away: once it's right again it carries on from half its gap (Anki's lapse), and
 * its ease drops a little, so a question that keeps slipping comes back more often from then on. Answering again before
 * it's due (practice) counts as right but doesn't move it on: the gap is what each step tests.
 */
/**
 * This question as it comes up next, given its [progress]: its next version, and for a maths skill how much of the
 * working the student does (see [QuestionCard.fade]). Met for the first time (after its worked example), they do the
 * last step and the answer; once they've got it right, the last two; after that just the answer, as in the exam. Got
 * wrong last time, they do every step again, laid out.
 */
fun QuestionCard.withProgress(progress: CardProgress): QuestionCard {
    val shown = withVariant(progress.variant)
    if (!shown.isSkill) return shown
    val steps = shown.skillVersion?.steps?.size ?: 0
    val fade = when {
        steps == 0 -> 0
        progress.lastWrong -> steps
        progress.correct == 0 -> 1
        progress.correct == 1 -> minOf(2, steps)
        else -> 0
    }
    return shown.copy(fade = fade)
}

object Spacing {
    /** A new question, right the first time: checked again this many cards later. */
    const val STEP = 5L
    /** Learnt (right twice): its first real gap, in cards. */
    const val LEARNT = 25L
    /** Mastered once its gap is this many cards or more (four right answers in a row, at gaps growing from [STEP]). */
    const val MASTERED_GAP = 150L
    /**
     * The longest gap, in cards (about 250 hours of revision): however well a question is known, it comes back. No
     * shorter: with every one of thousands of questions coming back at least this often, keeping them all costs
     * (questions / this) reviews per card shown, about a third of your revision once everything's known; any shorter
     * and keeping what you know would leave no room to learn the rest.
     */
    const val MAX_GAP = 20_000L
    /** How much each new answer counts in a question's running average of right answers ([CardProgress.recent]). */
    const val RECENT_WEIGHT = 0.3
    /** A wrong answer: the question comes back this many cards later; wrong again, three times as long ([retryGap]). */
    const val RETRY = 3L
    /** The longest wait after wrong answers in a row. */
    const val RETRY_MAX = 81L

    /** How long a question waits after [misses] wrong answers in a row: 3, 9, 27, then 81 cards. */
    fun retryGap(misses: Int): Long {
        var g = RETRY
        repeat((misses - 1).coerceIn(0, 10)) { g *= 3 }
        return min(RETRY_MAX, g)
    }
    const val EASE_START = 2.5
    const val EASE_MIN = 1.3
    const val EASE_MAX = 3.5
    /** How much easier a mastered question gets each time it's right again. */
    const val EASE_GAIN = 0.15
    /** How much a slip lowers a question's ease. */
    const val EASE_DROP = 0.2
    /** After a slip, the share of its gap it carries on from once relearnt. */
    const val LAPSE_KEEP = 0.5

    /**
     * How much the longer gaps vary, either way (a share of the gap). Without it, questions learnt together (a topic in
     * one sitting) would come back together at every gap ever after, a pile of reviews at once each time; varied, they
     * spread out and the reviews stay steady.
     */
    const val SPREAD = 0.15

    /**
     * [base] varied by up to [SPREAD] either way (gaps of [LEARNT] or more). How much is worked out from when it was
     * answered ([now], the card clock) and the gap, so it differs from question to question but is the same every time
     * for the same answer.
     */
    fun spread(base: Long, now: Long): Long {
        if (base < LEARNT) return base
        // SplitMix64's finaliser: a well-mixed 64-bit number, then its top 53 bits as a number in [0, 1).
        var z = (now + 1) * -0x61c8864680b583ebL + base
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        z = z xor (z ushr 31)
        val u = (z ushr 11).toDouble() / (1L shl 53).toDouble()
        return base + ((u * 2 - 1) * SPREAD * base).toLong()
    }

    /** Due for review now (a question never answered always is). */
    fun isDue(p: CardProgress, now: Long) = p.dueAt <= now

    /** [p] answered at [now] (the card clock), right or wrong. */
    fun answered(p: CardProgress, correct: Boolean, now: Long): CardProgress {
        val y = if (correct) 1.0 else 0.0
        val recent = if (p.recent < 0) y else p.recent + RECENT_WEIGHT * (y - p.recent)
        return move(p, correct, now).copy(recent = recent)
    }

    private fun move(p: CardProgress, correct: Boolean, now: Long): CardProgress {
        if (!correct) {
            // A slip on a learnt question: relearn it, then carry on from half its gap, a little less easy from now on.
            val learnt = p.gap > 0
            val misses = p.misses + 1
            return p.copy(
                box = 1, dueAt = now + retryGap(misses), wrong = p.wrong + 1, lastShownAt = now, lastWrong = true, misses = misses,
                gap = if (learnt) max(LEARNT, (p.gap * LAPSE_KEEP).toLong()) else 0L,
                ease = if (learnt) max(EASE_MIN, p.ease - EASE_DROP) else p.ease,
            )
        }
        val right = p.copy(correct = p.correct + 1, lastShownAt = now, lastWrong = false, misses = 0)
        return when {
            // Early: right, but it stays where it is.
            !isDue(p, now) -> right
            // Relearnt after a slip: back to its (shortened) gap, or, if it was never learnt, the check [STEP] cards on.
            p.lastWrong -> right.copy(dueAt = now + if (p.gap > 0) spread(p.gap, now) else STEP)
            // New, right first time: checked again shortly.
            p.box == 0 -> right.copy(box = 1, dueAt = now + STEP)
            // Right at the check: learnt.
            p.gap == 0L -> right.copy(box = 2, gap = LEARNT, dueAt = now + spread(LEARNT, now))
            // Right at its gap: the gap grows by its ease (a little more each time once it's mastered).
            else -> {
                val ease = if (p.gap >= MASTERED_GAP) min(EASE_MAX, p.ease + EASE_GAIN) else p.ease
                val gap = min(MAX_GAP, (p.gap * ease).toLong())
                right.copy(box = min(p.box + 1, 30), gap = gap, ease = ease, dueAt = now + spread(gap, now))
            }
        }
    }

    /** Mastered (as the home screen counts it): its gap has reached [MASTERED_GAP], and it wasn't just got wrong. */
    fun mastered(p: CardProgress) = p.gap >= MASTERED_GAP && !p.lastWrong

    /** How many cards it's meant to wait before coming back, where it is now. */
    fun waitFor(p: CardProgress): Long = when {
        p.lastWrong -> retryGap(max(1, p.misses))
        p.gap == 0L -> STEP
        else -> p.gap
    }

    /**
     * How overdue a question is for its gap: how many cards past due, against that gap. A question got wrong a few
     * cards ago is far more at risk of being forgotten than one known well and a few cards past a long gap, so it
     * comes first.
     */
    fun overdue(p: CardProgress, now: Long): Double = (now - p.dueAt).toDouble() / max(waitFor(p), 1L)

    fun infoSeen(p: CardProgress, now: Long): CardProgress =
        p.copy(box = max(p.box, 1), dueAt = now, lastShownAt = now)

    /**
     * Saved progress from before gaps were counted in cards (times in milliseconds, Leitner boxes 1 to 10), on the card
     * clock instead. [clock] is the card clock now (about how many cards had been shown), [nowMs] the time now, and
     * [rank] how recently it was shown (1 = the latest), so the order cards were seen in is kept. Each question goes to
     * the gap matching its old box (a day's gap or more counted as mastered, as it was), as far through it as it was,
     * and a little less easy for each time it was got wrong.
     */
    fun fromTimed(p: CardProgress, clock: Long, nowMs: Long, rank: Long): CardProgress {
        val oldGapMs = OLD_GAPS_MS.getOrElse(p.box.coerceIn(0, OLD_GAPS_MS.size - 1)) { 0L }
        val gap = OLD_TO_CARDS.getOrElse(p.box.coerceIn(0, OLD_TO_CARDS.size - 1)) { 0L }
        val left = if (oldGapMs <= 0) 0.0 else ((p.dueAt - nowMs).toDouble() / oldGapMs).coerceIn(0.0, 1.0)
        // (The gaps in cards line up with the old boxes from box 4 up: 156 cards is box 4, as a day's gap was.)
        val box = when {
            p.box <= 0 -> 0
            gap == 0L -> 1
            else -> p.box
        }
        return p.copy(
            box = box, gap = gap, dueAt = clock + (left * max(gap, STEP)).toLong(),
            lastShownAt = (clock - rank).coerceAtLeast(0), ease = max(EASE_MIN, EASE_START - 0.15 * min(p.wrong, 5)),
            recent = if (p.correct + p.wrong == 0) -1.0 else p.correct.toDouble() / (p.correct + p.wrong),
        )
    }

    /** The old Leitner boxes' gaps (milliseconds), and the gap in cards each now becomes. */
    private val OLD_GAPS_MS = longArrayOf(0, 600_000, 3_600_000, 28_800_000, 86_400_000, 259_200_000, 604_800_000, 1_209_600_000,
        2_592_000_000, 5_184_000_000, 10_368_000_000)
    private val OLD_TO_CARDS = longArrayOf(0, 0, 0, 0, 155, 410, 1_148, 3_386, 10_497, MAX_GAP, MAX_GAP)
}

/**
 * Picks the next card. Order of preference:
 *  1. a question you dodged last time (pressed Home instead of answering);
 *     then, if you got a question wrong, the fact it's about (again, before the question returns);
 *  2. the rest of the topic you're in the middle of: once a fact has been shown, its questions come
 *     next, before anything else (if it was shown a while ago, it's a new topic again: see 3);
 *  3. a mix of questions that are due for review (the most overdue for its box first) and starting the next
 *     topic (packs are worked through in order, so a fact always comes before the questions about it, and is shown
 *     again first if it was read a while ago). New topics give way as reviews pile up: past [Scheduler.BACKLOG] due
 *     questions, the reviews come first;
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

        // Got a question wrong whose fact you read a while ago? The fact comes back first, as a full card, before the
        // question does. (One just read is on the answer screen already: reading it again straight away would only
        // hold you up.)
        val relearn = all.asSequence()
            .filterIsInstance<QuestionCard>()
            .filter { p(it).lastWrong }
            .mapNotNull { q -> infoFor(q)?.takeIf { p(q).lastShownAt - p(it).lastShownAt > RELEARN_AFTER }?.let { q to it } }
            .filter { (_, info) -> info.id != lastShownId }
            .minByOrNull { (q, _) -> p(q).lastShownAt }
        if (relearn != null) return relearn.second

        // A fact shown in this sitting: its questions are fresh in mind.
        fun justRead(info: InfoCard) = p(info).seen && now - p(info).lastShownAt <= INFO_REFRESH

        // Finish the current topic: a new question whose fact you've just read. (One whose fact was read a while ago,
        // say a harder tier of a topic opening up once the easier questions are known, is a new topic again: it waits
        // its turn with the others, behind the reviews, and its fact is shown again first. Otherwise a whole topic's
        // worth of new questions would come at once, however many reviews were waiting.)
        val inProgress = packs.mapNotNull { pack ->
            val next = pack.cards.firstOrNull { !p(it).seen && available(it) } as? QuestionCard ?: return@mapNotNull null
            val info = infoFor(next) ?: return@mapNotNull null
            if (justRead(info)) next to info else null
        }.maxByOrNull { (_, info) -> p(info).lastShownAt }
        if (inProgress != null) return inProgress.first

        val due = all.asSequence()
            .filterIsInstance<QuestionCard>()
            .filter { it.id != lastShownId && p(it).seen && Spacing.isDue(p(it), now) }
            .sortedByDescending { Spacing.overdue(p(it), now) }
            .toList()

        // The next topic to start in each pack. If a pack's next card is a question whose fact hasn't been shown (it
        // points at a later card), or was shown a while ago, show that fact first.
        val nextNewPerPack = packs.mapNotNull { pack ->
            when (val next = pack.cards.firstOrNull { !p(it).seen && available(it) }) {
                is QuestionCard -> infoFor(next)?.takeIf { !justRead(it) } ?: next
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

        // A new topic now and then while there are reviews to do, less often the more there are, and none once there
        // are [BACKLOG]: reviews you can't keep up with are forgotten, so they come first.
        val newChance = (1 - reviewChance) * max(0.0, 1 - due.size.toDouble() / BACKLOG)
        if (due.isNotEmpty() && (nextNew == null || random.nextDouble() >= newChance)) return taught(due.first())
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
         * How many questions due for review hold up new topics completely (below this, the more there are, the rarer a
         * new topic): about half an hour's revision.
         */
        const val BACKLOG = 30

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
            return (due + later + fresh + rest).distinctBy { it.id }.take(n).map { it.withProgress(p(it)) }
        }

        /**
         * Which track of its subject a pack is in: Computer Science (H446) has one per component (paper 1,
         * computer systems, and paper 2, algorithms and programming), learnt side by side; every other
         * subject is one track, in specification order.
         */
        fun trackOf(pack: Pack): String = PARALLEL.find(pack.id)?.value ?: pack.subject

        private val PARALLEL = Regex("^h446-\\d")

        /** Come back to a half-finished topic after this many cards and you get the fact again first. */
        const val INFO_REFRESH = 60L

        /** A question got wrong more than this many cards after its fact was read: the fact is shown again first. */
        const val RELEARN_AFTER = 20L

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
        if (c is QuestionCard && Spacing.mastered(p)) mastered++
    }
    return PackStats(cards.size, seen, mastered)
}
