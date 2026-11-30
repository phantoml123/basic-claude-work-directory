package com.scrollrevise.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.maths.Diagram
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

/**
 * A question's diagram ([Diagram]), drawn to fit the card's width: axes with numbered ticks for a graph, curves,
 * points, lines, arrows, shading and labels. Nothing is drawn if the description can't be read.
 */
@Composable
internal fun DiagramView(spec: String, modifier: Modifier = Modifier) {
    val diagram = remember(spec) { Diagram.parse(spec) } ?: return
    val measurer = rememberTextMeasurer()
    val w = diagram.window
    val ratio = if (w.equal) ((w.x1 - w.x0) / (w.y1 - w.y0)).toFloat().coerceIn(0.6f, 2.2f) else 4f / 3f
    Canvas(modifier.fillMaxWidth().aspectRatio(ratio).background(Palette.Surface, RoundedCornerShape(12.dp))) {
        val pad = 22.sp.toPx()
        val left = pad
        val right = size.width - pad * 0.6f
        val top = pad * 0.6f
        val bottom = size.height - pad
        fun px(x: Double) = (left + (x - w.x0) / (w.x1 - w.x0) * (right - left)).toFloat()
        fun py(y: Double) = (bottom - (y - w.y0) / (w.y1 - w.y0) * (bottom - top)).toFloat()
        val label = TextStyle(color = Palette.Text, fontSize = 14.sp)
        val small = TextStyle(color = Palette.TextMuted, fontSize = 11.sp)
        fun text(s: String, at: Offset, style: TextStyle, centre: Boolean = false) {
            val layout = measurer.measure(s, style)
            val o = if (centre) Offset(at.x - layout.size.width / 2f, at.y - layout.size.height / 2f) else at
            drawText(layout, topLeft = o)
        }

        if (w.axes) {
            val ax = py(0.0.coerceIn(w.y0, w.y1))
            val ay = px(0.0.coerceIn(w.x0, w.x1))
            val (sx, sy) = step(w.x1 - w.x0) to step(w.y1 - w.y0)
            if (w.grid) {
                var gx = ceil(w.x0 / sx) * sx
                while (gx <= w.x1 + 1e-9) { drawLine(Palette.Outline.copy(alpha = 0.35f), Offset(px(gx), top), Offset(px(gx), bottom)); gx += sx }
                var gy = ceil(w.y0 / sy) * sy
                while (gy <= w.y1 + 1e-9) { drawLine(Palette.Outline.copy(alpha = 0.35f), Offset(left, py(gy)), Offset(right, py(gy))); gy += sy }
            }
            arrow(Offset(left, ax), Offset(right, ax), Palette.TextMuted, 1.5f)
            arrow(Offset(ay, bottom), Offset(ay, top), Palette.TextMuted, 1.5f)
            text("x", Offset(right - 10f, ax + 4f), small)
            text("y", Offset(ay + 6f, top - 4f), small)
            var tx = ceil(w.x0 / sx) * sx
            while (tx <= w.x1 + 1e-9) {
                if (abs(tx) > 1e-9) {
                    drawLine(Palette.TextMuted, Offset(px(tx), ax - 4f), Offset(px(tx), ax + 4f), strokeWidth = 1.5f)
                    text(tick(tx), Offset(px(tx), ax + 14f), small, centre = true)
                }
                tx += sx
            }
            var ty = ceil(w.y0 / sy) * sy
            while (ty <= w.y1 + 1e-9) {
                if (abs(ty) > 1e-9) {
                    drawLine(Palette.TextMuted, Offset(ay - 4f, py(ty)), Offset(ay + 4f, py(ty)), strokeWidth = 1.5f)
                    text(tick(ty), Offset(ay - 16f, py(ty)), small, centre = true)
                }
                ty += sy
            }
            if (w.x0 < 0 && w.x1 > 0 && w.y0 < 0 && w.y1 > 0) text("O", Offset(ay - 14f, ax + 2f), small)
        }

        clipRect(left - 2f, top - 2f, right + 2f, bottom + 2f) {
            for (item in diagram.items) when (item) {
                is Diagram.Item.Shade -> {
                    val path = Path()
                    val n = 120
                    path.moveTo(px(item.a), py(0.0))
                    for (k in 0..n) {
                        val x = item.a + (item.b - item.a) * k / n
                        val y = item.f.eval(mapOf('x' to x))
                        if (!y.isNaN()) path.lineTo(px(x), py(y))
                    }
                    path.lineTo(px(item.b), py(0.0))
                    path.close()
                    drawPath(path, Palette.Info.copy(alpha = 0.22f))
                }
                is Diagram.Item.Plot -> curve(item, ::px, ::py, w, if (item.accent) Palette.Accent else Palette.Info)
                is Diagram.Item.Segment -> {
                    val c = if (item.accent) Palette.Accent else Palette.Text.copy(alpha = 0.85f)
                    val a = Offset(px(item.x0), py(item.y0))
                    val b = Offset(px(item.x1), py(item.y1))
                    if (item.arrow) arrow(a, b, c, 2.5f, item.dashed) else drawLine(c, a, b, strokeWidth = 2.5f,
                        pathEffect = if (item.dashed) PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null)
                    item.label?.let { text(it, Offset((a.x + b.x) / 2 + 6f, (a.y + b.y) / 2 - 22f), label) }
                }
                is Diagram.Item.Polygon -> {
                    if (item.points.size >= 2) {
                        val path = Path()
                        path.moveTo(px(item.points[0].first), py(item.points[0].second))
                        for ((x, y) in item.points.drop(1)) path.lineTo(px(x), py(y))
                        path.close()
                        drawPath(path, Palette.Text.copy(alpha = 0.9f), style = Stroke(2.5f))
                    }
                }
                is Diagram.Item.Circle -> drawCircle(Palette.Text.copy(alpha = 0.9f), radius = abs(px(item.cx + item.r) - px(item.cx)),
                    center = Offset(px(item.cx), py(item.cy)), style = Stroke(2.5f))
                is Diagram.Item.Dot -> {
                    val c = Offset(px(item.x), py(item.y))
                    if (item.open) drawCircle(Palette.Text, 5f, c, style = Stroke(2f)) else drawCircle(Palette.Text, 5.5f, c)
                    item.label?.let { text(it, Offset(c.x + 8f, c.y - 26f), label) }
                }
                is Diagram.Item.Label -> text(item.text, Offset(px(item.x), py(item.y)), label, centre = true)
            }
        }
    }
}

/** A curve, sampled across the window, broken where it jumps off the window or isn't defined (asymptotes). */
private fun DrawScope.curve(p: Diagram.Item.Plot, px: (Double) -> Float, py: (Double) -> Float, w: Diagram.Window, colour: Color) {
    val n = 400
    val path = Path()
    var drawing = false
    var lastY = 0.0
    val span = w.y1 - w.y0
    for (k in 0..n) {
        val x = w.x0 + (w.x1 - w.x0) * k / n
        val y = p.f.eval(mapOf('x' to x))
        val ok = !y.isNaN() && !y.isInfinite() && y > w.y0 - 3 * span && y < w.y1 + 3 * span
        if (!ok || (drawing && abs(y - lastY) > 2 * span)) {
            drawing = false
            if (!ok) continue
        }
        if (!drawing) path.moveTo(px(x), py(y)) else path.lineTo(px(x), py(y))
        drawing = true
        lastY = y
    }
    drawPath(path, colour, style = Stroke(width = 3f, cap = StrokeCap.Round,
        pathEffect = if (p.dashed) PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null))
}

private fun DrawScope.arrow(a: Offset, b: Offset, colour: Color, width: Float, dashed: Boolean = false) {
    drawLine(colour, a, b, strokeWidth = width, pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null)
    val ang = atan2(b.y - a.y, b.x - a.x)
    val len = 9f + width * 2
    for (d in listOf(2.6, -2.6)) {
        drawLine(colour, b, Offset(b.x + (len * cos(ang + d)).toFloat(), b.y + (len * sin(ang + d)).toFloat()), strokeWidth = width)
    }
}

/** A tidy tick spacing for a range: 1, 2 or 5 times a power of ten, giving about 4 to 8 ticks. */
private fun step(range: Double): Double {
    val raw = range / 6
    val mag = 10.0.pow(floor(log10(raw)))
    val f = raw / mag
    return mag * when {
        f < 1.5 -> 1.0
        f < 3.5 -> 2.0
        f < 7.5 -> 5.0
        else -> 10.0
    }
}

private fun tick(v: Double): String {
    val r = Math.round(v * 1000) / 1000.0
    return if (r == floor(r)) "${r.toLong()}".replace("-", "−") else "$r".replace("-", "−")
}
