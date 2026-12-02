package com.scrollrevise.app.maths

import kotlin.math.E
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max

/**
 * A maths expression as a student types it, or as a pack gives an expected answer, worked out to numbers so that two
 * ways of writing the same thing can be compared: 3(2x + 1) and 6x + 3 are the same answer.
 *
 * It reads A Level notation: + − × ÷ * / ^, brackets, |x|, implicit multiplication (2x, 3(x + 1), x sin x, 2π), powers
 * as ^ or superscripts (x², x⁻¹, e^(2x)), √ and √(…), π and e, decimals, and the functions sin cos tan sec cosec cot
 * (sin²x and sin^2 x too), their inverses (arcsin or sin⁻¹), ln, log (base 10), exp, sqrt and abs. A function written
 * without brackets takes the plain product after it: sin 3x is sin(3x), sin x cos x is sin(x) × cos(x). Letters are
 * variables, one each (xy is x × y), apart from e and π.
 */
sealed class MathExpr {
    abstract fun eval(vars: Map<Char, Double>): Double
    /** The variables it uses. */
    abstract fun variables(): Set<Char>

    data class Num(val v: Double) : MathExpr() {
        override fun eval(vars: Map<Char, Double>) = v
        override fun variables() = emptySet<Char>()
    }

    data class Var(val name: Char) : MathExpr() {
        override fun eval(vars: Map<Char, Double>) = vars[name] ?: Double.NaN
        override fun variables() = setOf(name)
    }

    data class Neg(val a: MathExpr) : MathExpr() {
        override fun eval(vars: Map<Char, Double>) = -a.eval(vars)
        override fun variables() = a.variables()
    }

    data class Bin(val op: Char, val a: MathExpr, val b: MathExpr) : MathExpr() {
        override fun eval(vars: Map<Char, Double>): Double {
            val x = a.eval(vars)
            val y = b.eval(vars)
            return when (op) {
                '+' -> x + y
                '-' -> x - y
                '*' -> x * y
                '/' -> x / y
                '^' -> power(x, y)
                else -> Double.NaN
            }
        }
        override fun variables() = a.variables() + b.variables()
    }

    data class Fn(val name: String, val a: MathExpr) : MathExpr() {
        override fun eval(vars: Map<Char, Double>): Double {
            val x = a.eval(vars)
            return when (name) {
                "sin" -> kotlin.math.sin(x)
                "cos" -> kotlin.math.cos(x)
                "tan" -> kotlin.math.tan(x)
                "sec" -> 1 / kotlin.math.cos(x)
                "cosec" -> 1 / kotlin.math.sin(x)
                "cot" -> 1 / kotlin.math.tan(x)
                "arcsin" -> kotlin.math.asin(x)
                "arccos" -> kotlin.math.acos(x)
                "arctan" -> kotlin.math.atan(x)
                "ln" -> kotlin.math.ln(x)
                "log" -> kotlin.math.log10(x)
                "exp" -> kotlin.math.exp(x)
                "sqrt" -> kotlin.math.sqrt(x)
                "abs" -> abs(x)
                else -> Double.NaN
            }
        }
        override fun variables() = a.variables()
    }

    companion object {
        /** The expression in [text], or null if it can't be read. */
        fun parse(text: String): MathExpr? = runCatching { Parser(normalise(text)).parseAll() }.getOrNull()

        /** x^y, with a negative base allowed for whole and odd-root powers (so (−8)^(1/3) is −2). */
        internal fun power(x: Double, y: Double): Double {
            if (x >= 0 || y == kotlin.math.floor(y)) return Math.pow(x, y)
            // A negative base to a fractional power: real only for an odd denominator (1/3, 2/5, ...).
            for (q in listOf(3, 5, 7, 9)) {
                val p = y * q
                if (abs(p - kotlin.math.round(p)) < 1e-9) {
                    val r = -Math.pow(-x, 1.0 / q)
                    return Math.pow(r, kotlin.math.round(p).toDouble())
                }
            }
            return Double.NaN
        }

        private const val SUPERS = "⁰¹²³⁴⁵⁶⁷⁸⁹"

        /** Fraction characters, as some keyboards type them. */
        private val VULGAR = mapOf('½' to "1/2", '⅓' to "1/3", '⅔' to "2/3", '¼' to "1/4", '¾' to "3/4", '⅕' to "1/5", '⅙' to "1/6", '⅛' to "1/8")

        /** Typographic forms into plain ones: − × ÷ ·, superscript powers, and spaces kept (they separate words). */
        internal fun normalise(text: String): String {
            val s = StringBuilder()
            var i = 0
            // As typed on a phone's keyboard too: sqrt( ) for a root, pi for π, ** for a power.
            val t = VULGAR.entries.fold(text) { acc, (c, v) -> acc.replace(c.toString(), "($v)") }.replace('−', '-').replace('–', '-').replace('×', '*').replace('·', '*').replace('÷', '/')
                .replace(Regex("sqrt", RegexOption.IGNORE_CASE), "√").replace(Regex("pi", RegexOption.IGNORE_CASE), "π")
                .replace("**", "^")
            while (i < t.length) {
                val c = t[i]
                if (c in SUPERS || c == '⁻' || c == '⁺') {
                    // A run of superscript characters is one power.
                    val run = StringBuilder()
                    while (i < t.length && (t[i] in SUPERS || t[i] == '⁻' || t[i] == '⁺')) {
                        val d = t[i]
                        run.append(when (d) { '⁻' -> '-'; '⁺' -> '+'; else -> '0' + SUPERS.indexOf(d) })
                        i++
                    }
                    s.append("^(").append(run).append(')')
                    continue
                }
                s.append(c)
                i++
            }
            return s.toString()
        }

        /**
         * Whether [a] and [b] are the same expression: worked out at the same few points for every variable either
         * uses, they agree everywhere both are defined (at least three points). A tolerance of 1 in a million allows
         * for rounding.
         */
        fun equivalent(a: MathExpr, b: MathExpr): Boolean {
            val names = (a.variables() + b.variables()).toList()
            var compared = 0
            for (k in SAMPLES.indices) {
                val vars = names.withIndex().associate { (j, n) -> n to SAMPLES[(k + 3 * j) % SAMPLES.size] }
                val x = a.eval(vars)
                val y = b.eval(vars)
                if (x.isNaN() || y.isNaN() || x.isInfinite() || y.isInfinite()) {
                    // Defined for one and not the other: different (unless neither is defined here).
                    if (x.isNaN() != y.isNaN()) return false
                    continue
                }
                if (abs(x - y) > 1e-6 * max(1.0, max(abs(x), abs(y)))) return false
                compared++
            }
            return compared >= 3
        }

        /**
         * Whether [a] is a constant (non-zero) multiple of [b]: the same equation "… = 0" written another way, e.g.
         * 2x − 3y + 1 and −4x + 6y − 2.
         */
        fun proportional(a: MathExpr, b: MathExpr): Boolean {
            val names = (a.variables() + b.variables()).toList()
            var ratio = Double.NaN
            var compared = 0
            for (k in SAMPLES.indices) {
                val vars = names.withIndex().associate { (j, n) -> n to SAMPLES[(k + 3 * j) % SAMPLES.size] }
                val x = a.eval(vars)
                val y = b.eval(vars)
                if (x.isNaN() || y.isNaN() || x.isInfinite() || y.isInfinite()) continue
                if (abs(y) < 1e-9) {
                    if (abs(x) > 1e-6) return false
                    continue
                }
                val r = x / y
                if (abs(r) < 1e-9) return false
                if (ratio.isNaN()) ratio = r else if (abs(r - ratio) > 1e-6 * max(1.0, abs(ratio))) return false
                compared++
            }
            return compared >= 3
        }

        /** Points to compare at: away from 0, 1, π/2 and other special values, positive (so ln and √ are defined). */
        private val SAMPLES = doubleArrayOf(0.37, 1.29, 2.71828 / 1.9, 0.83, 1.71, 2.37, 0.61, 1.07, 3.19, 0.23)

        val CONSTANTS = mapOf('π' to PI, 'e' to E)
    }
}

/** Recursive descent over the normalised text. */
private class Parser(private val s: String) {
    private var i = 0
    /** How many |…| we're inside: there a | closes one rather than starting another. */
    private var bars = 0

    fun parseAll(): MathExpr {
        val e = expr()
        skipSpaces()
        if (i != s.length) error("unexpected '${s[i]}'")
        return e
    }

    private fun skipSpaces() {
        while (i < s.length && s[i] == ' ') i++
    }

    private fun peek(): Char? {
        skipSpaces()
        return s.getOrNull(i)
    }

    private fun expr(): MathExpr {
        var left = term()
        while (true) {
            val c = peek() ?: return left
            if (c != '+' && c != '-') return left
            i++
            val right = term()
            left = MathExpr.Bin(c, left, right)
        }
    }

    private fun term(): MathExpr {
        var left = unary()
        while (true) {
            val c = peek() ?: return left
            when {
                c == '*' || c == '/' -> {
                    i++
                    left = MathExpr.Bin(c, left, unary())
                }
                startsFactor(c) && !(c == '|' && bars > 0) -> left = MathExpr.Bin('*', left, power())
                else -> return left
            }
        }
    }

    private fun unary(): MathExpr {
        val c = peek()
        if (c == '-') { i++; return MathExpr.Neg(unary()) }
        if (c == '+') { i++; return unary() }
        return power()
    }

    /** A factor and its powers (right to left: 2^3^2 is 2^9); a unary minus in a power binds tightly. */
    private fun power(): MathExpr {
        val base = primary()
        skipSpaces()
        if (i < s.length && s[i] == '^') {
            i++
            val exp = if (peek() == '-') { i++; MathExpr.Neg(power()) } else if (peek() == '+') { i++; power() } else power()
            return MathExpr.Bin('^', base, exp)
        }
        return base
    }

    private fun startsFactor(c: Char) = c.isDigit() || c == '.' || c.isLetter() || c == '(' || c == '√' || c == 'π' || c == '|'

    private fun primary(): MathExpr {
        val c = peek() ?: error("missing a term")
        return when {
            c.isDigit() || c == '.' -> number()
            c == '(' -> {
                i++
                val e = expr()
                expect(')')
                e
            }
            c == '|' -> {
                i++
                bars++
                val e = expr()
                bars--
                expect('|')
                MathExpr.Fn("abs", e)
            }
            c == '√' -> {
                i++
                MathExpr.Fn("sqrt", if (peek() == '(') primary() else simple())
            }
            c == 'π' -> { i++; MathExpr.Num(PI) }
            c.isLetter() -> word()
            else -> error("unexpected '$c'")
        }
    }

    private fun number(): MathExpr {
        val start = i
        while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
        return MathExpr.Num(s.substring(start, i).toDouble())
    }

    private fun expect(c: Char) {
        if (peek() != c) error("expected '$c'")
        i++
    }

    /** A function name (with any power or inverse), or a single-letter variable or constant. */
    private fun word(): MathExpr {
        for (name in FUNCTIONS) {
            if (s.startsWith(name, i) && (name.length > 1)) {
                // "e" alone isn't a function; "exp" is. Check the longest names first (FUNCTIONS is ordered).
                i += name.length
                var fn = ALIASES[name] ?: name
                var pow: MathExpr? = null
                // sin^2 x, sin^(2) x, sin^(-1) x (the inverse).
                if (i < s.length && s[i] == '^') {
                    i++
                    val p = if (peek() == '(') primary() else if (peek() == '-') { i++; MathExpr.Neg(primary()) } else primary()
                    if (p is MathExpr.Neg && p.a == MathExpr.Num(1.0)) fn = INVERSE[fn] ?: error("no inverse of $fn") else pow = p
                }
                // ln(x), ln|x| or ln x
                val arg = if (peek() == '(' || peek() == '|') primary() else simple()
                val applied = MathExpr.Fn(fn, arg)
                return if (pow != null) MathExpr.Bin('^', applied, pow) else applied
            }
        }
        val c = s[i++]
        return MathExpr.CONSTANTS[c]?.let { MathExpr.Num(it) } ?: MathExpr.Var(c)
    }

    /**
     * The argument of a function written without brackets: a plain product of numbers, letters, constants and bracketed
     * groups, with their powers (3x, 2πt, x², (x + 1)), stopping at an operator or another function.
     */
    private fun simple(): MathExpr {
        var e = simpleFactor() ?: error("a function needs something to work on")
        while (true) {
            val save = i
            val next = simpleFactor() ?: run { i = save; return e }
            e = MathExpr.Bin('*', e, next)
        }
    }

    private fun simpleFactor(): MathExpr? {
        val c = peek() ?: return null
        if (c.isLetter() && FUNCTIONS.any { it.length > 1 && s.startsWith(it, i) }) return null
        if (!(c.isDigit() || c == '.' || c.isLetter() || c == 'π' || c == '(')) return null
        return power()
    }

    companion object {
        /** Longest first, so "cosec" is read before "cos" and "arcsin" before "sin". */
        val FUNCTIONS = listOf("arcsin", "arccos", "arctan", "cosec", "sqrt", "sin", "cos", "tan", "sec", "csc", "cot",
            "exp", "abs", "log", "ln")
        val ALIASES = mapOf("csc" to "cosec")
        val INVERSE = mapOf("sin" to "arcsin", "cos" to "arccos", "tan" to "arctan")
    }
}
