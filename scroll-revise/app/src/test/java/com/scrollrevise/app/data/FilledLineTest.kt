package com.scrollrevise.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** Mark-scheme lines with their answers written in as an examiner would write them. */
class FilledLineTest {
    private fun line(text: String, vararg answers: String) = BoxedLine(text, answers.map { AnswerBox(it, expression = true) })

    @Test fun signsAreTidied() {
        assertEquals("y − 7 = −8(x + 2)", line("y − ⟦0⟧ = ⟦1⟧(x − ⟦2⟧)", "7", "-8", "-2").filled())
        assertEquals("y = 2x − 3", line("y = 2x + ⟦0⟧", "-3").filled())
        assertEquals("x = 3", line("x = −⟦0⟧", "-3").filled())
        assertEquals("7 = −8 × (−2) + c", line("7 = ⟦0⟧ × ⟦1⟧ + c", "-8", "-2").filled())
        // Between two answers.
        assertEquals("a² = 200 + 71.6", line("a² = ⟦0⟧ − ⟦1⟧", "200", "-71.6").filled())
        assertEquals("20 − 8", line("⟦0⟧ + ⟦1⟧", "20", "-8").filled())
        assertEquals("2 × (−127)/(−1)", line("2 × ⟦0⟧/⟦1⟧", "-127", "-1").filled())
    }

    @Test fun zerosAndOnesAreLeftOut() {
        assertEquals("f′(x) = 3(x + 2)x > 0", line("f′(x) = 3(x − ⟦0⟧)(x − ⟦1⟧) > 0", "-2", "0").filled())
        assertEquals("f(x) = 0", line("f(x − ⟦0⟧) = 0", "0").filled())
        assertEquals("f′(x) = 0", line("f′(x − ⟦0⟧) = 0", "0").filled())
        assertEquals("x² + 9 = 25", line("(x − ⟦0⟧)² + 9 = 25", "0").filled())
        // A negative squared keeps its brackets: + (−8)² is + 64.
        assertEquals("6² + (−8)²", line("⟦0⟧² + ⟦1⟧²", "6", "-8").filled())
        assertEquals("i − j", line("⟦0⟧i + ⟦1⟧j", "1", "-1").filled())
        assertEquals("4i + 0j", line("⟦0⟧i + ⟦1⟧j", "4", "0").filled())
        assertEquals("1 − (1/2)x", line("1 + ⟦0⟧x", "-1/2").filled())
        assertEquals("−x + 3", line("⟦0⟧x + ⟦1⟧", "-1", "3").filled())
        // Not a coefficient: a function's name after the number.
        assertEquals("1sin x", line("⟦0⟧sin x", "1").filled())
    }
}
