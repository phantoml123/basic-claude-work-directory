package com.scrollrevise.app.data

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Marks typed answers: forgiving about case, punctuation, "the/a/an", small typos and number formatting. */
object AnswerMarker {

    enum class Verdict { CORRECT, CORRECT_WITH_TYPO, WRONG }

    data class Result(val verdict: Verdict, val matched: String?) {
        val isCorrect: Boolean get() = verdict != Verdict.WRONG
    }

    fun mark(given: String, card: QuestionCard): Result = mark(given, card.accepted, card.strict)

    fun mark(given: String, accepted: List<String>, strict: Boolean = false): Result {
        val g = normalize(given)
        if (g.isEmpty()) return Result(Verdict.WRONG, null)

        // 1. Same text once tidied up.
        accepted.firstOrNull { normalize(it) == g }?.let { return Result(Verdict.CORRECT, it) }

        // 2. Same number ("3.0" == "3", "1,000" == "1000", "37 degrees" == "37 °C").
        val givenNumbers = numbers(g)
        if (givenNumbers.size == 1) {
            for (a in accepted) {
                val acceptedNumbers = numbers(normalize(a))
                if (acceptedNumbers.size == 1 && approxEqual(acceptedNumbers[0], givenNumbers[0])) {
                    return Result(Verdict.CORRECT, a)
                }
            }
        }

        // 3. Small spelling slips in longer words (never for numbers, never for strict questions).
        if (!strict) {
            for (a in accepted) {
                val n = normalize(a)
                if (numbers(n).isNotEmpty()) continue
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

    private val COMBINING_MARKS = Regex("\\p{Mn}+")
    private val THOUSANDS_COMMA = Regex("(?<=\\d),(?=\\d{3}(\\D|$))")
    private val NON_DECIMAL_DOT = Regex("(?<!\\d)\\.|\\.(?!\\d)")
    private val NON_NEGATIVE_DASH = Regex("-(?!\\d)|(?<=\\w)-")
    private val JUNK = Regex("[^a-z0-9.+\\-]+")
    private val SPACES = Regex("\\s+")
    private val LEADING_ARTICLE = Regex("^(the|a|an) ")
    private val NUMBER = Regex("-?\\d+(\\.\\d+)?")

    fun normalize(s: String): String {
        var t = Normalizer.normalize(s, Normalizer.Form.NFKD).replace(COMBINING_MARKS, "")
        t = t.lowercase().replace("&", " and ")
        t = t.replace(THOUSANDS_COMMA, "")
        t = t.replace(NON_DECIMAL_DOT, " ")
        t = t.replace(NON_NEGATIVE_DASH, " ")
        t = t.replace(JUNK, " ").replace(SPACES, " ").trim()
        t = t.replace(LEADING_ARTICLE, "")
        return t
    }

    private fun numbers(s: String): List<Double> =
        NUMBER.findAll(s).mapNotNull { it.value.toDoubleOrNull() }.toList()

    private fun approxEqual(a: Double, b: Double): Boolean =
        abs(a - b) <= 1e-9 * max(1.0, max(abs(a), abs(b)))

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
