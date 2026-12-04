package com.scrollrevise.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class CalculatorTest {
    private fun ev(s: String, deg: Boolean = true, ans: Double = 0.0) = Calculator.evaluate(s, deg, ans)

    @Test fun arithmeticAndPrecedence() {
        assertEquals(14.0, ev("2+3×4"), 1e-12)
        assertEquals(20.0, ev("(2+3)×4"), 1e-12)
        assertEquals(-4.0, ev("−2^2"), 1e-12)
        assertEquals(512.0, ev("2^3^2"), 1e-12)
        assertEquals(0.5, ev("2^−1"), 1e-12)
        assertEquals(2.5, ev("5÷2"), 1e-12)
        assertEquals(9.0, ev("3²"), 1e-12)
    }

    @Test fun implicitMultiplicationAndMissingBrackets() {
        assertEquals(2 * Math.PI, ev("2π"), 1e-12)
        assertEquals(15.0, ev("3(4+1"), 1e-12)
        assertEquals(1.0, ev("2sin(30"), 1e-12)
        assertEquals(3e8, ev("3×10^(8"), 1e-3)
    }

    @Test fun functionsInDegreesAndRadians() {
        assertEquals(0.5, ev("sin(30)"), 1e-12)
        assertEquals(0.0, ev("sin(180)"), 0.0)
        assertEquals(30.0, ev("sin⁻¹(0.5)"), 1e-9)
        assertEquals(1.0, ev("sin(π÷2)", deg = false), 1e-12)
        assertEquals(Math.PI / 6, ev("sin⁻¹(0.5)", deg = false), 1e-12)
        assertEquals(1.0, ev("ln(e)"), 1e-12)
        assertEquals(3.0, ev("log(1000)"), 1e-12)
        assertEquals(4.0, ev("√(16)"), 1e-12)
        assertEquals(Math.E * Math.E, ev("e^(2)"), 1e-12)
        assertEquals(120.0, ev("10C3"), 0.0)
        assertEquals(7.0, ev("Ans+2", ans = 5.0), 1e-12)
    }

    @Test fun errors() {
        for (bad in listOf("1÷0", "√(−1)", "ln(0)", "sin⁻¹(2)", "3+", "×", "tan(90)")) {
            try {
                ev(bad)
                fail("no error for $bad")
            } catch (e: Calculator.CalcError) {
            }
        }
    }

    @Test fun formatting() {
        assertEquals("2.5", Calculator.format(2.5))
        assertEquals("0.3333333333", Calculator.format(1.0 / 3))
        assertEquals("3 × 10^10", Calculator.format(3e8 * 100))
        assertEquals("1.6 × 10^-19", Calculator.format(1.6e-19))
        assertEquals("120", Calculator.format(120.0))
        // What the calculator inserts must be read back by the marker.
        assertEquals(1.6e-19, AnswerMarker.quantity(Calculator.format(1.6e-19))!!, 1e-30)
    }
}
