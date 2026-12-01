package com.scrollrevise.app.maths

import com.scrollrevise.app.data.AnswerBox
import com.scrollrevise.app.data.SkillVersion
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/** Marks what a student types in the answer boxes of a maths question. */
object BoxMarker {
    enum class Result {
        RIGHT,
        WRONG,
        /** It can't be read as maths ("3x +", "2 ** x"): the student is told so, and can fix it. */
        UNREADABLE,
        /** Right, but as a decimal when the exact form (a fraction, a surd, π) was asked for. */
        NOT_EXACT,
    }

    fun mark(typed: String, box: AnswerBox): Result {
        if (typed.isBlank()) return Result.WRONG
        if (box.choices.isNotEmpty()) return if (chose(typed, box) == box.answer) Result.RIGHT else Result.WRONG
        val got = MathExpr.parse(typed) ?: return Result.UNREADABLE
        val want = MathExpr.parse(box.answer) ?: return Result.WRONG
        if (box.expression) {
            if (!MathExpr.equivalent(got, want)) return Result.WRONG
            return if (box.exact && hasDecimal(typed) && !hasDecimal(box.answer)) Result.NOT_EXACT else Result.RIGHT
        }
        // A number (which may be written as a calculation: 12/5, 2√3, 3π).
        if (got.variables().isNotEmpty()) return Result.WRONG
        val x = got.eval(emptyMap())
        val y = want.eval(emptyMap())
        if (x.isNaN() || y.isNaN()) return Result.WRONG
        val close = when {
            box.sf > 0 && y != 0.0 -> abs(x - y) <= 0.5 * 10.0.pow(floor(log10(abs(y))) - box.sf + 1) * (1 + 1e-9)
            box.dp > 0 -> abs(x - y) <= 0.5 * 10.0.pow(-box.dp) * (1 + 1e-9)
            box.tolerance > 0 -> abs(x - y) <= box.tolerance * abs(y)
            else -> abs(x - y) <= 1e-6 * max(1.0, abs(y))
        }
        if (!close) return Result.WRONG
        return if (box.exact && hasDecimal(typed) && abs(x - kotlin.math.round(x)) > 1e-12) Result.NOT_EXACT else Result.RIGHT
    }

    /**
     * Marks every box of an answer line ([typed] in box order). Where the line lists answers that can come in any
     * order ("x = □ or x = □", "( □ , □ ) and ( □ , □ )"), the parts may be typed in any order: each part is matched
     * with whichever of the right answers fits it best.
     */
    fun markLine(typed: List<String>, line: com.scrollrevise.app.data.BoxedLine): List<Result> {
        val straight = line.boxes.mapIndexed { k, box -> mark(typed.getOrElse(k) { "" }, box) }
        if (straight.all { it == Result.RIGHT }) return straight
        val parts = parts(line) ?: return straight
        // Try each order of the parts (at most 4 of them), and keep the one that gets the most boxes right.
        var best = straight
        for (order in permutations(parts.indices.toList())) {
            val out = straight.toMutableList()
            for ((slot, from) in order.withIndex()) {
                for ((j, k) in parts[slot].withIndex()) {
                    // The student's part [slot] checked against the right answer's part [from].
                    out[k] = mark(typed.getOrElse(k) { "" }, line.boxes[parts[from][j]])
                }
            }
            if (out.count { it == Result.RIGHT } > best.count { it == Result.RIGHT }) best = out
        }
        return best
    }

    /**
     * The boxes of [line] in parts that can be swapped: the line split at " or " / " and " (outside brackets) into two
     * to four parts with the same number of boxes each, all numbers or expressions. Null if it isn't like that.
     */
    private fun parts(line: com.scrollrevise.app.data.BoxedLine): List<List<Int>>? {
        if (line.boxes.size < 2 || line.boxes.any { it.choices.isNotEmpty() }) return null
        val segments = Regex("\\s(?:or|and)\\s").split(line.text)
        if (segments.size !in 2..4) return null
        val parts = segments.map { seg -> Regex("⟦(\\d+)⟧").findAll(seg).map { it.groupValues[1].toInt() }.toList() }
        if (parts.any { it.isEmpty() } || parts.map { it.size }.distinct().size != 1) return null
        return parts
    }

    private fun permutations(items: List<Int>): List<List<Int>> =
        if (items.size <= 1) listOf(items)
        else items.flatMap { first -> permutations(items - first).map { listOf(first) + it } }

    /** What to tell a student whose final answer is one of [version]'s known slips, or null if it isn't one. */
    fun slip(typed: List<String>, version: SkillVersion): String? {
        if (version.answer.boxes.size != 1) return null
        val got = MathExpr.parse(typed.firstOrNull().orEmpty()) ?: return null
        return version.slips.firstOrNull { s -> MathExpr.parse(s.answer)?.let { MathExpr.equivalent(got, it) } == true }?.message
    }

    /**
     * Which of [box]'s choices [typed] is, or null: the word itself in any case ("Minimum"), or the start of just one
     * of them, three letters or more ("max"), with "a" or "it's a" in front allowed.
     */
    private fun chose(typed: String, box: AnswerBox): String? {
        val t = typed.trim().lowercase().removePrefix("it's ").removePrefix("it is ").removePrefix("a ").trim().trimEnd('.')
        box.choices.firstOrNull { it.lowercase() == t }?.let { return it }
        if (t.length < 3) return null
        return box.choices.filter { it.lowercase().startsWith(t) }.singleOrNull()
    }

    private fun hasDecimal(s: String) = Regex("\\d\\.\\d|\\.\\d").containsMatchIn(s)
}
