package com.scrollrevise.app.planet

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.game.ui.GameFont
import com.scrollrevise.app.game.ui.Ui
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * What's drawn over the 3D view for the colony (docs/planet/13-ui.md): on the whole Moon, the outposts (a name and one
 * status light, never a list), the links between them at their load with loads moving along them, and the reticle while
 * founding an outpost; in a base, the site's edge, the deposits round it, rings filling on whatever's being built, and
 * the picked building.
 */

/** A point on a great circle between two directions, [t] of the way. */
private fun along(a: V3, b: V3, t: Double): V3 {
    val ang = kotlin.math.acos(a.dot(b).coerceIn(-1.0, 1.0))
    if (ang < 1e-9) return a
    return (a * (sin((1 - t) * ang) / sin(ang)) + b * (sin(t * ang) / sin(ang))).norm()
}

private fun DrawScope.groundLine(v: GlobeView, pts: List<V3>, colour: Color, width: Float, dash: PathEffect? = null) {
    var path: Path? = null
    for (p in pts) {
        val o = if (v.facing(p)) v.project(p) else null
        if (o == null) {
            path?.let { drawPath(it, colour, style = Stroke(width, cap = StrokeCap.Round, pathEffect = dash)) }
            path = null
            continue
        }
        if (path == null) path = Path().apply { moveTo(o.x, o.y) } else path.lineTo(o.x, o.y)
    }
    path?.let { drawPath(it, colour, style = Stroke(width, cap = StrokeCap.Round, pathEffect = dash)) }
}

/** The links between outposts, and the loads moving along them. */
fun DrawScope.drawLinks(v: GlobeView, s: MoonSession, lift: Double) {
    val c = s.colony
    val R = MoonTerrain.RADIUS
    val dp = density
    for (l in c.links) {
        val a = c.outpost(l.a)?.at ?: continue
        val b = c.outpost(l.b)?.at ?: continue
        val n = (48 * (l.km / 2000).coerceIn(0.2, 1.0)).toInt().coerceAtLeast(8)
        val frac = if (l.built) 1.0 else (l.progress / l.kind.buildSeconds(l.km)).coerceIn(0.0, 1.0)
        val col = linkColour(l.kind)
        val pts = (0..n).map { k -> along(a, b, k.toDouble() / n) * (R + lift) }
        val picked = (s.picked as? MoonSession.Pick.Lnk)?.id == l.id
        if (!l.built) {
            groundLine(v, pts, col.copy(alpha = 0.35f), 2f * dp, PathEffect.dashPathEffect(floatArrayOf(6 * dp, 6 * dp)))
            val m = (n * frac).toInt()
            if (m > 0) groundLine(v, pts.take(m + 1), col.copy(alpha = 0.85f), 2.5f * dp)
        } else {
            val w = (2f + 4f * l.load.toFloat()) * dp
            if (picked) groundLine(v, pts, Color.White.copy(alpha = 0.5f), w + 4 * dp)
            groundLine(v, pts, col.copy(alpha = if (l.load > 0.95) 1f else 0.75f), w,
                if (l.kind == LinkKind.POWER) PathEffect.dashPathEffect(floatArrayOf(10 * dp, 4 * dp)) else null)
            if (l.load > 0.95) groundLine(v, pts, Ui.Warn.copy(alpha = 0.6f), 1.2f * dp)
        }
    }
    // loads on their way
    for (sh in c.shipments) {
        var at: V3? = null
        val f = (sh.elapsed / sh.seconds).coerceIn(0.0, 1.0)
        // the path runs from the sender to the receiver, link by link
        var from = sh.from
        val legs = sh.path.reversed().mapNotNull { id -> c.link(id)?.let { l -> val to = l.other(from); val leg = Triple(from, to, l.km); from = to; leg } }
        val total = legs.sumOf { it.third }
        var d = f * total
        for ((x, y, km) in legs) {
            if (d <= km || (x == legs.last().first && y == legs.last().second)) {
                val pa = c.outpost(x)?.at ?: break
                val pb = c.outpost(y)?.at ?: break
                at = along(pa, pb, (d / km).coerceIn(0.0, 1.0))
                break
            }
            d -= km
        }
        val p = at?.let { it * (R + lift) } ?: continue
        if (!v.facing(p)) continue
        val o = v.project(p) ?: continue
        drawCircle(matColour(sh.mat), 3.5f * dp, o)
        drawCircle(Color.Black.copy(alpha = 0.6f), 3.5f * dp, o, style = Stroke(1f * dp))
    }
}

/** Every outpost on the whole Moon: a marker, its name and one light (green fine, amber short of power). */
fun DrawScope.drawOutposts(v: GlobeView, s: MoonSession, text: TextMeasurer) {
    val c = s.colony
    val dp = density
    val join = s.tool as? MoonSession.Tool.Join
    for (o in c.outposts) {
        val p = o.at * (MoonTerrain.RADIUS + 2000.0)
        if (!v.facing(p)) continue
        val q = v.project(p) ?: continue
        val chosen = join != null && (join.from == o.id || join.to == o.id)
        val hubDone = c.buildingsAt(o).any { it.spec == Specs.HUB && it.done }
        val light = when {
            !hubDone -> Ui.Line
            o.short -> Ui.Warn
            else -> Ui.Good
        }
        val r = 9f * dp
        val shape = Path().apply {
            moveTo(q.x, q.y - r); lineTo(q.x + r, q.y); lineTo(q.x, q.y + r); lineTo(q.x - r, q.y); close()
        }
        drawPath(shape, Color(0xE00A111B))
        drawPath(shape, if (chosen) Color.White else Ui.Line, style = Stroke((if (chosen) 2.4f else 1.6f) * dp))
        drawCircle(light, 3f * dp, q)
        // the roles: a dot in each material it makes
        val roles = c.roles(o).take(5)
        for ((i, m) in roles.withIndex()) drawCircle(matColour(m), 2.6f * dp, Offset(q.x + r + 6 * dp + i * 7 * dp, q.y + 9 * dp))
        val layout = text.measure(o.name, TextStyle(color = Ui.Ink, fontSize = 12.sp, fontFamily = GameFont, fontWeight = FontWeight.SemiBold))
        drawRect(Color(0xB00A111B), Offset(q.x + r + 3 * dp, q.y - 8 * dp - layout.size.height / 2f), Size(layout.size.width + 8 * dp, layout.size.height.toFloat()))
        drawText(layout, topLeft = Offset(q.x + r + 7 * dp, q.y - 8 * dp - layout.size.height / 2f))
    }
}

/** A ring on the ground [radius] metres round [at]. */
private fun DrawScope.groundRing(v: GlobeView, at: V3, radius: Double, height: (V3) -> Double, colour: Color, width: Float, dash: PathEffect? = null) {
    val (east, north) = Sky.frame(at)
    val pts = (0..72).map { k ->
        val a = 2 * PI * k / 72
        val d = (at + east * (radius * cos(a) / MoonTerrain.RADIUS) + north * (radius * sin(a) / MoonTerrain.RADIUS)).norm()
        d * (MoonTerrain.RADIUS + height(d) + 2.0)
    }
    groundLine(v, pts, colour, width, dash)
}

/** Founding an outpost: the new site's ring and a reticle in the middle of the screen. */
fun DrawScope.drawFounding(v: GlobeView, s: MoonSession) {
    val t = s.tool as? MoonSession.Tool.Found ?: return
    val dp = density
    val at = t.at
    val ok = t.check?.ok == true
    val col = if (ok) Ui.Good else Ui.Bad
    if (at != null) groundRing(v, at, s.colony.siteRadius, { 0.0 }, col, 2f * dp, PathEffect.dashPathEffect(floatArrayOf(8 * dp, 5 * dp)))
    for (o in s.colony.outposts) groundRing(v, o.at, s.colony.siteRadius, { 0.0 }, Ui.Line.copy(alpha = 0.5f), 1.2f * dp)
    val c = center
    drawCircle(col, 12f * dp, c, style = Stroke(2f * dp))
    for (k in 0 until 4) {
        val a = PI / 2 * k
        val d = Offset(cos(a).toFloat(), sin(a).toFloat())
        drawLine(col, c + d * (16f * dp), c + d * (26f * dp), 2f * dp)
    }
}

/**
 * Round a base: the site's edge, the deposits you've found nearby (where mines go), rings filling on whatever's being
 * built, the picked building, and the reticle while placing.
 */
fun DrawScope.drawBase(v: GlobeView, s: MoonSession, height: (V3) -> Double, text: TextMeasurer, hasModel: (String) -> Boolean = { true }) {
    val c = s.colony
    val dp = density
    val o = s.nav?.baseOutpost?.let(c::outpost) ?: return
    groundRing(v, o.at, c.siteRadius, height, Ui.Line.copy(alpha = 0.45f), 1.5f * dp, PathEffect.dashPathEffect(floatArrayOf(10 * dp, 6 * dp)))
    for (d in c.survey.revealedDeposits) {
        if (Sky.metres(d.centre, o.at) > c.siteRadius + d.radiusKm * 1000 + 5000) continue
        val col = SurveyLook.of(d.resource)
        groundRing(v, d.centre, d.radiusKm * 1000, height, col.copy(alpha = 0.7f), 1.8f * dp)
        if (d.drilled) {
            val p = d.sweetSpot * (MoonTerrain.RADIUS + height(d.sweetSpot) + 5.0)
            if (v.facing(p)) v.project(p)?.let { q ->
                drawCircle(col, 5f * dp, q)
                drawCircle(Color.White, 5f * dp, q, style = Stroke(1.5f * dp))
            }
        }
    }
    for (b in c.buildingsAt(o)) {
        val top = b.at * (MoonTerrain.RADIUS + b.ground + 30.0)
        if (!v.facing(top)) continue
        val q = v.project(top) ?: continue
        val picked = (s.picked as? MoonSession.Pick.Bld)?.id == b.id
        if (!hasModel(b.spec.model)) {
            // no model yet: its name on a marker, so it's still there to see and tap
            val layout = text.measure(b.spec.name, TextStyle(color = Ui.Ink, fontSize = 11.sp, fontFamily = GameFont, fontWeight = FontWeight.SemiBold))
            drawCircle(Ui.Line, 5f * dp, q)
            drawRect(Color(0xC00A111B), Offset(q.x - layout.size.width / 2f - 4 * dp, q.y + 8 * dp), Size(layout.size.width + 8 * dp, layout.size.height.toFloat()))
            drawText(layout, topLeft = Offset(q.x - layout.size.width / 2f, q.y + 8 * dp))
        }
        if (b.state != BuildState.RUNNING) {
            val r = 15f * dp
            drawCircle(Color(0xC00A111B), r + 3 * dp, q)
            drawCircle(Ui.Line.copy(alpha = 0.3f), r, q, style = Stroke(3f * dp))
            drawArc(if (b.needs.isEmpty()) Ui.Line else Ui.Warn, -90f, 360f * b.jobFraction.toFloat(), false, q - Offset(r, r), Size(2 * r, 2 * r),
                style = Stroke(3f * dp, cap = StrokeCap.Round))
            if (b.needs.isNotEmpty()) {
                val layout = text.measure("…", TextStyle(color = Ui.Warn, fontSize = 14.sp, fontFamily = GameFont))
                drawText(layout, topLeft = q - Offset(layout.size.width / 2f, layout.size.height / 2f))
            }
        } else if (b.status == "No power" || b.status.startsWith("Needs") || b.status == "Store full") {
            drawCircle(Ui.Warn, 4f * dp, q)
        }
        if (picked) {
            val r = max(22f * dp, min(80f * dp, v.pxPerKm(top) * b.spec.foot.radius.toFloat() / 1000f))
            for (k in 0 until 4) drawArc(Color.White, 90f * k + 15f, 60f, false, q - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(2f * dp))
        }
    }
    // placing: a reticle in the middle
    val t = s.tool as? MoonSession.Tool.Place
    if (t != null) {
        val col = if (t.check?.ok == true) Ui.Good else Ui.Bad
        drawCircle(col, 6f * dp, center, style = Stroke(2f * dp))
        drawLine(col, center - Offset(14f * dp, 0f), center - Offset(8f * dp, 0f), 2f * dp)
        drawLine(col, center + Offset(8f * dp, 0f), center + Offset(14f * dp, 0f), 2f * dp)
    }
}
