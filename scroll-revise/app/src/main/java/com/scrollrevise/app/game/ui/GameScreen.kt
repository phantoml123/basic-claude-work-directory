package com.scrollrevise.app.game.ui

import android.view.SurfaceView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import com.scrollrevise.app.game.GameSession
import com.scrollrevise.app.game.MoonData
import com.scrollrevise.app.game.Res
import com.scrollrevise.app.game.Research
import com.scrollrevise.app.game.WorldEngine
import com.scrollrevise.app.game.render.WorldRenderer
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// ---- look (shared by the game's screens) ----

internal val Glass = Color(0xE6181D33)
internal val GlassLine = Color(0x33FFFFFF)
internal val CardBg = Color(0xFF232A47)

fun researchColor(r: Research) = when (r) {
    Research.BITS -> Color(0xFF5CE1F0)
    Research.SPARKS -> Color(0xFFFFC15C)
    Research.PROOFS -> Color(0xFFB79CFF)
}

internal fun resColor(r: Res) = when (r) {
    Res.REGOLITH -> Color(0xFFA9A6A0)
    Res.ICE -> Color(0xFFBFE9FF)
    Res.WATER -> Color(0xFF4FB0FF)
    Res.METAL -> Color(0xFFC9D1DC)
    Res.HELIUM3 -> Color(0xFFFF9EDB)
    Res.FUEL -> Color(0xFFFF8A4C)
    Res.CARBON -> Color(0xFF8E97A8)
    Res.SILICON -> Color(0xFF6F8FD6)
    Res.ARGON -> Color(0xFFC8B6FF)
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
    /** Choosing where to put a new building; [at] is the corner tile being tried. */
    data class Placing(val type: String, val at: Pair<Int, Int>? = null, val rotated: Boolean = false) : Mode()
    data class Moving(val id: Int, val at: Pair<Int, Int>? = null, val rotated: Boolean = false) : Mode()
}

internal enum class Sheet { RESEARCH, WORLDS }

/** A building being dragged out of the build tray: where the finger is (in screen pixels). */
internal data class Drag(val type: String, val at: Offset)

/** The game screen: the 3D view of the world you're on, with the game's controls on top. */
@Composable
fun GameScreen(
    session: GameSession,
    graph: AppGraph,
    createRenderer: (SurfaceView, (Pair<Int, Int>?) -> Unit) -> WorldRenderer,
    renderer: () -> WorldRenderer?,
    onClose: () -> Unit,
) {
    session.watch()
    val world = session.world
    var mode by remember { mutableStateOf<Mode>(Mode.Idle) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var tray by remember { mutableStateOf(false) }
    var buildAt by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var turned by remember { mutableStateOf(false) }
    var drag by remember { mutableStateOf<Drag?>(null) }
    var trayTop by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    var studying by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var tip by remember { mutableStateOf<String?>(null) }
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

    /** Where a dragged building would go: the tile under (a little above) the finger, as its footprint's corner. */
    fun dragSpot(d: Drag): Pair<Int, Int>? {
        val tile = renderer()?.tileAt(d.at.x, d.at.y - aimAbove) ?: return null
        val t = MoonData.building(d.type)
        val w = if (turned) t.h else t.w
        val h = if (turned) t.w else t.h
        return (tile.first - (w - 1) / 2) to (tile.second - (h - 1) / 2)
    }

    // What the marker outlines: a building's footprint, a tile, or where a building would go (red where it can't).
    val d = drag
    val dragAt = d?.let { if (it.at.y < trayTop) dragSpot(it) else null }
    val highlight: List<Int>? = when {
        d != null -> dragAt?.let { at ->
            val t = MoonData.building(d.type)
            listOf(at.first, at.second, if (turned) t.h else t.w, if (turned) t.w else t.h)
        }
        else -> when (val m = mode) {
            is Mode.Placing -> m.at?.let { at ->
                val t = MoonData.building(m.type)
                listOf(at.first, at.second, if (m.rotated) t.h else t.w, if (m.rotated) t.w else t.h)
            }
            is Mode.Moving -> m.at?.let { at ->
                val t = world.state.buildings.firstOrNull { it.id == m.id }?.let { MoonData.building(it.type) }
                if (t == null) null else listOf(at.first, at.second, if (m.rotated) t.h else t.w, if (m.rotated) t.w else t.h)
            }
            Mode.Idle -> selected?.let { tile ->
                world.buildingAt(tile.first, tile.second)?.let { listOf(it.x, it.y, it.w, it.h) } ?: listOf(tile.first, tile.second, 1, 1)
            }
        }
    }
    val placementOk = d == null || dragAt == null ||
        world.placementProblem(MoonData.building(d.type), dragAt.first, dragAt.second, turned) == null
    LaunchedEffect(highlight, placementOk) {
        val h = highlight
        renderer()?.selectionOk(placementOk)
        if (h == null) renderer()?.select(null, null) else renderer()?.select(h[0], h[1], h[2], h[3])
    }
    LaunchedEffect(mode, tray, d != null) { renderer()?.placing = mode !is Mode.Idle || tray || d != null }
    LaunchedEffect(studying) { renderer()?.orbiting = studying }

    val onTap = rememberUpdatedState { tile: Pair<Int, Int>? ->
        val w = session.world
        val inside = tile != null && w.inGrid(tile.first, tile.second)
        when (val m = mode) {
            is Mode.Placing -> if (inside) mode = m.copy(at = tile) else session.toast("Tap a tile inside your base.")
            is Mode.Moving -> if (inside) mode = m.copy(at = tile) else session.toast("Tap a tile inside your base.")
            Mode.Idle -> selected = if (inside) tile else null
        }
    }

    fun place(m: Mode.Placing) {
        val at = m.at ?: return
        val result = session.world.build(m.type, at.first, at.second, m.rotated)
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
        val result = session.world.move(p, at.first, at.second, m.rotated)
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
        val problem = session.world.placementProblem(MoonData.building(dr.type), at.first, at.second, turned)
        if (problem != null) return session.toast(problem)
        val result = session.world.build(dr.type, at.first, at.second, turned)
        session.act(result)
        if (result == null) renderer()?.show(session.world)
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx -> SurfaceView(ctx).also { sv -> createRenderer(sv) { t -> onTap.value(t) } } },
            modifier = Modifier.fillMaxSize(),
        )

        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            TopHud(session, onClose, onWorlds = { sheet = Sheet.WORLDS }, onTip = { tip = it })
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
                    val problem = m.at?.let { session.world.placementProblem(t, it.first, it.second, m.rotated) }
                    PlaceBanner(
                        thumb = buildingThumb(t.id),
                        text = when {
                            m.at == null -> "Tap where the ${t.name} should go"
                            problem != null -> problem
                            else -> "Build the ${t.name} here?"
                        },
                        ok = m.at != null && problem == null, okLabel = "Build",
                        canTurn = t.w != t.h, onTurn = { mode = m.copy(rotated = !m.rotated) },
                        onOk = { place(m) }, onCancel = { mode = Mode.Idle },
                    )
                }
                is Mode.Moving -> {
                    val p = session.world.state.buildings.firstOrNull { it.id == m.id }
                    val t = p?.let { MoonData.building(it.type) }
                    val problem = if (p == null || t == null || m.at == null) null
                    else session.world.placementProblem(t, m.at.first, m.at.second, m.rotated, ignore = p)
                    PlaceBanner(
                        thumb = t?.let { buildingThumb(it.id) },
                        text = when {
                            m.at == null -> "Tap where it should go"
                            problem != null -> problem
                            else -> "Move it here?"
                        },
                        ok = m.at != null && problem == null, okLabel = "Move",
                        canTurn = t != null && t.w != t.h, onTurn = { mode = m.copy(rotated = !m.rotated) },
                        onOk = { moveTo(m) }, onCancel = { mode = Mode.Idle },
                    )
                }
                Mode.Idle -> if (!tray) selected?.let { tile ->
                    val p = world.buildingAt(tile.first, tile.second)
                    if (p != null) {
                        BuildingPanel(session, p, onMove = { mode = Mode.Moving(p.id, null, p.rotated) }, onClose = { selected = null },
                            onWorlds = { sheet = Sheet.WORLDS })
                    } else {
                        EmptyTilePanel(onBuild = { buildAt = tile; tray = true; selected = null }, onClose = { selected = null })
                    }
                }
            }
            if (tray && mode is Mode.Idle) {
                Box(Modifier.onGloballyPositioned { trayTop = it.positionInRoot().y }) {
                    BuildTray(
                        session, turned = turned, onTurn = { turned = !turned }, onClose = { tray = false; buildAt = null },
                        dragging = d?.type,
                        onDragStart = { type, at -> drag = Drag(type, at) },
                        onDrag = { at -> drag = drag?.copy(at = at) },
                        onDrop = { drag?.let(::drop) },
                        onCancel = { drag = null },
                        onTap = { type ->
                            val t = MoonData.building(type)
                            val at = buildAt
                            if (at != null && t.w == 1 && t.h == 1) {
                                place(Mode.Placing(type, at))
                                tray = false
                                buildAt = null
                            } else {
                                session.toast("Drag it onto your base")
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

        // The building being dragged, under the finger.
        d?.let { dr ->
            val px = with(density) { 84.dp.toPx() }
            Box(Modifier.offset { IntOffset((dr.at.x - px / 2).roundToInt(), (dr.at.y - px - aimAbove * 0.4f).roundToInt()) }) {
                buildingThumb(dr.type)?.let { Icon3D(it, 84.dp) }
            }
        }

        when (sheet) {
            Sheet.RESEARCH -> TechTreeSheet(session, onClose = { sheet = null })
            Sheet.WORLDS -> SystemMapSheet(session, onClose = { sheet = null })
            null -> {}
        }

        if (studying) StudyPanel(session, graph, onClose = { studying = false })

        session.welcome?.let { text ->
            Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { session.welcome = null }, contentAlignment = Alignment.Center) {
                GamePanel(Modifier.padding(24.dp).fillMaxWidth()) {
                    GameText("Welcome back", size = 22.sp, weight = FontWeight.Bold)
                    Spacer(Modifier.size(8.dp))
                    GameText(text, size = 15.sp, color = Ui.InkSoft, lineHeight = 21.sp)
                    Spacer(Modifier.size(12.dp))
                    CandyButton("OK", Modifier.fillMaxWidth()) { session.welcome = null }
                }
            }
        }
    }
}

/** Study, Build and Research: the three big buttons along the bottom. */
@Composable
internal fun BottomBar(onStudy: () -> Unit, onBuild: () -> Unit, onResearch: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CandyButton("Study", Modifier.weight(1.2f), colour = Ui.Green, icon = R.drawable.icon_study, height = 60.dp, onClick = onStudy)
        CandyButton("Build", Modifier.weight(1f), colour = Ui.Orange, icon = R.drawable.icon_build, height = 60.dp, onClick = onBuild)
        CandyButton("Research", Modifier.weight(1.25f), colour = Ui.Violet, icon = R.drawable.icon_research, height = 60.dp, textSize = 16.sp,
            onClick = onResearch)
    }
}

// ---- top of the screen ----

@Composable
internal fun TopHud(session: GameSession, onClose: () -> Unit, onWorlds: () -> Unit, onTip: (String) -> Unit = {}) {
    session.watch()
    val game = session.game
    val engine = session.engine
    val w = session.world
    val st = w.state
    val rates = w.rates
    val now = System.currentTimeMillis()
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Research, and the world you're on.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RoundButton("‹", size = 38.dp, onClick = onClose)
            for (r in Research.entries) {
                HudPill(onClick = {
                    onTip("${r.label}: earned by revising ${r.subjectName}. You spend them on research and buildings, on every world.")
                }) {
                    Icon3D(researchIcon(r), 30.dp)
                    GameText(fmt(game.research.getValue(r)), size = 16.sp, weight = FontWeight.Bold, maxLines = 1)
                }
            }
            Spacer(Modifier.weight(1f))
            val alerts = engine.worlds.count { it !== w && (it.rates.switchedOff > 0 || it.state.buildings.any { b -> b.damaged > 0 }) }
            HudPill(border = if (alerts > 0) Ui.Warn else worldColor(w.def.id).copy(alpha = 0.7f), onClick = onWorlds) {
                WorldIcon(w.def.id, 30.dp)
                GameText(" ▾", size = 14.sp, color = if (alerts > 0) Ui.Warn else Ui.InkSoft)
            }
        }
        // Power, the batteries, the time of day, and every material this world has.
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val made = rates.powerMade
            val used = rates.powerUsed
            val spare = made - used
            val short = rates.switchedOff > 0
            HudPill(border = if (short) Ui.Bad else null, onClick = {
                onTip(
                    "Power: making ${fmt(made)}, using ${fmt(used)}. " +
                        (if (short) "${rates.switchedOff} building${if (rates.switchedOff > 1) "s are" else " is"} switched off: build more power. "
                        else "") + "When you use more than you make, the batteries cover the gap; when they're empty, buildings switch off.",
                )
            }) {
                Icon3D(R.drawable.icon_power, 28.dp)
                GameBar(if (made <= 0) (if (used > 0) 1.0 else 0.0) else used / made, if (short) Ui.Bad else if (spare < 1) Ui.Warn else Ui.Good,
                    Modifier.width(34.dp))
                Spacer(Modifier.width(5.dp))
                GameText(if (short) "short" else "+${fmt(spare.coerceAtLeast(0.0))}", size = 14.sp, weight = FontWeight.Bold,
                    color = if (short) Ui.Bad else Ui.Good)
            }
            val battery = st.battery / w.batteryCap()
            HudPill(onClick = { onTip("Batteries: ${(battery * 100).roundToInt()}% full. They store spare power for the night and dust storms.") }) {
                Icon3D(R.drawable.icon_battery, 26.dp)
                GameText("${(battery * 100).roundToInt()}%", size = 14.sp, weight = FontWeight.SemiBold)
            }
            val night = w.def.light.isNight(st.dayTime)
            HudPill(onClick = { onTip(if (night) "Night: solar panels make nothing until the Sun is back up." else "Day: solar panels are working.") }) {
                Icon3D(if (night) R.drawable.icon_night else R.drawable.icon_day, 26.dp)
                GameText(if (night) "Night" else "Day", size = 14.sp, weight = FontWeight.SemiBold, color = if (night) Color(0xFFB9C8FF) else Ui.Warn)
            }
            val cap = w.storageCap()
            for (r in Res.entries) {
                val amount = st.resources.getValue(r)
                val rate = rates.perSecond[r] ?: 0.0
                if (r != Res.REGOLITH && amount < 0.5 && rate == 0.0) continue
                val full = amount >= cap - 0.5
                HudPill(border = if (full) Ui.Warn else null, onClick = {
                    onTip(
                        "${r.label}: ${fmt(amount)} of ${fmt(cap)} storage" +
                            (if (rate > 0.005) ", +${fmt(rate)} a second." else if (rate < -0.005) ", −${fmt(-rate)} a second." else ".") +
                            if (full) " Storage is full: build or upgrade a Storage Depot." else "",
                    )
                }) {
                    Icon3D(resIcon(r), 28.dp)
                    GameText(fmt(amount), size = 15.sp, weight = FontWeight.Bold, color = if (full) Ui.Warn else Ui.Ink)
                    if (rate > 0.01) GameText(" +${fmt(rate)}", size = 11.sp, color = Ui.Good)
                    if (rate < -0.01) GameText(" −${fmt(-rate)}", size = 11.sp, color = Ui.Bad)
                }
            }
        }
        // Only when something needs you.
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AlertPills(w, onTip)
            if (engine.overclocked(now)) {
                HudPill(border = Ui.Good, onClick = { onTip("Overclock: right answers make every base work 50% faster for a while.") }) {
                    Icon3D(R.drawable.icon_sparks, 24.dp)
                    GameText("×1.5  ${clock((game.overclockUntil - now) / 1000.0)}", size = 13.sp, weight = FontWeight.SemiBold, color = Ui.Good)
                }
            }
        }
    }
}

/** This world's troubles: upkeep, worn buildings, Mercury's heat, Venus's lift, Mars's storms, Ceres's boil-off and meteors. */
@androidx.compose.runtime.NonSkippableComposable
@Composable
private fun AlertPills(w: WorldEngine, onTip: (String) -> Unit) {
    val st = w.state
    val rates = w.rates
    if (rates.upkeepPaid < 0.999) {
        HudPill(border = Ui.Bad, onClick = {
            onTip("Upkeep: your buildings need ${fmt(w.upkeepPerHour())} metal an hour to stay in repair (the lander covers the first " +
                "three). Without it they wear out faster. Make metal with a Smelter.")
        }) {
            Icon3D(R.drawable.icon_upkeep, 24.dp)
            GameText("Needs metal", size = 13.sp, weight = FontWeight.SemiBold, color = Ui.Bad)
        }
    }
    val failing = w.failing().size
    if (failing > 0) {
        HudPill(border = Ui.Bad, onClick = {
            onTip("$failing building${if (failing > 1) "s are" else " is"} badly worn: tap it and repair it, or build a Maintenance Hub.")
        }) {
            Icon3D(R.drawable.icon_upkeep, 24.dp)
            GameText("$failing worn out", size = 13.sp, weight = FontWeight.SemiBold, color = Ui.Bad)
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
    if (w.def.stormEvery > 0) {
        val storm = w.def.inStorm(st.age)
        val cycle = st.age % w.def.stormEvery
        val until = w.def.stormEvery - w.def.stormLength - cycle
        HudPill(border = if (storm) Ui.Warn else null, onClick = {
            onTip("Dust storms black out the solar panels for a while. Batteries, fuel cells or fission keep the base going.")
        }) {
            Icon3D(R.drawable.icon_day, 22.dp, grey = true)
            GameText(if (storm) "Storm ${clock(w.def.stormEvery - cycle)}" else "Storm in ${clock(until)}", size = 13.sp,
                weight = FontWeight.SemiBold, color = if (storm) Ui.Warn else Ui.InkSoft)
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
        w.state.buildings.size == 1 && w.state.techs.isNotEmpty() -> "Tap Build and drag a building onto your base."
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
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        cost.research?.let { r ->
            IconAmount(researchIcon(r), fmt(cost.amount), session.game.research.getValue(r) >= cost.amount - 1e-9, colour = researchColor(r))
        }
        for ((r, n) in cost.resources) IconAmount(resIcon(r), fmt(n), world.state.resources.getValue(r) >= n - 1e-9)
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

/** An empty tile: build something on it. */
@Composable
internal fun EmptyTilePanel(onBuild: () -> Unit, onClose: () -> Unit) {
    GamePanel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GameText("Empty tile", Modifier.weight(1f), size = 18.sp, weight = FontWeight.Bold)
            CandyButton("Build here", Modifier.width(170.dp), colour = Ui.Orange, icon = R.drawable.icon_build, height = 46.dp, onClick = onBuild)
            RoundButton("✕", onClick = onClose)
        }
    }
}
