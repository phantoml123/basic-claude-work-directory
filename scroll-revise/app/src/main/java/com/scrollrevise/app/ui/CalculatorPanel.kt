package com.scrollrevise.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.data.Calculator

/**
 * "Calculator" button that opens a scientific calculator under the question. Only shown on
 * calculation questions. [onUse] (typed questions) copies the result into the answer box.
 */
@Composable
fun CalculatorSection(cardId: String, onUse: ((String) -> Unit)?) {
    var open by rememberSaveable(cardId) { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    OutlinedButton(
        onClick = {
            open = !open
            if (open) focus.clearFocus() // put the keyboard away
        },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.padding(top = 10.dp),
    ) { Text(if (open) "Hide calculator" else "Calculator", color = Palette.Accent) }
    AnimatedVisibility(visible = open) {
        CalculatorPanel(onUse)
    }
}

private val OPERATORS = setOf("+", "−", "×", "÷", "^", "²", "C")

@Composable
private fun CalculatorPanel(onUse: ((String) -> Unit)?) {
    val tokens = remember { mutableStateListOf<String>() }
    var degrees by rememberSaveable { mutableStateOf(true) }
    var result by remember { mutableStateOf<String?>(null) }
    var value by remember { mutableStateOf<Double?>(null) }
    var ans by remember { mutableStateOf(0.0) }
    var justEvaluated by remember { mutableStateOf(false) }

    fun press(token: String) {
        if (justEvaluated) {
            tokens.clear()
            // Carry on from the last result if an operator comes next.
            if (token in OPERATORS) tokens.add("Ans")
        }
        justEvaluated = false
        tokens.add(token)
    }

    fun evaluate() {
        if (tokens.isEmpty()) return
        try {
            val v = Calculator.evaluate(tokens.joinToString(""), degrees, ans)
            ans = v
            value = v
            result = Calculator.format(v)
        } catch (e: Calculator.CalcError) {
            value = null
            result = e.message
        }
        justEvaluated = true
    }

    Column(
        Modifier
            .padding(top = 10.dp)
            .fillMaxWidth()
            .background(Palette.Surface, RoundedCornerShape(16.dp))
            .padding(10.dp)
    ) {
        // Display
        Column(
            Modifier
                .fillMaxWidth()
                .background(Color(0xFF0B0C10), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                tokens.joinToString("").ifEmpty { "0" },
                color = Palette.TextMuted, fontSize = 18.sp, textAlign = TextAlign.End,
                maxLines = 2, modifier = Modifier.fillMaxWidth(),
            )
            Text(
                result ?: " ",
                color = if (value != null) Palette.Text else Palette.Wrong,
                fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End,
                maxLines = 1, modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
            Text(
                if (degrees) "Angles: DEG" else "Angles: RAD",
                color = Palette.Info, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clickable { degrees = !degrees }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
            )
            Spacer(Modifier.weight(1f))
            val v = value
            if (onUse != null && v != null && justEvaluated) {
                TextButton(onClick = { onUse(Calculator.format(v)) }) { Text("Use answer", color = Palette.Accent) }
            }
        }

        val sci = listOf(
            listOf("sin" to "sin(", "cos" to "cos(", "tan" to "tan(", "ln" to "ln(", "log" to "log(", "√" to "√("),
            listOf("sin⁻¹" to "sin⁻¹(", "cos⁻¹" to "cos⁻¹(", "tan⁻¹" to "tan⁻¹(", "eˣ" to "e^(", "10ˣ" to "10^(", "nCr" to "C"),
            listOf("(" to "(", ")" to ")", "x²" to "²", "xʸ" to "^", "π" to "π", "e" to "e"),
        )
        for (row in sci) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                for ((label, token) in row) {
                    Key(label, Modifier.weight(1f), Palette.Info, small = true) { press(token) }
                }
            }
        }
        val num = listOf(
            listOf("7", "8", "9", "DEL", "AC"),
            listOf("4", "5", "6", "×", "÷"),
            listOf("1", "2", "3", "+", "−"),
            listOf("0", ".", "×10ˣ", "Ans", "="),
        )
        for (row in num) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                for (label in row) {
                    val m = Modifier.weight(1f)
                    when (label) {
                        "DEL" -> Key(label, m, Palette.Wrong) {
                            justEvaluated = false
                            if (tokens.isNotEmpty()) tokens.removeAt(tokens.lastIndex)
                        }
                        "AC" -> Key(label, m, Palette.Wrong) {
                            tokens.clear(); result = null; value = null; justEvaluated = false
                        }
                        "=" -> Key(label, m, Palette.OnAccent, fill = Palette.Accent) { evaluate() }
                        "×10ˣ" -> Key(label, m, Palette.Accent, small = true) { press("×10^(") }
                        "Ans" -> Key(label, m, Palette.Accent, small = true) { press("Ans") }
                        "×", "÷", "+", "−" -> Key(label, m, Palette.Accent) { press(label) }
                        else -> Key(label, m, Palette.Text) { press(label) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Key(
    label: String,
    modifier: Modifier,
    color: Color,
    fill: Color = Palette.SurfaceHigh,
    small: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .height(if (small) 38.dp else 44.dp)
            .background(fill, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = color, fontSize = if (small) 15.sp else 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
