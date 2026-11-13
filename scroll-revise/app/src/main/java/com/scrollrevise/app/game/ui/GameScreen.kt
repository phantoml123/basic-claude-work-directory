package com.scrollrevise.app.game.ui

import android.view.SurfaceView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.scrollrevise.app.AppGraph
import com.scrollrevise.app.ai.ModelStore
import com.scrollrevise.app.data.Card
import com.scrollrevise.app.data.CardProgress
import com.scrollrevise.app.data.InfoCard
import com.scrollrevise.app.data.QuestionCard
import com.scrollrevise.app.game.BuildingType
import com.scrollrevise.app.game.Cost
import com.scrollrevise.app.game.Daylight
import com.scrollrevise.app.game.GameEngine
import com.scrollrevise.app.game.GameSession
import com.scrollrevise.app.game.MoonData
import com.scrollrevise.app.game.Placed
import com.scrollrevise.app.game.Res
import com.scrollrevise.app.game.Research
import com.scrollrevise.app.game.Tech
import com.scrollrevise.app.game.render.MoonRenderer
import com.scrollrevise.app.ui.CardScreen
import com.scrollrevise.app.ui.Palette
import com.scrollrevise.app.ui.subjectShortName
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// ---- look ----

private val Glass = Color(0xD9101219)
private val GlassLine = Color(0x33FFFFFF)

fun researchColor(r: Research) = when (r) {
    Research.BITS -> Color(0xFF5CE1F0)
    Research.SPARKS -> Color(0xFFFFC15C)
    Research.PROOFS -> Color(0xFFB79CFF)
}

private fun resColor(r: Res) = when (r) {
    Res.REGOLITH -> Color(0xFFA9A6A0)
    Res.ICE -> Color(0xFFBFE9FF)
    Res.WATER -> Color(0xFF4FB0FF)
    Res.METAL -> Color(0xFFC9D1DC)
    Res.HELIUM3 -> Color(0xFFFF9EDB)
}

private fun fmt(x: Double): String = when {
    x < 10 -> String.format(java.util.Locale.UK, "%.1f", x).removeSuffix(".0")
    x < 10_000 -> x.toInt().toString()
    x < 1_000_000 -> String.format(java.util.Locale.UK, "%.1fk", x / 1000)
    else -> String.format(java.util.Locale.UK, "%.1fM", x / 1_000_000)
}

/** Bits are cyan data cubes, Sparks golden energy orbs, Proofs violet crystals. */
@Composable
fun ResearchIcon(r: Research, size: Dp = 18.dp) {
    val c = researchColor(r)
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        when (r) {
            Research.BITS -> {
                val top = Path().apply { moveTo(w / 2, 0f); lineTo(w, h * 0.25f); lineTo(w / 2, h * 0.5f); lineTo(0f, h * 0.25f); close() }
                val left = Path().apply { moveTo(0f, h * 0.25f); lineTo(w / 2, h * 0.5f); lineTo(w / 2, h); lineTo(0f, h * 0.75f); close() }
                val right = Path().apply { moveTo(w, h * 0.25f); lineTo(w / 2, h * 0.5f); lineTo(w / 2, h); lineTo(w, h * 0.75f); close() }
                drawPath(top, c.copy(alpha = 1f).lighten(0.35f))
                drawPath(left, c)
                drawPath(right, c.darken(0.25f))
            }
            Research.SPARKS -> {
                drawCircle(Brush.radialGradient(listOf(Color.White, c, c.darken(0.3f)), center = Offset(w * 0.4f, h * 0.38f), radius = w * 0.55f),
                    radius = w * 0.42f)
                drawCircle(c.copy(alpha = 0.35f), radius = w * 0.5f)
            }
            Research.PROOFS -> {
                val gem = Path().apply { moveTo(w / 2, 0f); lineTo(w * 0.92f, h * 0.38f); lineTo(w / 2, h); lineTo(w * 0.08f, h * 0.38f); close() }
                val facet = Path().apply { moveTo(w / 2, 0f); lineTo(w * 0.92f, h * 0.38f); lineTo(w / 2, h * 0.5f); lineTo(w * 0.08f, h * 0.38f); close() }
                drawPath(gem, c.darken(0.15f))
                drawPath(facet, c.lighten(0.3f))
            }
        }
    }
}

private fun Color.lighten(f: Float) = Color(red + (1 - red) * f, green + (1 - green) * f, blue + (1 - blue) * f, alpha)
private fun Color.darken(f: Float) = Color(red * (1 - f), green * (1 - f), blue * (1 - f), alpha)

@Composable
private fun Dot(color: Color, size: Dp = 10.dp) = Box(Modifier.size(size).background(color, CircleShape))

@Composable
private fun Chip(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(
        modifier
            .background(Glass, RoundedCornerShape(12.dp))
            .border(1.dp, GlassLine, RoundedCornerShape(12.dp))
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

// ---- state ----

private sealed class Mode {
    data object Idle : Mode()
    data class Placing(val type: String) : Mode()
    data class Moving(val id: Int) : Mode()
}

private enum class Sheet { BUILD, RESEARCH }

/** The moon base screen: the 3D view with the game's controls on top. */
@Composable
fun GameScreen(
    session: GameSession,
    graph: AppGraph,
    createRenderer: (SurfaceView, (Pair<Int, Int>?) -> Unit) -> MoonRenderer,
    renderer: () -> MoonRenderer?,
    onClose: () -> Unit,
) {
    @Suppress("UNUSED_VARIABLE") val version = session.version // redraw as the base changes
    val state = session.state
    val engine = session.engine
    var mode by remember { mutableStateOf<Mode>(Mode.Idle) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var buildAt by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var studying by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    // Run the base ten times a second while the screen is showing, and keep the 3D view in step.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = System.nanoTime()
            while (true) {
                delay(100)
                val now = System.nanoTime()
                session.tick(((now - last) / 1e9).coerceAtMost(1.0))
                last = now
                renderer()?.let {
                    it.setDayTime(state.dayTime)
                    it.sync(state)
                }
            }
        }
    }
    // Save every half a minute as well as when you leave.
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            session.save()
        }
    }
    LaunchedEffect(selected) { renderer()?.select(selected) }
    LaunchedEffect(mode) { renderer()?.placing = mode !is Mode.Idle }

    val onTap = rememberUpdatedState { tile: Pair<Int, Int>? ->
        val inside = tile != null && engine.inGrid(tile.first, tile.second)
        when (val m = mode) {
            is Mode.Placing -> {
                if (tile == null || !inside || engine.buildingAt(tile.first, tile.second) != null) {
                    session.toast("Tap an empty tile inside your base.")
                } else {
                    val result = engine.build(m.type, tile.first, tile.second)
                    session.act(result)
                    if (result == null) {
                        mode = Mode.Idle
                        selected = tile
                        renderer()?.sync(state)
                    }
                }
            }
            is Mode.Moving -> {
                val p = state.buildings.firstOrNull { it.id == m.id }
                if (p == null || tile == null || !inside) {
                    session.toast("Tap an empty tile inside your base.")
                } else {
                    val result = engine.move(p, tile.first, tile.second)
                    session.act(result)
                    if (result == null) {
                        mode = Mode.Idle
                        selected = tile
                    }
                }
            }
            Mode.Idle -> selected = if (inside) tile else null
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx -> SurfaceView(ctx).also { sv -> createRenderer(sv) { t -> onTap.value(t) } } },
            modifier = Modifier.fillMaxSize(),
        )

        TopHud(session, onClose)
        Toasts(session, Modifier.align(Alignment.TopCenter).padding(top = 130.dp))

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            hint(session, graph)?.let { Hint(it) }
            when (val m = mode) {
                is Mode.Placing -> Banner("Tap an empty tile to build the ${MoonData.building(m.type).name}.") { mode = Mode.Idle }
                is Mode.Moving -> Banner("Tap an empty tile to move it there.") { mode = Mode.Idle }
                Mode.Idle -> selected?.let { tile ->
                    val p = engine.buildingAt(tile.first, tile.second)
                    if (p != null) {
                        BuildingPanel(session, p, onMove = { mode = Mode.Moving(p.id) }, onClose = { selected = null })
                    } else {
                        EmptyTilePanel(onBuild = { buildAt = tile; sheet = Sheet.BUILD }, onClose = { selected = null })
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { studying = true; selected = null; mode = Mode.Idle },
                    modifier = Modifier.weight(1.6f).heightIn(min = 56.dp),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Text("Study", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Research.entries.forEach { ResearchIcon(it, 14.dp); Spacer(Modifier.width(2.dp)) }
                }
                GlassButton("Build", Modifier.weight(1f)) { buildAt = null; sheet = Sheet.BUILD }
                GlassButton("Research", Modifier.weight(1.15f)) { sheet = Sheet.RESEARCH }
            }
        }

        when (sheet) {
            Sheet.BUILD -> BuildSheet(session, buildAt, onClose = { sheet = null }) { type ->
                sheet = null
                val at = buildAt
                if (at != null) {
                    val result = engine.build(type.id, at.first, at.second)
                    session.act(result)
                    if (result == null) renderer()?.sync(state)
                } else {
                    mode = Mode.Placing(type.id)
                    selected = null
                }
            }
            Sheet.RESEARCH -> ResearchSheet(session, onClose = { sheet = null })
            null -> {}
        }

        if (studying) StudyPanel(session, graph, onClose = { studying = false })

        session.welcome?.let { text ->
            AlertDialog(
                onDismissRequest = { session.welcome = null },
                title = { Text("Welcome back") },
                text = { Text(text) },
                confirmButton = { TextButton(onClick = { session.welcome = null }) { Text("OK") } },
            )
        }
    }
}

@Composable
private fun GlassButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 56.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Glass, contentColor = Palette.Text),
    ) { Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}

// ---- top of the screen ----

@Composable
private fun TopHud(session: GameSession, onClose: () -> Unit) {
    val state = session.state
    val engine = session.engine
    val rates = engine.rates
    val now = System.currentTimeMillis()
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(Modifier.clickable(onClick = onClose)) { Text("‹ Home", color = Palette.Text, fontSize = 13.sp) }
            for (r in Research.entries) {
                Chip {
                    ResearchIcon(r, 16.dp)
                    Spacer(Modifier.width(5.dp))
                    Text(fmt(state.research.getValue(r)), color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.weight(1f))
            val night = Daylight.isNight(state.dayTime)
            Chip { Text(if (night) "☾ Night" else "☀ Day", color = if (night) Color(0xFFAFC4FF) else Color(0xFFFFE08A), fontSize = 12.sp) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val cap = engine.storageCap()
            for (r in Res.entries) {
                val amount = state.resources.getValue(r)
                if (r != Res.REGOLITH && amount < 0.5 && (rates.perSecond[r] ?: 0.0) == 0.0) continue
                Chip {
                    Dot(resColor(r))
                    Spacer(Modifier.width(5.dp))
                    Text("${fmt(amount)}", color = if (amount >= cap - 0.5) Palette.Partial else Palette.Text, fontSize = 13.sp)
                    val rate = rates.perSecond[r] ?: 0.0
                    if (rate > 0.01) Text(" +${fmt(rate)}/s", color = Palette.TextMuted, fontSize = 11.sp)
                }
            }
            Chip {
                val ok = rates.powered >= 0.999
                Text("⚡", color = if (ok) Color(0xFFFFD166) else Palette.Wrong, fontSize = 13.sp)
                Spacer(Modifier.width(3.dp))
                Text("${fmt(rates.powerMade)}/${fmt(rates.powerUsed)}", color = if (ok) Palette.Text else Palette.Wrong, fontSize = 13.sp)
                Spacer(Modifier.width(5.dp))
                val frac = (state.battery / engine.batteryCap()).toFloat().coerceIn(0f, 1f)
                Box(Modifier.size(width = 26.dp, height = 9.dp).background(Color(0x33FFFFFF), RoundedCornerShape(3.dp))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(Color(0xFFFFC15C), RoundedCornerShape(3.dp)))
                }
            }
        }
        if (engine.overclocked(now)) {
            val left = ((state.overclockUntil - now) / 1000).toInt()
            Chip {
                Text("Overclock ×1.5", color = Palette.Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("  ${left / 60}:${(left % 60).toString().padStart(2, '0')}", color = Palette.TextMuted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun Toasts(session: GameSession, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (t in session.toasts.toList()) {
            key(t.id) {
                LaunchedEffect(t.id) {
                    delay(2600)
                    session.toasts.remove(t)
                }
                Chip {
                    t.research?.let { ResearchIcon(it, 16.dp); Spacer(Modifier.width(6.dp)) }
                    Text(t.text, color = t.research?.let(::researchColor) ?: Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun hint(session: GameSession, graph: AppGraph): String? {
    val s = session.state
    val waiting = graph.gameInbox.total()
    return when {
        s.earned.values.sum() == 0.0 ->
            "Tap Study and answer questions to earn research: Computer Science earns Bits, Physics earns Sparks and Maths earns Proofs."
        s.techs.isEmpty() -> "Open Research to unlock your first building."
        s.buildings.size == 1 -> "Tap Build (or tap an empty tile) to put up your first building."
        !session.hasDish && waiting > 0 -> "$waiting research from Shorts is waiting. Research Comms Link and build a Comms Dish to collect it."
        else -> null
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text, color = Palette.Text, fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().background(Glass, RoundedCornerShape(14.dp)).padding(10.dp),
    )
}

@Composable
private fun Banner(text: String, onCancel: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Glass, RoundedCornerShape(14.dp)).border(1.dp, Palette.Accent, RoundedCornerShape(14.dp))
            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = Palette.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
        TextButton(onClick = onCancel) { Text("Cancel") }
    }
}

// ---- costs ----

@Composable
private fun CostRow(session: GameSession, cost: Cost) {
    val st = session.state
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        cost.research?.let { r ->
            val enough = st.research.getValue(r) >= cost.amount - 1e-9
            Row(verticalAlignment = Alignment.CenterVertically) {
                ResearchIcon(r, 15.dp)
                Spacer(Modifier.width(3.dp))
                Text(fmt(cost.amount), color = if (enough) researchColor(r) else Palette.Wrong, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        for ((r, n) in cost.resources) {
            val enough = st.resources.getValue(r) >= n - 1e-9
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(resColor(r), 9.dp)
                Spacer(Modifier.width(3.dp))
                Text("${fmt(n)} ${r.label}", color = if (enough) Palette.Text else Palette.Wrong, fontSize = 13.sp)
            }
        }
    }
}

// ---- panels ----

@Composable
private fun PanelBox(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Glass, RoundedCornerShape(18.dp)).border(1.dp, GlassLine, RoundedCornerShape(18.dp)).padding(14.dp),
    ) { content() }
}

@Composable
private fun EmptyTilePanel(onBuild: () -> Unit, onClose: () -> Unit) {
    PanelBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Empty tile", color = Palette.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("Close", color = Palette.TextMuted) }
            Button(onClick = onBuild, shape = RoundedCornerShape(12.dp)) { Text("Build here") }
        }
    }
}

private fun describeRates(engine: GameEngine, p: Placed): String {
    val t = MoonData.building(p.type)
    val f = BuildingType.levelFactor(p.level)
    val parts = mutableListOf<String>()
    t.produces.forEach { (r, n) -> parts += "+${fmt(n * f)} ${r.label}/s" }
    t.consumes.forEach { (r, n) -> parts += "−${fmt(n * f)} ${r.label}/s" }
    if (t.power > 0) parts += "+${fmt(t.power * f)} power" + if (t.solar) " in daylight" else ""
    if (t.power < 0) parts += "uses ${fmt(-t.power * f)} power"
    if (t.batteryCapacity > 0) parts += "stores ${fmt(t.batteryCapacity * f)} power"
    if (t.storage > 0) parts += "+${fmt(t.storage * f)} storage"
    if (t.researchBonus > 0) parts += "+${(t.researchBonus * p.level * 100).roundToInt()}% research"
    return parts.joinToString(" · ")
}

@Composable
private fun BuildingPanel(session: GameSession, p: Placed, onMove: () -> Unit, onClose: () -> Unit) {
    val engine = session.engine
    val t = MoonData.building(p.type)
    var confirmRemove by remember { mutableStateOf(false) }
    PanelBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t.name, color = Palette.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text("Level ${p.level}" + if (p.level >= t.maxLevel) " (max)" else "", color = Palette.TextMuted, fontSize = 13.sp,
                modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("Close", color = Palette.TextMuted) }
        }
        Text(t.description, color = Palette.TextMuted, fontSize = 13.sp, lineHeight = 18.sp)
        Spacer(Modifier.height(4.dp))
        Text(describeRates(engine, p), color = Palette.Text, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        val cost = engine.upgradeCost(p)
        if (cost != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Upgrade to level ${p.level + 1}", color = Palette.TextMuted, fontSize = 12.sp)
                    CostRow(session, cost)
                }
                Button(onClick = { session.act(engine.upgrade(p)) }, enabled = engine.canAfford(cost), shape = RoundedCornerShape(12.dp)) {
                    Text("Upgrade")
                }
            }
        }
        if (p.type != "lander") {
            Row {
                TextButton(onClick = onMove) { Text("Move") }
                TextButton(onClick = { confirmRemove = true }) { Text("Remove", color = Palette.Wrong) }
            }
        }
    }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Remove the ${t.name}?") },
            text = { Text("You get half its resources back, but not the research.") },
            confirmButton = {
                TextButton(onClick = { session.act(engine.demolish(p)); confirmRemove = false; onClose() }) { Text("Remove", color = Palette.Wrong) }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } },
        )
    }
}

// ---- sheets ----

@Composable
private fun SheetFrame(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onClose)) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.78f)
                .background(Color(0xF2111319), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clickable(enabled = false) {}
                .navigationBarsPadding()
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("Close") }
            }
            content()
        }
    }
}

@Composable
private fun BuildSheet(session: GameSession, at: Pair<Int, Int>?, onClose: () -> Unit, onPick: (BuildingType) -> Unit) {
    val engine = session.engine
    val types = MoonData.buildings.filter { it.id != "lander" }
    SheetFrame(if (at == null) "Build" else "Build on this tile", onClose) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(types, key = { it.id }) { t ->
                val unlocked = engine.isUnlocked(t)
                val tech = MoonData.techs.firstOrNull { it.unlocksBuilding == t.id }
                val cost = engine.buildCost(t)
                val affordable = engine.canAfford(cost)
                val count = session.state.buildings.count { it.type == t.id }
                Column(
                    Modifier.fillMaxWidth().background(Color(0xFF1B1E26), RoundedCornerShape(16.dp))
                        .clickable(enabled = unlocked && affordable) { onPick(t) }
                        .padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        t.cost.research?.let { ResearchIcon(it, 18.dp) }
                        Spacer(Modifier.width(8.dp))
                        Text(t.name, color = if (unlocked) Palette.Text else Palette.TextMuted, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f))
                        if (count > 0) Text("You have $count", color = Palette.TextMuted, fontSize = 12.sp)
                    }
                    Text(t.description, color = Palette.TextMuted, fontSize = 13.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(6.dp))
                    if (!unlocked) {
                        Text("Unlock it in Research: ${tech?.name ?: "?"}", color = Palette.Partial, fontSize = 13.sp)
                    } else {
                        CostRow(session, cost)
                    }
                }
            }
        }
    }
}

@Composable
private fun ResearchSheet(session: GameSession, onClose: () -> Unit) {
    val engine = session.engine
    val techs = MoonData.techs.sortedWith(
        compareBy<Tech>({ if (it.id in session.state.techs) 2 else if (engine.techAvailable(it)) 0 else 1 }, { it.cost.amount }),
    )
    SheetFrame("Research", onClose) {
        Text(
            "Each research costs one kind: Bits from Computer Science, Sparks from Physics, Proofs from Maths.",
            color = Palette.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp),
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(techs, key = { it.id }) { t ->
                val done = t.id in session.state.techs
                val available = engine.techAvailable(t)
                Column(Modifier.fillMaxWidth().background(Color(0xFF1B1E26), RoundedCornerShape(16.dp)).padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        t.cost.research?.let { ResearchIcon(it, 18.dp) }
                        Spacer(Modifier.width(8.dp))
                        Text(t.name, color = if (done) Palette.TextMuted else Palette.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f))
                        if (done) Text("Done ✓", color = Palette.Accent, fontSize = 13.sp)
                    }
                    Text(t.description, color = Palette.TextMuted, fontSize = 13.sp)
                    if (!done) {
                        Spacer(Modifier.height(6.dp))
                        if (available) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) { CostRow(session, t.cost) }
                                Button(onClick = { session.act(engine.research(t)) }, enabled = engine.canAfford(t.cost),
                                    shape = RoundedCornerShape(12.dp)) { Text("Research") }
                            }
                        } else {
                            Text("Needs: " + t.requires.filter { it !in session.state.techs }.joinToString { MoonData.tech(it).name },
                                color = Palette.Partial, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

// ---- studying ----

/**
 * Questions without end: answer them to earn research. Uses the same cards, spaced repetition and
 * marking as the Shorts cards, so revision here counts there too (and the time counts towards
 * your daily revision time).
 */
@Composable
private fun StudyPanel(session: GameSession, graph: AppGraph, onClose: () -> Unit) {
    val context = LocalContext.current
    var subject by remember { mutableStateOf<String?>(null) }
    var card by remember { mutableStateOf<Card?>(null) }
    var before by remember { mutableStateOf(CardProgress()) }
    var paid by remember { mutableIntStateOf(0) }
    var serial by remember { mutableIntStateOf(0) }
    val subjects = remember { graph.activePacks().map { it.subject }.distinct() }

    fun next() {
        val c = graph.pickCard(subject = subject)
        before = c?.let { graph.progress[it.id] } ?: CardProgress()
        paid = 0
        card = c
        serial++
        if (c is InfoCard) session.rewardFact(c)
    }
    LaunchedEffect(subject) { next() }
    LaunchedEffect(serial) { card?.let { graph.clock.start(graph.subjectOf(it)) } }
    DisposableEffect(Unit) {
        onDispose {
            graph.clock.stop()
            graph.background.launch { graph.ai.release() }
        }
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (r in Research.entries) {
                Chip {
                    ResearchIcon(r, 15.dp)
                    Spacer(Modifier.width(4.dp))
                    Text(fmt(session.state.research.getValue(r)), color = Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.weight(1f))
            Chip(Modifier.clickable(onClick = onClose)) { Text("Back to base", color = Palette.Text, fontSize = 13.sp) }
        }
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SubjectChip("Mixed", null, subject == null) { subject = null }
            for (s in subjects) {
                val r = Research.forSubject(s)
                SubjectChip(subjectShortName(s), r, subject == s) { subject = s }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val c = card
            if (c == null) {
                Text("No cards to study: tick some topics on the home screen.", color = Palette.TextMuted,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp))
            } else {
                key(serial) {
                    val pack = graph.packFor(c)
                    val ai = graph.ai.takeIf { graph.settings.aiMarking && ModelStore.isReady(context) }
                    CardScreen(
                        card = c,
                        subject = pack?.subject.orEmpty(),
                        section = pack?.name.orEmpty(),
                        relatedInfo = (c as? QuestionCard)?.infoId?.let(graph::findCard) as? InfoCard,
                        backPresses = 0,
                        doneLabel = "Next",
                        onAnswered = { q, correct ->
                            if (!q.isWritten) session.rewardAnswer(q, before, correct)
                            graph.recordAnswer(q, correct)
                        },
                        onRegrade = { q, correct -> graph.regrade(q, correct) },
                        onMarks = { q, marks -> paid = session.rewardMarks(q, before, marks, paid) },
                        aiMark = ai?.let { it::mark },
                        aiWarmUp = ai?.let { it::warmUp },
                        onDone = ::next,
                        systemInsets = false,
                    )
                }
            }
        }
    }
    Toasts(session, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 100.dp))
    }
}

@Composable
private fun SubjectChip(label: String, r: Research?, on: Boolean, onClick: () -> Unit) {
    val accent = r?.let(::researchColor) ?: Palette.Accent
    Row(
        Modifier
            .background(if (on) accent.copy(alpha = 0.22f) else Color(0xFF16181E), RoundedCornerShape(20.dp))
            .border(1.dp, if (on) accent else GlassLine, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        r?.let { ResearchIcon(it, 13.dp); Spacer(Modifier.width(5.dp)) }
        Text(label, color = if (on) Palette.Text else Palette.TextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
