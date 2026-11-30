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
        if (box.choices.isNotEmpty()) return if (typed.trim() == box.answer) Result.RIGHT else Result.WRONG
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

    /** What to tell a student whose final answer is one of [version]'s known slips, or null if it isn't one. */
    fun slip(typed: List<String>, version: SkillVersion): String? {
        if (version.answer.boxes.size != 1) return null
        val got = MathExpr.parse(typed.firstOrNull().orEmpty()) ?: return null
        return version.slips.firstOrNull { s -> MathExpr.parse(s.answer)?.let { MathExpr.equivalent(got, it) } == true }?.message
    }

    private fun hasDecimal(s: String) = Regex("\\d\\.\\d|\\.\\d").containsMatchIn(s)
}
