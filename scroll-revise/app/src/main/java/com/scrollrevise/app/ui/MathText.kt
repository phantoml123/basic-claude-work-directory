package com.scrollrevise.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import kotlin.math.max

/*
 * Maths in card text, drawn as maths. The cards write formulas on one line ("T = 2π√(l/g)", "x^(1/2)", "y = k/x",
 * "(T₁/T₂)²"); here square roots get a real radical sign with a bar over what's under them, fractions are stacked over
 * a line, and powers written with ^ are raised and made smaller. Everything else stays ordinary text, and a slash in
 * ordinary words ("and/or", "km/h") is left alone.
 */

/** A piece of a formula. */
internal sealed interface MathNode {
    data class Txt(val s: String) : MathNode
    data class Row(val items: List<MathNode>) : MathNode
    data class Group(val body: MathNode) : MathNode
    data class Frac(val num: MathNode, val den: MathNode) : MathNode
    data class Root(val body: MathNode, val index: String?) : MathNode
    data class Pow(val base: MathNode, val exp: MathNode) : MathNode
}

/** A run of card text: plain, or a formula to draw. */
internal sealed interface MathSeg {
    data class Plain(val s: String) : MathSeg
    data class Formula(val node: MathNode, val source: String) : MathSeg
}

internal object MathParse {
    private const val SUPERS = "⁰¹²³⁴⁵⁶⁷⁸⁹ⁿᵐ⁺⁻⁼⁽⁾ˣʸᶻᵃᵇᶜᵏᵖʳᵗ"
    private const val SUBS = "₀₁₂₃₄₅₆₇₈₉ₙₘₐₑₒₓᵣₜ₊₋"
    private const val TRAILING = ".,;:!?"

    /** Split [text] into plain runs and formulas. */
    fun split(text: String): List<MathSeg> {
        if (text.none { it == '√' || it == '/' || it == '^' }) return listOf(MathSeg.Plain(text))
        val out = ArrayList<MathSeg>()
        val plain = StringBuilder()
        var i = 0
        while (i < text.length) {
            if (text[i].isWhitespace()) {
                plain.append(text[i]); i++; continue
            }
            // A chunk: up to the next space outside brackets.
            var j = i
            var depth = 0
            while (j < text.length && (depth > 0 || !text[j].isWhitespace())) {
                if (text[j] == '(') depth++ else if (text[j] == ')') depth = max(0, depth - 1)
                j++
            }
            var end = j
            while (end > i && text[end - 1] in TRAILING) end--
            val chunk = text.substring(i, end)
            val node = if (chunk.any { it == '√' || it == '/' || it == '^' }) formula(chunk, plain.endsWith("= ")) else null
            if (node != null) {
                if (plain.isNotEmpty()) { out += MathSeg.Plain(plain.toString()); plain.clear() }
                out += MathSeg.Formula(node, chunk)
                plain.append(text, end, j)
            } else {
                plain.append(text, i, j)
            }
            i = j
        }
        if (plain.isNotEmpty()) out += MathSeg.Plain(plain.toString())
        return out
    }

    /** The chunk as a formula, if it has anything worth drawing as maths. */
    fun formula(chunk: String, afterEquals: Boolean): MathNode? {
        // Inside a root or a power, or next to one, a slash between single letters is maths too.
        val p = Parser(chunk, afterEquals || chunk.any { it == '√' || it == '^' })
        val node = runCatching { p.expr() }.getOrNull() ?: return null
        if (p.pos < chunk.length) return null
        return if (hasMaths(node)) node else null
    }

    private fun hasMaths(n: MathNode): Boolean = when (n) {
        is MathNode.Frac, is MathNode.Root, is MathNode.Pow -> true
        is MathNode.Row -> n.items.any(::hasMaths)
        is MathNode.Group -> hasMaths(n.body)
        is MathNode.Txt -> false
    }

    private fun isWordChar(c: Char) = c.isLetterOrDigit() || c == '.' || c == '′' || c in SUPERS || c in SUBS

    private class Parser(val s: String, val afterEquals: Boolean) {
        var pos = 0
        fun peek() = s.getOrNull(pos)

        fun expr(): MathNode {
            val items = ArrayList<MathNode>()
            while (pos < s.length && peek() != ')') items += postfix(atom())
            return fractions(items)
        }

        private fun atom(): MathNode {
            val c = peek()!!
            return when {
                c == '(' -> { pos++; val body = expr(); if (peek() == ')') pos++; MathNode.Group(body) }
                c == '√' -> { pos++; MathNode.Root(radicand(), null) }
                c in SUPERS && s.getOrNull(pos + 1) == '√' -> { pos += 2; MathNode.Root(radicand(), c.toString()) }
                isWordChar(c) -> {
                    val start = pos
                    while (pos < s.length && isWordChar(s[pos]) && !(s[pos] in SUPERS && s.getOrNull(pos + 1) == '√')) pos++
                    MathNode.Txt(s.substring(start, pos))
                }
                else -> { pos++; MathNode.Txt(c.toString()) }
            }
        }

        /** What's under a root: a bracketed group (the brackets go: the bar replaces them) or the next atom. */
        private fun radicand(): MathNode {
            if (peek() == '(') {
                pos++
                val body = expr()
                if (peek() == ')') pos++
                return body
            }
            return postfixless()
        }

        private fun postfixless(): MathNode = if (pos < s.length && peek() != ')') atom() else MathNode.Txt("")

        private fun postfix(base: MathNode): MathNode {
            var b = base
            while (peek() == '^' && pos + 1 < s.length) {
                pos++
                val exp = if (peek() == '(') { pos++; val e = expr(); if (peek() == ')') pos++; e } else atom()
                b = MathNode.Pow(b, exp)
            }
            return b
        }

        /** Turn "a / b" (no spaces) into stacked fractions, where it's maths rather than words. */
        private fun fractions(items: List<MathNode>): MathNode {
            val out = ArrayList<MathNode>()
            var i = 0
            while (i < items.size) {
                val it = items[i]
                if (it == MathNode.Txt("/") && out.isNotEmpty() && i + 1 < items.size && isMaths(out.last(), items[i + 1])) {
                    val num = out.removeAt(out.size - 1)
                    out += MathNode.Frac(unwrap(num), unwrap(items[i + 1]))
                    i += 2
                } else {
                    out += it
                    i++
                }
            }
            return if (out.size == 1) out[0] else MathNode.Row(out)
        }

        private fun unwrap(n: MathNode) = if (n is MathNode.Group) n.body else n

        private fun mathy(n: MathNode): Boolean = when (n) {
            is MathNode.Txt -> n.s.any { it.isDigit() || it in SUPERS || it in SUBS || it in "πθλωαβγδεμσρφΔΩ′" }
            else -> true
        }

        private fun single(n: MathNode) = n is MathNode.Txt && n.s.length == 1 && n.s[0].isLetter()

        private fun isMaths(a: MathNode, b: MathNode) =
            mathy(a) || mathy(b) || (single(a) && single(b) && afterEquals)
    }
}

/** A formula laid out: how wide it is, how far it reaches above and below its baseline, and how to draw it. */
private abstract class Box {
    abstract val w: Float
    abstract val asc: Float
    abstract val desc: Float
    abstract fun draw(d: DrawScope, x: Float, baseline: Float, color: Color)
}

private class Layout(val measurer: TextMeasurer, val base: TextStyle, val density: Density) {
    private val em = with(density) { base.fontSize.toPx() }

    fun box(n: MathNode, scale: Float = 1f): Box = when (n) {
        is MathNode.Txt -> text(n.s, scale, spaced = scale > 0.8f)
        // A sign at the start ("−1/2") isn't an operator between two things: no space round it.
        is MathNode.Row -> row(n.items.mapIndexed { i, it ->
            if (i == 0 && it is MathNode.Txt && it.s in listOf("−", "-", "+", "±")) text(it.s, scale, spaced = false) else box(it, scale)
        })
        is MathNode.Group -> group(box(n.body, scale), scale)
        is MathNode.Frac -> frac(box(n.num, scale * 0.85f), box(n.den, scale * 0.85f), scale)
        is MathNode.Root -> root(box(n.body, scale), n.index, scale)
        is MathNode.Pow -> pow(box(n.base, scale), box(n.exp, scale * 0.7f), scale)
    }

    private fun text(s: String, scale: Float, spaced: Boolean = true): Box {
        // Operators get a little room either side, as in printed maths (not in small powers).
        val shown = if (spaced && s.length == 1 && s[0] in "=+−-×÷≠≈≤≥<>·±∝") " $s " else s
        val r: TextLayoutResult = measurer.measure(shown, base.copy(fontSize = base.fontSize * scale, lineHeight = TextUnit.Unspecified))
        return object : Box() {
            override val w = r.size.width.toFloat()
            override val asc = r.firstBaseline
            override val desc = r.size.height - r.firstBaseline
            override fun draw(d: DrawScope, x: Float, baseline: Float, color: Color) {
                d.drawText(r, color = color, topLeft = Offset(x, baseline - asc))
            }
        }
    }

    /** Brackets round [body], as tall as it is (ordinary brackets when it's no taller than text). */
    private fun group(body: Box, scale: Float): Box {
        val plain = text("(", scale)
        val tall = body.asc + body.desc > (plain.asc + plain.desc) * 1.15f
        if (!tall) return row(listOf(plain, body, text(")", scale)))
        val e = em * scale
        val pw = e * 0.32f
        val stroke = max(1.5f, e * 0.06f)
        return object : Box() {
            override val w = body.w + 2 * pw
            override val asc = body.asc + e * 0.05f
            override val desc = body.desc + e * 0.05f
            override fun draw(d: DrawScope, x: Float, baseline: Float, color: Color) {
                val top = baseline - asc
                val bottom = baseline + desc
                for (left in listOf(true, false)) {
                    val x0 = if (left) x + pw * 0.85f else x + w - pw * 0.85f
                    val bulge = if (left) x + pw * 0.2f else x + w - pw * 0.2f
                    val path = Path().apply {
                        moveTo(x0, top)
                        quadraticTo(bulge, (top + bottom) / 2, x0, bottom)
                    }
                    d.drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                body.draw(d, x + pw, baseline, color)
            }
        }
    }

    private fun row(items: List<Box>): Box = object : Box() {
        override val w = items.sumOf { it.w.toDouble() }.toFloat()
        override val asc = items.maxOfOrNull { it.asc } ?: 0f
        override val desc = items.maxOfOrNull { it.desc } ?: 0f
        override fun draw(d: DrawScope, x: Float, baseline: Float, color: Color) {
            var cx = x
            for (b in items) { b.draw(d, cx, baseline, color); cx += b.w }
        }
    }

    private fun frac(num: Box, den: Box, scale: Float): Box {
        val e = em * scale
        val bar = max(1.5f, e * 0.06f)
        val gap = e * 0.12f
        val axis = e * 0.3f // the fraction bar sits about halfway up a lower-case letter
        val pad = e * 0.12f
        return object : Box() {
            override val w = max(num.w, den.w) + 2 * pad
            override val asc = axis + bar / 2 + gap + num.asc + num.desc
            override val desc = den.asc + den.desc + gap + bar / 2 - axis
            override fun draw(d: DrawScope, x: Float, baseline: Float, color: Color) {
                val barY = baseline - axis
                num.draw(d, x + (w - num.w) / 2, barY - bar / 2 - gap - num.desc, color)
                den.draw(d, x + (w - den.w) / 2, barY + bar / 2 + gap + den.asc, color)
                d.drawLine(color, Offset(x + pad * 0.4f, barY), Offset(x + w - pad * 0.4f, barY), bar)
            }
        }
    }

    private fun root(body: Box, index: String?, scale: Float): Box {
        val e = em * scale
        val bar = max(1.5f, e * 0.06f)
        val gap = e * 0.1f
        val sign = e * 0.55f
        val idx = index?.let { text(it, scale * 0.6f) }
        val lead = max(0f, (idx?.w ?: 0f) - sign * 0.45f)
        return object : Box() {
            override val w = lead + sign + body.w + e * 0.08f
            override val asc = body.asc + gap + bar
            override val desc = body.desc
            override fun draw(d: DrawScope, x: Float, baseline: Float, color: Color) {
                val top = baseline - body.asc - gap - bar / 2
                val bottom = baseline + body.desc
                val x0 = x + lead
                val path = Path().apply {
                    moveTo(x0, bottom - (bottom - top) * 0.42f)
                    lineTo(x0 + sign * 0.22f, bottom - (bottom - top) * 0.5f)
                    lineTo(x0 + sign * 0.5f, bottom)
                    lineTo(x0 + sign * 0.92f, top)
                    lineTo(x0 + sign + body.w + e * 0.05f, top)
                }
                d.drawPath(path, color, style = Stroke(bar, cap = StrokeCap.Round, join = StrokeJoin.Round))
                idx?.draw(d, x, bottom - (bottom - top) * 0.5f - e * 0.08f, color)
                body.draw(d, x0 + sign, baseline, color)
            }
        }
    }

    private fun pow(base: Box, exp: Box, scale: Float): Box {
        val raise = em * scale * 0.42f
        return object : Box() {
            override val w = base.w + exp.w
            override val asc = max(base.asc, raise + exp.asc)
            override val desc = max(base.desc, exp.desc - raise)
            override fun draw(d: DrawScope, x: Float, baseline: Float, color: Color) {
                base.draw(d, x, baseline, color)
                exp.draw(d, x + base.w, baseline - raise, color)
            }
        }
    }
}

/**
 * Card text with its formulas drawn as maths (see [MathParse]); plain text is drawn just as [Text] would. Each formula
 * sits in the line like a word, lined up on the text's baseline.
 */
@Composable
fun MathText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    modifier: Modifier = Modifier,
    fontFamily: FontFamily? = null,
    textAlign: TextAlign? = null,
) {
    val segs = remember(text) { MathParse.split(text) }
    if (segs.none { it is MathSeg.Formula }) {
        Text(text, modifier, color = color, fontSize = fontSize, lineHeight = lineHeight, fontWeight = fontWeight, fontFamily = fontFamily,
            textAlign = textAlign)
        return
    }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = TextStyle(fontSize = fontSize, fontWeight = fontWeight, fontFamily = fontFamily)
    val laid = remember(text, fontSize, fontWeight, density) {
        val layout = Layout(measurer, style, density)
        // Where the text's middle is, above its baseline: formulas are centred there so their baselines line up.
        val ref = measurer.measure("x", style)
        val mid = (ref.firstBaseline - (ref.size.height - ref.firstBaseline)) / 2f
        segs.mapIndexedNotNull { i, s -> (s as? MathSeg.Formula)?.let { "math$i" to (layout.box(it.node) to mid) } }.toMap()
    }
    val annotated: AnnotatedString = buildAnnotatedString {
        segs.forEachIndexed { i, s ->
            when (s) {
                is MathSeg.Plain -> append(s.s)
                is MathSeg.Formula -> appendInlineContent("math$i", s.source)
            }
        }
    }
    val inline = laid.mapValues { (_, v) ->
        val (box, mid) = v
        // A box centred on the text's middle, tall enough for the formula above and below its baseline.
        val half = max(box.asc - mid, box.desc + mid)
        val h = 2 * half
        with(density) {
            InlineTextContent(Placeholder(box.w.toSp(), h.toSp(), PlaceholderVerticalAlign.TextCenter)) {
                Canvas(Modifier.fillMaxSize()) { box.draw(this, 0f, half + mid, color) }
            }
        }
    }
    Text(annotated, modifier, color = color, fontSize = fontSize, lineHeight = lineHeight, fontWeight = fontWeight, fontFamily = fontFamily,
        textAlign = textAlign, inlineContent = inline)
}
