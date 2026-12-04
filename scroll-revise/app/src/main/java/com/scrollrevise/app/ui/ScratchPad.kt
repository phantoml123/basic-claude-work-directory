package com.scrollrevise.app.ui

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** One line drawn on the pad: its points (in units of the pad's width, so it draws the same at any size), the pen's
 *  pressure at each, and whether it rubs out. */
internal class InkStroke(val erase: Boolean) {
    val points = mutableStateListOf<Offset>()
    val pressure = mutableStateListOf<Float>()
}

/**
 * The working on a question's scratch pad, kept while the question is up: the same working whether it's drawn in the
 * card or full screen, and what the on-device AI is shown to mark it ([picture]).
 */
internal class ScratchState {
    val strokes = mutableStateListOf<InkStroke>()
    var erasing by mutableStateOf(false)

    /** Nothing written (or all of it rubbed out by Clear). */
    val isEmpty: Boolean get() = strokes.none { !it.erase && it.points.isNotEmpty() }

    fun undo() {
        if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex)
    }

    /**
     * The working as a picture for the on-device AI: black ink on white, cut down to the writing (with a margin), at
     * most [maxSide] pixels on its longer side, as RGB bytes with its width and height. Null if nothing's written.
     */
    fun picture(maxSide: Int = 768): Triple<ByteArray, Int, Int>? {
        val ink = strokes.filter { !it.erase }.flatMap { it.points }
        if (ink.isEmpty()) return null
        val margin = 0.04f
        val x0 = ink.minOf { it.x } - margin
        val y0 = ink.minOf { it.y } - margin
        val x1 = ink.maxOf { it.x } + margin
        val y1 = ink.maxOf { it.y } + margin
        // The pad's width is drawn as 1000 pixels (the scale it's written at on a phone), then made smaller if need be.
        val scale = 1000f * minOf(1f, maxSide / (1000f * maxOf(x1 - x0, y1 - y0)))
        val w = ((x1 - x0) * scale).toInt().coerceAtLeast(32)
        val h = ((y1 - y0) * scale).toInt().coerceAtLeast(32)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.WHITE)
        val pen = Paint().apply {
            isAntiAlias = true
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for (s in strokes) {
            if (s.points.isEmpty()) continue
            pen.color = if (s.erase) android.graphics.Color.WHITE else android.graphics.Color.BLACK
            fun at(p: Offset) = Pair((p.x - x0) * scale, (p.y - y0) * scale)
            if (s.points.size == 1) {
                val (x, y) = at(s.points[0])
                pen.strokeWidth = if (s.erase) ERASER * scale else 0.006f * scale
                canvas.drawPoint(x, y, pen)
                continue
            }
            for (i in 1 until s.points.size) {
                pen.strokeWidth = if (s.erase) ERASER * scale else (0.0035f + 0.0075f * s.pressure.getOrElse(i) { 0.5f }.coerceIn(0f, 1f)) * scale
                val (ax, ay) = at(s.points[i - 1])
                val (bx, by) = at(s.points[i])
                canvas.drawLine(ax, ay, bx, by, pen)
            }
        }
        val px = IntArray(w * h)
        bitmap.getPixels(px, 0, w, 0, 0, w, h)
        bitmap.recycle()
        val rgb = ByteArray(w * h * 3)
        for (i in px.indices) {
            rgb[3 * i] = (px[i] shr 16 and 0xff).toByte()
            rgb[3 * i + 1] = (px[i] shr 8 and 0xff).toByte()
            rgb[3 * i + 2] = (px[i] and 0xff).toByte()
        }
        return Triple(rgb, w, h)
    }

    companion object {
        /** The eraser's width, in units of the pad's width. */
        const val ERASER = 0.07f
    }
}

/**
 * A pad for working, under a maths question. A stylus writes (pressing harder makes a thicker line) and its eraser end
 * rubs out; a finger scrolls the card as usual, unless "Finger draws" is on (for a phone without a stylus). Pen and
 * eraser buttons, Undo and Clear; it can be made taller, or opened full screen (with the question at the top), where a
 * finger draws too. The working is kept in [state] while the question is up.
 */
@Composable
internal fun ScratchPad(state: ScratchState, question: String) {
    var fingerDraws by remember { mutableStateOf(false) }
    var tall by remember { mutableStateOf(false) }
    var full by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Working", color = Palette.TextMuted, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            PadTools(state)
        }
        PadCanvas(
            state, fingerDraws,
            Modifier
                .fillMaxWidth()
                .height(if (tall) 520.dp else 300.dp)
                .border(1.dp, Palette.Outline, RoundedCornerShape(12.dp))
                .background(Palette.Surface, RoundedCornerShape(12.dp)),
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
            TextButton(onClick = { fingerDraws = !fingerDraws }) {
                Text(if (fingerDraws) "Finger draws: on" else "Finger draws: off", color = Palette.TextMuted, fontSize = 13.sp)
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { tall = !tall }) { Text(if (tall) "Smaller" else "Taller", color = Palette.TextMuted, fontSize = 13.sp) }
            TextButton(onClick = { full = true }) { Text("Full screen", color = Palette.Info, fontSize = 13.sp) }
        }
    }
    if (full) {
        Dialog(
            onDismissRequest = { full = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            Column(Modifier.fillMaxSize().background(Palette.Background).safeDrawingPadding().padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PadTools(state)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { full = false }) { Text("Done", color = Palette.Accent, fontSize = 16.sp) }
                }
                // The question, so it's there while you work (it scrolls if it's long).
                Column(Modifier.fillMaxWidth().height(96.dp).verticalScroll(rememberScrollState()).padding(horizontal = 4.dp)) {
                    MathText(question, color = Palette.Text, fontSize = 16.sp, lineHeight = 22.sp)
                }
                PadCanvas(
                    state, fingerDraws = true,
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .border(1.dp, Palette.Outline, RoundedCornerShape(12.dp))
                        .background(Palette.Surface, RoundedCornerShape(12.dp)),
                )
            }
        }
    }
}

/** Pen, Eraser, Undo and Clear. */
@Composable
private fun PadTools(state: ScratchState) {
    TextButton(onClick = { state.erasing = false }) { Text("Pen", color = if (!state.erasing) Palette.Info else Palette.TextMuted, fontSize = 14.sp) }
    TextButton(onClick = { state.erasing = true }) { Text("Eraser", color = if (state.erasing) Palette.Info else Palette.TextMuted, fontSize = 14.sp) }
    TextButton(onClick = { state.undo() }) { Text("Undo", color = Palette.TextMuted, fontSize = 14.sp) }
    TextButton(onClick = { state.strokes.clear() }) { Text("Clear", color = Palette.TextMuted, fontSize = 14.sp) }
}

/** The pad itself: draws [state]'s working to fit its width, and adds to it as you write. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun PadCanvas(state: ScratchState, fingerDraws: Boolean, modifier: Modifier) {
    Canvas(
        modifier
            // (Rubbing out clears pixels, so the pad draws on its own layer.)
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .pointerInput(state, fingerDraws) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitPointerEvent().changes.firstOrNull { it.pressed && !it.previousPressed } ?: continue
                        val pen = down.type == PointerType.Stylus || down.type == PointerType.Eraser
                        if (!pen && !fingerDraws) continue // a finger scrolls the card
                        val unit = size.width.toFloat().coerceAtLeast(1f)
                        val s = InkStroke(erase = state.erasing || down.type == PointerType.Eraser)
                        s.points += down.position / unit
                        s.pressure += down.pressure
                        state.strokes += s
                        down.consume()
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            // Every sample since the last frame (a stylus reports many), for a smooth line.
                            c.historical.forEach { h -> s.points += h.position / unit; s.pressure += c.pressure }
                            s.points += c.position / unit
                            s.pressure += c.pressure
                            c.consume()
                            if (!c.pressed) break
                        }
                    }
                }
            },
    ) {
        val unit = size.width
        for (s in state.strokes) {
            if (s.points.isEmpty()) continue
            if (s.erase) {
                val path = Path().apply {
                    moveTo(s.points[0].x * unit, s.points[0].y * unit)
                    for (p in s.points.drop(1)) lineTo(p.x * unit, p.y * unit)
                }
                drawPath(path, Palette.Surface, style = Stroke(width = ScratchState.ERASER * unit, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    blendMode = BlendMode.Clear)
                continue
            }
            if (s.points.size == 1) {
                drawCircle(Palette.Text, radius = 1.5.dp.toPx(), center = s.points[0] * unit)
                continue
            }
            // Each segment as thick as the pressure there (a light touch is thin).
            for (i in 1 until s.points.size) {
                val w = (1.2f + 2.6f * s.pressure.getOrElse(i) { 0.5f }.coerceIn(0f, 1f)).dp.toPx()
                drawLine(Palette.Text, s.points[i - 1] * unit, s.points[i] * unit, strokeWidth = w, cap = StrokeCap.Round)
            }
        }
    }
}
