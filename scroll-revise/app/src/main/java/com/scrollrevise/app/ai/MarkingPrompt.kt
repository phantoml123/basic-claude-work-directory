package com.scrollrevise.app.ai

import com.scrollrevise.app.data.MarkPoint
import com.scrollrevise.app.data.QuestionCard

/**
 * What the on-device model is asked when it marks a written answer, and how its reply is read. All the points still
 * to check go in one prompt (on a phone reading the question once is much quicker than once per point). It answers one
 * line per point, a short reason then YES or NO, so each verdict can be shown as soon as its line is written.
 *
 * Everything that's the same whatever the answer comes first (the instructions, with how to reply, in [SYSTEM], then
 * the question: [start]), so it can be read ahead while the student types; after they press Mark only their answer and
 * the points are left to read. (MarkingQualityTest checks a model's marking with exactly this prompt.)
 */
object MarkingPrompt {
    const val SYSTEM =
        "You are a fair A Level examiner. You are given a question, a student's answer and some points from the mark " +
            "scheme. Decide for each point, on its own, whether the student's answer makes that point. The answer may " +
            "also make other points or mention other things: ignore those and judge only the point in hand. Give the " +
            "mark if the answer clearly expresses the same idea, even in everyday words. A slash (/) separates " +
            "alternatives: any one of them is enough. Do not give it if the idea is missing, too vague, or wrong.\n\n" +
            "Reply with one line for each point, in order, and nothing else: the point's number, a colon, a short " +
            "reason (under 15 words), then YES if the answer makes the point or NO if it doesn't. For example:\n" +
            "1: names the idea in everyday words - YES"

    /**
     * How every prompt for [card] begins (the question), whatever the answer: read ahead while the student types, so
     * after they press Mark only their answer and the points are left to read.
     */
    fun start(card: QuestionCard): String = "Question: ${card.prompt}\n\n"

    /** The prompt for [points] (numbered 1, 2, … in this order) of [card], marking [answer]. */
    fun build(card: QuestionCard, points: List<MarkPoint>, answer: String): String {
        val clean = answer.trim().replace("<<", "«").replace(">>", "»")
        return buildString {
            append(start(card))
            append("Student's answer: <<").append(clean).append(">>\n\n")
            append("Mark scheme points:\n")
            points.forEachIndexed { i, p -> append(i + 1).append(". ").append(p.text).append('\n') }
            append("\nOne line for each of the ").append(points.size).append(" points.")
        }
    }

    /**
     * The verdicts in [reply] so far, by point number (1-based): only lines that are finished (followed by a new line),
     * unless [final], when the last line counts too.
     */
    fun parse(reply: String, final: Boolean): Map<Int, Boolean> {
        val lines = reply.split('\n')
        val done = if (final) lines else lines.dropLast(1)
        val out = LinkedHashMap<Int, Boolean>()
        for (line in done) {
            val m = LINE.find(line.trim().trimStart('*', '-', ' ')) ?: continue
            val verdict = verdict(m.groupValues[2]) ?: continue
            out.putIfAbsent(m.groupValues[1].toInt(), verdict)
        }
        return out
    }

    /**
     * true = YES, false = NO, null = neither. A verdict at the end ("spots anomalies - YES", the form it's asked for)
     * or else at the start ("YES (spots anomalies)") wins, so a "no" inside the reason can't flip it (not even one that
     * opens it: "No large gap is needed - YES"); otherwise the last one it says.
     */
    fun verdict(text: String): Boolean? {
        val t = text.uppercase().trim().trim('*', '"', '\'', ' ', '.', '!')
        END.find(t)?.let { return it.groupValues[1] == "YES" }
        START.find(t)?.let { return it.groupValues[1] == "YES" }
        return Regex("\\b(YES|NO)\\b").findAll(t).lastOrNull()?.let { it.value == "YES" }
    }

    private val START = Regex("^\\**(YES|NO)\\b")
    private val END = Regex("\\b(YES|NO)\\**$")

    private val LINE = Regex("^(?:point\\s*)?(\\d+)\\s*[:.)]\\s*(.*)$", RegexOption.IGNORE_CASE)
}
