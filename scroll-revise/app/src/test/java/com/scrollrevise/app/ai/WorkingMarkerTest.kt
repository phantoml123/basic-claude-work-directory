package com.scrollrevise.app.ai

import com.scrollrevise.app.data.AnswerBox
import com.scrollrevise.app.data.BoxedLine
import com.scrollrevise.app.data.SkillVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkingMarkerTest {
    private fun box(a: String) = AnswerBox(a, expression = true)
    private val question = "Find the equation of the tangent to y = 2x^2 + x + 2 at the point where x = −2."
    private val tangent = SkillVersion(
        question, null,
        listOf(
            BoxedLine("dy/dx = ⟦0⟧", listOf(box("4x + 1")), mark = "M1"),
            BoxedLine("The gradient at x = −2: m = ⟦0⟧", listOf(box("-7")), mark = "A1"),
            BoxedLine("The point: when x = −2, y = ⟦0⟧", listOf(box("8")), mark = "-"),
            BoxedLine("Put them in y − y₁ = m(x − x₁): y − ⟦0⟧ = ⟦1⟧(x − ⟦2⟧)", listOf(box("8"), box("-7"), box("-2")), mark = "M1",
                alternatives = listOf("y = −7x + c through (−2, 8): 8 = −7 × (−2) + c, so c = −6")),
        ),
        BoxedLine("y = ⟦0⟧", listOf(box("-7x - 6"))), null, emptyList(),
    )
    /** A model that never cites a line, so only exact working counts. */
    private val silent: (String, String, Int) -> String = { _, _, _ -> "1: 0\n2: 0" }

    @Test fun equationsAreFoundInWordsAndChains() {
        val eqs = WorkingMarker.equations("x = -2: m = 4(-2) + 1 = -7").map { it.e }
        assertEquals(4, eqs.size) // x + 2, m − (4(−2) + 1), (4(−2) + 1) − (−7), m + 7
        assertEquals(2, WorkingMarker.equations("the smaller solution is x = −1 and the larger x = 3").size)
    }

    @Test fun workingShownExactlyGetsItsMarks() {
        val all = WorkingMarker.mark(question, tangent, "dy/dx = 4x + 1\nm = 4(-2) + 1 = -7\ny - 8 = -7(x + 2)\ny = -7x - 6", silent)
        assertEquals(mapOf(0 to true, 1 to true, 3 to true), all)
        // y = mx + c, another accepted method, rearranged differently.
        val mxc = WorkingMarker.mark(question, tangent, "dy/dx = 4x+1\nm = -7\n8 = -7(-2) + c\nc = -6", silent)
        assertEquals(mapOf(0 to true, 1 to true, 3 to true), mxc)
    }

    @Test fun nothingIsGivenForWorkingThatIsntThere() {
        assertEquals(mapOf(0 to true, 1 to false, 3 to false), WorkingMarker.mark(question, tangent, "dy/dx = 4x + 1", silent))
        // Lines that only repeat the question can't be cited for a method, even by a model that tries.
        val pushy: (String, String, Int) -> String = { _, _, _ -> "1: 1\n2: 2" }
        val got = WorkingMarker.mark(question, tangent, "x = -2\ny = 2x^2 + x + 2", pushy)
        assertFalse(got.getValue(0))
        assertFalse(got.getValue(3))
        // A wrong value never gets an accuracy mark, whatever the model says, even after a right expression for it.
        assertFalse(WorkingMarker.mark(question, tangent, "dy/dx = 4x + 1\nm = -9\ny - 8 = -9(x + 2)", pushy).getValue(1))
        assertFalse(WorkingMarker.mark(question, tangent, "dy/dx = 4x + 1\nm = 4(-2) + 1 = -9", silent).getValue(1))
        // A line that can't be the method (the derivative, for the tangent's equation) can't be cited for it.
        val wrongLine: (String, String, Int) -> String = { _, _, _ -> "1: 1" }
        assertFalse(WorkingMarker.mark(question, tangent, "dy/dx = 4x + 1", wrongLine).getValue(3))
        assertFalse(WorkingMarker.mark(question, tangent, "y = 8", wrongLine).getValue(3))
    }

    @Test fun aMethodCarriedForwardIsGivenWhereTheModelCitesARealLine() {
        // The student's gradient is wrong (−9) but their line uses it correctly: the model cites line 3 for method 2.
        val model: (String, String, Int) -> String = { _, user, _ ->
            assertTrue("numbers are left out of the method", "y − … = …(x − …)" in user)
            "1: 3"
        }
        val got = WorkingMarker.mark(question, tangent, "dy/dx = 4x + 1\nm = -9\ny - 8 = -9(x + 2)", model)
        assertEquals(mapOf(0 to true, 1 to false, 3 to true), got)
    }

    @Test fun solvingWithoutWritingDyDxEqualsZero() {
        val q = "Find the x-coordinates of the stationary points of y = x^3 − 3x^2 − 9x + 1."
        val v = SkillVersion(q, null, listOf(
            BoxedLine("dy/dx = ⟦0⟧", listOf(box("3x^2 - 6x - 9")), mark = "M1"),
            BoxedLine("dy/dx = 0: the smaller solution is x = ⟦0⟧ and the larger x = ⟦1⟧", listOf(box("-1"), box("3")), mark = "M1"),
        ), BoxedLine("x = ⟦0⟧ or x = ⟦1⟧", listOf(box("-1"), box("3"))), null, emptyList())
        assertEquals(mapOf(0 to true, 1 to true),
            WorkingMarker.mark(q, v, "dy/dx = 3x^2 - 6x - 9\n3x^2 - 6x - 9 = 0\n(x - 3)(x + 1) = 0\nx = 3 or x = -1", silent))
        // Solving their own (wrong) dy/dx = 0: the model cites the line, and it has the letters the method has.
        val cites3: (String, String, Int) -> String = { _, _, _ -> "1: 0\n2: 3" }
        assertEquals(mapOf(0 to false, 1 to true), WorkingMarker.mark(q, v, "dy/dx = 3x^2 - 6x\n3x(x - 2) = 0\nx = 0 or x = 2", cites3))
    }

    @Test fun citationsAreRead() {
        assertEquals(listOf(1 to 3, 3 to 2), WorkingMarker.citations("1: 3\n2: 0\n3: line 2"))
    }
}
