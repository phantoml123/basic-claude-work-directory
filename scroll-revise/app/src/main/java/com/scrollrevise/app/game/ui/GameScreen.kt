package com.scrollrevise.app.game.ui

import android.view.SurfaceView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.scrollrevise.app.AppGraph
import com.scrollrevise.app.game.Cost
import com.scrollrevise.app.game.GameSession
import com.scrollrevise.app.game.MoonData
import com.scrollrevise.app.game.Res
import com.scrollrevise.app.game.Research
import com.scrollrevise.app.game.WorldEngine
import com.scrollrevise.app.game.render.WorldRenderer
import com.scrollrevise.app.ui.Palette
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// ---- look (shared by the game's screens) ----

internal val Glass = Color(0xD9101219)
internal val GlassLine = Color(0x33FFFFFF)
internal val CardBg = Color(0xFF1B1E26)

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
                drawPath(top, c.lighten(0.35f))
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

/** A little shaded globe for a world. */
@Composable
internal fun WorldGlobe(id: String, size: Dp = 18.dp) {
    val c = worldColor(id)
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        drawCircle(Brush.radialGradient(listOf(c.lighten(0.45f), c, c.darken(0.6f)), center = Offset(w * 0.35f, w * 0.32f), radius = w * 0.75f),
            radius = w / 2)
        if (id == "jupiter") {
            for (i in 1..3) drawRect(c.darken(0.3f).copy(alpha = 0.5f), topLeft = Offset(0f, w * (0.18f + 0.2f * i)),
                size = androidx.compose.ui.geometry.Size(w, w * 0.06f))
        }
    }
}

internal fun Color.lighten(f: Float) = Color(red + (1 - red) * f, green + (1 - green) * f, blue + (1 - blue) * f, alpha)
internal fun Color.darken(f: Float) = Color(red * (1 - f), green * (1 - f), blue * (1 - f), alpha)

@Composable
internal fun Dot(color: Color, size: Dp = 10.dp) = Box(Modifier.size(size).background(color, CircleShape))

@Composable
internal fun Chip(modifier: Modifier = Modifier, border: Color = GlassLine, content: @Composable () -> Unit) {
    Row(
        modifier
            .background(Glass, RoundedCornerShape(12.dp))
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/** A small bar, [frac] full. */
@Composable
internal fun Meter(frac: Double, color: Color, width: Dp = 26.dp) {
    Box(Modifier.size(width = width, height = 9.dp).background(Color(0x33FFFFFF), RoundedCornerShape(3.dp))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(frac.toFloat().coerceIn(0f, 1f)).background(color, RoundedCornerShape(3.dp)))
    }
}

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

internal enum class Sheet { BUILD, RESEARCH, WORLDS }

/** The game screen: the 3D view of the world you're on, with the game's controls on top. */
@Composable
fun GameScreen(
    session: GameSession,
    graph: AppGraph,
    createRenderer: (SurfaceView, (Pair<Int, Int>?) -> Unit) -> WorldRenderer,
    renderer: () -> WorldRenderer?,
    onClose: () -> Unit,
) {
    @Suppress("UNUSED_VARIABLE") val version = session.version // redraw as the bases change
    val world = session.world
    var mode by remember { mutableStateOf<Mode>(Mode.Idle) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var buildAt by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var studying by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Pair<Int, Int>?>(null) }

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

    // What the selection marker outlines: a building's footprint, a tile, or where a building would go.
    val highlight: List<Int>? = when (val m = mode) {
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
    LaunchedEffect(highlight) {
        val h = highlight
        if (h == null) renderer()?.select(null, null) else renderer()?.select(h[0], h[1], h[2], h[3])
    }
    LaunchedEffect(mode) { renderer()?.placing = mode !is Mode.Idle }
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

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx -> SurfaceView(ctx).also { sv -> createRenderer(sv) { t -> onTap.value(t) } } },
            modifier = Modifier.fillMaxSize(),
        )

        TopHud(session, onClose, onWorlds = { sheet = Sheet.WORLDS })
        Toasts(session, Modifier.align(Alignment.TopCenter).padding(top = 150.dp))

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            hint(session, graph)?.let { Hint(it) }
            when (val m = mode) {
                is Mode.Placing -> {
                    val t = MoonData.building(m.type)
                    val problem = m.at?.let { session.world.placementProblem(t, it.first, it.second, m.rotated) }
                    PlaceBanner(
                        text = when {
                            m.at == null -> "Tap where the ${t.name} should go."
                            problem != null -> problem
                            else -> "Build the ${t.name} here?"
                        },
                        ok = m.at != null && problem == null,
                        okLabel = "Build",
                        canTurn = t.w != t.h,
                        onTurn = { mode = m.copy(rotated = !m.rotated) },
                        onOk = { place(m) },
                        onCancel = { mode = Mode.Idle },
                    )
                }
                is Mode.Moving -> {
                    val p = session.world.state.buildings.firstOrNull { it.id == m.id }
                    val t = p?.let { MoonData.building(it.type) }
                    val problem = if (p == null || t == null || m.at == null) null
                    else session.world.placementProblem(t, m.at.first, m.at.second, m.rotated, ignore = p)
                    PlaceBanner(
                        text = when {
                            m.at == null -> "Tap where it should go."
                            problem != null -> problem
                            else -> "Move it here?"
                        },
                        ok = m.at != null && problem == null,
                        okLabel = "Move",
                        canTurn = t != null && t.w != t.h,
                        onTurn = { mode = m.copy(rotated = !m.rotated) },
                        onOk = { moveTo(m) },
                        onCancel = { mode = Mode.Idle },
                    )
                }
                Mode.Idle -> selected?.let { tile ->
                    val p = world.buildingAt(tile.first, tile.second)
                    if (p != null) {
                        BuildingPanel(session, p, onMove = { mode = Mode.Moving(p.id, null, p.rotated) }, onClose = { selected = null },
                            onWorlds = { sheet = Sheet.WORLDS })
                    } else {
                        EmptyTilePanel(onBuild = { buildAt = tile; sheet = Sheet.BUILD }, onClose = { selected = null })
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { studying = true; selected = null; mode = Mode.Idle },
                    modifier = Modifier.weight(1.5f).heightIn(min = 56.dp),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Text("Study", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    Research.entries.forEach { ResearchIcon(it, 13.dp); Spacer(Modifier.width(2.dp)) }
                }
                GlassButton("Build", Modifier.weight(1f)) { buildAt = null; sheet = Sheet.BUILD }
                GlassButton("Research", Modifier.weight(1.2f)) { sheet = Sheet.RESEARCH }
            }
        }

        when (sheet) {
            Sheet.BUILD -> BuildSheet(session, buildAt, onClose = { sheet = null }) { type ->
                sheet = null
                val at = buildAt
                if (at != null && type.w == 1 && type.h == 1) {
                    place(Mode.Placing(type.id, at))
                } else {
                    mode = Mode.Placing(type.id, at)
                    selected = null
                }
            }
            Sheet.RESEARCH -> ResearchSheet(session, onClose = { sheet = null })
            Sheet.WORLDS -> SystemMapSheet(session, onClose = { sheet = null })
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
internal fun GlassButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 56.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Glass, contentColor = Palette.Text),
    ) { Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}

// ---- top of the screen ----

@Composable
internal fun TopHud(session: GameSession, onClose: () -> Unit, onWorlds: () -> Unit) {
    session.watch()
    val game = session.game
    val engine = session.engine
    val w = session.world
    val st = w.state
    val rates = w.rates
    val now = System.currentTimeMillis()
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(Modifier.clickable(onClick = onClose)) { Text("‹", color = Palette.Text, fontSize = 15.sp) }
            for (r in Research.entries) {
                Chip {
                    ResearchIcon(r, 15.dp)
                    Spacer(Modifier.width(4.dp))
                    Text(fmt(game.research.getValue(r)), color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.weight(1f))
            // The world you're on: tap for the Solar System map (every world, rockets and the system projects).
            val alerts = engine.worlds.count { it !== w && (it.rates.switchedOff > 0 || it.state.buildings.any { b -> b.damaged > 0 }) }
            Chip(Modifier.clickable(onClick = onWorlds), border = worldColor(w.def.id).copy(alpha = 0.6f)) {
                WorldGlobe(w.def.id, 16.dp)
                Spacer(Modifier.width(5.dp))
                Text(w.def.name.substringBefore(","), color = Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("  Map ▾", color = if (alerts > 0) Palette.Partial else Palette.TextMuted, fontSize = 12.sp)
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val cap = w.storageCap()
            for (r in Res.entries) {
                val amount = st.resources.getValue(r)
                val rate = rates.perSecond[r] ?: 0.0
                if (r != Res.REGOLITH && amount < 0.5 && rate == 0.0) continue
                Chip {
                    Dot(resColor(r))
                    Spacer(Modifier.width(5.dp))
                    Text(fmt(amount), color = if (amount >= cap - 0.5) Palette.Partial else Palette.Text, fontSize = 13.sp)
                    if (rate > 0.01) Text(" +${fmt(rate)}/s", color = Palette.TextMuted, fontSize = 11.sp)
                    if (rate < -0.01) Text(" −${fmt(-rate)}/s", color = Palette.Wrong.copy(alpha = 0.8f), fontSize = 11.sp)
                }
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Power: made / wanted, the batteries, and anything switched off for lack of it.
            Chip(border = if (rates.switchedOff > 0) Palette.Wrong.copy(alpha = 0.7f) else GlassLine) {
                val ok = rates.switchedOff == 0
                Text("⚡", color = if (ok) Color(0xFFFFD166) else Palette.Wrong, fontSize = 13.sp)
                Spacer(Modifier.width(3.dp))
                Text("${fmt(rates.powerMade)}/${fmt(rates.powerUsed)}", color = if (ok) Palette.Text else Palette.Wrong, fontSize = 13.sp)
                Spacer(Modifier.width(5.dp))
                Meter(st.battery / w.batteryCap(), Color(0xFFFFC15C))
                if (!ok) Text("  ${rates.switchedOff} off", color = Palette.Wrong, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            val night = w.def.light.isNight(st.dayTime)
            Chip { Text(if (night) "☾ Night" else "☀ Day", color = if (night) Color(0xFFAFC4FF) else Color(0xFFFFE08A), fontSize = 12.sp) }
            LimitChips(w)
            if (engine.overclocked(now)) {
                val left = (game.overclockUntil - now) / 1000.0
                Chip {
                    Text("Overclock ×1.5", color = Palette.Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("  ${clock(left)}", color = Palette.TextMuted, fontSize = 12.sp)
                }
            }
        }
    }
}

/** This world's own troubles: Mercury's heat, Venus's lift, Mars's storms, Ceres's boil-off and meteors, and worn buildings. */
@androidx.compose.runtime.NonSkippableComposable
@Composable
private fun LimitChips(w: WorldEngine) {
    val st = w.state
    val rates = w.rates
    val failing = w.failing().size
    if (failing > 0 || rates.upkeepPaid < 0.999) {
        Chip(border = Palette.Wrong.copy(alpha = 0.7f)) {
            Text("⚠", color = Palette.Wrong, fontSize = 12.sp)
            Spacer(Modifier.width(4.dp))
            Text(
                listOfNotNull(
                    if (failing > 0) "$failing worn out" else null,
                    if (rates.upkeepPaid < 0.999) "upkeep short of metal" else null,
                ).joinToString(" · "),
                color = Palette.Wrong, fontSize = 12.sp,
            )
        }
    }
    w.def.heat?.let {
        val frac = st.heat / w.heatBuffer()
        val hot = rates.speed < 0.999
        Chip(border = if (hot) Palette.Wrong.copy(alpha = 0.7f) else GlassLine) {
            Text("🌡", fontSize = 12.sp)
            Spacer(Modifier.width(4.dp))
            Meter(frac, if (frac > 0.85) Palette.Wrong else Color(0xFFFF9A5C), 30.dp)
            Spacer(Modifier.width(5.dp))
            Text(
                if (hot) "Overheating: ${(rates.speed * 100).roundToInt()}% speed" else "${fmt(rates.heatIn)} in · ${fmt(rates.heatOut)} out",
                color = if (hot) Palette.Wrong else Palette.TextMuted, fontSize = 12.sp,
            )
        }
    }
    w.def.lift?.let {
        val lift = w.liftTotal()
        val weight = w.weight()
        val sinking = st.sink > 0.01
        Chip(border = if (sinking || lift < weight) Palette.Wrong.copy(alpha = 0.7f) else GlassLine) {
            Text("🎈", fontSize = 12.sp)
            Spacer(Modifier.width(4.dp))
            Text(
                when {
                    sinking -> "Sinking: ${(100 * st.sink).roundToInt()}% down · lift ${fmt(lift)} of ${fmt(weight)} weight"
                    else -> "Lift ${fmt(lift)} · weight ${fmt(weight)}"
                },
                color = if (sinking || lift < weight) Palette.Wrong else Palette.TextMuted, fontSize = 12.sp,
            )
        }
    }
    if (w.def.stormEvery > 0) {
        val storm = w.def.inStorm(st.age)
        val cycle = st.age % w.def.stormEvery
        val until = w.def.stormEvery - w.def.stormLength - cycle
        Chip(border = if (storm) Palette.Partial.copy(alpha = 0.7f) else GlassLine) {
            Text(
                if (storm) "🌪 Dust storm: ${clock(w.def.stormEvery - cycle)} left" else "Next dust storm ${clock(until)}",
                color = if (storm) Palette.Partial else Palette.TextMuted, fontSize = 12.sp,
            )
        }
    }
    if (w.def.sublimation != null) {
        val boiling = rates.boilOff.values.sum()
        Chip {
            Text("♨", color = Color(0xFFBFE9FF), fontSize = 12.sp)
            Spacer(Modifier.width(4.dp))
            Text(
                (if (boiling > 0.005) "Boiling off ${fmt(boiling * 60)}/min" else "Nothing boiling off") +
                    " · vaults ${fmt(w.vaultCap())}",
                color = Palette.TextMuted, fontSize = 12.sp,
            )
        }
    }
    w.def.impacts?.let { im ->
        val shower = im.inShower(st.age)
        val knocked = st.buildings.count { it.damaged > 0 }
        Chip(border = if (shower) Palette.Wrong.copy(alpha = 0.7f) else GlassLine) {
            Text("☄", color = if (shower) Palette.Wrong else Color(0xFFFFB38A), fontSize = 12.sp)
            Spacer(Modifier.width(4.dp))
            Text(
                (if (shower) "Meteor shower! ${clock(im.showerLeft(st.age))}" else "Meteors in ${clock(im.untilShower(st.age))}") +
                    " · defence ${(w.defenceChance() * 100).roundToInt()}%" + (if (knocked > 0) " · $knocked hit" else ""),
                color = if (shower || knocked > 0) Palette.Wrong else Palette.TextMuted, fontSize = 12.sp,
            )
        }
    }
}

@Composable
internal fun Toasts(session: GameSession, modifier: Modifier) {
    session.watch()
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (t in session.toasts.toList()) {
            key(t.id) {
                LaunchedEffect(t.id) {
                    delay(2800)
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
    val g = session.game
    val w = session.world
    return when {
        g.earned.values.sum() == 0.0 ->
            "Tap Study and answer questions to earn research: Computer Science earns Bits, Physics earns Sparks and Maths earns Proofs."
        w.def.id == "moon" && w.state.techs.isEmpty() -> "Open Research to unlock your first building."
        w.state.buildings.size == 1 && w.state.techs.isNotEmpty() -> "Tap Build (or tap an empty tile) to put up your first building."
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
private fun PlaceBanner(text: String, ok: Boolean, okLabel: String, canTurn: Boolean, onTurn: () -> Unit, onOk: () -> Unit, onCancel: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Glass, RoundedCornerShape(14.dp)).border(1.dp, Palette.Accent, RoundedCornerShape(14.dp))
            .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
    ) {
        Text(text, color = Palette.Text, fontSize = 14.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onCancel) { Text("Cancel", color = Palette.TextMuted) }
            if (canTurn) TextButton(onClick = onTurn) { Text("Turn ⟳") }
            Button(onClick = onOk, enabled = ok, shape = RoundedCornerShape(12.dp)) { Text(okLabel) }
        }
    }
}

// ---- costs ----

/** A price, in red where you're short. Resources are counted on [world] (where you'd pay). */
@Composable
internal fun CostRow(session: GameSession, cost: Cost, world: WorldEngine = session.world) {
    session.watch()
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        cost.research?.let { r ->
            val enough = session.game.research.getValue(r) >= cost.amount - 1e-9
            Row(verticalAlignment = Alignment.CenterVertically) {
                ResearchIcon(r, 15.dp)
                Spacer(Modifier.width(3.dp))
                Text(fmt(cost.amount), color = if (enough) researchColor(r) else Palette.Wrong, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        for ((r, n) in cost.resources) {
            val enough = world.state.resources.getValue(r) >= n - 1e-9
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(resColor(r), 9.dp)
                Spacer(Modifier.width(3.dp))
                Text("${fmt(n)} ${r.label}", color = if (enough) Palette.Text else Palette.Wrong, fontSize = 13.sp)
            }
        }
    }
}

// ---- frames ----

@Composable
internal fun PanelBox(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(max = 420.dp).background(Glass, RoundedCornerShape(18.dp))
            .border(1.dp, GlassLine, RoundedCornerShape(18.dp)).padding(14.dp),
    ) { content() }
}

@Composable
internal fun SheetFrame(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onClose)) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.82f)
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
