package com.scrollrevise.app.maths

/**
 * An inequality answer, typed as it's written in the exam: "x < −2 or x > 3", "−2 ≤ x < 5", "X ≥ 7", "f(x) ≥ 1",
 * "|x − 3| < 2", with <=, >= for ≤, ≥. It's read as the set of values it allows (a union of intervals), so any way of
 * writing the same set is right ("3 > x" for "x < 3", the parts in either order). tools/skills.py reads them the same.
 */
data class Inequality(val subject: String, val intervals: List<Interval>) {
    /** Values from [lo] to [hi] (infinite for no end), each end included or not. */
    data class Interval(val lo: Double, val loIn: Boolean, val hi: Double, val hiIn: Boolean)

    companion object {
        private val OPS = Regex("(≤|≥|<|>)")

        /** The inequality in [text], or null if it can't be read as one. */
        fun parse(text: String): Inequality? = runCatching { read(text) }.getOrNull()

        private fun read(text: String): Inequality? {
            val t = text.replace("<=", "≤").replace(">=", "≥").replace("=<", "≤").replace("=>", "≥").replace('−', '-').trim()
            if (!OPS.containsMatchIn(t)) return null
            var subject: String? = null
            val union = ArrayList<Interval>()
            for (clause in t.split(Regex("\\s+or\\s+|,|∪"))) {
                var lo = Double.NEGATIVE_INFINITY
                var loIn = false
                var hi = Double.POSITIVE_INFINITY
                var hiIn = false
                for (part in clause.split(Regex("\\s+and\\s+|∩"))) {
                    val bits = OPS.split(part).map { it.trim() }
                    val ops = OPS.findAll(part).map { it.value }.toList()
                    if (bits.size != ops.size + 1 || ops.isEmpty() || ops.size > 2) return null
                    // Which bit is the subject (x, f(x), |x − 3|): the one that isn't a number.
                    val values = bits.map { number(it) }
                    val at = values.indexOfFirst { it == null }
                    if (at < 0 || values.count { it == null } != 1) return null
                    val s = bits[at]
                    if (subject == null) subject = s else if (!same(subject, s)) return null
                    // Each comparison next to the subject bounds it.
                    fun bound(op: String, value: Double, subjectOnLeft: Boolean) {
                        val upper = (op == "<" || op == "≤") == subjectOnLeft
                        val inclusive = op == "≤" || op == "≥"
                        if (upper) {
                            if (value < hi || (value == hi && !inclusive)) { hi = value; hiIn = inclusive }
                        } else {
                            if (value > lo || (value == lo && !inclusive)) { lo = value; loIn = inclusive }
                        }
                    }
                    if (at > 0) bound(ops[at - 1], values[at - 1]!!, subjectOnLeft = false)
                    if (at < ops.size) bound(ops[at], values[at + 1]!!, subjectOnLeft = true)
                }
                if (lo > hi || (lo == hi && !(loIn && hiIn))) return null
                union += Interval(lo, loIn, hi, hiIn)
            }
            return Inequality(subject ?: return null, merge(union))
        }

        /** A number (possibly a calculation: 9/4, √2, −3), or null if it has a letter in it. */
        private fun number(s: String): Double? {
            val e = MathExpr.parse(s) ?: return null
            if (e.variables().isNotEmpty()) return null
            return e.eval(emptyMap()).takeIf { !it.isNaN() }
        }

        /** The same subject: the same expression (x and x, |x − 3| and |x-3|) or, if it isn't one, the same text. */
        fun same(a: String, b: String): Boolean {
            val ea = MathExpr.parse(a)
            val eb = MathExpr.parse(b)
            if (ea != null && eb != null) return MathExpr.equivalent(ea, eb)
            return a.replace(" ", "") == b.replace(" ", "")
        }

        private fun merge(all: List<Interval>): List<Interval> {
            val sorted = all.sortedWith(compareBy({ it.lo }, { if (it.loIn) 0 else 1 }))
            val out = ArrayList<Interval>()
            for (i in sorted) {
                val last = out.lastOrNull()
                if (last != null && (i.lo < last.hi || (i.lo == last.hi && (i.loIn || last.hiIn)))) {
                    val hi = maxOf(last.hi, i.hi)
                    val hiIn = when {
                        i.hi > last.hi -> i.hiIn
                        i.hi < last.hi -> last.hiIn
                        else -> i.hiIn || last.hiIn
                    }
                    out[out.lastIndex] = last.copy(hi = hi, hiIn = hiIn)
                } else out += i
            }
            return out
        }
    }

    /** The same set of values as [other], ends compared with [close] (which allows the box's rounding). */
    fun sameAs(other: Inequality, close: (Double, Double) -> Boolean): Boolean {
        if (!same(subject, other.subject) || intervals.size != other.intervals.size) return false
        fun end(a: Double, b: Double) = if (a.isInfinite() || b.isInfinite()) a == b else close(a, b)
        return intervals.zip(other.intervals).all { (a, b) ->
            end(a.lo, b.lo) && end(a.hi, b.hi) && (a.lo.isInfinite() || a.loIn == b.loIn) && (a.hi.isInfinite() || a.hiIn == b.hiIn)
        }
    }
}
