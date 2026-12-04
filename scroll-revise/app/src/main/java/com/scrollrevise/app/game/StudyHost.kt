package com.scrollrevise.app.game

import androidx.compose.runtime.snapshots.SnapshotStateList
import com.scrollrevise.app.data.CardProgress
import com.scrollrevise.app.data.InfoCard
import com.scrollrevise.app.data.QuestionCard

/** A short message that pops up over the game (a reward, or why something can't be done). */
data class Toast(val id: Long, val text: String, val research: Research? = null)

/** One price on the saving list: its icon, what you have and what it costs. */
class Price(val icon: Int, val have: Double, val need: Double)

/** Something on the saving list, as the Study screen shows it. */
class SavingItem(val key: String, val name: String, val picture: Int?, val prices: List<Price>) {
    val ready get() = prices.all { it.have >= it.need - 1e-9 }
}

/**
 * What the Study screen needs from the game it sits in: the research counters, paying for answers, the boosts that right
 * answers give, the saving list and the message pops. Compose reads [version] so the screen redraws as things change.
 */
interface StudyHost {
    val version: Int
    val toasts: SnapshotStateList<Toast>
    fun research(r: Research): Double
    fun rewardFact(card: InfoCard)
    fun rewardAnswer(card: QuestionCard, before: CardProgress, correct: Boolean)
    /** Written answers pay per mark; [paid] is what this answer has already earned. Returns the new total. */
    fun rewardMarks(card: QuestionCard, before: CardProgress, marks: Int, paid: Int): Int
    /** Seconds of overclock left at [nowMs] (0 when none). */
    fun overclockLeft(nowMs: Long): Double
    val correctSinceCrate: Int
    val crateEvery: Int
    fun saving(): List<SavingItem>
    fun forget(item: SavingItem)
}
