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

    @Test fun aKnownSlipGetsItsMessage() {
        val v = SkillVersion("Differentiate y = 4x^7.", null, emptyList(), BoxedLine("dy/dx = ⟦0⟧", listOf(box("28x^6", expression = true))),
            null, listOf(Slip("4x^6", "You took one off the power but didn't multiply by it.")))
        assertEquals("You took one off the power but didn't multiply by it.", BoxMarker.slip(listOf("4x⁶"), v))
        assertNull(BoxMarker.slip(listOf("28x^6"), v))
        assertNull(BoxMarker.slip(listOf("nonsense +"), v))
    }
}
