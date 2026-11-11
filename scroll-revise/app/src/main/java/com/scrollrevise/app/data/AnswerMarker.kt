package com.scrollrevise.app.data

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Marks typed answers: forgiving about case, punctuation, "the/a/an", small typos, units after a
 * number, scientific notation (3 x 10^8, 3×10⁸, 3e8), fractions (3/4) and number formatting.
 */
object AnswerMarker {

    enum class Verdict { CORRECT, CORRECT_WITH_TYPO, WRONG }

    data class Result(val verdict: Verdict, val matched: String?) {
        val isCorrect: Boolean get() = verdict != Verdict.WRONG
    }

    fun mark(given: String, card: QuestionCard): Result = mark(given, card.accepted, card.strict, card.tolerance)

    fun mark(given: String, accepted: List<String>, strict: Boolean = false, tolerance: Double = 0.0): Result {
        val g = normalize(given)
        if (g.isEmpty()) return Result(Verdict.WRONG, null)

        // 1. Same text once tidied up.
        accepted.firstOrNull { normalize(it) == g }?.let { return Result(Verdict.CORRECT, it) }

        // 2. Same number ("3.0" == "3", "1,000" == "1000", "37 degrees" == "37 °C", "3x10^8" == "3e8"),
        //    within the question's tolerance.
        val givenValue = quantity(given)
        if (givenValue != null) {
            for (a in accepted) {
                val value = quantity(a) ?: continue
                // Only accepted answers that are plain numbers are compared by value, so "2F" (hex)
                // or "4A3B2C1D" aren't mistaken for a number followed by units.
                if (quantityRest(a).isNotEmpty()) continue
                if (close(value, givenValue, tolerance)) return Result(Verdict.CORRECT, a)
            }
        }

        // 3. Small spelling slips in longer words (never for numbers, never for strict questions).
        if (!strict) {
            for (a in accepted) {
                val n = normalize(a)
                if (DIGIT.containsMatchIn(n)) continue
                val allowed = when {
                    n.length >= 10 -> 2
                    n.length >= 5 -> 1
                    else -> 0
                }
                if (allowed > 0 && abs(n.length - g.length) <= allowed && editDistance(g, n) <= allowed) {
                    return Result(Verdict.CORRECT_WITH_TYPO, a)
                }
            }
        }
        return Result(Verdict.WRONG, null)
    }

    // --- Written answers -----------------------------------------------------------------------

    /** Which mark points of a written answer were hit. */
    fun markWritten(answer: String, card: QuestionCard): List<Boolean> {
        val words = normalize(answer).split(' ').filter { it.isNotEmpty() }
        return card.points.map { point -> point.keywords.any { matchesPhrase(words, it) } }
    }

    /** Every word of [phrase] appears in the answer. "word*" matches any word starting with "word". */
    fun matchesPhrase(answerWords: List<String>, phrase: String): Boolean {
        val wanted = phrase.trim().split(SPACES).flatMap { token ->
            val prefix = token.endsWith("*")
            val parts = normalize(token.removeSuffix("*")).split(' ').filter { it.isNotEmpty() }
            if (prefix && parts.isNotEmpty()) parts.dropLast(1) + (parts.last() + "*") else parts
        }
        if (wanted.isEmpty()) return false
        return wanted.all { w -> answerWords.any { a -> wordMatches(a, w) } }
    }

    private fun wordMatches(answerWord: String, wanted: String): Boolean {
        if (wanted.endsWith("*")) {
            val stem = wanted.dropLast(1)
            if (answerWord.startsWith(stem)) return true
            // allow one slip in the stem of longer words
            return stem.length >= 6 && answerWord.length >= stem.length &&
                editDistance(answerWord.take(stem.length), stem) <= 1
        }
        if (answerWord == wanted) return true
        // Plurals and small slips: "registers" for "register", "intrupt" for "interrupt".
        if (answerWord == wanted + "s" || answerWord == wanted + "es") return true
        if (DIGIT.containsMatchIn(wanted)) return false
        val allowed = when {
            wanted.length >= 9 -> 2
            wanted.length >= 5 -> 1
            else -> 0
        }
        return allowed > 0 && abs(answerWord.length - wanted.length) <= allowed && editDistance(answerWord, wanted) <= allowed
    }

    // --- Text tidying --------------------------------------------------------------------------

    private val COMBINING_MARKS = Regex("\\p{Mn}+")
    private val THOUSANDS_COMMA = Regex("(?<=\\d),(?=\\d{3}(\\D|$))")
    private val NON_DECIMAL_DOT = Regex("(?<!\\d)\\.|\\.(?!\\d)")
    private val NON_NEGATIVE_DASH = Regex("-(?!\\d)|(?<=\\w)-")
    private val JUNK = Regex("[^a-z0-9.+\\-]+")
    private val SPACES = Regex("\\s+")
    private val LEADING_ARTICLE = Regex("^(the|a|an) ")
    private val DIGIT = Regex("\\d")

    fun normalize(s: String): String {
        // Keep maths symbols meaningful instead of stripping them: "3π/4" ≠ "3/4".
        val symbols = s.replace('−', '-').replace("π", "pi").replace("√", " sqrt ")
        var t = Normalizer.normalize(symbols, Normalizer.Form.NFKD).replace(COMBINING_MARKS, "")
        t = t.lowercase().replace("&", " and ")
        t = t.replace(THOUSANDS_COMMA, "")
        t = t.replace(NON_DECIMAL_DOT, " ")
        t = t.replace(NON_NEGATIVE_DASH, " ")
        t = t.replace(JUNK, " ").replace(SPACES, " ").trim()
        t = t.replace(LEADING_ARTICLE, "")
        return t
    }

    // --- Numbers -------------------------------------------------------------------------------

    private const val SUPERSCRIPTS = "⁰¹²³⁴⁵⁶⁷⁸⁹"
    private val LEADING_NUMBER = Regex(
        "^([-+]?(?:\\d+(?:\\.\\d*)?|\\.\\d+))\\s*(?:[x×*]\\s*10\\s*\\^\\s*([-+]?\\d+)|[eE]([-+]?\\d+)(?![a-zA-Z])|/\\s*(\\d+(?:\\.\\d+)?))?"
    )

    /**
     * The value of an answer that is a single number, optionally followed by units
     * ("9.81 m s^-2", "3.0 x 10^8 m/s", "3/4", "x100"). Null if it isn't, or if it contains a
     * second number ("11 or 12").
     */
    fun quantity(raw: String): Double? = parseQuantity(raw)?.first

    /** What follows the number in [raw] (its units), or "" if it isn't a quantity. */
    private fun quantityRest(raw: String): String = parseQuantity(raw)?.second?.trim().orEmpty()

    private fun parseQuantity(raw: String): Pair<Double, String>? {
        var s = raw.trim()
            .replace('−', '-').replace('–', '-')
            .replace("⁻", "^-")
        // Superscript digits → ^digits ("10⁸" → "10^8").
        s = buildString {
            var prevSuper = false
            for (c in s) {
                val k = SUPERSCRIPTS.indexOf(c)
                if (k >= 0) {
                    val afterCaret = isNotEmpty() && (last() == '^' || (last() == '-' && length >= 2 && this[length - 2] == '^'))
                    if (!prevSuper && !afterCaret) append('^')
                    append('0' + k)
                    prevSuper = true
                } else {
                    append(c)
                    prevSuper = false
                }
            }
        }
        s = s.replace(Regex("(?<=\\d),(?=\\d{3}(\\D|$))"), "")   // 1,000 → 1000
        s = s.replace(Regex("^[x×]\\s*(?=\\d)"), "")             // "x100" (a magnification)
        val m = LEADING_NUMBER.find(s) ?: return null
        val base = m.groupValues[1].toDoubleOrNull() ?: return null
        val value = when {
            m.groupValues[2].isNotEmpty() -> base * Math.pow(10.0, m.groupValues[2].toDouble())
            m.groupValues[3].isNotEmpty() -> base * Math.pow(10.0, m.groupValues[3].toDouble())
            m.groupValues[4].isNotEmpty() -> m.groupValues[4].toDouble().let { if (it == 0.0) return null else base / it }
            else -> base
        }
        // Whatever follows must be units: any digits in it must be exponents (after ^ or a letter).
        val rest = s.substring(m.range.last + 1)
        var i = 0
        while (i < rest.length) {
            if (rest[i].isDigit()) {
                var j = i - 1
                if (j >= 0 && (rest[j] == '-' || rest[j] == '+')) j--
                val before = if (j >= 0) rest[j] else ' '
                if (!(before == '^' || before.isLetter() || before.isDigit())) return null
            }
            i++
        }
        return value to rest
    }

    private fun close(a: Double, b: Double, tolerance: Double): Boolean {
        val scale = max(abs(a), abs(b))
        return abs(a - b) <= max(1e-9 * max(1.0, scale), tolerance * abs(a))
    }

    /** Optimal string alignment distance (Levenshtein + adjacent swaps count as one slip). */
    fun editDistance(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var v = min(min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    v = min(v, d[i - 2][j - 2] + 1)
                }
                d[i][j] = v
            }
        }
        return d[a.length][b.length]
    }
}
