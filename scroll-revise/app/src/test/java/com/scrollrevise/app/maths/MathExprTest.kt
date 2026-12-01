package com.scrollrevise.app.maths

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MathExprTest {
    private fun same(a: String, b: String) = MathExpr.equivalent(MathExpr.parse(a)!!, MathExpr.parse(b)!!)
    private fun value(s: String, x: Double = 0.0) = MathExpr.parse(s)!!.eval(mapOf('x' to x))

    @Test fun equivalentFormsMatch() {
        assertTrue(same("3(2x + 1)", "6x + 3"))
        assertTrue(same("12x^6", "12x⁶"))
        assertTrue(same("x^-1", "1/x"))
        assertTrue(same("x⁻²", "1/x^2"))
        assertTrue(same("2x(x+1)", "2x^2 + 2x"))
        assertTrue(same("sin 2x", "2 sin x cos x"))
        assertTrue(same("e^(2x)", "(e^x)^2"))
        assertTrue(same("√x", "x^(1/2)"))
        assertTrue(same("√(x)", "x^0.5"))
        assertTrue(same("3x^2 − 4x + 1", "(3x − 1)(x − 1)"))
        assertTrue(same("ln(x^3)", "3 ln x"))
        assertTrue(same("sec^2 x", "1/cos²x"))
        assertTrue(same("−2 sin 3x", "-2sin(3x)"))
        assertTrue(same("1/(2√x)", "0.5x^(-1/2)"))
    }

    @Test fun differentAnswersDont() {
        assertFalse(same("12x^5", "12x^6"))
        assertFalse(same("6x + 3", "6x + 1"))
        assertFalse(same("sin 3x", "3 sin x"))
        assertFalse(same("cos 3x", "−3 sin 3x"))
        assertFalse(same("x + k", "x"))
        assertFalse(same("2x", "2"))
    }

    @Test fun readsTheWaysStudentsWriteThings() {
        assertEquals(5.0, value("2 + 3"), 1e-12)
        assertEquals(-4.0, value("-2^2"), 1e-12)        // the power first: −(2²)
        assertEquals(0.5, value("2^-1"), 1e-12)
        assertEquals(512.0, value("2^3^2"), 1e-12)      // right to left
        assertEquals(6.0, value("2(3)"), 1e-12)
        assertEquals(Math.PI * 2, value("2π"), 1e-12)
        assertEquals(Math.E, value("e"), 1e-12)
        assertEquals(3.0, value("√9"), 1e-12)
        assertEquals(4.0, value("|−4|"), 1e-12)
        assertEquals(-2.0, value("(-8)^(1/3)"), 1e-12)   // an odd root of a negative number
        assertEquals(Math.PI / 6, value("sin⁻¹(0.5)"), 1e-12)
        assertEquals(Math.PI / 4, value("arctan 1"), 1e-12)
        assertEquals(2.0, value("log 100"), 1e-12)
        assertEquals(Math.sin(1.0) * Math.cos(1.0), value("sin x cos x", 1.0), 1e-12)
        assertEquals(Math.sin(3.0), value("sin 3x", 1.0), 1e-12)
        assertEquals(Math.sin(1.0) * Math.sin(1.0), value("sin²x", 1.0), 1e-12)
        assertEquals(4.0 * 8.0, value("4x³", 2.0), 1e-12)
        assertEquals(12.0, value("3 × 4"), 1e-12)
        assertEquals(3.0, value("12 ÷ 4"), 1e-12)
    }

    @Test fun nonsenseIsntRead() {
        assertNull(MathExpr.parse("3 +"))
        assertNull(MathExpr.parse("(x + 1"))
        assertNull(MathExpr.parse("sin"))
        assertNull(MathExpr.parse("2 */ x"))
    }

    @Test fun asTypedOnAPhoneKeyboard() {
        // ** for a power, sqrt( ) for a root and pi for π, as well as the symbols.
        assertEquals(MathExpr.parse("2^x").toString(), MathExpr.parse("2 ** x").toString())
        assertEquals(Math.sqrt(2.0), MathExpr.parse("sqrt(2)")!!.eval(emptyMap()), 1e-12)
        assertEquals(2 * Math.PI, MathExpr.parse("2pi")!!.eval(emptyMap()), 1e-12)
    }
}
