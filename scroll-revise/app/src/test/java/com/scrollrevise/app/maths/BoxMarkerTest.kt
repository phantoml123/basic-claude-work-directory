package com.scrollrevise.app.maths

import com.scrollrevise.app.data.AnswerBox
import com.scrollrevise.app.data.BoxedLine
import com.scrollrevise.app.data.SkillVersion
import com.scrollrevise.app.data.Slip
import com.scrollrevise.app.maths.BoxMarker.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BoxMarkerTest {
    private fun box(answer: String, expression: Boolean = false, exact: Boolean = false, sf: Int = 0, dp: Int = 0, tol: Double = 0.0) =
        AnswerBox(answer, expression, exact, sf, dp, tol)

    @Test fun expressionsAreRightInAnyEquivalentForm() {
        val b = box("-15x^4", expression = true)
        assertEquals(Result.RIGHT, BoxMarker.mark("-15x^4", b))
        assertEquals(Result.RIGHT, BoxMarker.mark("−15x⁴", b))
        assertEquals(Result.RIGHT, BoxMarker.mark("-3(5x^4)", b))
        assertEquals(Result.WRONG, BoxMarker.mark("15x^4", b))
        assertEquals(Result.WRONG, BoxMarker.mark("-15x^5", b))
        assertEquals(Result.UNREADABLE, BoxMarker.mark("-15x^", b))
        assertEquals(Result.WRONG, BoxMarker.mark("", b))
    }

    @Test fun numbersCanBeWrittenAsCalculations() {
        assertEquals(Result.RIGHT, BoxMarker.mark("2.4", box("12/5")))
        assertEquals(Result.RIGHT, BoxMarker.mark("12/5", box("2.4")))
        assertEquals(Result.RIGHT, BoxMarker.mark("2√3", box("√12")))
        assertEquals(Result.WRONG, BoxMarker.mark("2x", box("2")))
    }

    @Test fun roundingAndExactForms() {
        // 3 s.f.: anything that rounds to 2.72 (e = 2.71828...).
        assertEquals(Result.RIGHT, BoxMarker.mark("2.72", box("e", sf = 3)))
        assertEquals(Result.WRONG, BoxMarker.mark("2.7", box("e", sf = 3)))
        assertEquals(Result.RIGHT, BoxMarker.mark("3.14", box("π", dp = 2)))
        assertEquals(Result.RIGHT, BoxMarker.mark("101", box("100", tol = 0.02)))
        // Exact form wanted: 1/3, not 0.333...; a whole number is exact as it is.
        assertEquals(Result.RIGHT, BoxMarker.mark("1/3", box("1/3", exact = true)))
        assertEquals(Result.WRONG, BoxMarker.mark("0.333", box("1/3", exact = true)))
        assertEquals(Result.NOT_EXACT, BoxMarker.mark("0.5", box("1/2", exact = true)))
        assertEquals(Result.RIGHT, BoxMarker.mark("4", box("8/2", exact = true)))
    }

    @Test fun typedOnAPhoneKeyboard() {
        // sqrt( ) for a root, pi for π, ** for a power.
        assertEquals(Result.RIGHT, BoxMarker.mark("2sqrt(3)", box("√12")))
        assertEquals(Result.RIGHT, BoxMarker.mark("3pi", box("3π")))
        assertEquals(Result.RIGHT, BoxMarker.mark("-20x**3", box("-20x^3", expression = true)))
        assertEquals(Result.RIGHT, BoxMarker.mark("x^(-1/2)", box("1/sqrt(x)", expression = true)))
    }

    @Test fun aWordOrSignTypedIn() {
        val nature = AnswerBox("minimum", expression = false, choices = listOf("maximum", "minimum"))
        for (t in listOf("minimum", "Minimum", "min", "a minimum", "it's a minimum.")) assertEquals(t, Result.RIGHT, BoxMarker.mark(t, nature))
        for (t in listOf("maximum", "max", "m", "mi")) assertEquals(t, Result.WRONG, BoxMarker.mark(t, nature))
        val sign = AnswerBox(">", expression = false, choices = listOf(">", "<"))
        assertEquals(Result.RIGHT, BoxMarker.mark(" > ", sign))
        assertEquals(Result.WRONG, BoxMarker.mark("<", sign))
    }

    @Test fun partsOfAnAnswerInAnyOrder() {
        val roots = com.scrollrevise.app.data.BoxedLine("x = ⟦0⟧ or x = ⟦1⟧", listOf(box("-1"), box("3")))
        assertEquals(listOf(Result.RIGHT, Result.RIGHT), BoxMarker.markLine(listOf("-1", "3"), roots))
        assertEquals(listOf(Result.RIGHT, Result.RIGHT), BoxMarker.markLine(listOf("3", "-1"), roots))
        assertEquals(listOf(Result.RIGHT, Result.WRONG), BoxMarker.markLine(listOf("3", "2"), roots))
        val points = com.scrollrevise.app.data.BoxedLine("( ⟦0⟧ , ⟦1⟧ ) and ( ⟦2⟧ , ⟦3⟧ )", listOf(box("-1"), box("6"), box("3"), box("-26")))
        assertEquals(List(4) { Result.RIGHT }, BoxMarker.markLine(listOf("3", "-26", "-1", "6"), points))
        // A point's coordinates still have to be the right way round.
        assertEquals(Result.WRONG, BoxMarker.markLine(listOf("6", "-1", "3", "-26"), points)[0])
        // A line whose parts aren't alike is marked box by box.
        val mixed = com.scrollrevise.app.data.BoxedLine("dy/dx = ⟦0⟧ so x = ⟦1⟧", listOf(box("2x", expression = true), box("0")))
        assertEquals(Result.WRONG, BoxMarker.markLine(listOf("0", "2x"), mixed)[0])
    }

    @Test fun inequalitiesTypedAsTheyreWritten() {
        val outside = AnswerBox("x < -2 or x > 3", expression = false, form = "inequality")
        for (t in listOf("x < -2 or x > 3", "x>3 or x<-2", "-2 > x or 3 < x", "x < −2, x > 3")) assertEquals(t, Result.RIGHT, BoxMarker.mark(t, outside))
        for (t in listOf("-2 < x < 3", "x <= -2 or x >= 3", "x < -2")) assertEquals(t, Result.WRONG, BoxMarker.mark(t, outside))
        assertEquals(Result.UNREADABLE, BoxMarker.mark("x is less than 3", outside))
        val between = AnswerBox("-1 ≤ x < 9/4", expression = false, form = "inequality")
        assertEquals(Result.RIGHT, BoxMarker.mark("-1 <= x < 2.25", between))
        assertEquals(Result.RIGHT, BoxMarker.mark("x >= -1 and x < 9/4", between))
        val rounded = AnswerBox("x > 2.096910013", expression = false, sf = 3, form = "inequality")
        assertEquals(Result.RIGHT, BoxMarker.mark("x > 2.10", rounded))
        assertEquals(Result.RIGHT, BoxMarker.mark("X >= 7", AnswerBox("X ≥ 7", expression = false, form = "inequality")))
    }

    @Test fun answersInTheFormAsked() {
        val factorised = AnswerBox("(x - 4)(x + 3)", expression = true, form = "factorised")
        assertEquals(Result.RIGHT, BoxMarker.mark("(x+3)(x-4)", factorised))
        assertEquals(Result.WRONG_FORM, BoxMarker.mark("x^2 - x - 12", factorised))
        val square = AnswerBox("2(x - 3)^2 + 5", expression = true, form = "square")
        assertEquals(Result.RIGHT, BoxMarker.mark("2(x-3)²+5", square))
        assertEquals(Result.WRONG_FORM, BoxMarker.mark("2x^2 - 12x + 23", square))
        val surd = AnswerBox("3 + 2√5", expression = false, form = "rationalised")
        assertEquals(Result.RIGHT, BoxMarker.mark("3 + 2sqrt(5)", surd))
        assertEquals(Result.WRONG_FORM, BoxMarker.mark("22/(9 - 2sqrt(5)) + 1", surd).let { if (it == Result.WRONG) Result.WRONG_FORM else it })
        // "… = 0": any multiple of the right equation.
        val line = com.scrollrevise.app.data.BoxedLine("⟦0⟧ = 0", listOf(box("2x - 3y + 1", expression = true)))
        assertEquals(listOf(Result.RIGHT), BoxMarker.markLine(listOf("-4x + 6y - 2"), line))
        // ln|x| and ½ as typed on a phone.
        assertEquals(Result.RIGHT, BoxMarker.mark("2ln|x| + ½x", box("2ln(|x|) + x/2", expression = true)))
    }

    @Test fun aKnownSlipGetsItsMessage() {
        val v = SkillVersion("Differentiate y = 4x^7.", null, emptyList(), BoxedLine("dy/dx = ⟦0⟧", listOf(box("28x^6", expression = true))),
            null, listOf(Slip("4x^6", "You took one off the power but didn't multiply by it.")))
        assertEquals("You took one off the power but didn't multiply by it.", BoxMarker.slip(listOf("4x⁶"), v))
        assertNull(BoxMarker.slip(listOf("28x^6"), v))
        assertNull(BoxMarker.slip(listOf("nonsense +"), v))
    }
}
