package com.scrollrevise.app.planet

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.R
import com.scrollrevise.app.game.ui.GameBar
import com.scrollrevise.app.game.ui.GamePanel
import com.scrollrevise.app.game.ui.GameText
import com.scrollrevise.app.game.ui.HudPill
import com.scrollrevise.app.game.ui.Icon3D
import com.scrollrevise.app.game.ui.RoundButton
import com.scrollrevise.app.game.ui.StripDivider
import com.scrollrevise.app.game.ui.TechButton
import com.scrollrevise.app.game.ui.Ui
import com.scrollrevise.app.game.ui.cut
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What the survey screen can ask of the globe it sits on. */
interface GlobeNav {
    fun flyTo(at: V3, altitude: Double)
    fun faceNorth()
    fun orbit()
    fun home()
}

/**
 * The planet screen with its survey layer (docs/planet/02-surveying.md "On screen", docs/planet/13-ui.md): the layer
 * drawn over the globe, a few readings at the top, notification chips, the layer switch and the camera buttons on the
 * sides, the satellites along the bottom, and a small card for whatever is selected. Taps on the globe itself come from
 * the screen's own touch handling ([SurveyLab.hit]); everything here is buttons.
 *
 * [view] gives this frame's camera for a canvas of the given size (null while the Moon is loading). [live] runs the
 * survey in real time (off for still pictures, where the caller ticks it).
 */
@Composable
fun SurveyScreen(
    lab: SurveyLab,
    view: (Size) -> GlobeView?,
    nav: GlobeNav,
    readout: () -> String,
    onBack: () -> Unit,
    testSpeed: Boolean = true,
    live: Boolean = true,
) {
    var frame by remember { mutableLongStateOf(0L) }
    val last = remember { arrayOfNulls<GlobeView>(1) }
    if (live) LaunchedEffect(lab) {
        var before = -1L
        while (true) withFrameNanos { now ->
            if (before >= 0) lab.tick((now - before) / 1e9)
            before = now
            frame = now
        }
    }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            frame
            val v = view(size) ?: return@Canvas
            last[0] = v
            lab.lastView = v
            if (lab.layer == SurveyLab.Layer.SURVEY) drawSurvey(v, lab)
        }
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 10.dp, vertical = 8.dp)) {
            TopBar(lab, readout, onBack, testSpeed, frame)
            Spacer(Modifier.height(8.dp))
            Chips(lab, nav)
            Spacer(Modifier.weight(1f))
            Bottom(lab, nav)
        }
        Column(Modifier.align(Alignment.CenterStart).safeDrawingPadding().padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LayerTile("Terrain", lab.layer == SurveyLab.Layer.TERRAIN, { terrainGlyph(it) }) { lab.layer = SurveyLab.Layer.TERRAIN; lab.select(null) }
            LayerTile("Survey", lab.layer == SurveyLab.Layer.SURVEY, { surveyGlyph(it) }) { lab.layer = SurveyLab.Layer.SURVEY }
        }
        Column(Modifier.align(Alignment.CenterEnd).safeDrawingPadding().padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlyphButton({ compassGlyph(it, (frame.let { last[0]?.northAngle() } ?: 0f)) }) { nav.faceNorth() }
            GlyphButton({ orbitGlyph(it) }) { nav.orbit() }
            GlyphButton({ homeGlyph(it) }) { nav.home() }
        }
    }
}

// ---------------------------------------------------------------------------------------------------- top

@Composable
private fun TopBar(lab: SurveyLab, readout: () -> String, onBack: () -> Unit, testSpeed: Boolean, frame: Long) {
    // tapping the readout shows all of it (a long message, such as why the Moon couldn't load, doesn't fit the bar)
    var full by remember { mutableStateOf<String?>(null) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundButton("‹", size = 38.dp, onClick = onBack)
        Spacer(Modifier.width(8.dp))
        frame
        val text = readout()
        HudPill(Modifier.height(38.dp).weight(1f, fill = false), onClick = { full = text }) {
            Spacer(Modifier.width(6.dp))
            GameText("Moon", size = 13.sp, weight = FontWeight.Bold, color = Ui.Line, caps = true)
            StripDivider()
            GameText(text, size = 13.sp, color = Ui.Ink, maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        if (testSpeed) {
            HudPill(Modifier.height(38.dp), border = Ui.Violet.copy(alpha = 0.6f), onClick = {
                lab.speed = when (lab.speed) { 1 -> 30; 30 -> 300; else -> 1 }
            }) {
                Spacer(Modifier.width(6.dp))
                Column {
                    GameText("Test", size = 9.sp, color = Ui.InkSoft, caps = true, lineHeight = 10.sp)
                    GameText("×${lab.speed}", size = 14.sp, weight = FontWeight.Bold, color = Ui.Violet, lineHeight = 15.sp)
                }
            }
        }
    }
    full?.let { FullText(it) { full = null } }
}

/** The whole of a message from the top bar, with a button to copy it. */
@Composable
private fun FullText(text: String, onClose: () -> Unit) {
    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        containerColor = Color(0xF00A111B),
        text = { androidx.compose.foundation.text.selection.SelectionContainer { GameText(text, size = 14.sp, color = Ui.Ink) } },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { clip.setText(androidx.compose.ui.text.AnnotatedString(text)) }) {
                GameText("Copy", size = 14.sp, weight = FontWeight.Bold, color = Ui.Line, caps = true)
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onClose) { GameText("Close", size = 14.sp, color = Ui.InkSoft, caps = true) }
        },
    )
}

@Composable
private fun Chips(lab: SurveyLab, nav: GlobeNav) {
    lab.version
    Column(Modifier.fillMaxWidth().padding(start = 64.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (c in lab.chips) key(c.id) {
            val age = lab.clock - c.time
            val a = (minOf(age / 0.35, (SurveyLab.CHIP_SECONDS - age) / 1.0, 1.0)).toFloat().coerceIn(0f, 1f)
            val shape = cut(8.dp)
            Row(
                Modifier.alpha(a).padding(start = ((1 - minOf(1.0, age / 0.35)) * 40).dp)
                    .background(Brush.horizontalGradient(listOf(c.colour.copy(alpha = 0.22f), Color(0xEB0A111B))), shape)
                    .border(1.dp, c.colour.copy(alpha = 0.7f), shape)
                    .clickable {
                        c.sel?.let { lab.select(it) }
                        c.at?.let { nav.flyTo(it, altitudeFor(c.sel)) }
                        lab.dismiss(c)
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Canvas(Modifier.size(10.dp)) {
                    drawCircle(c.colour.copy(alpha = 0.35f), size.minDimension / 2)
                    drawCircle(c.colour, size.minDimension / 4)
                }
                Spacer(Modifier.width(8.dp))
                GameText(c.text, size = 14.sp, weight = FontWeight.SemiBold, maxLines = 1)
                Spacer(Modifier.width(8.dp))
                GameText("›", size = 16.sp, color = c.colour)
            }
        }
    }
}

/** High enough to see the whole Moon on a tall phone screen. */
const val ORBIT_ALT = 6_500_000.0

/*
 * Heights to fly to. The camera looks along the ground low down and straight down from high up, and in between it
 * aims below the ground (so the whole globe swings into view), which leaves the target high on the screen; these
 * heights keep what you flew to in the middle.
 */
const val SIGNAL_ALT = 180_000.0
const val GROUND_ALT = 120_000.0
const val WIDE_ALT = 1_600_000.0

private fun altitudeFor(s: SurveyLab.Sel?): Double = when (s) {
    is SurveyLab.Sel.Sat -> 4_000_000.0
    is SurveyLab.Sel.Sig -> SIGNAL_ALT
    is SurveyLab.Sel.Dep -> GROUND_ALT
    is SurveyLab.Sel.Disc -> GROUND_ALT
    is SurveyLab.Sel.Hang -> WIDE_ALT
    null -> WIDE_ALT
}

// ---------------------------------------------------------------------------------------------------- side rails

@Composable
private fun LayerTile(label: String, on: Boolean, glyph: DrawScope.(Color) -> Unit, onClick: () -> Unit) {
    val shape = cut(8.dp)
    val c = if (on) Ui.Line else Ui.Grey
    Column(
        Modifier.width(54.dp)
            .background(Brush.verticalGradient(listOf(c.copy(alpha = if (on) 0.28f else 0.08f), Color(0xE00A111B))), shape)
            .border(1.dp, c.copy(alpha = if (on) 0.95f else 0.45f), shape)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(26.dp)) { glyph(if (on) Ui.Line else Ui.InkSoft) }
        Spacer(Modifier.height(3.dp))
        GameText(label, size = 9.sp, weight = FontWeight.Bold, caps = true, color = if (on) Ui.Ink else Ui.InkSoft)
    }
}

@Composable
private fun GlyphButton(glyph: DrawScope.(Color) -> Unit, onClick: () -> Unit) {
    val shape = cut(7.dp)
    Box(
        Modifier.size(44.dp).background(Color(0xD90A111B), shape).border(1.dp, Ui.Line.copy(alpha = 0.6f), shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Canvas(Modifier.size(24.dp)) { glyph(Ui.Line) } }
}

private fun DrawScope.terrainGlyph(c: Color) {
    val r = size.minDimension / 2
    drawCircle(c, r * 0.9f, center, style = Stroke(1.5f.dp.toPx()))
    drawCircle(c.copy(alpha = 0.45f), r * 0.25f, center + Offset(-r * 0.3f, -r * 0.2f), style = Stroke(1.dp.toPx()))
    drawCircle(c.copy(alpha = 0.45f), r * 0.18f, center + Offset(r * 0.35f, r * 0.3f), style = Stroke(1.dp.toPx()))
    drawCircle(c.copy(alpha = 0.45f), r * 0.12f, center + Offset(-r * 0.1f, r * 0.5f), style = Stroke(1.dp.toPx()))
}

private fun DrawScope.surveyGlyph(c: Color) {
    val r = size.minDimension / 2
    drawCircle(c, r * 0.9f, center, style = Stroke(1.5f.dp.toPx()))
    rotate(-30f, center) {
        drawRect(c.copy(alpha = 0.35f), Offset(center.x - r * 0.9f, center.y - r * 0.22f), Size(r * 1.8f, r * 0.44f))
        drawLine(c, Offset(center.x - r * 0.9f, center.y - r * 0.22f), Offset(center.x + r * 0.9f, center.y - r * 0.22f), 1.dp.toPx())
        drawLine(c, Offset(center.x - r * 0.9f, center.y + r * 0.22f), Offset(center.x + r * 0.9f, center.y + r * 0.22f), 1.dp.toPx())
    }
    drawCircle(Color.White, 1.6f.dp.toPx(), center + Offset(r * 0.35f, -r * 0.55f))
}

private fun DrawScope.compassGlyph(c: Color, angle: Float) {
    val r = size.minDimension / 2
    drawCircle(c.copy(alpha = 0.5f), r * 0.95f, center, style = Stroke(1.dp.toPx()))
    rotate(Math.toDegrees(angle.toDouble()).toFloat(), center) {
        val n = Path().apply { moveTo(center.x, center.y - r * 0.85f); lineTo(center.x + r * 0.28f, center.y); lineTo(center.x - r * 0.28f, center.y); close() }
        val s = Path().apply { moveTo(center.x, center.y + r * 0.85f); lineTo(center.x + r * 0.28f, center.y); lineTo(center.x - r * 0.28f, center.y); close() }
        drawPath(n, Color(0xFFFF5F6D))
        drawPath(s, c.copy(alpha = 0.6f))
    }
}

private fun DrawScope.orbitGlyph(c: Color) {
    val r = size.minDimension / 2
    drawCircle(c, r * 0.45f, center, style = Stroke(1.5f.dp.toPx()))
    rotate(-25f, center) {
        drawOval(c, Offset(center.x - r * 0.95f, center.y - r * 0.32f), Size(r * 1.9f, r * 0.64f), style = Stroke(1.2f.dp.toPx()))
    }
    drawCircle(Color.White, 1.8f.dp.toPx(), center + Offset(r * 0.8f, -r * 0.35f))
}

private fun DrawScope.homeGlyph(c: Color) {
    val r = size.minDimension / 2
    val p = Path().apply {
        moveTo(center.x - r * 0.7f, center.y + r * 0.7f); lineTo(center.x - r * 0.7f, center.y - r * 0.1f)
        lineTo(center.x, center.y - r * 0.75f); lineTo(center.x + r * 0.7f, center.y - r * 0.1f); lineTo(center.x + r * 0.7f, center.y + r * 0.7f)
    }
    drawPath(p, c, style = Stroke(1.5f.dp.toPx(), cap = StrokeCap.Round))
    drawLine(c, Offset(center.x - r * 0.95f, center.y + r * 0.7f), Offset(center.x + r * 0.95f, center.y + r * 0.7f), 1.5f.dp.toPx())
}

// ---------------------------------------------------------------------------------------------------- bottom

@Composable
private fun Bottom(lab: SurveyLab, nav: GlobeNav) {
    lab.version
    val edit = lab.editing
    if (edit != null) { EditPanel(lab, edit); return }
    if (lab.layer != SurveyLab.Layer.SURVEY) return
    AnimatedContent(
        lab.selected,
        transitionSpec = { (slideInVertically(tween(220)) { it / 3 } + fadeIn(tween(220))) togetherWith fadeOut(tween(120)) },
        label = "card",
    ) { sel ->
        when (sel) {
            is SurveyLab.Sel.Sat -> lab.satellite(sel.id)?.let { SatCard(lab, nav, it) }
            is SurveyLab.Sel.Sig -> lab.signal(sel.id)?.let { SignalCard(lab, nav, it) }
            is SurveyLab.Sel.Dep -> lab.deposit(sel.id)?.let { DepositCard(lab, nav, it) }
            is SurveyLab.Sel.Disc -> lab.discovery(sel.id)?.let { DiscoveryCard(lab, nav, it) }
            is SurveyLab.Sel.Hang -> lab.hangar(sel.id)?.let { HangarCard(lab, nav, it) }
            null -> Spacer(Modifier.height(0.dp))
        }
    }
    Spacer(Modifier.height(8.dp))
    SatelliteBar(lab, nav)
}

@Composable
private fun SatelliteBar(lab: SurveyLab, nav: GlobeNav) {
    lab.version
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (s in lab.survey.satellites) {
            val col = SurveyLook.of(s.focus)
            val chosen = (lab.selected as? SurveyLab.Sel.Sat)?.id == s.id
            HudPill(Modifier.height(44.dp), border = if (chosen) col else col.copy(alpha = 0.35f), onClick = {
                lab.select(SurveyLab.Sel.Sat(s.id))
                nav.flyTo(lab.survey.track(s, lab.satAngle(s)), 4_000_000.0)
            }) {
                Spacer(Modifier.width(4.dp))
                ProgressRing(if (s.moving > 0) 1 - s.moving / Survey.MOVE_SECONDS else s.progress, col, 30.dp, moving = s.moving > 0)
                Spacer(Modifier.width(6.dp))
                Column {
                    GameText("Sat ${s.id}", size = 11.sp, weight = FontWeight.Bold, caps = true, color = col, lineHeight = 12.sp)
                    GameText(
                        when { s.moving > 0 -> "Moving"; s.done -> "Mapped"; else -> "${(s.progress * 100).toInt()}%" },
                        size = 12.sp, color = Ui.InkSoft, lineHeight = 13.sp,
                    )
                }
            }
        }
        if (lab.canLaunch) {
            HudPill(Modifier.height(44.dp), border = Ui.Line.copy(alpha = 0.5f), onClick = {
                val c = lab.viewCentre()
                lab.startLaunch(c)
                nav.flyTo(c, ORBIT_ALT)
            }) {
                Spacer(Modifier.width(6.dp))
                GameText("+", size = 20.sp, weight = FontWeight.Bold, color = Ui.Line)
                Spacer(Modifier.width(4.dp))
                GameText("Satellite", size = 11.sp, weight = FontWeight.Bold, caps = true, color = Ui.Ink)
            }
        }
    }
}

@Composable
private fun ProgressRing(f: Double, colour: Color, size: androidx.compose.ui.unit.Dp, moving: Boolean = false) {
    Canvas(Modifier.size(size)) {
        val w = 3.dp.toPx()
        val r = this.size.minDimension / 2 - w
        drawCircle(Color(0x33FFFFFF), r, style = Stroke(w))
        drawArc(if (moving) Color.White else colour, -90f, 360f * f.toFloat().coerceIn(0f, 1f), false,
            Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = Stroke(w, cap = StrokeCap.Round))
        if (f >= 1.0 && !moving) {
            val p = Path().apply {
                moveTo(center.x - r * 0.4f, center.y); lineTo(center.x - r * 0.1f, center.y + r * 0.3f); lineTo(center.x + r * 0.45f, center.y - r * 0.35f)
            }
            drawPath(p, colour, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        } else drawCircle(colour, 2.dp.toPx())
    }
}

// ---------------------------------------------------------------------------------------------------- cards

@Composable
private fun Card(accent: Color, glyph: @Composable () -> Unit, title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    GamePanel(Modifier.fillMaxWidth(), corner = 12.dp, accent = accent.copy(alpha = 0.8f), padding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) { glyph() }
            Spacer(Modifier.width(8.dp))
            GameText(title, Modifier.weight(1f), size = 16.sp, weight = FontWeight.Bold, caps = true, maxLines = 1)
            RoundButton("×", size = 30.dp, colour = Ui.Grey, onClick = onClose)
        }
        Spacer(Modifier.height(6.dp))
        content()
    }
}

@Composable
private fun Status(text: String, colour: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(8.dp)) { drawCircle(colour) }
        Spacer(Modifier.width(6.dp))
        GameText(text, size = 14.sp, weight = FontWeight.SemiBold, color = colour)
    }
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        GameText(label, size = 10.sp, color = Ui.InkFaint, caps = true, lineHeight = 11.sp)
        GameText(value, size = 15.sp, weight = FontWeight.SemiBold, lineHeight = 17.sp, maxLines = 1)
    }
}

@Composable
private fun Refusal(lab: SurveyLab) {
    lab.refusal?.let {
        Spacer(Modifier.height(4.dp))
        GameText(it, size = 13.sp, color = Ui.Bad)
    }
}

private fun focusIcon(f: Focus) = when (f) {
    Focus.ICE -> R.drawable.icon_ice
    Focus.METALS -> R.drawable.icon_metal
    Focus.HELIUM3 -> R.drawable.icon_helium3
    Focus.RARE -> R.drawable.icon_platinum
}

private fun resourceIcon(r: Resource) = when (r) {
    Resource.ICE -> R.drawable.icon_ice
    Resource.ORE -> R.drawable.icon_metal
    Resource.HELIUM3 -> R.drawable.icon_helium3
    Resource.TITANIUM -> R.drawable.icon_titanium
    Resource.PLATINUM -> R.drawable.icon_platinum
}

@Composable
private fun SatGlyph(colour: Color) {
    Canvas(Modifier.size(30.dp)) {
        val u = size.minDimension / 30
        rotate(-35f, center) {
            drawRect(colour.copy(alpha = 0.35f), Offset(center.x - 14 * u, center.y - 4 * u), Size(9 * u, 8 * u))
            drawRect(colour, Offset(center.x - 14 * u, center.y - 4 * u), Size(9 * u, 8 * u), style = Stroke(u))
            drawRect(colour.copy(alpha = 0.35f), Offset(center.x + 5 * u, center.y - 4 * u), Size(9 * u, 8 * u))
            drawRect(colour, Offset(center.x + 5 * u, center.y - 4 * u), Size(9 * u, 8 * u), style = Stroke(u))
            drawRect(Color(0xFF0A111B), Offset(center.x - 4 * u, center.y - 4 * u), Size(8 * u, 8 * u))
            drawRect(Color.White, Offset(center.x - 4 * u, center.y - 4 * u), Size(8 * u, 8 * u), style = Stroke(1.4f * u))
            drawLine(Color.White, Offset(center.x, center.y + 4 * u), Offset(center.x, center.y + 9 * u), u)
        }
    }
}

@Composable
private fun SignalGlyph(colour: Color, unusual: Boolean) {
    Canvas(Modifier.size(32.dp)) {
        drawCircle(Brush.radialGradient(listOf(colour.copy(alpha = 0.7f), colour.copy(alpha = 0.15f), Color.Transparent), center, size.minDimension / 2))
        if (unusual) {
            val d = size.minDimension * 0.22f
            val p = Path().apply { moveTo(center.x, center.y - d); lineTo(center.x + d, center.y); lineTo(center.x, center.y + d); lineTo(center.x - d, center.y); close() }
            drawPath(p, colour, style = Stroke(1.5f.dp.toPx()))
        } else drawCircle(Color.White, 2.5f.dp.toPx())
    }
}

@Composable
private fun FocusChip(f: Focus, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val col = SurveyLook.of(f)
    val shape = cut(6.dp)
    Column(
        modifier.background(if (on) col.copy(alpha = 0.2f) else Color(0x660A111B), shape)
            .border(1.dp, if (on) col else Ui.Edge, shape)
            .clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon3D(focusIcon(f), 26.dp, grey = !on)
        GameText(if (f == Focus.RARE) "Rare" else f.label, size = 10.sp, weight = FontWeight.Bold, caps = true,
            color = if (on) col else Ui.InkSoft, maxLines = 1)
    }
}

@Composable
private fun FocusRow(chosen: Focus, onPick: (Focus) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (f in Focus.entries) FocusChip(f, f == chosen, { onPick(f) }, Modifier.weight(1f))
    }
}

@Composable
private fun SatCard(lab: SurveyLab, nav: GlobeNav, s: Satellite) {
    lab.version
    val col = SurveyLook.of(s.focus)
    Card(col, { SatGlyph(col) }, "Survey satellite ${s.id}", { lab.select(null) }) {
        when {
            s.moving > 0 -> Status("Moving to its new strip · ${SurveyLab.clockText(s.moving)}", Ui.Line)
            s.done -> Status("Strip mapped · ${lab.survey.signals.count { lab.survey.inStrip(s, it.at) && (it.focus == s.focus || it.unusual) }} signals", Ui.Good)
            else -> Status("Mapping ${s.focus.label.lowercase()} · ${(s.progress * 100).toInt()}%", col)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                ProgressRing(if (s.moving > 0) 1 - s.moving / Survey.MOVE_SECONDS else s.progress, col, 58.dp, moving = s.moving > 0)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                GameText("Looking for", size = 10.sp, color = Ui.InkFaint, caps = true)
                Spacer(Modifier.height(3.dp))
                FocusRow(s.focus) { lab.refocus(s, it) }
            }
        }
        Spacer(Modifier.height(6.dp))
        val left = (1 - s.progress) * lab.survey.stripSeconds
        GameText(
            if (s.done || s.moving > 0) "300 km strip · switch what it looks for to map it again"
            else "${SurveyLab.clockText(left)} to finish the strip · switching starts it again",
            size = 12.sp, color = Ui.InkSoft,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TechButton("Move strip", Modifier.weight(1f), colour = Ui.Blue, height = 44.dp, enabled = s.moving <= 0) {
                lab.startMove(s)
                nav.flyTo(lab.viewCentre(), ORBIT_ALT)
            }
            TechButton("Fly to", Modifier.weight(1f), colour = Ui.Line, height = 44.dp) { nav.flyTo(lab.survey.track(s, lab.satAngle(s)), 4_000_000.0) }
        }
    }
}

@Composable
private fun SignalCard(lab: SurveyLab, nav: GlobeNav, g: Signal) {
    lab.version
    val sv = lab.survey
    val col = if (g.unusual) SurveyLook.Unusual else SurveyLook.of(g.focus)
    val title = if (g.unusual) "Unusual signal" else "${g.strength.name.lowercase()} ${g.focus?.label?.lowercase() ?: ""} signal"
    Card(col, { SignalGlyph(col, g.unusual) }, title, { lab.select(null) }) {
        val pr = sv.scanProgress(g)
        when {
            pr != null -> {
                Status("Drone scanning · ${SurveyLab.clockText(pr.left)} left", Ui.Line)
                Spacer(Modifier.height(6.dp))
                GameBar(pr.done, Ui.Line, Modifier.fillMaxWidth(), segments = 16)
            }
            g.scanned && g.found.isNotEmpty() -> Status("${g.found.size} deposit${if (g.found.size == 1) "" else "s"} found", Ui.Good)
            g.scanned && g.oddity != null -> Status("Something unusual found", SurveyLook.Unusual)
            g.scanned -> Status("Nothing found here", Ui.InkSoft)
            else -> {}
        }
        if (g.scanned && g.found.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            for (d in g.found.take(4)) {
                Row(
                    Modifier.fillMaxWidth().clickable { lab.select(SurveyLab.Sel.Dep(d.id)); nav.flyTo(d.centre, GROUND_ALT) }.padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon3D(resourceIcon(d.resource), 26.dp)
                    Spacer(Modifier.width(6.dp))
                    GameText(d.resource.label, Modifier.weight(1f), size = 14.sp, weight = FontWeight.SemiBold)
                    Stars(d.stars, false, SurveyLook.of(d.resource))
                    Spacer(Modifier.width(8.dp))
                    GameText(d.size.label, size = 13.sp, color = Ui.InkSoft)
                    GameText(" ›", size = 15.sp, color = Ui.Line)
                }
            }
        }
        if (!g.scanned && pr == null) {
            Spacer(Modifier.height(8.dp))
            val plan = sv.scanPlan(g)
            val near = sv.nearestHangar(g.at)
            Row {
                if (plan != null) {
                    Figure("From", "${lab.hangarName(plan.first)} · ${Geology.km(plan.first.at, g.at).toInt()} km", Modifier.weight(1.4f))
                    Figure("Scan", "${(plan.second / 60).toInt()} min", Modifier.weight(0.6f))
                    Figure("Drones", "${sv.dronesFree(plan.first)} free", Modifier.weight(0.7f))
                } else if (near != null) {
                    Figure("Nearest hangar", "${lab.hangarName(near.first)} · ${"%,d".format(near.second.toInt())} km", Modifier.weight(1f))
                    Figure("Drone range", "${sv.upgrades.droneRangeKm.toInt()} km", Modifier.weight(0.7f))
                }
            }
            Refusal(lab)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TechButton("Scan", Modifier.weight(1f), colour = Ui.Green, height = 44.dp,
                    enabled = plan != null && sv.dronesFree(plan.first) > 0) { lab.scan(g) }
                TechButton("Fly to", Modifier.weight(1f), colour = Ui.Line, height = 44.dp) { nav.flyTo(g.at, SIGNAL_ALT) }
            }
        }
    }
}

@Composable
private fun Stars(n: Int, bonus: Boolean, colour: Color) {
    Row {
        for (i in 0 until 5) {
            val c = when {
                i < n -> colour
                i == n && bonus -> Ui.Good
                else -> Ui.InkFaint.copy(alpha = 0.6f)
            }
            GameText(if (i < n || (i == n && bonus)) "★" else "☆", size = 15.sp, color = c)
        }
    }
}

@Composable
private fun DepositCard(lab: SurveyLab, nav: GlobeNav, d: Deposit) {
    lab.version
    val col = SurveyLook.of(d.resource)
    Card(col, { Icon3D(resourceIcon(d.resource), 34.dp) }, "${d.resource.label} deposit", { lab.select(null) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Stars(d.stars, d.drilled, col)
            Spacer(Modifier.width(10.dp))
            val pr = lab.survey.drillProgress(d)
            when {
                pr != null -> GameText("Test drilling · ${SurveyLab.clockText(pr.left)} left", size = 14.sp, weight = FontWeight.SemiBold, color = Ui.Line)
                d.drilled -> GameText("Sweet spot marked", size = 14.sp, weight = FontWeight.SemiBold, color = Ui.Good)
                else -> GameText("Revealed", size = 14.sp, weight = FontWeight.SemiBold, color = col)
            }
        }
        lab.survey.drillProgress(d)?.let {
            Spacer(Modifier.height(6.dp))
            GameBar(it.done, Ui.Good, Modifier.fillMaxWidth(), segments = 16)
        }
        Spacer(Modifier.height(8.dp))
        Row {
            Figure("Size", d.size.label, Modifier.weight(1f))
            Figure("One mine lasts", "~${d.size.hours.toInt()} h", Modifier.weight(1.2f))
            Figure("Across", "${(d.radiusKm * 2).toInt()} km", Modifier.weight(0.8f))
        }
        Spacer(Modifier.height(6.dp))
        GameText(
            if (d.drilled) "A mine on the sweet spot gets ${"★".repeat(minOf(5, d.stars + 1))}" else "A test drill finds its sweet spot: one star more for a mine there",
            size = 12.sp, color = Ui.InkSoft,
        )
        Refusal(lab)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val busy = lab.survey.drillProgress(d) != null
            TechButton(if (d.drilled) "Drilled" else "Test drill · ${(Survey.DRILL_SECONDS[d.size.ordinal] / 60).toInt()} min", Modifier.weight(1.3f),
                colour = Ui.Green, height = 44.dp, enabled = !d.drilled && !busy) { lab.drill(d) }
            TechButton("Fly to", Modifier.weight(0.7f), colour = Ui.Line, height = 44.dp) { nav.flyTo(d.centre, GROUND_ALT) }
        }
    }
}

@Composable
private fun DiscoveryCard(lab: SurveyLab, nav: GlobeNav, d: Discovery) {
    lab.version
    val col = SurveyLook.Unusual
    Card(col, { SignalGlyph(col, true) }, if (d.identified) SurveyLab.shortName(d.kind) else "Something unusual", { lab.select(null) }) {
        val pr = lab.survey.drillProgress(d)
        when {
            pr != null -> Status("Test drilling · ${SurveyLab.clockText(pr.left)} left", Ui.Line)
            d.identified -> Status(d.kind.label, col)
            else -> Status("A test drill will show what it is", Ui.InkSoft)
        }
        pr?.let { Spacer(Modifier.height(6.dp)); GameBar(it.done, Ui.Good, Modifier.fillMaxWidth(), segments = 16) }
        Refusal(lab)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TechButton(if (d.identified) "Identified" else "Test drill · 15 min", Modifier.weight(1.3f), colour = Ui.Green, height = 44.dp,
                enabled = !d.identified && pr == null) { lab.drill(d) }
            TechButton("Fly to", Modifier.weight(0.7f), colour = Ui.Line, height = 44.dp) { nav.flyTo(d.centre, GROUND_ALT) }
        }
    }
}

@Composable
private fun HangarCard(lab: SurveyLab, nav: GlobeNav, h: Hangar) {
    lab.version
    val sv = lab.survey
    Card(Ui.Line, {
        Canvas(Modifier.size(28.dp)) {
            val r = size.minDimension / 2 * 0.85f
            val p = Path().apply {
                for (i in 0 until 6) {
                    val a = PI / 6 + i * PI / 3
                    val q = center + Offset((cos(a) * r).toFloat(), (sin(a) * r).toFloat())
                    if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y)
                }
                close()
            }
            drawPath(p, Ui.Line.copy(alpha = 0.25f))
            drawPath(p, Ui.Line, style = Stroke(1.5f.dp.toPx()))
        }
    }, "${lab.hangarName(h)} hangar", { lab.select(null) }) {
        val free = sv.dronesFree(h)
        Status(if (free > 0) "$free drone${if (free == 1) "" else "s"} ready" else "All drones out scanning", if (free > 0) Ui.Good else Ui.Line)
        Spacer(Modifier.height(8.dp))
        Row {
            Figure("Drones", "${sv.upgrades.dronesPerHangar}", Modifier.weight(1f))
            Figure("Range", "${sv.upgrades.droneRangeKm.toInt()} km", Modifier.weight(1f))
            Figure("Scans", "5–10 min", Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        TechButton("Fly to", Modifier.fillMaxWidth(), colour = Ui.Line, height = 44.dp) { nav.flyTo(h.at, WIDE_ALT) }
    }
}

@Composable
private fun EditPanel(lab: SurveyLab, e: SurveyLab.Edit) {
    val col = SurveyLook.of(e.focus)
    GamePanel(Modifier.fillMaxWidth(), corner = 12.dp, accent = col.copy(alpha = 0.8f), padding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SatGlyph(col)
            Spacer(Modifier.width(8.dp))
            GameText(if (e.sat == null) "New survey satellite" else "Move satellite ${e.sat.id}", size = 16.sp, weight = FontWeight.Bold, caps = true)
        }
        Spacer(Modifier.height(4.dp))
        GameText("Drag the globe to swing the strip round. It maps the band all the way round the Moon.", size = 13.sp, color = Ui.InkSoft)
        if (e.sat == null) {
            Spacer(Modifier.height(8.dp))
            FocusRow(e.focus) { lab.editFocus(it) }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TechButton("Cancel", Modifier.weight(0.7f), colour = Ui.Grey, height = 44.dp) { lab.cancelEdit() }
            TechButton(if (e.sat == null) "Launch" else "Move here · 4 min", Modifier.weight(1.3f), colour = Ui.Green, height = 44.dp) { lab.confirmEdit() }
        }
    }
}
