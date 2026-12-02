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
        val given = equations(question)
        val written = lines.map { equations(it) }
        val out = LinkedHashMap<Int, Boolean>()
        for (k in marked) out[k] = shown(version.steps[k], written.flatten(), given)
        // Method marks not shown exactly: does any line do the method with the student's own numbers?
        val open = marked.filter { out[it] == false && version.steps[it].mark.startsWith("M") }
        if (open.isNotEmpty()) {
            val reply = judge(WorkingPrompt.METHOD_SYSTEM, WorkingPrompt.method(question, lines, open.map { method(version.steps[it]) }),
                WorkingPrompt.methodTokens(open.size))
            for ((i, line) in citations(reply)) {
                val k = open.getOrNull(i - 1) ?: continue
                val cited = lines.getOrNull(line - 1) ?: continue
                if (!restates(written[line - 1], given) && cited.any { it.isLetterOrDigit() }) out[k] = true
            }
        }
        return out
    }

    /** The step's working is in the student's ([written]): all its own equations, or any equation of another method. */
    internal fun shown(step: BoxedLine, written: List<MathExpr>, given: List<MathExpr>): Boolean {
        fun has(e: MathExpr) = written.any { MathExpr.proportional(it, e) }
        fun fresh(eqs: List<MathExpr>) = eqs.filter { e -> e.variables().isNotEmpty() && given.none { MathExpr.proportional(it, e) } }
        val own = fresh(equations(step.filled()))
        if (own.isNotEmpty() && own.all(::has)) return true
        return step.alternatives.any { alt -> fresh(equations(alt)).any(::has) }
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
    internal fun equations(text: String): List<MathExpr> {
        val out = ArrayList<MathExpr>()
        val t = text.replace('−', '-').replace('×', '*').replace("≠", "!")
        for (segment in t.split(Regex("[:;,]|\\s+(?:so|and|or|then|hence|gives|giving|which|where|when)\\s+"))) {
            if ('=' !in segment) continue
            val parts = segment.split('=').map { it.trim() }.toMutableList()
            parts[0] = stripWords(parts[0], leading = true)
            parts[parts.lastIndex] = stripWords(parts.last(), leading = false)
            val exprs = parts.map { if (it.isEmpty()) null else MathExpr.parse(it) }
            fun add(a: MathExpr?, b: MathExpr?) {
                if (a != null && b != null) out += MathExpr.Bin('-', a, b)
            }
            for (i in 0 until exprs.size - 1) add(exprs[i], exprs[i + 1])
            if (exprs.size > 2) add(exprs.first(), exprs.last())
        }
        return out
    }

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
