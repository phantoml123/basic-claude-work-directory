package com.scrollrevise.app.data

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Evaluates what's typed on the in-app calculator, e.g. "2sin(30)+3×10^(8)÷√(4)", "10C3", "e^(2)".
 * Supports + − × ÷ ^, brackets (missing closing brackets are added), implicit multiplication
 * (2π, 3(4+1)), sin cos tan and their inverses (degrees or radians), ln, log, √, π, e, Ans and nCr.
 */
object Calculator {

    class CalcError(message: String) : Exception(message)

    fun evaluate(expression: String, degrees: Boolean, ans: Double = 0.0): Double {
        val open = expression.count { it == '(' } - expression.count { it == ')' }
        val tokens = tokenize(expression + ")".repeat(maxOf(0, open)))
        val p = Parser(tokens, degrees, ans)
        val value = p.expression()
        if (!p.atEnd()) throw CalcError("Syntax error")
        if (value.isNaN() || value.isInfinite()) throw CalcError("Math error")
        return value
    }

    /** Short, readable result: up to 10 significant figures; ×10^ for very big or small numbers. */
    fun format(x: Double): String {
        if (x == 0.0) return "0"
        val a = abs(x)
        if (a >= 1e10 || a < 1e-6) {
            val exp = floor(log10(a)).toInt()
            var mantissa = x / 10.0.pow(exp)
            var e = exp
            if (abs(mantissa) >= 9.9999999995) { mantissa /= 10; e += 1 }
            return trim(BigDecimal(mantissa).round(MathContext(8)).toPlainString()) + " × 10^$e"
        }
        return trim(BigDecimal(x).round(MathContext(10)).toPlainString())
    }

    private fun trim(s: String): String =
        if ('.' in s) s.trimEnd('0').trimEnd('.') else s

    // --- Tokens --------------------------------------------------------------------------------

    private sealed class Tok {
        data class Num(val v: Double) : Tok()
        data class Op(val c: Char) : Tok()          // + - × ÷ ^ C
        data class Func(val name: String) : Tok()   // sin cos tan asin acos atan ln log sqrt
        object LParen : Tok()
        object RParen : Tok()
        data class Const(val name: String) : Tok()  // pi e ans
    }

    private val FUNCS = listOf(
        "sin⁻¹" to "asin", "cos⁻¹" to "acos", "tan⁻¹" to "atan",
        "sin" to "sin", "cos" to "cos", "tan" to "tan", "ln" to "ln", "log" to "log", "√" to "sqrt",
    )

    private fun tokenize(s: String): List<Tok> {
        val out = ArrayList<Tok>()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || c == '.' -> {
                    var j = i
                    while (j < s.length && (s[j].isDigit() || s[j] == '.')) j++
                    val v = s.substring(i, j).toDoubleOrNull() ?: throw CalcError("Syntax error")
                    out += Tok.Num(v)
                    i = j
                }
                c == '(' -> { out += Tok.LParen; i++ }
                c == ')' -> { out += Tok.RParen; i++ }
                c == '+' -> { out += Tok.Op('+'); i++ }
                c == '-' || c == '−' -> { out += Tok.Op('-'); i++ }
                c == '×' || c == '*' -> { out += Tok.Op('×'); i++ }
                c == '÷' || c == '/' -> { out += Tok.Op('÷'); i++ }
                c == '^' -> { out += Tok.Op('^'); i++ }
                c == 'C' -> { out += Tok.Op('C'); i++ }
                c == '²' -> { out += Tok.Op('^'); out += Tok.Num(2.0); i++ }
                c == 'π' -> { out += Tok.Const("pi"); i++ }
                s.startsWith("Ans", i) -> { out += Tok.Const("ans"); i += 3 }
                else -> {
                    val f = FUNCS.firstOrNull { s.startsWith(it.first, i) }
                    when {
                        f != null -> { out += Tok.Func(f.second); i += f.first.length }
                        c == 'e' -> { out += Tok.Const("e"); i++ }
                        else -> throw CalcError("Syntax error")
                    }
                }
            }
        }
        return out
    }

    // --- Recursive descent ----------------------------------------------------------------------

    private class Parser(val t: List<Tok>, val degrees: Boolean, val ans: Double) {
        var pos = 0
        fun atEnd() = pos >= t.size
        fun peek() = t.getOrNull(pos)

        // expression := term (('+'|'-') term)*
        fun expression(): Double {
            var v = term()
            while (true) {
                val tk = peek()
                if (tk is Tok.Op && (tk.c == '+' || tk.c == '-')) {
                    pos++
                    val r = term()
                    v = if (tk.c == '+') v + r else v - r
                } else return v
            }
        }

        // term := unary (('×'|'÷'|'C') unary | <implicit ×> unary)*
        fun term(): Double {
            var v = unary()
            while (true) {
                val tk = peek()
                when {
                    tk is Tok.Op && (tk.c == '×' || tk.c == '÷' || tk.c == 'C') -> {
                        pos++
                        val r = unary()
                        v = when (tk.c) {
                            '×' -> v * r
                            '÷' -> if (r == 0.0) throw CalcError("Math error") else v / r
                            else -> nCr(v, r)
                        }
                    }
                    tk is Tok.Num || tk is Tok.Const || tk is Tok.Func || tk is Tok.LParen -> v *= unary()
                    else -> return v
                }
            }
        }

        // unary := ('-'|'+') unary | power
        fun unary(): Double {
            val tk = peek()
            if (tk is Tok.Op && (tk.c == '-' || tk.c == '+')) {
                pos++
                val v = unary()
                return if (tk.c == '-') -v else v
            }
            return power()
        }

        // power := primary ('^' unary)?   (right-associative: 2^3^2 = 2^9)
        fun power(): Double {
            val base = primary()
            val tk = peek()
            if (tk is Tok.Op && tk.c == '^') {
                pos++
                return base.pow(unary())
            }
            return base
        }

        fun primary(): Double {
            val tk = peek() ?: throw CalcError("Syntax error")
            pos++
            return when (tk) {
                is Tok.Num -> tk.v
                is Tok.Const -> when (tk.name) {
                    "pi" -> PI
                    "e" -> Math.E
                    else -> ans
                }
                is Tok.LParen -> {
                    val v = expression()
                    if (peek() != Tok.RParen) throw CalcError("Syntax error")
                    pos++
                    v
                }
                is Tok.Func -> {
                    if (peek() != Tok.LParen) throw CalcError("Syntax error")
                    val x = primary()
                    apply(tk.name, x)
                }
                else -> throw CalcError("Syntax error")
            }
        }

        fun apply(f: String, x: Double): Double {
            val toRad = if (degrees) PI / 180 else 1.0
            return when (f) {
                "sin" -> cleanTrig(kotlin.math.sin(x * toRad))
                "cos" -> cleanTrig(kotlin.math.cos(x * toRad))
                "tan" -> {
                    val c = kotlin.math.cos(x * toRad)
                    if (abs(c) < 1e-12) throw CalcError("Math error")
                    cleanTrig(kotlin.math.tan(x * toRad))
                }
                "asin" -> if (x < -1 || x > 1) throw CalcError("Math error") else kotlin.math.asin(x) / toRad
                "acos" -> if (x < -1 || x > 1) throw CalcError("Math error") else kotlin.math.acos(x) / toRad
                "atan" -> kotlin.math.atan(x) / toRad
                "ln" -> if (x <= 0) throw CalcError("Math error") else ln(x)
                "log" -> if (x <= 0) throw CalcError("Math error") else log10(x)
                "sqrt" -> if (x < 0) throw CalcError("Math error") else sqrt(x)
                else -> throw CalcError("Syntax error")
            }
        }

        /** sin(180°) should show 0, not 1.2 × 10^-16. */
        fun cleanTrig(v: Double) = if (abs(v) < 1e-12) 0.0 else v

        fun nCr(n: Double, r: Double): Double {
            if (n != floor(n) || r != floor(r) || n < 0 || r < 0 || r > n) throw CalcError("Math error")
            var result = 1.0
            val k = minOf(r, n - r).toInt()
            for (i in 1..k) result = result * (n - k + i) / i
            return Math.round(result).toDouble()
        }
    }
}
