package com.scrollrevise.app.planet

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * The survey layer drawn over the globe (docs/planet/02-surveying.md, "On screen"), like an orbital survey station's
 * screen: a faint grid and the globe's outline from far out; each satellite's strip, bright where it has mapped and
 * brightest just behind the sweep, with the satellite riding over it and its scan beam; signals as soft glows in their
 * resource's colour (pulsing when strong, a diamond when unusual); drones flying out from their hangars and sweeping
 * the ground; revealed deposits outlined on the ground with their stars; the strip being dragged, ready to place.
 *
 * Everything is placed in planet space and projected with this frame's [GlobeView], so it sits on the ground as the
 * camera moves; anything round the back of the Moon is left out.
 */

private val Line = Color(0xFF4FD8FF)
private val Glass = Color(0xE60A111B)

fun DrawScope.drawSurvey(v: GlobeView, lab: SurveyLab) {
    val t = lab.clock
    val far = v.altitude > 700_000
    if (v.altitude > 250_000) graticule(v, if (far) 1f else ((v.altitude - 250_000) / 450_000).toFloat())
    if (v.altitude > 1_200_000) limb(v, t)
    val sv = lab.survey
    val sel = lab.selected
    val editing = lab.editing
    for (s in sv.satellites) {
        val chosen = (sel as? SurveyLab.Sel.Sat)?.id == s.id || editing?.sat == s
        strip(v, lab, s, chosen, dim = editing != null)
    }
    // hangars and their drones' reach
    val planFor = (sel as? SurveyLab.Sel.Sig)?.let { lab.signal(it.id) }?.takeIf { !it.scanned && !sv.scanning(it) }
    val planHangar = planFor?.let { sv.scanPlan(it)?.first ?: sv.nearestHangar(it.at)?.first }
    for (h in sv.hangars) {
        val chosen = (sel as? SurveyLab.Sel.Hang)?.id == h.id || h == planHangar
        if (chosen) groundCircle(v, lab, h.at, sv.upgrades.droneRangeKm, Line.copy(alpha = 0.55f), fill = Line.copy(alpha = 0.05f), dashed = true)
        hangar(v, lab, h, sv.dronesFree(h), chosen)
    }
    if (planFor != null && planHangar != null) route(v, lab, planHangar.at, planFor.at, Line.copy(alpha = if (sv.scanPlan(planFor) != null) 0.8f else 0.3f))
    for (g in sv.signals) signal(v, lab, g, (sel as? SurveyLab.Sel.Sig)?.id == g.id)
    for (g in sv.scansUnderWay) sv.scanProgress(g)?.let { drone(v, lab, g, it) }
    for (d in sv.revealedDeposits) deposit(v, lab, d, (sel as? SurveyLab.Sel.Dep)?.id == d.id)
    for (d in sv.geology.discoveries) if (d.noticed) discovery(v, lab, d, (sel as? SurveyLab.Sel.Disc)?.id == d.id)
    if (editing != null) editStrip(v, lab, editing)
    sel?.let { s -> lab.whereIs(s)?.let { at -> reticle(v, lab, s, at) } }
}

// ---------------------------------------------------------------------------------------------------- helpers

/** Split a run of points into the pieces that can be seen (on the near side of the Moon, in front of the camera). */
private fun visibleRuns(v: GlobeView, pts: List<V3>, ground: Boolean = true): List<List<Offset>> {
    val out = ArrayList<List<Offset>>()
    var cur = ArrayList<Offset>()
    for (p in pts) {
        val ok = if (ground) v.facing(p) else v.inSight(p)
        val o = if (ok) v.project(p) else null
        if (o == null) {
            if (cur.size > 1) out += cur
            cur = ArrayList()
        } else cur += o
    }
    if (cur.size > 1) out += cur
    return out
}

private val Shade = Color(0xFF02060C)

/** Lines over the ground, each on a soft dark underlay so it reads on bright highlands as well as dark maria. */
private fun DrawScope.polyline(runs: List<List<Offset>>, colour: Color, width: Float, dash: FloatArray? = null, under: Boolean = true) {
    for (r in runs) {
        val path = Path().apply { moveTo(r[0].x, r[0].y); for (i in 1 until r.size) lineTo(r[i].x, r[i].y) }
        val fx = dash?.let { PathEffect.dashPathEffect(it) }
        if (under) drawPath(path, Shade.copy(alpha = 0.4f * colour.alpha), style = Stroke(width + 2.5f.dp.toPx(), cap = StrokeCap.Round, pathEffect = fx))
        drawPath(path, colour, style = Stroke(width, cap = StrokeCap.Round, pathEffect = fx))
    }
}

private fun east(c: V3) = V3(0.0, 1.0, 0.0).cross(c).let { if (it.length() < 1e-6) V3(1.0, 0.0, 0.0) else it.norm() }

/** A circle of [km] radius on the ground round [c]. */
private fun ringPoints(lab: SurveyLab, c: V3, km: Double, n: Int = 48, lift: Double = 0.0): List<V3> {
    val e = east(c)
    val nth = c.cross(e)
    val a = km / Geology.R_KM
    return (0..n).map { i ->
        val th = 2 * PI * i / n
        lab.onGround((c * cos(a) + (e * cos(th) + nth * sin(th)) * sin(a)).norm(), lift)
    }
}

private fun DrawScope.groundCircle(v: GlobeView, lab: SurveyLab, c: V3, km: Double, colour: Color, fill: Color? = null, dashed: Boolean = false, width: Float = 1.4f) {
    val pts = ringPoints(lab, c, km, 72)
    val runs = visibleRuns(v, pts)
    if (fill != null && runs.size == 1 && runs[0].size == pts.size) {
        val r = runs[0]
        drawPath(Path().apply { moveTo(r[0].x, r[0].y); for (i in 1 until r.size) lineTo(r[i].x, r[i].y); close() }, fill)
    }
    polyline(runs, colour, width.dp.toPx(), if (dashed) floatArrayOf(6.dp.toPx(), 5.dp.toPx()) else null)
}

private fun DrawScope.glow(at: Offset, radius: Float, colour: Color, strength: Float) {
    drawCircle(Brush.radialGradient(listOf(colour.copy(alpha = 0.55f * strength), colour.copy(alpha = 0.22f * strength), Color.Transparent),
        center = at, radius = radius), radius, at)
}

// ---------------------------------------------------------------------------------------------------- the globe

private fun DrawScope.graticule(v: GlobeView, k: Float) {
    val c = Line.copy(alpha = 0.07f * k)
    val w = 1.dp.toPx()
    for (lat in -75..75 step 15) {
        val pts = (0..120).map { i -> Geology.dir(lat.toDouble(), -180.0 + i * 3.0) * GlobeView.R }
        polyline(visibleRuns(v, pts), if (lat == 0) Line.copy(alpha = 0.16f * k) else c, w, under = false)
    }
    for (lon in -180 until 180 step 15) {
        val pts = (0..60).map { i -> Geology.dir(-90.0 + i * 3.0, lon.toDouble()) * GlobeView.R }
        polyline(visibleRuns(v, pts), c, w, under = false)
    }
}

/** A thin ring round the globe with ticks every 10°, and a slow sweep along it. */
private fun DrawScope.limb(v: GlobeView, t: Double) {
    val (c, r0) = v.limb() ?: return
    val r = r0 + 10.dp.toPx()
    drawCircle(Line.copy(alpha = 0.22f), r, c, style = Stroke(1.dp.toPx()))
    for (i in 0 until 36) {
        val a = i * PI / 18
        val l = (if (i % 9 == 0) 12 else if (i % 3 == 0) 7 else 4).dp.toPx()
        val d = Offset(cos(a).toFloat(), sin(a).toFloat())
        drawLine(Line.copy(alpha = if (i % 9 == 0) 0.6f else 0.3f), c + d * r, c + d * (r + l), 1.dp.toPx())
    }
    val sweep = ((t * 12) % 360).toFloat()
    drawArc(Brush.sweepGradient(listOf(Color.Transparent, Line.copy(alpha = 0.0f), Line.copy(alpha = 0.55f)), c),
        sweep - 40f, 40f, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = Stroke(2.dp.toPx()))
}

// ---------------------------------------------------------------------------------------------------- strips

private const val N = 240

/** A strip's edges and middle on the ground, worked out once per orbit (the ground heights take a moment). */
private class StripShape(val normal: V3, val mid: List<V3>, val a: List<V3>, val b: List<V3>)

private val shapes = HashMap<Pair<V3, Double>, StripShape>()

private fun shape(lab: SurveyLab, normal: V3, widthKm: Double, terrain: Boolean): StripShape {
    fun make(): StripShape {
        val hw = Survey.halfAngle(widthKm)
        val mid = ArrayList<V3>(); val a = ArrayList<V3>(); val b = ArrayList<V3>()
        for (i in 0..N) {
            val c = Survey.trackOf(normal, i.toDouble() / N)
            val pa = (c * cos(hw) + normal * sin(hw)).norm()
            val pb = (c * cos(hw) - normal * sin(hw)).norm()
            if (terrain) { mid += lab.onGround(c); a += lab.onGround(pa); b += lab.onGround(pb) }
            else { mid += c * GlobeView.R; a += pa * GlobeView.R; b += pb * GlobeView.R }
        }
        return StripShape(normal, mid, a, b)
    }
    if (!terrain) return make()
    if (shapes.size > 24) shapes.clear()
    return shapes.getOrPut(normal to widthKm) { make() }
}

private fun DrawScope.strip(v: GlobeView, lab: SurveyLab, s: Satellite, chosen: Boolean, dim: Boolean) {
    val col = SurveyLook.of(s.focus)
    val sh = shape(lab, s.normal, lab.survey.upgrades.stripWidthKm, terrain = true)
    val k = (if (chosen) 1f else 0.7f) * (if (dim) 0.45f else 1f)
    val mapped = if (s.moving > 0) 0.0 else s.progress
    val cut = (mapped * N).toInt().coerceIn(0, N)
    val mapping = s.moving <= 0 && !s.done
    // close to the ground the band covers the whole view: keep it a light tint there
    val near = (v.altitude / 400_000.0).toFloat().coerceIn(0.35f, 1f)
    // the mapped part: a translucent band, brightest just behind the sweep, with scan lines across it
    for (i in 0 until cut) {
        val pts = listOf(sh.a[i], sh.a[i + 1], sh.b[i + 1], sh.b[i])
        if (!pts.all { v.facing(it) }) continue
        val o = pts.map { v.project(it) ?: return@map null }
        if (o.any { it == null }) continue
        val age = (cut - i).toDouble() / N
        val fresh = if (mapping) exp(-age / 0.05).toFloat() else 0f
        val alpha = (0.1f + 0.3f * fresh) * k * near
        drawPath(Path().apply { moveTo(o[0]!!.x, o[0]!!.y); lineTo(o[1]!!.x, o[1]!!.y); lineTo(o[2]!!.x, o[2]!!.y); lineTo(o[3]!!.x, o[3]!!.y); close() },
            col.copy(alpha = alpha))
        if (i % 3 == 0) drawLine(col.copy(alpha = (0.22f + 0.4f * fresh) * k * near), o[0]!!, o[3]!!, 1.dp.toPx())
    }
    val w = (if (chosen) 2f else 1.5f).dp.toPx()
    val dash = floatArrayOf(3.dp.toPx(), 5.dp.toPx())
    for (edge in listOf(sh.a, sh.b)) {
        polyline(visibleRuns(v, edge.subList(0, cut + 1)), col.copy(alpha = 0.95f * k), w)
        polyline(visibleRuns(v, edge.subList(cut, N + 1)), col.copy(alpha = (if (s.moving > 0) 0.7f else 0.5f) * k), w, dash)
    }
    if (chosen) polyline(visibleRuns(v, sh.mid), col.copy(alpha = 0.22f), 1.dp.toPx(), floatArrayOf(1.dp.toPx(), 6.dp.toPx()))
    // the sweep: a bright line across the strip where it's mapping now
    if (mapping && cut in 0..N && v.facing(sh.a[cut]) && v.facing(sh.b[cut])) {
        val pa = v.project(sh.a[cut]); val pb = v.project(sh.b[cut])
        if (pa != null && pb != null) {
            drawLine(col.copy(alpha = 0.25f * k), pa, pb, 7.dp.toPx(), StrokeCap.Round)
            drawLine(Color.White.copy(alpha = 0.85f * k), pa, pb, 1.6.dp.toPx(), StrokeCap.Round)
        }
    }
    // the satellite over its track, and its beam down to the sweep
    val ang = lab.satAngle(s)
    val c = Survey.trackOf(s.normal, ang)
    val sat = c * (GlobeView.R + SurveyLab.SAT_ALT)
    if (!v.inSight(sat)) return
    val so = v.project(sat) ?: return
    if (mapping) {
        val i = (ang * N).toInt().coerceIn(0, N)
        val pa = if (v.facing(sh.a[i])) v.project(sh.a[i]) else null
        val pb = if (v.facing(sh.b[i])) v.project(sh.b[i]) else null
        if (pa != null && pb != null) {
            val beam = Path().apply { moveTo(so.x, so.y); lineTo(pa.x, pa.y); lineTo(pb.x, pb.y); close() }
            drawPath(beam, Brush.linearGradient(listOf(col.copy(alpha = 0.32f * k), col.copy(alpha = 0.04f * k)), so, (pa + pb) / 2f))
        }
    }
    // the satellite: a body with two panels across its track
    val ahead = v.project(Survey.trackOf(s.normal, ang + 0.01) * (GlobeView.R + SurveyLab.SAT_ALT))
    val dir = if (ahead != null) (ahead - so).let { val l = it.getDistance(); if (l > 0.01f) it / l else Offset(1f, 0f) } else Offset(1f, 0f)
    val deg = Math.toDegrees(kotlin.math.atan2(dir.y.toDouble(), dir.x.toDouble())).toFloat()
    glow(so, 16.dp.toPx(), col, if (chosen) 1f else 0.7f)
    rotate(deg, so) {
        val u = 1.dp.toPx()
        drawRect(Glass, Offset(so.x - 3.5f * u, so.y - 3.5f * u), Size(7 * u, 7 * u))
        drawRect(Color.White.copy(alpha = 0.95f), Offset(so.x - 3.5f * u, so.y - 3.5f * u), Size(7 * u, 7 * u), style = Stroke(1.2f * u))
        for (sd in listOf(-1f, 1f)) {
            val y0 = so.y + sd * 5f * u - (if (sd < 0) 9f * u else 0f)
            drawRect(col.copy(alpha = 0.55f), Offset(so.x - 2.5f * u, y0), Size(5 * u, 9 * u))
            drawRect(col, Offset(so.x - 2.5f * u, y0), Size(5 * u, 9 * u), style = Stroke(1f * u))
            drawLine(col, Offset(so.x, so.y + sd * 3.5f * u), Offset(so.x, so.y + sd * 5f * u), 1f * u)
        }
    }
    if (s.moving > 0) {
        // on its way to a new strip: a ring that fills as it goes
        val f = (1 - s.moving / Survey.MOVE_SECONDS).toFloat()
        val r = 13.dp.toPx()
        drawArc(Color.White.copy(alpha = 0.85f), -90f, 360f * f, false, so - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(1.6f.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** The strip being placed: drawn bright, with chevrons showing which way the satellite will go. */
private fun DrawScope.editStrip(v: GlobeView, lab: SurveyLab, e: SurveyLab.Edit) {
    val col = SurveyLook.of(e.focus)
    val sh = shape(lab, e.normal, lab.survey.upgrades.stripWidthKm, terrain = false)
    for (i in 0 until N) {
        val pts = listOf(sh.a[i], sh.a[i + 1], sh.b[i + 1], sh.b[i])
        if (!pts.all { v.facing(it) }) continue
        val o = pts.mapNotNull { v.project(it) }
        if (o.size < 4) continue
        drawPath(Path().apply { moveTo(o[0].x, o[0].y); lineTo(o[1].x, o[1].y); lineTo(o[2].x, o[2].y); lineTo(o[3].x, o[3].y); close() }, col.copy(alpha = 0.13f))
    }
    val pulse = (0.75f + 0.25f * sin(lab.clock * 4).toFloat())
    for (edge in listOf(sh.a, sh.b)) polyline(visibleRuns(v, edge), Color.White.copy(alpha = 0.9f * pulse), 1.8f.dp.toPx(), floatArrayOf(8.dp.toPx(), 5.dp.toPx()))
    val phase = (lab.clock * 0.02) % (1.0 / 12)
    for (k in 0 until 12) {
        val f = k / 12.0 + phase
        val p0 = sh.mid[(f * N).toInt().coerceIn(0, N)]
        val p1 = Survey.trackOf(e.normal, f + 0.006) * GlobeView.R
        if (!v.facing(p0)) continue
        val a = v.project(p0) ?: continue
        val b = v.project(p1) ?: continue
        val d = (b - a).let { val l = it.getDistance(); if (l < 0.01f) continue else it / l }
        val side = Offset(-d.y, d.x) * 5.dp.toPx()
        val tip = a + d * 4.dp.toPx()
        drawLine(col, tip, a - d * 2.dp.toPx() + side, 1.6f.dp.toPx(), StrokeCap.Round)
        drawLine(col, tip, a - d * 2.dp.toPx() - side, 1.6f.dp.toPx(), StrokeCap.Round)
    }
}

// ---------------------------------------------------------------------------------------------------- signals

private fun DrawScope.signal(v: GlobeView, lab: SurveyLab, g: Signal, chosen: Boolean) {
    val p = lab.onGround(g.at)
    if (!v.facing(p)) return
    val o = v.project(p) ?: return
    val t = lab.clock
    val sv = lab.survey
    if (g.scanned) {
        if (g.found.isNotEmpty()) {
            if (v.pxPerKm(p) * Survey.SCAN_RADIUS_KM > 30.dp.toPx())
                groundCircle(v, lab, g.at, Survey.SCAN_RADIUS_KM, Line.copy(alpha = 0.18f), dashed = true, width = 1f)
            return
        }
        if (g.oddity != null) return
        // nothing there: a small grey ring with a cross
        val r = 6.dp.toPx()
        drawCircle(SurveyLook.Nothing.copy(alpha = 0.7f), r, o, style = Stroke(1.2f.dp.toPx()))
        val q = r * 0.5f
        drawLine(SurveyLook.Nothing, o + Offset(-q, -q), o + Offset(q, q), 1.2f.dp.toPx())
        drawLine(SurveyLook.Nothing, o + Offset(-q, q), o + Offset(q, -q), 1.2f.dp.toPx())
        return
    }
    val col = if (g.unusual) SurveyLook.Unusual else SurveyLook.of(g.focus)
    val (size, power) = when (g.strength) {
        Strength.FAINT -> 0.8f to 0.45f
        Strength.CLEAR -> 1.0f to 0.75f
        Strength.STRONG -> 1.25f to 1.0f
    }
    val r = (v.pxPerKm(p) * Survey.SIGNAL_SPREAD_KM.toFloat() * 1.4f * size).coerceIn(9.dp.toPx() * size, 140.dp.toPx())
    val flicker = 0.88f + 0.12f * sin(t * 2.3 + g.id).toFloat()
    val ring = (r * 0.42f).coerceAtLeast(6.dp.toPx() * size)
    // a dark halo so the mark reads on bright ground, the resource's glow, then a crisp ring and a bright core
    drawCircle(Brush.radialGradient(listOf(Shade.copy(alpha = 0.45f), Color.Transparent), o, ring * 1.9f), ring * 1.9f, o)
    glow(o, r, col, power * flicker * (if (chosen) 1.25f else 1f))
    val rw = 1.6f.dp.toPx()
    when (g.strength) {
        Strength.FAINT -> drawCircle(col.copy(alpha = 0.85f), ring, o, style = Stroke(rw, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
        Strength.CLEAR -> drawCircle(col, ring, o, style = Stroke(rw))
        Strength.STRONG -> {
            drawCircle(col, ring, o, style = Stroke(rw * 1.2f))
            drawCircle(col.copy(alpha = 0.6f), ring * 1.35f, o, style = Stroke(rw * 0.7f))
            val f = ((t * 0.6 + g.id * 0.13) % 1.0).toFloat()
            drawCircle(col.copy(alpha = 0.7f * (1 - f)), ring * (1f + 1.6f * f), o, style = Stroke(1.2f.dp.toPx()))
        }
    }
    if (g.unusual) {
        val d = ring * 0.75f
        val dia = Path().apply { moveTo(o.x, o.y - d); lineTo(o.x + d, o.y); lineTo(o.x, o.y + d); lineTo(o.x - d, o.y); close() }
        drawPath(dia, Glass)
        drawPath(dia, col, style = Stroke(1.5f.dp.toPx()))
        drawCircle(col, 1.6f.dp.toPx(), o)
    } else {
        drawCircle(Shade.copy(alpha = 0.6f), 3.4f.dp.toPx(), o)
        drawCircle(col, 2.4f.dp.toPx(), o)
        drawCircle(Color.White, 1.1f.dp.toPx(), o)
    }
    // a new signal: a ring that spreads out from it
    val age = t - (lab.born[g.id] ?: -100.0)
    if (age in 0.0..2.5) {
        val f = (age / 2.5).toFloat()
        drawCircle(Color.White.copy(alpha = 0.8f * (1 - f)), 6.dp.toPx() + 40.dp.toPx() * f, o, style = Stroke(1.5f.dp.toPx()))
    }
    // being scanned: a radar sweep over the scan area
    if (sv.scanning(g)) {
        val rs = max(16.dp.toPx(), v.pxPerKm(p) * Survey.SCAN_RADIUS_KM.toFloat())
        drawCircle(Line.copy(alpha = 0.45f), rs, o, style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))
        val a = ((t * 90) % 360).toFloat()
        rotate(a, o) {
            drawArc(Brush.sweepGradient(listOf(Color.Transparent, Color.Transparent, Line.copy(alpha = 0.22f)), o), -60f, 60f, true,
                Offset(o.x - rs, o.y - rs), Size(2 * rs, 2 * rs))
        }
    }
}

// ---------------------------------------------------------------------------------------------------- drones and hangars

private fun DrawScope.hangar(v: GlobeView, lab: SurveyLab, h: Hangar, free: Int, chosen: Boolean) {
    val p = lab.onGround(h.at)
    if (!v.facing(p)) return
    val o = v.project(p) ?: return
    val r = (if (chosen) 9 else 7).dp.toPx()
    val hex = Path().apply {
        for (i in 0 until 6) {
            val a = PI / 6 + i * PI / 3
            val q = o + Offset((cos(a) * r).toFloat(), (sin(a) * r).toFloat())
            if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y)
        }
        close()
    }
    glow(o, r * 2.4f, Line, 0.5f)
    drawPath(hex, Glass)
    drawPath(hex, Line, style = Stroke(1.5f.dp.toPx()))
    // one light per drone at home
    for (i in 0 until free.coerceAtMost(3)) drawCircle(Color.White, 1.4f.dp.toPx(), o + Offset((i - (free - 1) / 2f) * 3.5f.dp.toPx(), 0f))
}

private fun slerp(a: V3, b: V3, f: Double): V3 {
    val d = a.dot(b).coerceIn(-1.0, 1.0)
    val th = kotlin.math.acos(d)
    if (th < 1e-6) return a
    val s = sin(th)
    return (a * (sin((1 - f) * th) / s) + b * (sin(f * th) / s)).norm()
}

/** A drone's way out to a signal: a dashed arc over the ground. */
private fun DrawScope.route(v: GlobeView, lab: SurveyLab, from: V3, to: V3, colour: Color) {
    val km = Geology.km(from, to)
    val pts = (0..40).map { i ->
        val f = i / 40.0
        lab.onGround(slerp(from, to, f), lift = km * 1000 * 0.08 * sin(PI * f))
    }
    polyline(visibleRuns(v, pts, ground = false), colour, 1.4f.dp.toPx(), floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
}

/** A scan under way: out along the route, round and round the signal, then home. */
private fun DrawScope.drone(v: GlobeView, lab: SurveyLab, g: Signal, pr: Survey.Progress) {
    val h = pr.hangar ?: return
    route(v, lab, h.at, g.at, Line.copy(alpha = 0.35f))
    val f = pr.done
    val km = Geology.km(h.at, g.at)
    fun arc(x: Double, a: V3, b: V3) = lab.onGround(slerp(a, b, x), lift = km * 1000 * 0.08 * sin(PI * x) + 3000, keep = false)
    val pos: V3 = when {
        f < 0.15 -> arc(f / 0.15, h.at, g.at)
        f > 0.85 -> arc((f - 0.85) / 0.15, g.at, h.at)
        else -> {
            val e = east(g.at)
            val n = g.at.cross(e)
            val a = lab.clock * 1.6
            val rr = Survey.SCAN_RADIUS_KM * 0.6 / Geology.R_KM
            lab.onGround((g.at + (e * cos(a) + n * sin(a)) * rr).norm(), lift = 3000.0, keep = false)
        }
    }
    if (!v.inSight(pos)) return
    val o = v.project(pos) ?: return
    glow(o, 12.dp.toPx(), Color.White, 0.8f)
    drawCircle(Color.White, 2.6f.dp.toPx(), o)
    drawCircle(Line, 4.5f.dp.toPx(), o, style = Stroke(1.dp.toPx()))
}

// ---------------------------------------------------------------------------------------------------- deposits

private fun DrawScope.star(c: Offset, r: Float, fill: Color?, edge: Color) {
    val p = Path()
    for (i in 0 until 10) {
        val a = -PI / 2 + i * PI / 5
        val rr = if (i % 2 == 0) r else r * 0.45f
        val q = c + Offset((cos(a) * rr).toFloat(), (sin(a) * rr).toFloat())
        if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y)
    }
    p.close()
    if (fill != null) drawPath(p, fill)
    drawPath(p, edge, style = Stroke(0.8f.dp.toPx()))
}

/** A small dark badge with the deposit's stars (and the extra one a drilled sweet spot gives, in green). */
private fun DrawScope.starBadge(at: Offset, stars: Int, bonus: Boolean, colour: Color) {
    val r = 4.dp.toPx()
    val gap = 9.5f.dp.toPx()
    val n = 5
    val w = gap * n + 6.dp.toPx()
    val h = 13.dp.toPx()
    val tl = Offset(at.x - w / 2, at.y - h / 2)
    val cutC = 4.dp.toPx()
    val badge = Path().apply {
        moveTo(tl.x + cutC, tl.y); lineTo(tl.x + w, tl.y); lineTo(tl.x + w, tl.y + h - cutC); lineTo(tl.x + w - cutC, tl.y + h)
        lineTo(tl.x, tl.y + h); lineTo(tl.x, tl.y + cutC); close()
    }
    drawPath(badge, Glass)
    drawPath(badge, colour.copy(alpha = 0.6f), style = Stroke(1.dp.toPx()))
    for (i in 0 until n) {
        val c = Offset(tl.x + 3.dp.toPx() + gap * (i + 0.5f), at.y)
        when {
            i < stars -> star(c, r, colour, colour)
            i == stars && bonus -> star(c, r, Color(0xFF4FE3A8), Color(0xFF4FE3A8))
            else -> star(c, r, null, Color(0x668DA2B8))
        }
    }
}

private fun DrawScope.deposit(v: GlobeView, lab: SurveyLab, d: Deposit, chosen: Boolean) {
    val p = lab.onGround(d.centre)
    if (!v.facing(p)) return
    val o = v.project(p) ?: return
    val col = SurveyLook.of(d.resource)
    val rPx = v.pxPerKm(p) * d.radiusKm.toFloat()
    if (rPx < 5.dp.toPx() && !chosen) {
        // too small to outline from here: a diamond
        val q = 4.5f.dp.toPx()
        val dia = Path().apply { moveTo(o.x, o.y - q); lineTo(o.x + q, o.y); lineTo(o.x, o.y + q); lineTo(o.x - q, o.y); close() }
        glow(o, 12.dp.toPx(), col, 0.6f)
        drawPath(dia, col)
        drawPath(dia, Color.White.copy(alpha = 0.8f), style = Stroke(0.8f.dp.toPx()))
        return
    }
    val pts = ringPoints(lab, d.centre, d.radiusKm, 56)
    val runs = visibleRuns(v, pts)
    if (runs.size == 1 && runs[0].size == pts.size) {
        val r = runs[0]
        drawPath(Path().apply { moveTo(r[0].x, r[0].y); for (i in 1 until r.size) lineTo(r[i].x, r[i].y); close() }, col.copy(alpha = if (chosen) 0.16f else 0.09f))
    }
    polyline(runs, col.copy(alpha = 0.95f), (if (chosen) 2f else 1.5f).dp.toPx(),
        if (d.drilled) null else floatArrayOf(7.dp.toPx(), 4.dp.toPx()))
    // a test drill under way: a ring filling round the middle
    lab.survey.drillProgress(d)?.let { pr ->
        val r = 11.dp.toPx()
        drawCircle(Color.White.copy(alpha = 0.25f), r, o, style = Stroke(2.dp.toPx()))
        drawArc(Color(0xFF4FE3A8), -90f, 360f * pr.done.toFloat(), false, o - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
    // the sweet spot, once drilled: crosshairs
    if (d.drilled) {
        val sp = lab.onGround(d.sweetSpot)
        v.project(sp)?.let { s ->
            val q = 6.dp.toPx()
            val c = Color(0xFF4FE3A8)
            drawCircle(c, q * 0.55f, s, style = Stroke(1.4f.dp.toPx()))
            drawLine(c, s - Offset(q * 1.4f, 0f), s - Offset(q * 0.75f, 0f), 1.4f.dp.toPx())
            drawLine(c, s + Offset(q * 1.4f, 0f), s + Offset(q * 0.75f, 0f), 1.4f.dp.toPx())
            drawLine(c, s - Offset(0f, q * 1.4f), s - Offset(0f, q * 0.75f), 1.4f.dp.toPx())
            drawLine(c, s + Offset(0f, q * 1.4f), s + Offset(0f, q * 0.75f), 1.4f.dp.toPx())
        }
    }
    // stars above it (the top of the outline on screen)
    val top = runs.flatten().minByOrNull { it.y } ?: o
    starBadge(Offset(o.x, min(top.y, o.y - 8.dp.toPx()) - 12.dp.toPx()), d.stars, d.drilled, col)
}

private fun DrawScope.discovery(v: GlobeView, lab: SurveyLab, d: Discovery, chosen: Boolean) {
    val p = lab.onGround(d.centre)
    if (!v.facing(p)) return
    val o = v.project(p) ?: return
    val col = SurveyLook.Unusual
    val q = (if (chosen) 9 else 7).dp.toPx()
    glow(o, q * 3, col, 0.8f + 0.2f * sin(lab.clock * 3).toFloat())
    val dia = Path().apply { moveTo(o.x, o.y - q); lineTo(o.x + q, o.y); lineTo(o.x, o.y + q); lineTo(o.x - q, o.y); close() }
    drawPath(dia, if (d.identified) col.copy(alpha = 0.8f) else Glass)
    drawPath(dia, col, style = Stroke(1.6f.dp.toPx()))
    if (!d.identified) {
        // a question: a small ring and a dot
        drawArc(col, 200f, 250f, false, o - Offset(2.6f.dp.toPx(), 4.6f.dp.toPx()), Size(5.2f.dp.toPx(), 5.2f.dp.toPx()), style = Stroke(1.3f.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(col, 1.dp.toPx(), o + Offset(0f, 3.4f.dp.toPx()))
    }
    lab.survey.drillProgress(d)?.let { pr ->
        val r = q + 5.dp.toPx()
        drawArc(Color(0xFF4FE3A8), -90f, 360f * pr.done.toFloat(), false, o - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
}

// ---------------------------------------------------------------------------------------------------- selection

/** Corner brackets that close in on whatever is selected. */
private fun DrawScope.reticle(v: GlobeView, lab: SurveyLab, s: SurveyLab.Sel, at: V3) {
    val p = when (s) {
        is SurveyLab.Sel.Sat -> at * (GlobeView.R + SurveyLab.SAT_ALT)
        else -> lab.onGround(at)
    }
    if (s is SurveyLab.Sel.Sat) { if (!v.inSight(p)) return } else if (!v.facing(p)) return
    val o = v.project(p) ?: return
    val base = when (s) {
        is SurveyLab.Sel.Dep -> lab.deposit(s.id)?.let { v.pxPerKm(p) * it.radiusKm.toFloat() } ?: 0f
        is SurveyLab.Sel.Sig -> v.pxPerKm(p) * Survey.SIGNAL_SPREAD_KM.toFloat() * 0.8f
        else -> 0f
    }
    val r = max(18.dp.toPx(), min(base + 8.dp.toPx(), 150.dp.toPx())) * (1f + 0.06f * sin(lab.clock * 3).toFloat())
    val l = min(r * 0.45f, 12.dp.toPx())
    val w = 2.dp.toPx()
    val c = Color.White.copy(alpha = 0.9f)
    for ((sx, sy) in listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f)) {
        val corner = o + Offset(sx * r, sy * r)
        drawLine(c, corner, corner - Offset(sx * l, 0f), w, StrokeCap.Square)
        drawLine(c, corner, corner - Offset(0f, sy * l), w, StrokeCap.Square)
    }
}
