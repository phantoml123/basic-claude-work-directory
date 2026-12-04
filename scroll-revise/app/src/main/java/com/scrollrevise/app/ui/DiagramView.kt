package com.scrollrevise.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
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
 * points, lines, arrows, shading and labels. Numbers and labels sit on a patch of the background so a curve passing
 * behind them can't make them unreadable. Nothing is drawn if the description can't be read.
 */
@Composable
internal fun DiagramView(spec: String, modifier: Modifier = Modifier) {
    val diagram = remember(spec) { Diagram.parse(spec) } ?: return
    val measurer = rememberTextMeasurer()
    val w = diagram.window
    val ratio = if (w.equal) ((w.x1 - w.x0) / (w.y1 - w.y0)).toFloat().coerceIn(0.6f, 2.2f) else 4f / 3f
    val bg = Palette.Surface
    Canvas(modifier.fillMaxWidth().aspectRatio(ratio).background(bg, RoundedCornerShape(12.dp))) {
        val small = TextStyle(color = Palette.TextMuted, fontSize = 12.sp)
        val label = TextStyle(color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        val (sx, sy) = step(w.x1 - w.x0) to step(w.y1 - w.y0)
        val xTicks = ticks(w.x0, w.x1, sx)
        val yTicks = ticks(w.y0, w.y1, sy)
        val gap = 6.dp.toPx()
        val tickHeight = measurer.measure("0", small).size.height
        val widestY = yTicks.maxOfOrNull { measurer.measure(tick(it), small).size.width } ?: 0

        // Room round the plot for numbers that sit outside it: the y-axis's down the left if it's at the left edge (the
        // window starts at x ≥ 0), the x-axis's along the bottom if it's at the bottom (y ≥ 0).
        val edge = 14.dp.toPx()
        val left = if (w.axes && w.x0 >= 0) widestY + 2 * gap else edge
        val bottomPad = if (w.axes && w.y0 >= 0) tickHeight + 2 * gap else edge
        val right = size.width - edge
        val top = edge
        val bottom = size.height - bottomPad
        fun px(x: Double) = (left + (x - w.x0) / (w.x1 - w.x0) * (right - left)).toFloat()
        fun py(y: Double) = (bottom - (y - w.y0) / (w.y1 - w.y0) * (bottom - top)).toFloat()

        if (w.axes) {
            val ax = py(0.0.coerceIn(w.y0, w.y1))
            val ay = px(0.0.coerceIn(w.x0, w.x1))
            if (w.grid) {
                for (gx in xTicks) drawLine(Palette.Outline.copy(alpha = 0.45f), Offset(px(gx), top), Offset(px(gx), bottom), 1.dp.toPx())
                for (gy in yTicks) drawLine(Palette.Outline.copy(alpha = 0.45f), Offset(left, py(gy)), Offset(right, py(gy)), 1.dp.toPx())
            }
            arrow(Offset(left - (if (w.x0 >= 0) 0f else 4.dp.toPx()), ax), Offset(right, ax), Palette.TextMuted, 1.4.dp.toPx())
            arrow(Offset(ay, bottom + (if (w.y0 >= 0) 0f else 4.dp.toPx())), Offset(ay, top), Palette.TextMuted, 1.4.dp.toPx())
        }

        clipRect(left - 3.dp.toPx(), top - 3.dp.toPx(), right + 3.dp.toPx(), bottom + 3.dp.toPx()) {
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
                is Diagram.Item.Plot -> curve(item, ::px, ::py, w, if (item.accent) Palette.Accent else Palette.Info, 2.6.dp.toPx())
                is Diagram.Item.Segment -> {
                    val c = if (item.accent) Palette.Accent else Palette.Text.copy(alpha = 0.85f)
                    val a = Offset(px(item.x0), py(item.y0))
                    val b = Offset(px(item.x1), py(item.y1))
                    val width = 2.2.dp.toPx()
                    if (item.arrow) arrow(a, b, c, width, item.dashed) else drawLine(c, a, b, strokeWidth = width,
                        pathEffect = if (item.dashed) PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null)
                }
                is Diagram.Item.Polygon -> {
                    if (item.points.size >= 2) {
                        val path = Path()
                        path.moveTo(px(item.points[0].first), py(item.points[0].second))
                        for ((x, y) in item.points.drop(1)) path.lineTo(px(x), py(y))
                        path.close()
                        drawPath(path, Palette.Text.copy(alpha = 0.9f), style = Stroke(2.2.dp.toPx()))
                    }
                }
                is Diagram.Item.Circle -> drawCircle(Palette.Text.copy(alpha = 0.9f), radius = abs(px(item.cx + item.r) - px(item.cx)),
                    center = Offset(px(item.cx), py(item.cy)), style = Stroke(2.2.dp.toPx()))
                else -> {}
            }
        }

        // Numbers on the axes, after the curves so they're never hidden.
        if (w.axes) {
            val ax = py(0.0.coerceIn(w.y0, w.y1))
            val ay = px(0.0.coerceIn(w.x0, w.x1))
            val tickLen = 4.dp.toPx()
            val xName = measurer.measure("x", small)
            val yName = measurer.measure("y", small)
            for (tx in xTicks) {
                if (abs(tx) < 1e-9 && w.y0 < 0 && w.x0 < 0) continue // the origin gets "O"
                val x = px(tx)
                drawLine(Palette.TextMuted, Offset(x, ax - tickLen), Offset(x, ax + tickLen), 1.4.dp.toPx())
                if (abs(tx) < 1e-9 && w.x0 < 0) continue // on the y-axis
                if (x > right - xName.size.width - 2 * gap) continue // where "x" goes
                val t = measurer.measure(tick(tx), small)
                val below = ax + tickLen + gap / 2 + t.size.height <= size.height
                val y = if (below) ax + tickLen + gap / 2 else ax - tickLen - gap / 2 - t.size.height
                textOn(t, Offset(x - t.size.width / 2f, y), bg)
            }
            for (ty in yTicks) {
                if (abs(ty) < 1e-9 && (w.y0 < 0 || w.x0 < 0)) continue
                val y = py(ty)
                drawLine(Palette.TextMuted, Offset(ay - tickLen, y), Offset(ay + tickLen, y), 1.4.dp.toPx())
                if (y < top + yName.size.height + gap) continue // where "y" goes
                val t = measurer.measure(tick(ty), small)
                val x = ay - tickLen - gap / 2 - t.size.width
                textOn(t, Offset(if (x >= 0) x else ay + tickLen + gap / 2, y - t.size.height / 2f), bg)
            }
            textOn(xName, Offset(right - xName.size.width, ax - tickLen - gap / 2 - xName.size.height), bg)
            textOn(yName, Offset(ay + tickLen + gap / 2, top - 2.dp.toPx()), bg)
            if (w.x0 < 0 && w.x1 > 0 && w.y0 < 0 && w.y1 > 0) {
                val o = measurer.measure("O", small)
                textOn(o, Offset(ay - gap / 2 - o.size.width, ax + gap / 3), bg)
            }
        }

        // Points and labels on top of everything.
        for (item in diagram.items) when (item) {
            is Diagram.Item.Dot -> {
                val c = Offset(px(item.x), py(item.y))
                if (c.x < left - 1 || c.x > right + 1 || c.y < top - 1 || c.y > bottom + 1) continue
                if (item.open) {
                    drawCircle(bg, 5.dp.toPx(), c)
                    drawCircle(Palette.Text, 4.5.dp.toPx(), c, style = Stroke(2.dp.toPx()))
                } else {
                    drawCircle(bg, 6.dp.toPx(), c)
                    drawCircle(Palette.Text, 4.5.dp.toPx(), c)
                }
                item.label?.let {
                    val t = measurer.measure(it, label)
                    // Above and to the right, or wherever there's room inside the picture.
                    val x = if (c.x + gap + t.size.width <= size.width) c.x + gap else c.x - gap - t.size.width
                    val y = if (c.y - gap - t.size.height >= 0) c.y - gap - t.size.height else c.y + gap
                    textOn(t, Offset(x, y), bg)
                }
            }
            is Diagram.Item.Segment -> item.label?.let {
                val t = measurer.measure(it, label)
                val mid = Offset((px(item.x0) + px(item.x1)) / 2, (py(item.y0) + py(item.y1)) / 2)
                textOn(t, Offset(mid.x + gap, mid.y - gap - t.size.height), bg)
            }
            is Diagram.Item.Label -> {
                val t = measurer.measure(item.text, label)
                textOn(t, Offset(px(item.x) - t.size.width / 2f, py(item.y) - t.size.height / 2f), bg)
            }
            else -> {}
        }
    }
}

/** Text on a patch of the background, so whatever's behind it doesn't show through. */
private fun DrawScope.textOn(t: TextLayoutResult, at: Offset, bg: Color) {
    val pad = 2.dp.toPx()
    drawRoundRect(bg.copy(alpha = 0.9f), Offset(at.x - pad, at.y), Size(t.size.width + 2 * pad, t.size.height.toFloat()),
        CornerRadius(3.dp.toPx()))
    drawText(t, topLeft = at)
}

/** A curve, sampled across the window, broken where it jumps off the window or isn't defined (asymptotes). */
private fun DrawScope.curve(p: Diagram.Item.Plot, px: (Double) -> Float, py: (Double) -> Float, w: Diagram.Window, colour: Color, width: Float) {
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
    drawPath(path, colour, style = Stroke(width = width, cap = StrokeCap.Round,
        pathEffect = if (p.dashed) PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null))
}

private fun DrawScope.arrow(a: Offset, b: Offset, colour: Color, width: Float, dashed: Boolean = false) {
    drawLine(colour, a, b, strokeWidth = width, pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null)
    val ang = atan2(b.y - a.y, b.x - a.x)
    val len = 5.dp.toPx() + width * 2
    for (d in listOf(2.6, -2.6)) {
        drawLine(colour, b, Offset(b.x + (len * cos(ang + d)).toFloat(), b.y + (len * sin(ang + d)).toFloat()), strokeWidth = width)
    }
}

/** The tick positions across a range, at [step] apart. */
private fun ticks(from: Double, to: Double, step: Double): List<Double> {
    val out = ArrayList<Double>()
    var t = ceil(from / step - 1e-9) * step
    while (t <= to + 1e-9) {
        out += if (abs(t) < step * 1e-9) 0.0 else t
        t += step
    }
    return out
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

