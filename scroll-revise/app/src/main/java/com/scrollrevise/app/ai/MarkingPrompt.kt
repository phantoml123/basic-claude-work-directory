package com.scrollrevise.app.ai

import com.scrollrevise.app.data.MarkPoint
import com.scrollrevise.app.data.QuestionCard

/**
 * What the on-device model is asked when it marks a written answer, and how its reply is read.
 * Each mark-scheme point is judged on its own with a plain YES/NO question: asking about every point
 * at once made the small model copy a pattern instead of judging.
 */
object MarkingPrompt {
    // Worked out by testing on the built-in questions. Without the "ignore those" sentence the model refused
    // an advantage because the same answer also gave a disadvantage.
    const val SYSTEM =
        "You are a fair A Level examiner marking one point of a mark scheme. Decide whether the student's " +
            "answer makes that point. The answer may also make other points or mention other things: ignore " +
            "those and judge only this point. Give the mark if the answer clearly expresses the same idea, even " +
            "in everyday words. A slash (/) separates alternatives: any one of them is enough. Do not give it if " +
            "the idea is missing, too vague, or wrong. Think briefly, in one or two sentences, then answer."

    fun build(card: QuestionCard, point: MarkPoint, answer: String): String {
        val clean = answer.trim().replace("<<", "«").replace(">>", "»")
        return "Question: ${card.prompt}\n\nMark scheme point: ${point.text}\n\n" +
            "Student's answer: <<$clean>>\n\nDoes the student's answer make this point? Answer YES or NO."
    }

    /** true = the point is earned, false = not, null = the reply couldn't be read. */
    fun parse(reply: String): Boolean? {
        val r = reply.trim().trimStart('*', '"', '\'').uppercase()
        val words = Regex("\\b(YES|NO)\\b").findAll(r).toList()
        // Normally it's just "YES" or "NO". If not (e.g. "Final answer: **YES**"), go by the last one it says.
        return (words.firstOrNull()?.takeIf { it.range.first == 0 } ?: words.lastOrNull())?.let { it.value == "YES" }
    }
}
