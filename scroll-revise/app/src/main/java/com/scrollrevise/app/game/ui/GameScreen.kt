package com.scrollrevise.app.game.ui

import android.view.SurfaceView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.scrollrevise.app.AppGraph
import com.scrollrevise.app.R
import com.scrollrevise.app.game.Cost
import com.scrollrevise.app.game.Footprint
import com.scrollrevise.app.game.GameSession
import com.scrollrevise.app.game.MoonData
import com.scrollrevise.app.game.Res
import com.scrollrevise.app.game.Research
import com.scrollrevise.app.game.WorldEngine
import com.scrollrevise.app.game.render.WorldRenderer
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// ---- look (shared by the game's screens) ----

internal val Glass = Color(0xEB0D1520)
internal val GlassLine = Color(0x334FD8FF)
internal val CardBg = Color(0xD9142030)

/** Each research's tint: Bits cyan-blue, Sparks amber, Proofs lavender. */
fun researchColor(r: Research) = when (r) {
    Research.BITS -> Color(0xFF5CC8F0)
    Research.SPARKS -> Color(0xFFF2B85C)
    Research.PROOFS -> Color(0xFFAE9CF5)
}

internal fun resColor(r: Res) = when (r) {
    Res.REGOLITH -> Color(0xFFA9A6A0)
    Res.ICE -> Color(0xFFBFE9FF)
    Res.WATER -> Color(0xFF4FB0FF)
    Res.METAL -> Color(0xFFC9D1DC)
    Res.HELIUM3 -> Color(0xFFFF9EDB)
    Res.FUEL -> Color(0xFFFF8A4C)
    Res.COMPONENTS -> Color(0xFFD9B47C)
    Res.TITANIUM -> Color(0xFFA9C4DE)
    Res.LITHIUM -> Color(0xFFE9F0B8)
    Res.PLATINUM -> Color(0xFFE8E6E1)
    Res.CARBON -> Color(0xFF8E97A8)
    Res.SILICON -> Color(0xFF6F8FD6)
    Res.ARGON -> Color(0xFFC8B6FF)
    Res.AXIOMITE -> Color(0xFFD08CFF)
    Res.QUANTIUM -> Color(0xFFFFB347)
    Res.LOGICITE -> Color(0xFF4FD8F0)
}

/** Each world's colour, for its chips and globe. */
internal fun worldColor(id: String) = when (id) {
    "moon" -> Color(0xFFC9CCD3)
    "mercury" -> Color(0xFFD9A066)
    "venus" -> Color(0xFFF0CF84)
    "mars" -> Color(0xFFE0703F)
    "ceres" -> Color(0xFF9FB4D9)
    else -> Color(0xFFE8B98A)
}

internal fun fmt(x: Double): String = when {
    x < 10 -> String.format(java.util.Locale.UK, "%.1f", x).removeSuffix(".0")
    x < 10_000 -> x.toInt().toString()
    x < 1_000_000 -> String.format(java.util.Locale.UK, "%.1fk", x / 1000)
    else -> String.format(java.util.Locale.UK, "%.1fM", x / 1_000_000)
}

/** Seconds as m:ss (or h:mm:ss). */
internal fun clock(seconds: Double): String {
    val s = seconds.coerceAtLeast(0.0).roundToInt()
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = (s % 60).toString().padStart(2, '0')
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$sec" else "$m:$sec"
}

/** Bits, Sparks and Proofs: their 3D icons. */
@Composable
fun ResearchIcon(r: Research, size: Dp = 18.dp) = Icon3D(researchIcon(r), size * 1.35f)

/** A little shaded globe for a world (when there's no picture). */
@Composable
internal fun WorldGlobe(id: String, size: Dp = 18.dp) {
    val c = worldColor(id)
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        drawCircle(Brush.radialGradient(listOf(c.lighten(0.45f), c, c.darken(0.6f)), center = Offset(w * 0.35f, w * 0.32f), radius = w * 0.75f),
            radius = w / 2)
    }
}

internal fun Color.lighten(f: Float) = Color(red + (1 - red) * f, green + (1 - green) * f, blue + (1 - blue) * f, alpha)
internal fun Color.darken(f: Float) = Color(red * (1 - f), green * (1 - f), blue * (1 - f), alpha)

@Composable
internal fun Dot(color: Color, size: Dp = 10.dp) = Box(Modifier.size(size).background(color, CircleShape))

@Composable
internal fun Chip(modifier: Modifier = Modifier, border: Color = GlassLine, content: @Composable () -> Unit) {
    HudPill(modifier, border = border) { Spacer(Modifier.width(6.dp)); content() }
}

/** A small bar, [frac] full. */
@Composable
internal fun Meter(frac: Double, color: Color, width: Dp = 26.dp) = GameBar(frac, color, Modifier.width(width))

/**
 * Redraw the calling composable whenever the game changes. The game lives in plain objects that change in place; with
 * strong skipping (always on in Kotlin 2.4), a composable handed the same session or world as last time is skipped, so
 * it would keep showing old numbers unless it reads the session's version itself.
 */
@Composable
internal fun GameSession.watch(): Int = version

// ---- state ----

internal sealed class Mode {
    data object Idle : Mode()
    /** Choosing where to put a new building; [at] is where its centre would go (metres from the middle). */
    data class Placing(val type: String, val at: Pair<Double, Double>? = null, val angle: Double = 0.0) : Mode()
    data class Moving(val id: Int, val at: Pair<Double, Double>? = null, val angle: Double = 0.0) : Mode()
}

/** A footprint to outline on the ground: [shape] centred at (x, y), turned by [angle]. */
internal data class Mark(val x: Double, val y: Double, val angle: Double, val shape: Footprint)

/** A building shown as a hologram where it would go: its type and level, centred at (x, y), turned by [angle]. */
internal data class Ghost(val type: String, val level: Int, val x: Double, val y: Double, val angle: Double)

/** Each tap of Turn turns a building this far. */
internal const val TURN_STEP = Math.PI / 4

internal enum class Sheet { RESEARCH, WORLDS }

/** A building being dragged out of the build tray: where the finger is (in screen pixels). */
internal data class Drag(val type: String, val at: Offset)

/** The game screen: the 3D view of the world you're on, with the game's controls on top. */
@Composable
fun GameScreen(
    session: GameSession,
    graph: AppGraph,
    createRenderer: (SurfaceView, (Pair<Double, Double>?) -> Unit) -> WorldRenderer,
    renderer: () -> WorldRenderer?,
    onClose: () -> Unit,
) {
    session.watch()
    val world = session.world
    var mode by remember { mutableStateOf<Mode>(Mode.Idle) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var tray by remember { mutableStateOf(false) }
    var buildAt by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    /** How far a building being dragged out of the tray is turned (Turn adds [TURN_STEP]). */
    var angle by remember { mutableDoubleStateOf(0.0) }
    var drag by remember { mutableStateOf<Drag?>(null) }
    var trayTop by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    var studying by remember { mutableStateOf(false) }
    /** The asteroid run being mined (its rocket waiting there), if any. */
    var mining by remember { mutableStateOf<Int?>(null) }
    /** The point on the ground last tapped: a building there is selected, or empty ground offers to build. */
    var selected by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var tip by remember { mutableStateOf<String?>(null) }
    /** A building tapped (not dragged) in the build tray: its details, and saving up for it. */
    var info by remember { mutableStateOf<String?>(null) }
    val density = LocalDensity.current
    val aimAbove = with(density) { 46.dp.toPx() }

    // Run every base ten times a second while the screen is showing, and keep the 3D view in step.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = System.nanoTime()
            while (true) {
                delay(100)
                val now = System.nanoTime()
                session.tick(((now - last) / 1e9).coerceAtMost(1.0))
                last = now
                renderer()?.show(session.world)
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
    // A different world: start fresh.
    LaunchedEffect(world.def.id) {
        mode = Mode.Idle
        selected = null
        renderer()?.show(world)
    }
    LaunchedEffect(tip) {
        if (tip != null) {
            delay(6000)
            tip = null
        }
    }

    /** Where a dragged building's centre would go: the ground under (a little above) the finger. */
    fun dragSpot(d: Drag): Pair<Double, Double>? = renderer()?.groundAt(d.at.x, d.at.y - aimAbove)

    // What the marker outlines: a building's footprint, or where a building would go (red where it can't).
    val d = drag
    val dragAt = d?.let { if (it.at.y < trayTop) dragSpot(it) else null }
    val highlight: Mark? = when {
        d != null -> dragAt?.let { at -> Mark(at.first, at.second, angle, MoonData.building(d.type).shape) }
        else -> when (val m = mode) {
            is Mode.Placing -> m.at?.let { at -> Mark(at.first, at.second, m.angle, MoonData.building(m.type).shape) }
            is Mode.Moving -> m.at?.let { at ->
                world.state.buildings.firstOrNull { it.id == m.id }?.let { p -> Mark(at.first, at.second, m.angle, p.shape) }
            }
            Mode.Idle -> selected?.let { pt ->
                world.buildingAt(pt.first, pt.second)?.let { Mark(it.x, it.y, it.angle, it.shape) }
                    ?: Mark(pt.first, pt.second, 0.0, Footprint.circle(0.3))
            }
        }
    }
    val placementOk = when {
        d != null -> dragAt == null || world.placementProblem(MoonData.building(d.type), dragAt.first, dragAt.second, angle) == null
        else -> when (val m = mode) {
            is Mode.Placing -> m.at == null || world.placementProblem(MoonData.building(m.type), m.at.first, m.at.second, m.angle) == null
            is Mode.Moving -> {
                val p = world.state.buildings.firstOrNull { it.id == m.id }
                m.at == null || p == null || world.placementProblem(MoonData.building(p.type), m.at.first, m.at.second, m.angle, ignore = p) == null
            }
            Mode.Idle -> true
        }
    }
    LaunchedEffect(highlight, placementOk) {
        val h = highlight
        renderer()?.selectionOk(placementOk)
        if (h == null) renderer()?.select(null, null) else renderer()?.select(h.x, h.y, h.angle, h.shape)
    }
    // The building itself, as a hologram of its real model, standing where it would go (red where it can't).
    val ghost: Ghost? = when {
        d != null -> dragAt?.let { at -> Ghost(d.type, 1, at.first, at.second, angle) }
        else -> when (val m = mode) {
            is Mode.Placing -> m.at?.let { at -> Ghost(m.type, 1, at.first, at.second, m.angle) }
            is Mode.Moving -> m.at?.let { at ->
                world.state.buildings.firstOrNull { it.id == m.id }?.let { p -> Ghost(p.type, p.level, at.first, at.second, m.angle) }
            }
            Mode.Idle -> null
        }
    }
    LaunchedEffect(ghost, placementOk) {
        val g = ghost
        if (g == null) renderer()?.ghost(null) else renderer()?.ghost(g.type, g.level, g.x, g.y, g.angle, placementOk)
    }
    LaunchedEffect(mode, tray, d != null) { renderer()?.placing = mode !is Mode.Idle || tray || d != null }
    // Studying covers the whole screen: the 3D view stops drawing meanwhile (nothing moving behind your cards, and
    // less battery), and picks up again when you go back to the base.
    LaunchedEffect(studying, mining) { renderer()?.let { if (studying || mining != null) it.pause() else it.resume() } }

    val onTap = rememberUpdatedState { point: Pair<Double, Double>? ->
        val w = session.world
        val inside = point != null && w.inBase(point.first, point.second)
        when (val m = mode) {
            is Mode.Placing -> if (inside) mode = m.copy(at = point) else session.toast("Tap somewhere inside your base's circle.")
            is Mode.Moving -> if (inside) mode = m.copy(at = point) else session.toast("Tap somewhere inside your base's circle.")
            Mode.Idle -> selected = if (inside) point else null
        }
    }

    fun place(m: Mode.Placing) {
        val at = m.at ?: return
        val result = session.world.build(m.type, at.first, at.second, m.angle)
        session.act(result)
        if (result == null) {
            mode = Mode.Idle
            selected = at
            renderer()?.show(session.world)
        }
    }

    fun moveTo(m: Mode.Moving) {
        val at = m.at ?: return
        val p = session.world.state.buildings.firstOrNull { it.id == m.id } ?: return
        val result = session.world.move(p, at.first, at.second, m.angle)
        session.act(result)
        if (result == null) {
            mode = Mode.Idle
            selected = at
        }
    }

    fun drop(dr: Drag) {
        drag = null
        if (dr.at.y >= trayTop) return // dropped back on the tray: never mind
        val at = dragSpot(dr) ?: return session.toast("Drop it on your base.")
        val problem = session.world.placementProblem(MoonData.building(dr.type), at.first, at.second, angle)
        if (problem != null) return session.toast(problem)
        val result = session.world.build(dr.type, at.first, at.second, angle)
        session.act(result)
        if (result == null) renderer()?.show(session.world)
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx -> SurfaceView(ctx).also { sv -> createRenderer(sv) { t -> onTap.value(t) } } },
            modifier = Modifier.fillMaxSize(),
        )

        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            TopHud(session, onClose, onWorlds = { sheet = Sheet.WORLDS }, onTip = { tip = it }, onMine = { mining = it })
            AnimatedVisibility(tip != null, enter = fadeIn(), exit = fadeOut()) {
                GamePanel(Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth().clickable { tip = null }, corner = 16.dp,
                    padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                    GameText(tip.orEmpty(), size = 14.sp, lineHeight = 19.sp)
                }
            }
        }
        Toasts(session, Modifier.align(Alignment.TopCenter).padding(top = 170.dp))

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!tray) hint(session)?.let { Hint(it) }
            when (val m = mode) {
                is Mode.Placing -> {
                    val t = MoonData.building(m.type)
                    val problem = m.at?.let { session.world.placementProblem(t, it.first, it.second, m.angle) }
                    PlaceBanner(
                        thumb = buildingThumb(t.id),
                        text = when {
                            m.at == null -> "Tap where the ${t.name} should go"
                            problem != null -> problem
                            else -> "Build the ${t.name} here?"
                        },
                        ok = m.at != null && problem == null, okLabel = "Build",
                        canTurn = !t.shape.round, onTurn = { mode = m.copy(angle = m.angle + TURN_STEP) },
                        onOk = { place(m) }, onCancel = { mode = Mode.Idle },
                    )
                }
                is Mode.Moving -> {
                    val p = session.world.state.buildings.firstOrNull { it.id == m.id }
                    val t = p?.let { MoonData.building(it.type) }
                    val problem = if (p == null || t == null || m.at == null) null
                    else session.world.placementProblem(t, m.at.first, m.at.second, m.angle, ignore = p)
                    PlaceBanner(
                        thumb = t?.let { buildingThumb(it.id) },
                        text = when {
                            m.at == null -> "Tap where it should go"
                            problem != null -> problem
                            else -> "Move it here?"
                        },
                        ok = m.at != null && problem == null, okLabel = "Move",
                        canTurn = t != null && !t.shape.round, onTurn = { mode = m.copy(angle = m.angle + TURN_STEP) },
                        onOk = { moveTo(m) }, onCancel = { mode = Mode.Idle },
                    )
                }
                Mode.Idle -> if (!tray) selected?.let { pt ->
                    val p = world.buildingAt(pt.first, pt.second)
                    if (p != null) {
                        BuildingPanel(session, p, onMove = { mode = Mode.Moving(p.id, null, p.angle) }, onClose = { selected = null },
                            onWorlds = { sheet = Sheet.WORLDS })
                    } else {
                        EmptyTilePanel(onBuild = { buildAt = pt; tray = true; selected = null }, onClose = { selected = null })
                    }
                }
            }
            if (tray && mode is Mode.Idle) {
                Box(Modifier.onGloballyPositioned { trayTop = it.positionInRoot().y }) {
                    BuildTray(
                        session, angle = angle, onTurn = { angle += TURN_STEP }, onClose = { tray = false; buildAt = null },
                        dragging = d?.type,
                        onDragStart = { type, at -> drag = Drag(type, at) },
                        onDrag = { at -> drag = drag?.copy(at = at) },
                        onDrop = { drag?.let(::drop) },
                        onCancel = { drag = null },
                        onTap = { type ->
                            val t = MoonData.building(type)
                            val at = buildAt
                            // Tapped some open ground first: put it there (or as near as it fits).
                            val spot = at?.let { (x, y) ->
                                if (world.placementProblem(t, x, y, angle) == null) x to y else world.freeSpot(t, angle, x, y)
                            }
                            if (at != null && spot != null && world.isUnlocked(t)) {
                                place(Mode.Placing(type, spot, angle))
                                tray = false
                                buildAt = null
                            } else {
                                info = type
                            }
                        },
                    )
                }
            } else if (mode is Mode.Idle) {
                BottomBar(
                    onStudy = { studying = true; selected = null; mode = Mode.Idle },
                    onBuild = { buildAt = null; tray = true; selected = null },
                    onResearch = { sheet = Sheet.RESEARCH },
                )
            }
        }

        // The building being dragged, under the finger, while it's still over the tray (over the base, its hologram
        // stands on the ground instead).
        d?.takeIf { dragAt == null }?.let { dr ->
            val px = with(density) { 84.dp.toPx() }
            Box(Modifier.offset { IntOffset((dr.at.x - px / 2).roundToInt(), (dr.at.y - px - aimAbove * 0.4f).roundToInt()) }) {
                buildingThumb(dr.type)?.let { Icon3D(it, 84.dp) }
            }
        }

        info?.let { type -> BuildInfoDialog(session, type) { info = null } }

        when (sheet) {
            Sheet.RESEARCH -> TechTreeSheet(session, onClose = { sheet = null })
            Sheet.WORLDS -> SystemMapSheet(session, onClose = { sheet = null }, onMine = { sheet = null; mining = it })
            null -> {}
        }

        if (studying) StudyPanel(session, graph, onClose = { studying = false })
        mining?.let { id -> key(id) { MiningScreen(session, graph, id, onClose = { mining = null }) } }
    }
}

/** Study, Build and Research: the three big buttons along the bottom. */
@Composable
internal fun BottomBar(onStudy: () -> Unit, onBuild: () -> Unit, onResearch: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NavButton("Study", R.drawable.icon_study, Modifier.weight(1f), colour = Ui.Green, onClick = onStudy)
        NavButton("Build", R.drawable.icon_build, Modifier.weight(1f), onClick = onBuild)
        NavButton("Research", R.drawable.icon_research, Modifier.weight(1f), colour = Ui.Violet, onClick = onResearch)
    }
}

// ---- top of the screen ----

@Composable
internal fun TopHud(
    session: GameSession, onClose: () -> Unit, onWorlds: () -> Unit, onTip: (String) -> Unit = {}, onMine: (Int) -> Unit = {},
) {
    session.watch()
    val game = session.game
    val engine = session.engine
    val w = session.world
    val now = System.currentTimeMillis()
    var stormControls by remember { mutableStateOf(false) }
    var fabricating by remember { mutableStateOf(false) }
    if (fabricating) FabricateDialog(session) { fabricating = false }
    var energy by remember { mutableStateOf(false) }
    if (energy) EnergyDialog(session) { energy = false }
    var logDialog by remember { mutableStateOf(false) }
    if (logDialog) BalanceLogDialog(session) { logDialog = false }
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        // Back, the world you're on, and your research.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RoundButton("‹", size = 36.dp, onClick = onClose)
            val alerts = engine.worlds.count { it !== w && (it.rates.switchedOff > 0 || it.state.buildings.any { b -> b.damaged > 0 }) }
            HudPill(border = if (alerts > 0) Ui.Warn else Ui.Shine, onClick = onWorlds) {
                WorldIcon(w.def.id, 26.dp)
                Spacer(Modifier.width(4.dp))
                GameText(w.def.name.removePrefix("The "), size = 13.sp, weight = FontWeight.Bold, caps = true, maxLines = 1)
                GameText(" ▾", size = 12.sp, color = if (alerts > 0) Ui.Warn else Ui.Line)
            }
            // The balancing log, which always records: tap to export it.
            HudPill(border = Ui.Edge, onClick = { logDialog = true }) {
                GameText("LOG", size = 11.sp, weight = FontWeight.Bold, color = Ui.InkFaint, maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.consoleFrame(6.dp).padding(horizontal = 4.dp, vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                for ((i, r) in Research.entries.withIndex()) {
                    if (i > 0) Box(Modifier.padding(horizontal = 3.dp).width(1.dp).height(18.dp).background(Ui.Edge))
                    Row(Modifier.clickable {
                        onTip("${r.label}: earned by revising ${r.subjectName}. You spend them on research and buildings, on every world.")
                    }, verticalAlignment = Alignment.CenterVertically) {
                        Icon3D(researchIcon(r), 24.dp)
                        GameText(fmt(game.research.getValue(r)), size = 14.sp, weight = FontWeight.Bold, color = researchColor(r).lighten(0.35f),
                            maxLines = 1)
                    }
                }
            }
        }
        StatusStrip(session, w, onTip, onWeather = { stormControls = !stormControls }, onEnergy = { energy = true })
        EnergyBar(w, onClick = { energy = true })
        MaterialsBar(w, onTip)
        val forecast = engine.forecasts().firstOrNull { it.world == w.def.id }
        val stormy = w.hasStorms() && (w.def.inStorm(w.state.age) || (forecast != null && forecast.inSeconds < 300) ||
            w.state.foldArrays || w.dronesParked() > 0)
        if (w.hasStorms() && (stormControls || stormy)) StormControls(session, w)
        // Only when something needs you.
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AlertPills(w, onTip)
            // A rocket waiting at an asteroid to be mined.
            engine.waitingRuns().firstOrNull()?.let { run ->
                HudPill(border = researchColor(run.kind.research), onClick = { onMine(run.id) }) {
                    MaterialIcon(run.kind.epic, 22.dp)
                    Spacer(Modifier.width(4.dp))
                    GameText("${run.kind.label}: mine it", size = 12.sp, weight = FontWeight.SemiBold,
                        color = researchColor(run.kind.research).lighten(0.3f), caps = true)
                }
            }
            // The Olympus AI is fully charged (whichever world you're on).
            if (engine.aiReady()) HudPill(border = Ui.Violet, onClick = { fabricating = true }) {
                Icon3D(R.drawable.icon_power, 22.dp)
                Spacer(Modifier.width(4.dp))
                GameText("AI charged: fabricate", size = 12.sp, weight = FontWeight.SemiBold, color = Ui.Violet.lighten(0.3f), caps = true)
            }
            // Weather coming to your other worlds.
            for (f in engine.forecasts()) if (f.world != w.def.id && f.inSeconds in 0.5..300.0) {
                HudPill(border = Ui.Warn, onClick = { session.switchTo(f.world) }) {
                    WorldIcon(f.world, 22.dp)
                    Spacer(Modifier.width(4.dp))
                    GameText("${f.what} in ${clock(f.inSeconds)}", size = 12.sp, weight = FontWeight.SemiBold, color = Ui.Warn, caps = true)
                }
            }
            if (engine.overclocked(now)) {
                HudPill(border = Ui.Good, onClick = { onTip("Overclock: right answers make every base work 50% faster for a while.") }) {
                    Icon3D(R.drawable.icon_sparks, 22.dp)
                    GameText("×1.5  ${clock((game.overclockUntil - now) / 1000.0)}", size = 13.sp, weight = FontWeight.SemiBold, color = Ui.Good)
                }
            }
        }
    }
}

/** Power, the batteries, how long until dusk or dawn, and (on Mars) the weather: one console strip. */
@Composable
private fun StatusStrip(session: GameSession, w: WorldEngine, onTip: (String) -> Unit, onWeather: () -> Unit, onEnergy: () -> Unit) {
    session.watch()
    val st = w.state
    val rates = w.rates
    Row(
        Modifier.fillMaxWidth().consoleFrame(8.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Power: plainly how much is spare (or how many buildings are off for lack of it), and the batteries' direction.
        // Either one opens the full breakdown.
        val spare = rates.powerMade - rates.powerUsed
        val off = w.offCount()
        val short = off > 0
        Row(Modifier.clickable(onClick = onEnergy), verticalAlignment = Alignment.CenterVertically) {
            Icon3D(R.drawable.icon_power, 26.dp)
            GameText(if (short) "$off off" else "+${fmt(spare.coerceAtLeast(0.0))}/s spare", size = 13.sp,
                weight = FontWeight.Bold, color = if (short) Ui.Bad else if (spare < 0.5) Ui.Warn else Ui.Good)
        }
        StripDivider()
        val night = w.def.light.isNight(st.dayTime)
        val change = w.def.light.untilChange(st.dayTime)
        Row(Modifier.clickable {
            onTip(if (night) "Night: solar panels make nothing. The Sun rises in ${clock(change)}." else "Day: solar panels are working. Night falls in ${clock(change)}.")
        }, verticalAlignment = Alignment.CenterVertically) {
            Icon3D(if (night) R.drawable.icon_night else R.drawable.icon_day, 24.dp)
            GameText(clock(change), size = 13.sp, weight = FontWeight.SemiBold, color = if (night) Color(0xFFAFC2F0) else Ui.Warn)
        }
        if (w.hasStorms()) {
            StripDivider()
            val storm = w.def.inStorm(st.age)
            val forecast = session.engine.forecasts().firstOrNull { it.world == w.def.id }
            val text = when {
                storm && forecast != null -> "Storm ${clock(forecast.lasts)}"
                storm -> "Storm"
                forecast != null -> "Storm in ${clock(forecast.inSeconds)}"
                else -> "No forecast"
            }
            Row(Modifier.clickable {
                onTip(
                    "Dust storms black out the solar arrays, and when one arrives it damages drones caught out flying and scours " +
                        "open arrays. Fold the arrays and call the drones home in time. " +
                        if (forecast == null) "The Weather Relay would warn you before each one." else "The Weather Relay is watching.",
                )
                onWeather()
            }, verticalAlignment = Alignment.CenterVertically) {
                GameText("☁", size = 16.sp, color = if (storm) Ui.Warn else Ui.InkSoft)
                Spacer(Modifier.width(4.dp))
                GameText(text, size = 12.sp, weight = FontWeight.SemiBold, caps = true,
                    color = if (storm || (forecast != null && forecast.inSeconds < 120)) Ui.Warn else Ui.InkSoft)
            }
        }
    }
}

/**
 * The energy stored in the batteries, as its own bar: yellow for what you have against grey for the room left (red when
 * it's running low), an arrow while it's charging or draining, and the numbers.
 */
@androidx.compose.runtime.NonSkippableComposable
@Composable
private fun EnergyBar(w: WorldEngine, onClick: () -> Unit) {
    val cap = w.batteryCap()
    val stored = w.state.battery.coerceIn(0.0, cap)
    val frac = if (cap > 0) stored / cap else 0.0
    val trend = batteryTrend(w)
    val low = frac < 0.2
    Row(
        Modifier.fillMaxWidth().consoleFrame(8.dp).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon3D(R.drawable.icon_battery, 24.dp)
        Spacer(Modifier.width(6.dp))
        GameBar(frac, if (low) Ui.Bad else Color(0xFFFFD23F), Modifier.weight(1f), segments = 20, empty = Color(0x40B8C2CC),
            height = 10.dp)
        Spacer(Modifier.width(6.dp))
        GameText(
            when {
                trend.charging -> "▲"
                trend.draining -> "▼"
                else -> " "
            },
            size = 13.sp, weight = FontWeight.Bold, color = if (trend.charging) Ui.Good else Ui.Warn,
        )
        Spacer(Modifier.width(4.dp))
        GameText("${fmt(stored)}/${fmt(cap)}", size = 13.sp, weight = FontWeight.Bold, color = if (low) Ui.Bad else Ui.Ink, maxLines = 1)
    }
}

/** Every material this world has: amount, how fast it's changing, and a warning when storage is full. */
@androidx.compose.runtime.NonSkippableComposable
@Composable
private fun MaterialsBar(w: WorldEngine, onTip: (String) -> Unit) {
    val st = w.state
    val rates = w.rates
    val cap = w.storageCap()
    val shown = Res.entries.filter { r -> r == Res.REGOLITH || st.resources.getValue(r) >= 0.5 || (rates.perSecond[r] ?: 0.0) != 0.0 }
    Row(
        Modifier.fillMaxWidth().consoleFrame(8.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        for (r in shown) {
            val amount = st.resources.getValue(r)
            // Per minute: materials come in slowly.
            val rate = (rates.perSecond[r] ?: 0.0) * 60
            val full = amount >= cap - 0.5
            Row(Modifier.clickable {
                onTip("${r.label}: ${fmt(amount)} of ${fmt(cap)} storage" +
                    (if (rate > 0.05) ", +${fmt(rate)} a minute." else if (rate < -0.05) ", −${fmt(-rate)} a minute." else ".") +
                    if (full) " Storage is full: build or upgrade a Storage Silo." else "")
            }, verticalAlignment = Alignment.CenterVertically) {
                MaterialIcon(r, 26.dp)
                Column {
                    GameText(fmt(amount), size = 13.sp, weight = FontWeight.Bold, color = if (full) Ui.Warn else Ui.Ink, maxLines = 1)
                    when {
                        full -> GameText("Full", size = 9.sp, color = Ui.Warn, caps = true)
                        rate > 0.05 -> GameText("+${fmt(rate)}/min", size = 9.sp, color = Ui.Good)
                        rate < -0.05 -> GameText("−${fmt(-rate)}/min", size = 9.sp, color = Ui.Bad)
                        else -> GameText("–", size = 9.sp, color = Ui.InkFaint)
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f, fill = false))
        GameText("Store ${fmt(cap)}", size = 10.sp, color = Ui.InkFaint, caps = true)
    }
}

/** Mars: fold the Solar Arrays away and call the drones home before a dust storm, and undo it after. */
@Composable
private fun StormControls(session: GameSession, w: WorldEngine) {
    session.watch()
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val folding = w.state.foldArrays
        val pct = (w.state.fold * 100).roundToInt()
        TechButton(
            when {
                folding && pct < 100 -> "Folding $pct%"
                folding -> "Open arrays"
                pct > 0 -> "Opening ${100 - pct}%"
                else -> "Fold arrays"
            },
            Modifier.weight(1f), colour = if (folding) Ui.Warn else Ui.Line, height = 36.dp, textSize = 12.sp,
        ) {
            w.setFolded(!folding)
            session.changed()
        }
        val out = w.dronesOut()
        val parked = w.dronesParked()
        if (out > 0 || parked > 0) TechButton(
            if (out > 0) "Recall $out drone${if (out > 1) "s" else ""}" else "Send drones out",
            Modifier.weight(1f), colour = if (out > 0) Ui.Line else Ui.Good, height = 36.dp, textSize = 12.sp,
        ) {
            if (out > 0) w.recallDrones() else w.sendDronesOut()
            session.changed()
        }
    }
}

/** This world's troubles: worn buildings, Mercury's heat, Venus's lift, Ceres's boil-off and meteors. */
@androidx.compose.runtime.NonSkippableComposable
@Composable
private fun AlertPills(w: WorldEngine, onTip: (String) -> Unit) {
    val st = w.state
    val rates = w.rates
    // Nothing repairs itself: a reminder once buildings are getting worn (red when one is close to collapsing).
    val worn = st.buildings.count { it.condition < 0.6 && w.canCollapse(it) }
    val failing = w.failing().count { w.canCollapse(it) }
    if (worn > 0) {
        HudPill(border = if (failing > 0) Ui.Bad else Ui.Warn, onClick = {
            onTip("$worn building${if (worn > 1) "s are" else " is"} getting worn. Nothing repairs itself: tap one and Repair it " +
                "(it costs metal). One that wears right down collapses. A Drone Bay's maintenance drones can do the repairs for you.")
        }) {
            Icon3D(R.drawable.icon_upkeep, 24.dp)
            GameText("$worn to repair", size = 13.sp, weight = FontWeight.SemiBold, color = if (failing > 0) Ui.Bad else Ui.Warn)
        }
    }
    w.def.heat?.let {
        val frac = st.heat / w.heatBuffer()
        val hot = rates.speed < 0.999
        HudPill(border = if (hot) Ui.Bad else null, onClick = {
            onTip("Heat: ${fmt(rates.heatIn)} coming in, ${fmt(rates.heatOut)} going out a second. When the store is full the base " +
                "overheats and slows down. Radiator Fins shed heat; Molten Salt Stores soak it up.")
        }) {
            Icon3D(R.drawable.icon_heat, 24.dp)
            GameBar(frac, if (frac > 0.85) Ui.Bad else Ui.Orange, Modifier.width(34.dp))
            Spacer(Modifier.width(4.dp))
            GameText(if (hot) "${(rates.speed * 100).roundToInt()}% speed" else "${(frac * 100).roundToInt()}%", size = 13.sp,
                weight = FontWeight.SemiBold, color = if (hot) Ui.Bad else Ui.InkSoft)
        }
    }
    w.def.lift?.let {
        val lift = w.liftTotal()
        val weight = w.weight()
        val sinking = st.sink > 0.01
        HudPill(border = if (sinking || lift < weight) Ui.Bad else null, onClick = {
            onTip("Lift: the Lift Cells hold up ${fmt(lift)}, the city weighs ${fmt(weight)}. If it's heavier than they can hold, it sinks " +
                "into the heat: build or upgrade Lift Cells.")
        }) {
            Icon3D(R.drawable.icon_lift, 24.dp)
            GameText(if (sinking) "Sinking ${(100 * st.sink).roundToInt()}%" else "${fmt(lift)} / ${fmt(weight)}", size = 13.sp,
                weight = FontWeight.SemiBold, color = if (sinking || lift < weight) Ui.Bad else Ui.InkSoft)
        }
    }
    if (w.def.sublimation != null) {
        val boiling = rates.boilOff.values.sum()
        HudPill(onClick = { onTip("Ice, water and fuel boil away in the open here. Cryo Vaults keep ${fmt(w.vaultCap())} of each safe.") }) {
            Icon3D(R.drawable.icon_ice, 22.dp)
            GameText(if (boiling > 0.005) "−${fmt(boiling * 60)}/min" else "Safe", size = 13.sp, weight = FontWeight.SemiBold, color = Ui.InkSoft)
        }
    }
    w.def.impacts?.let { im ->
        val shower = im.inShower(st.age)
        HudPill(border = if (shower) Ui.Bad else null, onClick = {
            onTip("Meteor showers knock buildings out. Point Defence turrets stop ${(w.defenceChance() * 100).roundToInt()}% of rocks.")
        }) {
            Spacer(Modifier.width(8.dp))
            GameText(if (shower) "Meteors! ${clock(im.showerLeft(st.age))}" else "Meteors in ${clock(im.untilShower(st.age))}", size = 13.sp,
                weight = FontWeight.SemiBold, color = if (shower) Ui.Bad else Ui.InkSoft)
        }
    }
}

@Composable
internal fun Toasts(session: GameSession, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (t in session.toasts.toList()) {
            key(t.id) {
                LaunchedEffect(t.id) {
                    delay(2800)
                    session.toasts.remove(t)
                }
                HudPill(border = t.research?.let(::researchColor)?.copy(alpha = 0.7f)) {
                    t.research?.let { Icon3D(researchIcon(it), 26.dp) } ?: Spacer(Modifier.width(8.dp))
                    GameText(t.text, size = 15.sp, weight = FontWeight.SemiBold, color = t.research?.let(::researchColor) ?: Ui.Ink)
                }
            }
        }
    }
}

private fun hint(session: GameSession): String? {
    val g = session.game
    val w = session.world
    return when {
        g.earned.values.sum() == 0.0 -> "Tap Study and answer questions to earn research to build with."
        w.def.id == "moon" && w.state.techs.isEmpty() -> "Open Research and unlock your first building."
        w.state.buildings.isEmpty() && w.state.techs.isNotEmpty() -> "Tap Build and drag a building anywhere inside your base's circle."
        else -> null
    }
}

@Composable
private fun Hint(text: String) {
    GamePanel(Modifier.fillMaxWidth(), corner = 16.dp, padding = PaddingValues(12.dp)) {
        GameText(text, Modifier.fillMaxWidth(), size = 15.sp, align = TextAlign.Center, lineHeight = 20.sp)
    }
}

@Composable
private fun PlaceBanner(thumb: Int?, text: String, ok: Boolean, okLabel: String, canTurn: Boolean, onTurn: () -> Unit, onOk: () -> Unit,
                        onCancel: () -> Unit) {
    GamePanel(Modifier.fillMaxWidth(), accent = if (ok) Ui.Good else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            thumb?.let { Icon3D(it, 48.dp); Spacer(Modifier.width(8.dp)) }
            GameText(text, Modifier.weight(1f), size = 16.sp, weight = FontWeight.SemiBold, color = if (ok) Ui.Ink else Ui.InkSoft)
        }
        Spacer(Modifier.size(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CandyButton("Cancel", Modifier.weight(1f), colour = Ui.Grey, height = 46.dp, onClick = onCancel)
            if (canTurn) CandyButton("Turn", Modifier.weight(1f), colour = Ui.Blue, height = 46.dp, onClick = onTurn)
            CandyButton(okLabel, Modifier.weight(1.2f), colour = Ui.Green, height = 46.dp, enabled = ok, onClick = onOk)
        }
    }
}

// ---- costs ----

/** A price as 3D icons and numbers, in red where you're short. Resources are counted on [world] (where you'd pay). */
@Composable
internal fun CostRow(session: GameSession, cost: Cost, world: WorldEngine = session.world) {
    session.watch()
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        cost.research?.let { r ->
            IconAmount(researchIcon(r), fmt(cost.amount), session.game.research.getValue(r) >= cost.amount - 1e-9, colour = researchColor(r))
        }
        for ((r, n) in cost.resources) MaterialAmount(r, fmt(n), world.state.resources.getValue(r) >= n - 1e-9)
    }
}

// ---- frames ----

@Composable
internal fun PanelBox(content: @Composable ColumnScope.() -> Unit) {
    GamePanel(Modifier.fillMaxWidth().heightIn(max = 460.dp), content = content)
}

/** A sheet that comes up from the bottom, with a title bar. */
@Composable
internal fun SheetFrame(title: String, onClose: () -> Unit, icon: Int? = null, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onClose)) {
        GamePanel(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.86f).clickable(enabled = false) {}.navigationBarsPadding(),
            corner = 26.dp,
        ) {
            SheetTitle(title, icon, onClose)
            content()
        }
    }
}

/** Open ground inside the base: build something there. */
@Composable
internal fun EmptyTilePanel(onBuild: () -> Unit, onClose: () -> Unit) {
    GamePanel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GameText("Open ground", Modifier.weight(1f), size = 18.sp, weight = FontWeight.Bold)
            CandyButton("Build here", Modifier.width(170.dp), colour = Ui.Orange, icon = R.drawable.icon_build, height = 46.dp, onClick = onBuild)
            RoundButton("✕", onClick = onClose)
        }
    }
}

/** Export or clear the balancing log, which always records (see [com.scrollrevise.app.game.BalanceLog]). */
@Composable
internal fun BalanceLogDialog(session: GameSession, onClose: () -> Unit) {
    session.watch()
    val log = session.balanceLog
    val context = androidx.compose.ui.platform.LocalContext.current
    GameDialog(onDismiss = onClose) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GameText("Balance log", Modifier.weight(1f), size = 19.sp, weight = FontWeight.Bold, caps = true)
            RoundButton("✕", size = 32.dp, onClick = onClose)
        }
        Spacer(Modifier.height(8.dp))
        GameText(
            "Always recording what happens in your game, for balancing it: everything you build, upgrade, research and lose, " +
                "and every five minutes of play a snapshot of each base (materials, power, heat, lift, condition) and the " +
                "research you've earned. Play as normal, then export it and send the file over.",
            size = 13.sp, color = Ui.InkFaint,
        )
        Spacer(Modifier.height(6.dp))
        GameText("Recording. ${log.sizeKb()} KB so far", size = 13.sp, color = Ui.Ink)
        Spacer(Modifier.height(10.dp))
        TechButton("Export log", Modifier.fillMaxWidth(), colour = Ui.Line, enabled = log.file.exists()) {
            val out = java.io.File(context.cacheDir, "exports/scrollrevise-balance-log.txt")
            log.exportTo(out)
            val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", out)
            val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(android.content.Intent.EXTRA_STREAM, uri)
                .putExtra(android.content.Intent.EXTRA_SUBJECT, "ScrollRevise balance log")
                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(android.content.Intent.createChooser(send, "Export the balance log"))
        }
        Spacer(Modifier.height(8.dp))
        TechButton("Clear and start again", Modifier.fillMaxWidth(), colour = Ui.Grey, enabled = log.file.exists()) {
            log.clear(session)
            session.changed()
        }
    }
}
