package com.scrollrevise.app.ai

import com.scrollrevise.app.data.MarkPoint
import com.scrollrevise.app.data.QuestionCard

/**
 * What the on-device model is asked when it marks a written answer, and how its reply is read. All the points still
 * to check go in one prompt (on a phone reading the question once is much quicker than once per point). It answers one
 * line per point (a short reason then YES or NO, or for a model that marks as well without, just YES or NO), so each
 * verdict can be shown as soon as its line is written.
 *
 * Everything that's the same whatever the answer comes first: the instructions ([system]), then the question and all
 * its mark scheme points ([start]). That's read ahead while the student types, so after they press Mark only their
 * answer and which points to judge are left to read. (MarkingQualityTest checks a model's marking with this prompt.)
 */
object MarkingPrompt {
    private const val EXAMINER =
        "You are a fair A Level examiner. You are given a question, the points in its mark scheme and a student's " +
            "answer. Decide for each point you're asked about, on its own, whether the student's answer makes that " +
            "point. The answer may also make other points or mention other things: ignore those and judge only the " +
            "point in hand. Give the mark if the answer clearly expresses the same idea, even in everyday words. A " +
            "slash (/) separates alternatives: any one of them is enough. Do not give it if the idea is missing, too " +
            "vague, or wrong.\n\n"

    /** For a model that marks better with a short reason before each verdict (the 4B). */
    const val SYSTEM = EXAMINER +
        "Reply with one line for each point you're asked about, in order, and nothing else: the point's number, a " +
        "colon, a short reason (under 15 words), then YES if the answer makes the point or NO if it doesn't. For " +
        "example:\n1: names the idea in everyday words - YES"

    /**
     * Verdicts only, no reasons: a quarter of the writing, for a model that marks as well without them (the 27B, which
     * writes about a word a second on a phone).
     */
    const val SYSTEM_BRIEF = EXAMINER +
        "Reply with one line for each point you're asked about, in order, and nothing else: the point's number, a " +
        "colon, then YES if the answer makes the point or NO if it doesn't. For example:\n2: YES"

    fun system(brief: Boolean) = if (brief) SYSTEM_BRIEF else SYSTEM

    /** How long a reply can be, for [n] points. */
    fun maxTokens(brief: Boolean, n: Int) = if (brief) 8 + 8 * n else 40 + 40 * n

    /**
     * How every prompt for [card] begins, whatever the answer: the question and all its mark scheme points, numbered.
     * It's read ahead while the student types, so after they press Mark only their answer is left to read.
     */
    fun start(card: QuestionCard): String = buildString {
        append("Question: ").append(card.prompt).append("\n\nMark scheme points:\n")
        card.points.forEachIndexed { i, p -> append(i + 1).append(". ").append(p.text).append('\n') }
        append('\n')
    }

    /** The prompt for marking [answer] to [card] on the points at [check] (0-based places in its mark scheme). */
    fun build(card: QuestionCard, check: List<Int>, answer: String): String {
        val clean = answer.trim().replace("<<", "«").replace(">>", "»")
        val numbers = check.map { it + 1 }
        val which = when (numbers.size) {
            card.points.size -> "each point"
            1 -> "point ${numbers[0]}"
            else -> "points " + numbers.dropLast(1).joinToString(", ") + " and " + numbers.last()
        }
        return buildString {
            append(start(card))
            append("Student's answer: <<").append(clean).append(">>\n\n")
            append("Judge ").append(which).append(": one line for each.")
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
