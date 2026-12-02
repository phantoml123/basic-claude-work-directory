package com.scrollrevise.app.ai

import com.scrollrevise.app.data.BoxedLine
import com.scrollrevise.app.data.SkillVersion
import com.scrollrevise.app.maths.MathExpr

/**
 * Gives a maths question's method marks from the student's working (copied out of the scratch pad by the model: see
 * [WorkingPrompt]), as an examiner would, in two passes:
 *
 * 1. **Exactly.** A mark whose working appears in the student's (each of the step's equations, rearranged or not:
 *    "y − 8 = −7(x + 2)" for "y − 8 = −7(x − (−2))"; or any equation of one of the other methods it accepts) is given,
 *    checked by the app, not the model, so it can't be given for working that isn't there.
 * 2. **Method, carried forward.** A method mark (M1) the student's working doesn't match exactly may still be earned
 *    with their own (wrong) numbers. The model is shown the method with its numbers left out and the working's lines,
 *    numbered, and names the line that does it. A line that only repeats the question ("x = −2") doesn't count.
 *
 * Accuracy and independent marks (A1, B1) need the right value, so only the first pass gives them.
 */
object WorkingMarker {
    /**
     * The verdict for each of [version]'s marked steps (by index), from the student's [working] (the model's copy).
     * [judge] runs the model on (system, user message, most tokens), for the second pass.
     */
    fun mark(question: String, version: SkillVersion, working: String, judge: (String, String, Int) -> String): Map<Int, Boolean> {
        val marked = WorkingPrompt.marks(version)
        val lines = working.lines().map { it.trim() }.filter { it.isNotEmpty() }.take(40)
        if (lines.isEmpty() || WorkingPrompt.empty(working)) return marked.associateWith { false }
        val given = equations(question).map { it.e }
        val written = lines.map { equations(it) }
        val out = LinkedHashMap<Int, Boolean>()
        for (k in marked) {
            // An accuracy or independent mark needs the value the student ends on ("m = 4(−2) + 1 = −9" says m = −9).
            val step = version.steps[k]
            val eqs = written.flatten().filter { step.mark.startsWith("M") || it.final }.map { it.e }
            out[k] = shown(step, eqs, given)
        }
        // Method marks not shown exactly: does any line do the method with the student's own numbers?
        val open = marked.filter { out[it] == false && version.steps[it].mark.startsWith("M") }
        if (open.isNotEmpty()) {
            val reply = judge(WorkingPrompt.METHOD_SYSTEM, WorkingPrompt.method(question, lines, open.map { method(version.steps[it]) }),
                WorkingPrompt.methodTokens(open.size))
            for ((i, line) in citations(reply)) {
                val k = open.getOrNull(i - 1) ?: continue
                val cited = lines.getOrNull(line - 1) ?: continue
                val eqs = written[line - 1].map { it.e }
                if (!restates(eqs, given) && cited.any { it.isLetterOrDigit() } && fits(version.steps[k], eqs)) out[k] = true
            }
        }
        return out
    }

    /** The step's working is in the student's ([written]): all its own equations, or any equation of another method. */
    internal fun shown(step: BoxedLine, written: List<MathExpr>, given: List<MathExpr>): Boolean {
        fun has(e: MathExpr) = written.any { MathExpr.proportional(it, e) }
        fun fresh(eqs: List<MathExpr>) = eqs.filter { e -> e.variables().isNotEmpty() && given.none { MathExpr.proportional(it, e) } }
        val own = fresh(equations(step.filled()).map { it.e })
        // A method step's working may leave out one of its equations ("dy/dx = 0" before solving 3x² − 6x − 9 = 0);
        // an accuracy mark needs all of them.
        val needed = if (step.mark.startsWith("M") && own.size > 1) own.size - 1 else own.size
        if (own.isNotEmpty() && own.count(::has) >= needed) return true
        return step.alternatives.any { alt -> fresh(equations(alt).map { it.e }).any(::has) }
    }

    /**
     * A line cited for a method could be doing it: it has the letters the method's working has (a line of the tangent's
     * equation has x and y; "dy/dx = 4x + 1" or "y = 8" can't be it), for the step or one of its other methods.
     */
    internal fun fits(step: BoxedLine, cited: List<MathExpr>): Boolean {
        val has = cited.flatMap { it.variables() }.toSet()
        if (has.isEmpty()) return false
        // Any one of its equations' letters (x for "x = … and x = …"; x and y for the tangent's line).
        val ways = (listOf(equations(step.filled())) + step.alternatives.map { equations(it) }).flatten()
        if (ways.isEmpty()) return true
        return ways.any { eq -> val need = eq.e.variables(); need.isNotEmpty() && has.containsAll(need) }
    }

    /** A line of working that only says what the question says (every equation in it is one of the question's). */
    internal fun restates(eqs: List<MathExpr>, given: List<MathExpr>) =
        eqs.isNotEmpty() && eqs.all { e -> given.any { MathExpr.proportional(it, e) } }

    /** The method of a step, its numbers left out ("dy/dx = …"), and the other methods it accepts. */
    internal fun method(step: BoxedLine): String {
        val bare = Regex("⟦\\d+⟧").replace(step.text, "…")
        return if (step.alternatives.isEmpty()) bare else bare + " (or: " + step.alternatives.joinToString("; or: ") + ")"
    }

    /** "1: 3", "2: 0" in the model's reply: each method's number and the line it cites (0 for none). */
    internal fun citations(reply: String): List<Pair<Int, Int>> =
        Regex("(?m)^\\s*(\\d+)\\s*[:.)-]\\s*(?:line\\s*)?(\\d+)").findAll(reply)
            .map { it.groupValues[1].toInt() to it.groupValues[2].toInt() }.filter { it.second > 0 }.toList()

    /**
     * The equations in a line of text or working, each as (left − right): "The gradient at x = −2: m = −7" gives
     * x + 2 and m + 7. A chain "m = 4(−2) + 1 = −7" gives each link and its ends. Words around them are left out, and
     * anything that doesn't read as maths is skipped.
     */
    /** An equation (left − right), and whether its right side is the last thing said (the value it ends on). */
    internal class Eq(val e: MathExpr, val final: Boolean)

    internal fun equations(text: String): List<Eq> {
        val out = ArrayList<Eq>()
        // A derivative (dy/dx, d²y/dx², dV/dt) is one thing, not d × y ÷ (d × x): each becomes a letter of its own.
        val t = Regex("d(²?)([A-Za-zθ])/d([A-Za-zθ])(²?)").replace(text.replace('−', '-').replace('×', '*').replace("≠", "!")) { m ->
            DERIVATIVES[(m.value.hashCode() and 0x7fffffff) % DERIVATIVES.length].toString()
        }
        for (segment in t.split(Regex("[:;,]|\\s+(?:so|and|or|then|hence|gives|giving|which|where|when)\\s+"))) {
            if ('=' !in segment) continue
            val parts = segment.split('=').map { it.trim() }.toMutableList()
            parts[0] = stripWords(parts[0], leading = true)
            parts[parts.lastIndex] = stripWords(parts.last(), leading = false)
            val exprs = parts.map { if (it.isEmpty()) null else MathExpr.parse(it) }
            fun add(a: MathExpr?, b: MathExpr?, final: Boolean) {
                if (a != null && b != null) out += Eq(MathExpr.Bin('-', a, b), final)
            }
            for (i in 0 until exprs.size - 1) add(exprs[i], exprs[i + 1], final = i + 1 == exprs.lastIndex)
            if (exprs.size > 2) add(exprs.first(), exprs.last(), final = true)
        }
        return out
    }

    /** Letters standing for derivatives (none of them a letter a student writes in maths). */
    private const val DERIVATIVES = "ðþŋħŧłđƀƈɗɠɦ"

    private val FUNCTIONS = setOf("sin", "cos", "tan", "sec", "cosec", "cot", "ln", "log", "exp", "sqrt", "arcsin", "arccos", "arctan", "abs")

    /** Words (two letters or more, not a function's name) cut off the start (or end) of a side of an equation. */
    private fun stripWords(side: String, leading: Boolean): String {
        val words = side.split(Regex("\\s+")).toMutableList()
        fun isWord(w: String) = w.length >= 2 && w.all { it.isLetter() } && w.lowercase() !in FUNCTIONS
        if (leading) while (words.size > 1 && isWord(words.first())) words.removeAt(0)
        else while (words.size > 1 && isWord(words.last())) words.removeAt(words.lastIndex)
        return words.joinToString(" ")
    }
}
