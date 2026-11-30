package com.scrollrevise.app.maths

import kotlin.math.abs

/**
 * A diagram for a question, from a short description (a pack's "diagram"; written with dg: in the content files, and
 * checked and previewed by tools/diagrams.py, which reads it the same way). Commands are separated by ";":
 *
 *     graph x0 x1 y0 y1 [grid]          axes over that window, with numbered ticks
 *     space x0 x1 y0 y1                 a plain area (no axes), for geometry; equal scales
 *     plot f(x) [dash] [accent]         a curve (f in the app's maths: 2x^2 - 3x, sin x, e^(-x))
 *     point x y ["P"] [open]            a dot, with a label
 *     line x0 y0 x1 y1 [dash] [arrow] ["label"]
 *     vector x0 y0 x1 y1 ["label"]      an arrow
 *     tangent f(x) at a                 the tangent to y = f(x) at x = a, across the window
 *     normal f(x) at a                  the normal there
 *     vline x [dash]    hline y [dash]  a line across the window
 *     shade f(x) from a to b            the area between the curve and the x-axis
 *     polygon x0 y0 x1 y1 x2 y2 ...     a closed shape (a triangle, ...)
 *     circle cx cy r
 *     label x y "text"
 *
 * Numbers can be calculations (1/2, √3, π/4).
 */
class Diagram(val window: Window, val items: List<Item>) {
    data class Window(val x0: Double, val x1: Double, val y0: Double, val y1: Double, val axes: Boolean, val grid: Boolean, val equal: Boolean)

    sealed class Item {
        data class Plot(val f: MathExpr, val dashed: Boolean, val accent: Boolean) : Item()
        data class Dot(val x: Double, val y: Double, val label: String?, val open: Boolean) : Item()
        data class Segment(val x0: Double, val y0: Double, val x1: Double, val y1: Double, val dashed: Boolean, val arrow: Boolean,
                           val label: String?, val accent: Boolean) : Item()
        data class Shade(val f: MathExpr, val a: Double, val b: Double) : Item()
        data class Polygon(val points: List<Pair<Double, Double>>) : Item()
        data class Circle(val cx: Double, val cy: Double, val r: Double) : Item()
        data class Label(val x: Double, val y: Double, val text: String) : Item()
    }

    companion object {
        /** The diagram described by [spec], or null if it can't be read (the question then shows without it). */
        fun parse(spec: String): Diagram? = runCatching { read(spec) }.getOrNull()

        private fun read(spec: String): Diagram {
            var window: Window? = null
            val items = ArrayList<Item>()
            val later = ArrayList<String>() // tangents and normals need the window, so they're worked out last
            for (raw in splitCommands(spec)) {
                val cmd = raw.trim()
                if (cmd.isEmpty()) continue
                val word = cmd.substringBefore(' ')
                val rest = cmd.substringAfter(' ', "").trim()
                when (word) {
                    "graph", "space" -> {
                        val t = tokens(rest)
                        window = Window(num(t[0]), num(t[1]), num(t[2]), num(t[3]), axes = word == "graph", grid = "grid" in t,
                            equal = word == "space")
                    }
                    "plot" -> {
                        val (expr, flags) = exprAndFlags(rest)
                        items += Item.Plot(MathExpr.parse(expr) ?: error("can't read $expr"), "dash" in flags, "accent" in flags)
                    }
                    "point" -> {
                        val t = tokens(rest)
                        items += Item.Dot(num(t[0]), num(t[1]), t.drop(2).firstOrNull { it.startsWith("\"") }?.trim('"'), "open" in t)
                    }
                    "line", "vector" -> {
                        val t = tokens(rest)
                        items += Item.Segment(num(t[0]), num(t[1]), num(t[2]), num(t[3]), "dash" in t, word == "vector" || "arrow" in t,
                            t.drop(4).firstOrNull { it.startsWith("\"") }?.trim('"'), word == "vector")
                    }
                    "tangent", "normal", "vline", "hline" -> later += cmd
                    "shade" -> {
                        val expr = rest.substringBefore(" from ")
                        val (a, b) = tokens(rest.substringAfter(" from ")).let { num(it[0]) to num(it[2]) }
                        items += Item.Shade(MathExpr.parse(expr) ?: error("can't read $expr"), a, b)
                    }
                    "polygon" -> {
                        val t = tokens(rest).map(::num)
                        items += Item.Polygon(t.chunked(2).filter { it.size == 2 }.map { it[0] to it[1] })
                    }
                    "circle" -> tokens(rest).let { items += Item.Circle(num(it[0]), num(it[1]), num(it[2])) }
                    "label" -> tokens(rest).let { items += Item.Label(num(it[0]), num(it[1]), it.drop(2).joinToString(" ").trim('"')) }
                    else -> error("unknown command $word")
                }
            }
            val w = window ?: error("a diagram needs a graph or space window")
            for (cmd in later) {
                val word = cmd.substringBefore(' ')
                val rest = cmd.substringAfter(' ', "").trim()
                when (word) {
                    "vline" -> tokens(rest).let { items += Item.Segment(num(it[0]), w.y0, num(it[0]), w.y1, "dash" in it, false, null, false) }
                    "hline" -> tokens(rest).let { items += Item.Segment(w.x0, num(it[0]), w.x1, num(it[0]), "dash" in it, false, null, false) }
                    else -> {
                        val f = MathExpr.parse(rest.substringBefore(" at ")) ?: error("can't read the curve")
                        val a = num(rest.substringAfter(" at ").trim())
                        val y = f.eval(mapOf('x' to a))
                        val h = 1e-5
                        val m = (f.eval(mapOf('x' to a + h)) - f.eval(mapOf('x' to a - h))) / (2 * h)
                        val slope = if (word == "tangent") m else -1 / m
                        // Across the window (clipped when drawn); a vertical normal if the tangent is flat.
                        if (word == "normal" && abs(m) < 1e-12) items += Item.Segment(a, w.y0, a, w.y1, false, false, null, true)
                        else items += Item.Segment(w.x0, y + slope * (w.x0 - a), w.x1, y + slope * (w.x1 - a), false, false, null, true)
                    }
                }
            }
            return Diagram(w, items)
        }

        /** The commands, split at ";" outside quotes. */
        private fun splitCommands(spec: String): List<String> {
            val out = ArrayList<String>()
            val cur = StringBuilder()
            var quoted = false
            for (c in spec) {
                if (c == '"') quoted = !quoted
                if (c == ';' && !quoted) {
                    out += cur.toString()
                    cur.clear()
                } else cur.append(c)
            }
            out += cur.toString()
            return out
        }

        /** Words, keeping "quoted text" together. */
        private fun tokens(s: String): List<String> = Regex("\"[^\"]*\"|\\S+").findAll(s).map { it.value }.toList()

        /** A curve's maths, then any flags after it (dash, accent). */
        private fun exprAndFlags(s: String): Pair<String, Set<String>> {
            val words = s.split(' ').toMutableList()
            val flags = HashSet<String>()
            while (words.isNotEmpty() && words.last() in setOf("dash", "accent")) flags += words.removeAt(words.lastIndex)
            return words.joinToString(" ") to flags
        }

        private fun num(s: String): Double =
            MathExpr.parse(s)?.takeIf { it.variables().isEmpty() }?.eval(emptyMap())?.takeIf { !it.isNaN() } ?: error("not a number: $s")
    }
}
