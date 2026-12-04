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
        /** Right, but not in the form asked for (factorised, completed square): the student is told so. */
        WRONG_FORM,
    }

    fun mark(typed: String, box: AnswerBox): Result {
        if (typed.isBlank()) return Result.WRONG
        if (box.choices.isNotEmpty()) return if (chose(typed, box) == box.answer) Result.RIGHT else Result.WRONG
        if (box.form == "inequality") {
            // "x < −2 or x > 3": the same set of values, its ends compared as numbers are.
            val got = Inequality.parse(typed) ?: return Result.UNREADABLE
            val want = Inequality.parse(box.answer) ?: return Result.WRONG
            return if (got.sameAs(want) { x, y -> close(x, y, box) }) Result.RIGHT else Result.WRONG
        }
        val got = MathExpr.parse(typed) ?: return Result.UNREADABLE
        val want = MathExpr.parse(box.answer) ?: return Result.WRONG
        if (box.expression) {
            if (!MathExpr.equivalent(got, want)) return Result.WRONG
            if (box.form != null && !inForm(got, box.form)) return Result.WRONG_FORM
            return if (box.exact && hasDecimal(typed) && !hasDecimal(box.answer)) Result.NOT_EXACT else Result.RIGHT
        }
        // A number (which may be written as a calculation: 12/5, 2√3, 3π).
        if (got.variables().isNotEmpty()) return Result.WRONG
        val x = got.eval(emptyMap())
        val y = want.eval(emptyMap())
        if (x.isNaN() || y.isNaN()) return Result.WRONG
        if (!close(x, y, box)) return Result.WRONG
        if (box.form != null && !inForm(got, box.form)) return Result.WRONG_FORM
        return if (box.exact && hasDecimal(typed) && abs(x - kotlin.math.round(x)) > 1e-12) Result.NOT_EXACT else Result.RIGHT
    }

    /** A typed number [x] close enough to the answer [y], as [box] allows (significant figures, decimal places...). */
    private fun close(x: Double, y: Double, box: AnswerBox): Boolean = when {
        box.sf > 0 && y != 0.0 -> abs(x - y) <= 0.5 * 10.0.pow(floor(log10(abs(y))) - box.sf + 1) * (1 + 1e-9)
        box.dp > 0 -> abs(x - y) <= 0.5 * 10.0.pow(-box.dp) * (1 + 1e-9)
        box.tolerance > 0 -> abs(x - y) <= box.tolerance * abs(y)
        else -> abs(x - y) <= 1e-6 * max(1.0, abs(y))
    }

    /**
     * Whether [e] is written in [form]: "factorised" (a product or a power, not a sum: (x − 4)(x + 3), 3(x + 2)²),
     * or "square" (completed square: a squared bracket times a number, plus or minus numbers: 2(x − 3)² + 5).
     */
    fun inForm(e: MathExpr, form: String): Boolean {
        val top = if (e is MathExpr.Neg) e.a else e
        return when (form) {
            "factorised" -> top is MathExpr.Bin && (top.op == '*' || top.op == '^' || top.op == '/')
            "square" -> {
                val terms = terms(e)
                val withX = terms.filter { it.variables().isNotEmpty() }
                withX.size == 1 && squared(withX[0])
            }
            // No surd left on the bottom of a fraction: 2 + 3√5, not 7/(3 − √5).
            "rationalised" -> !surdBelow(e)
            else -> true
        }
    }

    private fun surdBelow(e: MathExpr): Boolean = when (e) {
        is MathExpr.Bin -> (e.op == '/' && hasRoot(e.b)) || surdBelow(e.a) || surdBelow(e.b)
        is MathExpr.Neg -> surdBelow(e.a)
        is MathExpr.Fn -> surdBelow(e.a)
        else -> false
    }

    private fun hasRoot(e: MathExpr): Boolean = when (e) {
        is MathExpr.Fn -> e.name == "sqrt" || hasRoot(e.a)
        is MathExpr.Bin -> (e.op == '^' && (e.b as? MathExpr.Num)?.v?.let { it != kotlin.math.floor(it) } == true) || hasRoot(e.a) || hasRoot(e.b)
        is MathExpr.Neg -> hasRoot(e.a)
        else -> false
    }

    /** The terms added or taken away at the top of [e]. */
    private fun terms(e: MathExpr): List<MathExpr> = when {
        e is MathExpr.Bin && (e.op == '+' || e.op == '-') -> terms(e.a) + terms(e.b)
        e is MathExpr.Neg -> terms(e.a)
        else -> listOf(e)
    }

    /** A bracket squared, times a number either side: (x + 1)², 3(x − 2)², (x − 2)²/4. */
    private fun squared(e: MathExpr): Boolean = when {
        e is MathExpr.Neg -> squared(e.a)
        e is MathExpr.Bin && e.op == '^' -> (e.b as? MathExpr.Num)?.v == 2.0 && e.a.variables().isNotEmpty()
        e is MathExpr.Bin && (e.op == '*' || e.op == '/') ->
            (e.a.variables().isEmpty() && squared(e.b)) || (e.b.variables().isEmpty() && squared(e.a))
        else -> false
    }

    /**
     * Marks every box of an answer line ([typed] in box order). Where the line lists answers that can come in any
     * order ("x = □ or x = □", "( □ , □ ) and ( □ , □ )"), the parts may be typed in any order: each part is matched
     * with whichever of the right answers fits it best.
     */
    fun markLine(typed: List<String>, line: com.scrollrevise.app.data.BoxedLine): List<Result> {
        val straight = line.boxes.mapIndexed { k, box -> mark(typed.getOrElse(k) { "" }, box) }
        if (straight.all { it == Result.RIGHT }) return straight
        // "□ = 0": the equation of a line or curve, right whatever it's multiplied by (2x − 3y + 1 = 0 or −2x + 3y − 1 = 0).
        if (line.boxes.size == 1 && line.boxes[0].expression && Regex("^⟦0⟧\\s*=\\s*0$").matches(line.text.trim()) && straight[0] == Result.WRONG) {
            val got = MathExpr.parse(typed.getOrElse(0) { "" })
            val want = MathExpr.parse(line.boxes[0].answer)
            if (got != null && want != null && MathExpr.proportional(got, want)) return listOf(Result.RIGHT)
        }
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
