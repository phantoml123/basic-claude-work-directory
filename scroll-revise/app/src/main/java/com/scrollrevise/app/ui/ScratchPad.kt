package com.scrollrevise.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One line drawn on the pad: its points (with the pen's pressure), and whether it rubs out. */
private class InkStroke(val erase: Boolean) {
    val points = mutableStateListOf<Offset>()
    val pressure = mutableStateListOf<Float>()
}

/**
 * A pad for working, under a maths question. A stylus writes (pressing harder makes a thicker line) and its eraser end
 * rubs out; a finger scrolls the card as usual, unless "Finger draws" is on (for a phone without a stylus). Pen and
 * eraser buttons, Undo and Clear; it can be made taller. The working stays while the question is up ([key]).
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun ScratchPad(key: String) {
    val strokes = remember(key) { mutableStateListOf<InkStroke>() }
    var erasing by remember(key) { mutableStateOf(false) }
    var fingerDraws by remember { mutableStateOf(false) }
    var tall by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Working", color = Palette.TextMuted, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { erasing = false }) { Text("Pen", color = if (!erasing) Palette.Info else Palette.TextMuted, fontSize = 14.sp) }
            TextButton(onClick = { erasing = true }) { Text("Eraser", color = if (erasing) Palette.Info else Palette.TextMuted, fontSize = 14.sp) }
            TextButton(onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) }) { Text("Undo", color = Palette.TextMuted, fontSize = 14.sp) }
            TextButton(onClick = { strokes.clear() }) { Text("Clear", color = Palette.TextMuted, fontSize = 14.sp) }
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(if (tall) 520.dp else 300.dp)
                .border(1.dp, Palette.Outline, RoundedCornerShape(12.dp))
                .background(Palette.Surface, RoundedCornerShape(12.dp))
                // (Rubbing out clears pixels, so the pad draws on its own layer.)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .pointerInput(key, fingerDraws) {
                    awaitPointerEventScope {
                        while (true) {
                            val down = awaitPointerEvent().changes.firstOrNull { it.pressed && !it.previousPressed } ?: continue
                            val pen = down.type == PointerType.Stylus || down.type == PointerType.Eraser
                            if (!pen && !fingerDraws) continue // a finger scrolls the card
                            val s = InkStroke(erase = erasing || down.type == PointerType.Eraser)
                            s.points += down.position
                            s.pressure += down.pressure
                            strokes += s
                            down.consume()
                            while (true) {
                                val ev = awaitPointerEvent()
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                // Every sample since the last frame (a stylus reports many), for a smooth line.
                                c.historical.forEach { h -> s.points += h.position; s.pressure += c.pressure }
                                s.points += c.position
                                s.pressure += c.pressure
                                c.consume()
                                if (!c.pressed) break
                            }
                        }
                    }
                },
        ) {
            for (s in strokes) {
                if (s.points.isEmpty()) continue
                if (s.erase) {
                    val path = Path().apply {
                        moveTo(s.points[0].x, s.points[0].y)
                        for (p in s.points.drop(1)) lineTo(p.x, p.y)
                    }
                    drawPath(path, Palette.Surface, style = Stroke(width = 28.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        blendMode = BlendMode.Clear)
                    continue
                }
                if (s.points.size == 1) {
                    drawCircle(Palette.Text, radius = 1.5.dp.toPx(), center = s.points[0])
                    continue
                }
                // Each segment as thick as the pressure there (a light touch is thin).
                for (i in 1 until s.points.size) {
                    val w = (1.2f + 2.6f * s.pressure.getOrElse(i) { 0.5f }.coerceIn(0f, 1f)).dp.toPx()
                    drawLine(Palette.Text, s.points[i - 1], s.points[i], strokeWidth = w, cap = StrokeCap.Round)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
            TextButton(onClick = { fingerDraws = !fingerDraws }) {
                Text(if (fingerDraws) "Finger draws: on" else "Finger draws: off", color = Palette.TextMuted, fontSize = 13.sp)
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { tall = !tall }) { Text(if (tall) "Smaller" else "Taller", color = Palette.TextMuted, fontSize = 13.sp) }
        }
    }
}
