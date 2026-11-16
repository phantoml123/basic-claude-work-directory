package com.scrollrevise.app.game.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.R
import com.scrollrevise.app.game.GameSession
import com.scrollrevise.app.game.SystemUpgrade
import com.scrollrevise.app.game.Tech
import com.scrollrevise.app.game.WorldEngine

private val NODE = 60.dp
private val ROOT = 74.dp
private val COL = 126.dp
private val ROW = 112.dp
private val MARGIN = 28.dp

/**
 * Where each tech sits: its column (how many steps from the lander) and row (in rows above or below the lander's line,
 * which is row 0), and how many rows the tree spans each way.
 */
private class TreeLayout(val at: Map<String, Pair<Int, Float>>, val cols: Int, val half: Float, val parent: Map<String, String?>)

/**
 * The tree grows from the lander on the left. A tech's column is one more than its deepest prerequisite's (a tech with
 * none hangs off the lander), and it sits centred beside the techs that grow from it. Branches are packed as close as
 * they'll go without overlapping in any column (so a short branch can tuck in beside a long one), with the biggest
 * branches nearest the middle: so it fans out both up and down from the lander.
 */
private fun layout(techs: List<Tech>): TreeLayout {
    val byId = techs.associateBy { it.id }
    val depth = HashMap<String, Int>()
    fun d(t: Tech): Int = depth.getOrPut(t.id) { t.requires.mapNotNull { byId[it] }.maxOfOrNull { d(it) + 1 } ?: 1 }
    techs.forEach { d(it) }
    // Each tech hangs off its deepest prerequisite (the first listed if there's a tie), or the lander.
    val parent = techs.associate { t -> t.id to t.requires.mapNotNull { byId[it] }.maxByOrNull { depth.getValue(it.id) }?.id }
    val children = techs.groupBy { parent[it.id] }
    val count = HashMap<String, Int>()
    fun size(id: String): Int = count.getOrPut(id) { 1 + children[id].orEmpty().sumOf { size(it.id) } }
    fun middleOut(list: List<Tech>): List<Tech> {
        val above = ArrayList<Tech>()
        val below = ArrayList<Tech>()
        for ((i, t) in list.sortedByDescending { size(it.id) }.withIndex()) if (i % 2 == 0) below += t else above += t
        return above.reversed() + below
    }

    /** A branch laid out with its own tech on row 0: every tech's row, and its top and bottom row in each column. */
    class Branch(val rows: HashMap<String, Float>, val top: HashMap<Int, Float>, val bottom: HashMap<Int, Float>)

    fun shift(b: Branch, by: Float) {
        for (k in b.rows.keys) b.rows[k] = b.rows.getValue(k) + by
        for (k in b.top.keys) b.top[k] = b.top.getValue(k) + by
        for (k in b.bottom.keys) b.bottom[k] = b.bottom.getValue(k) + by
    }

    fun branch(id: String?, col: Int): Branch {
        val out = Branch(HashMap(), HashMap(), HashMap())
        val kids = middleOut(children[id].orEmpty())
        val placed = ArrayList<Float>()
        for (k in kids) {
            val sub = branch(k.id, col + 1)
            // As high as it'll go without overlapping what's already placed in any column.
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
        // This tech sits halfway between its first and last branch.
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

/** The picture for a tech: the building it unlocks, or what it improves. */
private fun techIcon(w: WorldEngine, t: Tech): Int = when {
    t.unlocksBuilding != null -> buildingThumb(t.unlocksBuilding)
    t.buildingBonus != null -> buildingThumb(t.buildingBonus.first)
    t.gridSize != null -> buildingThumb("lander")
    t.extraDroneSlots > 0 || t.droneCargoBonus > 0 || t.droneSpeedBonus > 0 -> buildingThumb("drone_bay")
    t.defenceBonus > 0 -> buildingThumb("defence")
    t.sublimationCut > 0 -> R.drawable.icon_ice
    t.powerSaving > 0 -> R.drawable.icon_power
    t.sunShade > 0 -> R.drawable.icon_day
    t.acidCut > 0 -> R.drawable.icon_lift
    t.productionBonus > 0 || t.repairBonus > 0 -> R.drawable.icon_upkeep
    else -> null
} ?: researchIcon(w.techCost(t).research ?: com.scrollrevise.app.game.Research.BITS)

/** Research, as a tech tree you can pan and zoom, and the network research of a finished world. */
@Composable
internal fun TechTreeSheet(session: GameSession, onClose: () -> Unit) {
    session.watch()
    val w = session.world
    val network = session.engine.networkResearch(w.def.id)
    var tab by remember { mutableStateOf(0) }
    var picked by remember { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0D1520), Color(0xFF05080D))))) {
        GridBackdrop()
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                WorldIcon(w.def.id, 38.dp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    GameText("Research · ${w.def.name.removePrefix("The ")}", size = 18.sp, weight = FontWeight.Bold, maxLines = 1, caps = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GameBar(w.completion(), Ui.Line, Modifier.width(90.dp), segments = 10)
                        GameText("  ${(w.completion() * 100).toInt()}% complete", size = 12.sp, color = Ui.InkSoft)
                    }
                }
                RoundButton("✕", onClick = onClose)
            }
            if (network.isNotEmpty()) {
                Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TabPill("Tech tree", tab == 0) { tab = 0 }
                    TabPill("Network", tab == 1) { tab = 1 }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (tab == 0 || network.isEmpty()) TreeView(session, picked) { picked = it } else NetworkView(session, network)
            }
            picked?.let { id -> w.def.techs.firstOrNull { it.id == id } }?.takeIf { tab == 0 || network.isEmpty() }?.let { t ->
                TechDetail(session, t, onClose = { picked = null })
            }
        }
    }
}

/** A faint console grid behind the tree. */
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
private fun TabPill(text: String, on: Boolean, onClick: () -> Unit) {
    val shape = cut(6.dp)
    Box(
        Modifier.background(if (on) Ui.Line.copy(alpha = 0.22f) else Color(0xCC0A111B), shape).border(1.dp, if (on) Ui.Line else Ui.Edge, shape)
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 7.dp),
    ) { GameText(text, size = 13.sp, weight = FontWeight.SemiBold, color = if (on) Ui.Ink else Ui.InkSoft, caps = true) }
}

@Composable
private fun TreeView(session: GameSession, picked: String?, onPick: (String) -> Unit) {
    session.watch()
    val w = session.world
    val techs = w.def.techs
    val tree = remember(w.def.id) { layout(techs) }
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
        val (c, r) = tree.at.getValue(id)
        return Offset(margin + labelW / 2 + c * colPx, midY + r * rowPx)
    }
    val rootAt = Offset(margin + labelW / 2, midY)
    var scale by remember { mutableFloatStateOf(0.72f) }
    var pan by remember(w.def.id) { mutableStateOf<Offset?>(null) }
    var view by remember { mutableStateOf(IntSize.Zero) }
    val glow by rememberInfiniteTransition(label = "glow").animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "g")

    fun clamp(p: Offset, s: Float): Offset {
        val freeX = view.width - contentW * s
        val freeY = view.height - contentH * s
        return Offset(p.x.coerceIn(minOf(0f, freeX), maxOf(0f, freeX)), p.y.coerceIn(minOf(0f, freeY), maxOf(0f, freeY)))
    }
    // Start with the lander at the left, halfway down.
    if (pan == null && view.height > 0) pan = clamp(Offset(0f, view.height / 2f - midY * scale), scale)
    val at = pan ?: Offset.Zero
    Box(
        Modifier.fillMaxSize().clipToBounds().onSizeChanged { view = it }
            .pointerInput(w.def.id) {
                detectTransformGestures { centroid, delta, zoom, _ ->
                    val s = (scale * zoom).coerceIn(0.4f, 1.6f)
                    // Zoom about the fingers.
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
            // Circuit-board traces from each prerequisite (or the lander) to what it leads to, lit once that's done.
            Canvas(Modifier.fillMaxSize()) {
                val corner = 10.dp.toPx()
                fun trace(from: Offset, fromR: Float, to: Offset, lit: Boolean, colour: Color, extra: Boolean, focus: Boolean = false) {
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
                    val c = when {
                        extra && !focus -> Color(0x1F8FD8FF)
                        lit -> colour.copy(alpha = if (extra) 0.7f else 0.85f)
                        else -> Color(0x334FD8FF)
                    }
                    drawPath(path, c, style = Stroke(width = (if (lit && !extra) 2.5.dp else 1.5.dp).toPx(),
                        pathEffect = if (extra) PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx())) else null))
                }
                for (t in techs) {
                    val to = centre(t.id)
                    val colour = researchColor(w.techCost(t).research ?: com.scrollrevise.app.game.Research.BITS)
                    val main = tree.parent[t.id]
                    if (main == null) trace(rootAt, root / 2, to, true, Ui.Line, false)
                    for (req in t.requires) {
                        if (tree.at[req] == null) continue
                        trace(centre(req), node / 2, to, req in w.state.techs, colour, extra = req != main, focus = picked == t.id || picked == req)
                    }
                }
            }
            // The lander you started with.
            val rootDp = with(density) { Offset(rootAt.x - labelW / 2, rootAt.y - root / 2) }
            Column(Modifier.offset(with(density) { rootDp.x.toDp() }, with(density) { rootDp.y.toDp() }).width(with(density) { labelW.toDp() }),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(ROOT).background(Brush.radialGradient(listOf(Color(0xFF1C2C40), Color(0xFF0A111B))), CircleShape)
                    .border(2.dp, Ui.Line, CircleShape), contentAlignment = Alignment.Center) {
                    buildingThumb("lander")?.let { Icon3D(it, 56.dp) }
                }
                GameText("Lander", size = 11.sp, weight = FontWeight.Bold, color = Ui.Line.lighten(0.4f), caps = true)
            }
            for (t in techs) {
                val c = centre(t.id)
                TechNode(session, t, picked == t.id, glow, Modifier.offset(
                    with(density) { (c.x - labelW / 2).toDp() }, with(density) { (c.y - node / 2).toDp() },
                ).width(with(density) { labelW.toDp() })) { onPick(t.id) }
            }
        }
    }
}

/** A tech as a round node: its picture in a ring of its research's colour, its name and price underneath. */
@Composable
private fun TechNode(session: GameSession, t: Tech, picked: Boolean, glow: Float, modifier: Modifier, onClick: () -> Unit) {
    session.watch()
    val w = session.world
    val done = t.id in w.state.techs
    val available = w.techAvailable(t)
    val cost = w.techCost(t)
    val affordable = available && w.canAfford(cost)
    val colour = researchColor(cost.research ?: com.scrollrevise.app.game.Research.BITS)
    val great = t.unlocksBuilding == w.def.capstone
    val ring = when {
        picked -> Color.White
        done -> colour
        affordable -> colour.copy(alpha = glow)
        great -> Ui.Warn
        available -> colour.copy(alpha = 0.6f)
        else -> Color(0x334FD8FF)
    }
    Column(modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            if (affordable) Box(Modifier.size(NODE + 10.dp).border(1.dp, colour.copy(alpha = glow * 0.6f), CircleShape))
            Box(
                Modifier.size(NODE)
                    .background(Brush.radialGradient(listOf(if (done) colour.copy(alpha = 0.35f) else Color(0xFF16222F), Color(0xFF080D15))), CircleShape)
                    .border(if (done || affordable || picked) 2.5.dp else 1.5.dp, ring, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon3D(techIcon(w, t), 40.dp, Modifier.alpha(if (available || done) 1f else 0.45f), grey = !available && !done)
            }
            if (done) Box(Modifier.align(Alignment.BottomEnd).size(18.dp).background(Ui.Good, CircleShape), contentAlignment = Alignment.Center) {
                GameText("✓", size = 11.sp, weight = FontWeight.Bold, color = Color(0xFF06261A))
            }
        }
        GameText(t.name, Modifier.fillMaxWidth().padding(top = 3.dp), size = 11.sp, weight = FontWeight.SemiBold, maxLines = 2,
            lineHeight = 13.sp, align = TextAlign.Center, color = if (available || done) Ui.Ink else Ui.InkFaint)
        if (!done) cost.research?.let { r ->
            IconAmount(researchIcon(r), fmt(cost.amount), session.game.research.getValue(r) >= cost.amount - 1e-9, size = 15.dp,
                textSize = 11.sp, colour = researchColor(r))
        }
    }
}

/** The tech you've tapped: what it does, what it costs, and the button to research it. */
@Composable
private fun TechDetail(session: GameSession, t: Tech, onClose: () -> Unit) {
    session.watch()
    val w = session.world
    val done = t.id in w.state.techs
    val available = w.techAvailable(t)
    val cost = w.techCost(t)
    GamePanel(Modifier.fillMaxWidth().padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon3D(techIcon(w, t), 56.dp, grey = !available && !done)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                GameText(t.name, size = 17.sp, weight = FontWeight.Bold)
                GameText(t.description, size = 14.sp, color = Ui.InkSoft, lineHeight = 19.sp)
            }
            if (!done) {
                val wish = com.scrollrevise.app.game.Wishlist.techWish(w, t)
                WishButton(com.scrollrevise.app.game.Wishlist.has(session.game, wish)) { session.toggleWish(wish) }
                Spacer(Modifier.width(6.dp))
            }
            RoundButton("✕", size = 36.dp, onClick = onClose)
        }
        Spacer(Modifier.height(10.dp))
        when {
            done -> GameText("Researched ✓", size = 16.sp, weight = FontWeight.SemiBold, color = Ui.Good)
            !available -> GameText(
                "Needs " + t.requires.filter { it !in w.state.techs }.joinToString(" and ") { id -> w.def.techs.firstOrNull { it.id == id }?.name ?: id },
                size = 15.sp, color = Ui.Warn,
            )
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { CostRow(session, cost) }
                TechButton("Research", Modifier.weight(1f), colour = Ui.Violet, icon = R.drawable.icon_research, height = 48.dp,
                    enabled = w.canAfford(cost)) { session.act(w.research(t)) }
            }
        }
    }
}

/** A finished world's network research: each line, its level, and the next level's price. */
@Composable
private fun NetworkView(session: GameSession, lines: List<SystemUpgrade>) {
    session.watch()
    val engine = session.engine
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GameText("These help every world, and finish this one off.", size = 14.sp, color = Ui.InkSoft)
        for (u in lines) {
            val level = engine.upgradeLevel(u)
            val cost = engine.systemCost(u)
            GameCard(accent = researchColor(u.research)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon3D(researchIcon(u.research), 44.dp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        GameText(u.name, size = 17.sp, weight = FontWeight.Bold)
                        GameText(u.description, size = 13.sp, color = Ui.InkSoft, lineHeight = 17.sp, maxLines = 2)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (i in 1..u.maxLevel) Box(Modifier.size(width = 14.dp, height = 8.dp).background(
                            if (i <= level) researchColor(u.research) else Color(0x22FFFFFF), cut(2.dp)))
                    }
                    if (cost != null) {
                        IconAmount(researchIcon(u.research), fmt(cost.amount), session.game.research.getValue(u.research) >= cost.amount, size = 22.dp,
                            colour = researchColor(u.research))
                        Spacer(Modifier.width(8.dp))
                        TechButton(if (level == 0) "Buy" else "Upgrade", Modifier.width(110.dp), colour = Ui.Violet, height = 42.dp,
                            enabled = session.game.research.getValue(u.research) >= cost.amount) { session.act(engine.buySystem(u)) }
                    } else {
                        GameText("Complete ✓", size = 14.sp, color = Ui.Good, weight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
