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
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlin.math.max
import kotlin.math.roundToInt

private val NODE_W = 160.dp
private val NODE_H = 88.dp
private val COL = 206.dp
private val ROW = 102.dp
private val MARGIN = 24.dp

/** Where each tech sits: its column (how deep in the tree) and row. */
private class TreeLayout(val at: Map<String, Pair<Int, Int>>, val cols: Int, val rows: Int)

/**
 * Lay the tree out left to right: a tech's column is one more than its deepest prerequisite's, and in each column techs
 * sit as close to the middle of their prerequisites as they can, so the lines run mostly straight.
 */
private fun layout(techs: List<Tech>): TreeLayout {
    val byId = techs.associateBy { it.id }
    val depth = HashMap<String, Int>()
    fun d(t: Tech): Int = depth.getOrPut(t.id) { t.requires.mapNotNull { byId[it] }.maxOfOrNull { d(it) + 1 } ?: 0 }
    techs.forEach { d(it) }
    val row = HashMap<String, Int>()
    val columns = techs.groupBy { depth.getValue(it.id) }.toSortedMap()
    for ((c, list) in columns) {
        fun target(t: Tech) = t.requires.mapNotNull { row[it] }.takeIf { it.isNotEmpty() }?.average()
        val ordered = if (c == 0) list else list.sortedBy { target(it) ?: 0.0 }
        var next = 0
        for (t in ordered) {
            val r = max(next, (target(t) ?: next.toDouble()).roundToInt())
            row[t.id] = r
            next = r + 1
        }
    }
    return TreeLayout(techs.associate { it.id to (depth.getValue(it.id) to row.getValue(it.id)) },
        (depth.values.maxOrNull() ?: 0) + 1, (row.values.maxOrNull() ?: 0) + 1)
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
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF151A30), Color(0xFF0B0E1C))))) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                WorldIcon(w.def.id, 40.dp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    GameText("Research · ${w.def.name}", size = 21.sp, weight = FontWeight.Bold, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GameBar(w.completion(), worldColor(w.def.id), Modifier.width(90.dp))
                        GameText("  ${(w.completion() * 100).toInt()}% complete", size = 13.sp, color = Ui.InkSoft)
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

@Composable
private fun TabPill(text: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.background(if (on) Ui.Violet else Ui.Card, shape).border(1.5.dp, if (on) Ui.Shine else Ui.Edge, shape)
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 7.dp),
    ) { GameText(text, size = 15.sp, weight = FontWeight.SemiBold, color = if (on) Color.White else Ui.InkSoft) }
}

@Composable
private fun TreeView(session: GameSession, picked: String?, onPick: (String) -> Unit) {
    val w = session.world
    val techs = w.def.techs
    val tree = remember(w.def.id) { layout(techs) }
    val density = LocalDensity.current
    val colPx = with(density) { COL.toPx() }
    val rowPx = with(density) { ROW.toPx() }
    val nodeW = with(density) { NODE_W.toPx() }
    val nodeH = with(density) { NODE_H.toPx() }
    val margin = with(density) { MARGIN.toPx() }
    val contentW = margin * 2 + (tree.cols - 1) * colPx + nodeW
    val contentH = margin * 2 + (tree.rows - 1) * rowPx + nodeH
    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember(w.def.id) { mutableStateOf(Offset.Zero) }
    var view by remember { mutableStateOf(IntSize.Zero) }
    val glow by rememberInfiniteTransition(label = "glow").animateFloat(0.45f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "g")

    fun clamp(p: Offset, s: Float): Offset {
        val minX = (view.width - contentW * s).coerceAtMost(0f)
        val minY = (view.height - contentH * s).coerceAtMost(0f)
        return Offset(p.x.coerceIn(minX, 0f), p.y.coerceIn(minY, 0f))
    }
    Box(
        Modifier.fillMaxSize().clipToBounds().onSizeChanged { view = it }
            .pointerInput(w.def.id) {
                detectTransformGestures { centroid, delta, zoom, _ ->
                    val s = (scale * zoom).coerceIn(0.45f, 1.6f)
                    // Zoom about the fingers.
                    val p = centroid - (centroid - pan) * (s / scale) + delta
                    scale = s
                    pan = clamp(p, s)
                }
            },
    ) {
        Box(
            Modifier.graphicsLayer {
                translationX = pan.x
                translationY = pan.y
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }.size(with(density) { contentW.toDp() }, with(density) { contentH.toDp() }),
        ) {
            // The lines: from each prerequisite to what it leads to, lit once the prerequisite is done.
            Canvas(Modifier.fillMaxSize()) {
                for (t in techs) {
                    val (c, r) = tree.at.getValue(t.id)
                    val end = Offset(margin + c * colPx, margin + r * rowPx + nodeH / 2)
                    for (req in t.requires) {
                        val (pc, pr) = tree.at[req] ?: continue
                        val start = Offset(margin + pc * colPx + nodeW, margin + pr * rowPx + nodeH / 2)
                        val mid = (start.x + end.x) / 2
                        val path = Path().apply {
                            moveTo(start.x, start.y)
                            cubicTo(mid, start.y, mid, end.y, end.x, end.y)
                        }
                        val done = req in w.state.techs
                        val colour = if (done) researchColor(w.techCost(t).research ?: com.scrollrevise.app.game.Research.BITS).copy(alpha = 0.85f)
                        else Color(0x40FFFFFF)
                        drawPath(path, colour, style = Stroke(width = if (done) 5f else 3f))
                    }
                }
            }
            for (t in techs) {
                val (c, r) = tree.at.getValue(t.id)
                TechNode(session, t, picked == t.id, glow, Modifier.offset(
                    with(density) { (margin + c * colPx).toDp() }, with(density) { (margin + r * rowPx).toDp() },
                )) { onPick(t.id) }
            }
        }
    }
}

@Composable
private fun TechNode(session: GameSession, t: Tech, picked: Boolean, glow: Float, modifier: Modifier, onClick: () -> Unit) {
    val w = session.world
    val done = t.id in w.state.techs
    val available = w.techAvailable(t)
    val cost = w.techCost(t)
    val affordable = available && w.canAfford(cost)
    val colour = researchColor(cost.research ?: com.scrollrevise.app.game.Research.BITS)
    val great = t.unlocksBuilding == w.def.capstone
    val shape = RoundedCornerShape(18.dp)
    val bg = when {
        done -> Brush.verticalGradient(listOf(colour.copy(alpha = 0.42f), colour.copy(alpha = 0.18f)))
        available -> Brush.verticalGradient(listOf(Ui.Card.lighten(0.08f), Ui.CardDeep))
        else -> Brush.verticalGradient(listOf(Ui.CardDeep, Color(0xFF12162A)))
    }
    val border = when {
        picked -> Color.White
        affordable -> colour.copy(alpha = glow)
        great -> Color(0xFFFFC857)
        available -> colour.copy(alpha = 0.55f)
        done -> colour.copy(alpha = 0.7f)
        else -> Ui.Edge
    }
    Row(
        modifier.size(NODE_W, NODE_H).background(bg, shape).border(if (affordable || picked) 2.5.dp else 1.5.dp, border, shape)
            .clickable(onClick = onClick).padding(8.dp).alpha(if (available || done) 1f else 0.55f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            Icon3D(techIcon(w, t), 50.dp, grey = !available && !done)
            if (done) Box(Modifier.size(20.dp).background(Ui.Good, CircleShape), contentAlignment = Alignment.Center) {
                GameText("✓", size = 13.sp, weight = FontWeight.Bold, color = Color(0xFF0B2A17))
            }
        }
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            GameText(t.name, size = 13.sp, weight = FontWeight.SemiBold, maxLines = 2, lineHeight = 15.sp)
            Spacer(Modifier.height(3.dp))
            if (!done) cost.research?.let { r ->
                IconAmount(researchIcon(r), fmt(cost.amount), session.game.research.getValue(r) >= cost.amount - 1e-9, size = 18.dp,
                    textSize = 13.sp, colour = researchColor(r))
            }
        }
    }
}

/** The tech you've tapped: what it does, what it costs, and the button to research it. */
@Composable
private fun TechDetail(session: GameSession, t: Tech, onClose: () -> Unit) {
    val w = session.world
    val done = t.id in w.state.techs
    val available = w.techAvailable(t)
    val cost = w.techCost(t)
    GamePanel(Modifier.fillMaxWidth().padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon3D(techIcon(w, t), 60.dp, grey = !available && !done)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                GameText(t.name, size = 19.sp, weight = FontWeight.Bold, maxLines = 2)
                GameText(t.description, size = 14.sp, color = Ui.InkSoft, lineHeight = 19.sp, maxLines = 4)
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
                CandyButton("Research", Modifier.width(170.dp), colour = Ui.Violet, icon = R.drawable.icon_research, height = 50.dp,
                    enabled = w.canAfford(cost)) { session.act(w.research(t)) }
            }
        }
    }
}

/** A finished world's network research: each line, its level, and the next level's price. */
@Composable
private fun NetworkView(session: GameSession, lines: List<SystemUpgrade>) {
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
                        for (i in 1..u.maxLevel) Box(Modifier.size(14.dp).background(
                            if (i <= level) researchColor(u.research) else Color(0x33FFFFFF), CircleShape))
                    }
                    if (cost != null) {
                        IconAmount(researchIcon(u.research), fmt(cost.amount), session.game.research.getValue(u.research) >= cost.amount, size = 22.dp,
                            colour = researchColor(u.research))
                        Spacer(Modifier.width(8.dp))
                        CandyButton(if (level == 0) "Buy" else "Up", Modifier.width(92.dp), colour = Ui.Violet, height = 42.dp,
                            enabled = session.game.research.getValue(u.research) >= cost.amount) { session.act(engine.buySystem(u)) }
                    } else {
                        GameText("Complete ✓", size = 14.sp, color = Ui.Good, weight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
