package com.scrollrevise.app.planet

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.R
import com.scrollrevise.app.game.Research
import com.scrollrevise.app.game.ui.GameBar
import com.scrollrevise.app.game.ui.GamePanel
import com.scrollrevise.app.game.ui.GameText
import com.scrollrevise.app.game.ui.HudPill
import com.scrollrevise.app.game.ui.Icon3D
import com.scrollrevise.app.game.ui.RoundButton
import com.scrollrevise.app.game.ui.TechButton
import com.scrollrevise.app.game.ui.Ui
import com.scrollrevise.app.game.ui.WishButton
import com.scrollrevise.app.game.ui.fmt
import com.scrollrevise.app.game.ui.lighten
import com.scrollrevise.app.game.ui.researchColor
import com.scrollrevise.app.game.ui.researchIcon

private val NODE = 60.dp
private val ROOT = 74.dp
private val COL = 126.dp
private val ROW = 116.dp
private val MARGIN = 28.dp

/** Where each technology sits: its column (steps from your first base) and row (above or below its line, row 0). */
private class TreeLayout(val at: Map<String, Pair<Int, Float>>, val cols: Int, val half: Float, val parent: Map<String, String?>)

/**
 * The tree grows from your first base on the left (as the old game's did from the lander). A technology's column is one
 * more than its deepest prerequisite's, and it sits centred beside the ones that grow from it; branches are packed as
 * close as they'll go, the biggest nearest the middle, so it fans out both up and down.
 */
private fun layout(techs: List<Tech>): TreeLayout {
    val byId = techs.associateBy { it.id }
    val depth = HashMap<String, Int>()
    fun d(t: Tech): Int = depth.getOrPut(t.id) { t.needs.mapNotNull { byId[it] }.maxOfOrNull { d(it) + 1 } ?: 1 }
    techs.forEach { d(it) }
    val parent = techs.associate { t -> t.id to t.needs.mapNotNull { byId[it] }.maxByOrNull { depth.getValue(it.id) }?.id }
    val children = techs.groupBy { parent[it.id] }
    val count = HashMap<String, Int>()
    fun size(id: String): Int = count.getOrPut(id) { 1 + children[id].orEmpty().sumOf { size(it.id) } }
    fun middleOut(list: List<Tech>): List<Tech> {
        val above = ArrayList<Tech>()
        val below = ArrayList<Tech>()
        for ((i, t) in list.sortedByDescending { size(it.id) }.withIndex()) if (i % 2 == 0) below += t else above += t
        return above.reversed() + below
    }

    class Branch(val rows: HashMap<String, Float>, val top: HashMap<Int, Float>, val bottom: HashMap<Int, Float>)

    fun shift(b: Branch, by: Float) {
        for (k in b.rows.keys) b.rows[k] = b.rows.getValue(k) + by
        for (k in b.top.keys) b.top[k] = b.top.getValue(k) + by
        for (k in b.bottom.keys) b.bottom[k] = b.bottom.getValue(k) + by
    }

    fun branch(id: String?, col: Int): Branch {
        val out = Branch(HashMap(), HashMap(), HashMap())
        val placed = ArrayList<Float>()
        for (k in middleOut(children[id].orEmpty())) {
            val sub = branch(k.id, col + 1)
            var offset = Float.NEGATIVE_INFINITY
            for ((c, t) in sub.top) out.bottom[c]?.let { offset = maxOf(offset, it + 1 - t) }
            if (offset == Float.NEGATIVE_INFINITY) offset = 0f
            if (placed.isNotEmpty()) offset = maxOf(offset, placed.last() + 1)
            shift(sub, offset)
            placed += sub.rows.getValue(k.id)
            out.rows.putAll(sub.rows)
            for ((c, t) in sub.top) out.top[c] = minOf(out.top[c] ?: t, t)
            for ((c, b) in sub.bottom) out.bottom[c] = maxOf(out.bottom[c] ?: b, b)
        }
        val mid = if (placed.isEmpty()) 0f else (placed.first() + placed.last()) / 2
        shift(out, -mid)
        if (id != null) out.rows[id] = 0f
        out.top[col] = minOf(out.top[col] ?: 0f, 0f)
        out.bottom[col] = maxOf(out.bottom[col] ?: 0f, 0f)
        return out
    }

    val all = branch(null, 0)
    val half = maxOf(-(all.top.values.minOrNull() ?: 0f), all.bottom.values.maxOrNull() ?: 0f)
    return TreeLayout(techs.associate { it.id to (depth.getValue(it.id) to all.rows.getValue(it.id)) },
        (depth.values.maxOrNull() ?: 1) + 1, half + 0.5f, parent)
}

/** The building a technology unlocks, if it unlocks one (its picture is the node's). */
private fun unlocks(t: Tech): Spec? = Specs.ALL.firstOrNull { it.tech == t.id && it.buildable } ?: if (t.id.startsWith("g_")) Specs.MASS_DRIVER else null

/** The subject most of a technology's price is in (its colour). */
private fun mainResearch(t: Tech): Research = t.cost.maxByOrNull { it.value }?.key ?: Research.BITS

/** Research as a tree you can pan and zoom, from your first base outwards; tap a technology for what it does. */
@Composable
internal fun ResearchTree(session: MoonSession, onClose: () -> Unit) {
    session.version
    val c = session.colony
    var picked by remember { mutableStateOf<String?>(session.focusTech) }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0D1520), Color(0xFF05080D)))).clickable(enabled = false) {}) {
        GridBackdrop()
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    GameText("Research · The Moon", size = 18.sp, weight = FontWeight.Bold, maxLines = 1, caps = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val f = c.techs.size.toDouble() / Techs.ALL.size
                        GameBar(f, Ui.Line, Modifier.width(90.dp), segments = 10)
                        GameText("  ${c.techs.size} of ${Techs.ALL.size} researched", size = 12.sp, color = Ui.InkSoft)
                    }
                }
                RoundButton("✕", onClick = onClose)
            }
            Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (r in Research.entries) HudPill(Modifier.height(34.dp)) {
                    Icon3D(researchIcon(r), 22.dp)
                    GameText(fmt(c.research.getValue(r)) + " " + r.label.lowercase(), size = 12.sp, weight = FontWeight.Bold)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                TreeView(session, picked) { picked = it; session.focusTech = it; session.act(null) }
            }
            picked?.let { id -> Techs.ALL.firstOrNull { it.id == id } }?.let { t -> TechDetail(session, t) { picked = null; session.focusTech = null; session.act(null) } }
        }
    }
}

@Composable
private fun GridBackdrop() {
    Canvas(Modifier.fillMaxSize()) {
        val step = 32.dp.toPx()
        var x = 0f
        while (x < size.width) { drawLine(Color(0x0F4FD8FF), Offset(x, 0f), Offset(x, size.height)); x += step }
        var y = 0f
        while (y < size.height) { drawLine(Color(0x0F4FD8FF), Offset(0f, y), Offset(size.width, y)); y += step }
    }
}

@Composable
private fun TreeView(session: MoonSession, picked: String?, onPick: (String) -> Unit) {
    session.version
    val c = session.colony
    val techs = Techs.ALL
    val tree = remember { layout(techs) }
    val density = LocalDensity.current
    val colPx = with(density) { COL.toPx() }
    val rowPx = with(density) { ROW.toPx() }
    val node = with(density) { NODE.toPx() }
    val root = with(density) { ROOT.toPx() }
    val margin = with(density) { MARGIN.toPx() }
    val labelW = with(density) { 108.dp.toPx() }
    val contentW = margin * 2 + (tree.cols - 1) * colPx + labelW
    val contentH = margin * 2 + tree.half * 2 * rowPx
    val midY = margin + tree.half * rowPx
    fun centre(id: String): Offset {
        val (col, r) = tree.at.getValue(id)
        return Offset(margin + labelW / 2 + col * colPx, midY + r * rowPx)
    }
    val rootAt = Offset(margin + labelW / 2, midY)
    var scale by remember { mutableFloatStateOf(0.72f) }
    var pan by remember { mutableStateOf<Offset?>(null) }
    var view by remember { mutableStateOf(IntSize.Zero) }
    val glow by rememberInfiniteTransition(label = "glow").animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "g")

    fun clamp(p: Offset, s: Float): Offset {
        val freeX = view.width - contentW * s
        val freeY = view.height - contentH * s
        return Offset(p.x.coerceIn(minOf(0f, freeX), maxOf(0f, freeX)), p.y.coerceIn(minOf(0f, freeY), maxOf(0f, freeY)))
    }
    if (pan == null && view.height > 0) {
        // start on the technology you came for, or with your base at the left, halfway down
        val focus = session.focusTech?.let { tree.at[it] }?.let { centre(session.focusTech!!) }
        pan = if (focus != null) clamp(Offset(view.width / 2f - focus.x * scale, view.height / 2f - focus.y * scale), scale)
        else clamp(Offset(0f, view.height / 2f - midY * scale), scale)
    }
    val at = pan ?: Offset.Zero
    Box(
        Modifier.fillMaxSize().clipToBounds().onSizeChanged { view = it }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, delta, zoom, _ ->
                    val s = (scale * zoom).coerceIn(0.4f, 1.6f)
                    val now = pan ?: Offset.Zero
                    val p = centroid - (centroid - now) * (s / scale) + delta
                    scale = s
                    pan = clamp(p, s)
                }
            },
    ) {
        Box(
            Modifier.graphicsLayer {
                translationX = at.x
                translationY = at.y
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }.size(with(density) { contentW.toDp() }, with(density) { contentH.toDp() }),
        ) {
            // circuit traces from each prerequisite (or your base) to what it leads to, lit once it's researched
            Canvas(Modifier.fillMaxSize()) {
                val corner = 10.dp.toPx()
                fun trace(from: Offset, fromR: Float, to: Offset, lit: Boolean, colour: Color, extra: Boolean, focus: Boolean) {
                    val a = Offset(from.x + fromR, from.y)
                    val b = Offset(to.x - node / 2, to.y)
                    val mx = a.x + (b.x - a.x) * (if (extra) 0.7f else 0.45f)
                    val dy = b.y - a.y
                    val k = minOf(corner, kotlin.math.abs(dy) / 2, (b.x - a.x) / 4).coerceAtLeast(0f) * kotlin.math.sign(dy)
                    val path = Path().apply {
                        moveTo(a.x, a.y)
                        lineTo(mx - kotlin.math.abs(k), a.y)
                        lineTo(mx, a.y + k)
                        lineTo(mx, b.y - k)
                        lineTo(mx + kotlin.math.abs(k), b.y)
                        lineTo(b.x, b.y)
                    }
                    val col = when {
                        extra && !focus -> Color(0x1F8FD8FF)
                        lit -> colour.copy(alpha = if (extra) 0.7f else 0.85f)
                        else -> Color(0x334FD8FF)
                    }
                    drawPath(path, col, style = Stroke(width = (if (lit && !extra) 2.5.dp else 1.5.dp).toPx(),
                        pathEffect = if (extra) PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx())) else null))
                }
                for (t in techs) {
                    val to = centre(t.id)
                    val colour = researchColor(mainResearch(t))
                    val main = tree.parent[t.id]
                    if (main == null) trace(rootAt, root / 2, to, true, Ui.Line, false, false)
                    for (req in t.needs) {
                        if (tree.at[req] == null) continue
                        trace(centre(req), node / 2, to, req in c.techs, colour, extra = req != main, focus = picked == t.id || picked == req)
                    }
                }
            }
            // your first base, where it all grows from
            val rootDp = Offset(rootAt.x - labelW / 2, rootAt.y - root / 2)
            Column(Modifier.offset(with(density) { rootDp.x.toDp() }, with(density) { rootDp.y.toDp() }).width(with(density) { labelW.toDp() }),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(ROOT).clip(CircleShape).background(Color(0xFF0A111B)).border(2.dp, Ui.Line, CircleShape), contentAlignment = Alignment.Center) {
                    ThumbImage("hub", Modifier.fillMaxSize(), grey = false)
                }
                GameText(c.outposts.firstOrNull()?.name ?: "Base", size = 11.sp, weight = FontWeight.Bold, color = Ui.Line.lighten(0.4f), caps = true,
                    align = TextAlign.Center, maxLines = 2)
            }
            for (t in techs) {
                val p = centre(t.id)
                TechNode(session, t, picked == t.id, glow, Modifier.offset(
                    with(density) { (p.x - labelW / 2).toDp() }, with(density) { (p.y - node / 2).toDp() },
                ).width(with(density) { labelW.toDp() })) { onPick(t.id) }
            }
        }
    }
}

/** A building's picture (greyed when it's still locked), filling its box. */
@Composable
private fun ThumbImage(model: String, modifier: Modifier, grey: Boolean) {
    androidx.compose.foundation.Image(
        painterResource(thumb(model)), null, modifier, contentScale = ContentScale.Crop,
        colorFilter = if (grey) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null,
    )
}

/** A technology as a round node: the building it unlocks (or its subject's icon), its name, and its price. */
@Composable
private fun TechNode(session: MoonSession, t: Tech, picked: Boolean, glow: Float, modifier: Modifier, onClick: () -> Unit) {
    val c = session.colony
    val done = t.id in c.techs
    val open = c.canResearch(t)
    val affordable = open && t.cost.all { (r, n) -> c.research.getValue(r) >= n - 1e-9 }
    val colour = researchColor(mainResearch(t))
    val great = t.branch == Branch.PROJECT
    val wished = session.wished("tech:" + t.id)
    val ring = when {
        picked -> Color.White
        done -> colour
        affordable -> colour.copy(alpha = glow)
        great -> Ui.Warn
        open -> colour.copy(alpha = 0.6f)
        else -> Color(0x334FD8FF)
    }
    Column(modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            if (affordable) Box(Modifier.size(NODE + 10.dp).border(1.dp, colour.copy(alpha = glow * 0.6f), CircleShape))
            Box(
                Modifier.size(NODE).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(if (done) colour.copy(alpha = 0.35f) else Color(0xFF16222F), Color(0xFF080D15))))
                    .border(if (done || affordable || picked) 2.5.dp else 1.5.dp, ring, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                val spec = unlocks(t)
                if (spec != null) ThumbImage(spec.model, Modifier.fillMaxSize().alpha(if (open || done) 1f else 0.5f), grey = !open && !done)
                else Icon3D(researchIcon(mainResearch(t)), 40.dp, Modifier.alpha(if (open || done) 1f else 0.45f), grey = !open && !done)
            }
            if (done) Box(Modifier.align(Alignment.BottomEnd).size(18.dp).background(Ui.Good, CircleShape), contentAlignment = Alignment.Center) {
                GameText("✓", size = 11.sp, weight = FontWeight.Bold, color = Color(0xFF06261A))
            }
            if (wished && !done) Box(Modifier.align(Alignment.TopEnd).size(18.dp).background(Ui.Warn, CircleShape), contentAlignment = Alignment.Center) {
                GameText("★", size = 10.sp, weight = FontWeight.Bold, color = Color(0xFF2A1A00))
            }
        }
        GameText(t.name, Modifier.fillMaxWidth().padding(top = 3.dp), size = 11.sp, weight = FontWeight.SemiBold, maxLines = 2,
            lineHeight = 13.sp, align = TextAlign.Center, color = if (open || done) Ui.Ink else Ui.InkFaint)
        if (!done) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((r, n) in t.cost) ResearchCost(r, n, c.research.getValue(r), iconSize = 15.dp)
        }
    }
}

/** The technology you've tapped: what it does, what it costs, and the button to research it (which says why not, if not). */
@Composable
private fun TechDetail(session: MoonSession, t: Tech, onClose: () -> Unit) {
    session.version
    val c = session.colony
    val done = t.id in c.techs
    val open = c.canResearch(t)
    GamePanel(Modifier.fillMaxWidth().padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val spec = unlocks(t)
            if (spec != null) Box(Modifier.size(56.dp).clip(CircleShape).border(1.dp, Ui.Edge, CircleShape)) { ThumbImage(spec.model, Modifier.fillMaxSize(), grey = !open && !done) }
            else Icon3D(researchIcon(mainResearch(t)), 56.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                GameText(t.name, size = 17.sp, weight = FontWeight.Bold)
                GameText(t.blurb, size = 14.sp, color = Ui.InkSoft, lineHeight = 19.sp)
            }
            if (!done) {
                WishButton(session.wished("tech:" + t.id)) { session.toggleWish("tech:" + t.id) }
                Spacer(Modifier.width(6.dp))
            }
            RoundButton("✕", size = 36.dp, onClick = onClose)
        }
        Spacer(Modifier.height(10.dp))
        when {
            done -> GameText("Researched ✓", size = 16.sp, weight = FontWeight.SemiBold, color = Ui.Good)
            else -> {
                if (!open) GameText("First: " + t.needs.filter { it !in c.techs }.joinToString(" and ") { Techs.get(it).name },
                    size = 14.sp, color = Ui.Warn, modifier = Modifier.padding(bottom = 6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for ((r, n) in t.cost) ResearchCost(r, n, c.research.getValue(r), iconSize = 24.dp)
                    }
                    val short = t.cost.filter { (r, n) -> c.research.getValue(r) < n - 1e-9 }
                    TechButton("Research", Modifier.weight(1f), colour = if (open && short.isEmpty()) Ui.Violet else Ui.Grey, icon = R.drawable.icon_research,
                        height = 48.dp) {
                        if (session.act(c.buy(t))) session.toast("${t.name} researched")
                    }
                }
                val short = t.cost.filter { (r, n) -> c.research.getValue(r) < n - 1e-9 }
                if (open && short.isNotEmpty()) GameText("Study for " + short.entries.joinToString(" and ") { (r, n) -> "${fmt(n - c.research.getValue(r))} more ${r.label}" } +
                    " (${short.keys.joinToString(" or ") { it.subjectName }})", size = 12.sp, color = Ui.InkSoft, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}
