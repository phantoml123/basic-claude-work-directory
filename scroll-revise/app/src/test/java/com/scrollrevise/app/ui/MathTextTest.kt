package com.scrollrevise.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class MathTextTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun formulas(text: String) = MathParse.split(text).filterIsInstance<MathSeg.Formula>().map { it.source }

    @Test fun findsTheMathsAndLeavesTheWordsAlone() {
        assertEquals(listOf("2π√(l/g)"), formulas("The period is T = 2π√(l/g) for small swings."))
        assertEquals(listOf("1/x", "k/x"), formulas("y ∝ 1/x means y = k/x, a hyperbola."))
        assertEquals(listOf("x^(1/2)"), formulas("√ is the same as x^(1/2)").filter { it.startsWith("x") })
        assertTrue(formulas("Use and/or in your answer, in km/h.").isEmpty())
        assertTrue(formulas("No maths here at all.").isEmpty())
        // A full stop after a formula stays ordinary text.
        assertEquals(listOf("5√2"), formulas("so √50 = 5√2.").filter { it == "5√2" })
    }

    @Test fun drawFormulas() {
        rule.setContent {
            Column(Modifier.fillMaxSize().background(Color(0xFF0B0D12)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                MathText("The period of a pendulum is T = 2π√(l/g) for small swings.", Color.White, 20.sp, 30.sp)
                MathText("y ∝ 1/x means y = k/x, a hyperbola.", Color.White, 20.sp, 30.sp)
                MathText("Evaluate 27^(2/3) and 16^(−1/2).", Color.White, 20.sp, 30.sp)
                MathText("√(ab) = √a × √b and √(a/b) = √a/√b, so √50 = 5√2.", Color.White, 20.sp, 30.sp)
                MathText("For orbits, (T₁/T₂)² = (r₁/r₂)³ and g = GM/r².", Color.White, 20.sp, 30.sp)
                MathText("Use and/or, in km/h: no maths here.", Color.White, 20.sp, 30.sp)
            }
        }
        rule.shot("math-text")
    }
}
