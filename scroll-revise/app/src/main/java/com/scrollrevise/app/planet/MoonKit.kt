package com.scrollrevise.app.planet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.game.Research
import com.scrollrevise.app.game.ui.GamePanel
import com.scrollrevise.app.game.ui.GameText
import com.scrollrevise.app.game.ui.Icon3D
import com.scrollrevise.app.game.ui.RoundButton
import com.scrollrevise.app.game.ui.Ui
import com.scrollrevise.app.game.ui.cut
import com.scrollrevise.app.game.ui.fmt
import com.scrollrevise.app.game.ui.researchColor
import com.scrollrevise.app.game.ui.researchIcon
import kotlin.math.abs

/*
 * The Moon screen's shared pieces: cards, sheets, the figures and cost rows on them, and the small gauges that say what's
 * happening in words as well as numbers.
 */

/** A card for something tapped: its picture, name and a line under it, and a close button. */
@Composable
internal fun MoonCard(title: String, sub: String?, model: String?, onClose: () -> Unit, accent: Color = Ui.Line.copy(alpha = 0.7f),
                      content: @Composable ColumnScope.() -> Unit) {
    GamePanel(Modifier.fillMaxWidth(), corner = 12.dp, accent = accent, padding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (model != null) {
                Thumb(model, Modifier.size(56.dp, 42.dp).border(1.dp, Ui.Edge, cut(6.dp)))
                Spacer(Modifier.width(8.dp))
            }
            Column(Modifier.weight(1f)) {
                GameText(title, size = 16.sp, weight = FontWeight.Bold, caps = true, maxLines = 1)
                if (sub != null) GameText(sub, size = 12.sp, color = Ui.InkSoft, maxLines = 1)
            }
            RoundButton("×", size = 32.dp, colour = Ui.Grey, onClick = onClose)
        }
        Spacer(Modifier.height(6.dp))
        content()
    }
}

/** A sheet that rises from the bottom over a dimmed view; tapping outside closes it. */
@Composable
internal fun SheetFrame(title: String, onClose: () -> Unit, sub: String? = null, tall: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xB0000000)).clickable(onClick = onClose)) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = if (tall) 760.dp else 640.dp).navigationBarsPadding()
                .background(Brush.verticalGradient(listOf(Color(0xF4101826), Color(0xF8070B12))), cut(16.dp))
                .border(1.dp, Ui.Edge, cut(16.dp)).clickable(enabled = false) {}.padding(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    GameText(title, size = 20.sp, weight = FontWeight.Bold, caps = true, maxLines = 1)
                    if (sub != null) GameText(sub, size = 12.sp, color = Ui.InkSoft, maxLines = 2)
                }
                RoundButton("✕", onClick = onClose)
            }
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

/** A section heading in a sheet: a label with a line after it. */
@Composable
internal fun SectionHead(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        GameText(text, size = 12.sp, weight = FontWeight.Bold, color = Ui.Line, caps = true)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f).height(1.dp).background(Ui.Edge))
        trailing()
    }
}

/** Small explaining text. */
@Composable
internal fun Explain(text: String, modifier: Modifier = Modifier, colour: Color = Ui.InkSoft) {
    GameText(text, modifier, size = 12.sp, color = colour, lineHeight = 16.sp)
}

/** A card's figures: a small label over a value. */
@Composable
internal fun Fig(label: String, value: String, modifier: Modifier = Modifier, colour: Color = Ui.Ink) {
    Column(modifier) {
        GameText(label, size = 10.sp, color = Ui.InkFaint, caps = true, lineHeight = 11.sp)
        GameText(value, size = 14.sp, weight = FontWeight.SemiBold, lineHeight = 16.sp, maxLines = 1, color = colour)
    }
}

/** A building's state as a coloured dot and words. */
@Composable
internal fun StatusLine(text: String) {
    val col = statusColour(text)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(8.dp)) { drawCircle(col) }
        Spacer(Modifier.width(6.dp))
        GameText(text, size = 14.sp, weight = FontWeight.SemiBold, color = col, maxLines = 2)
    }
}

internal fun statusColour(text: String) = when {
    text.startsWith("Running") || text.startsWith("In sunlight") || text.startsWith("Ready") -> Ui.Good
    text.startsWith("Building") || text.startsWith("Upgrading") -> Ui.Line
    text.startsWith("Paused") -> Ui.InkSoft
    text.startsWith("No power") || text.startsWith("Deposit worked out") -> Ui.Bad
    else -> Ui.Warn
}

/** Research of one subject: its icon and the amount, coloured by whether you have enough. */
@Composable
internal fun ResearchCost(r: Research, n: Double, have: Double, iconSize: Dp = 20.dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon3D(researchIcon(r), iconSize)
        GameText(fmt(n), size = 13.sp, weight = FontWeight.SemiBold, color = if (have >= n - 1e-9) researchColor(r) else Ui.Bad)
    }
}

/**
 * What something costs: its research (paid when you start it) and its materials (brought to it by the drones), each
 * coloured by whether there's enough of it now.
 */
@Composable
internal fun CostRow(session: MoonSession, cost: Map<Mat, Double>, at: Outpost?, research: Pair<Research, Double>? = null) {
    session.version
    Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (research != null && research.second > 0) {
            ResearchCost(research.first, research.second, session.colony.research.getValue(research.first))
            if (cost.isNotEmpty()) Box(Modifier.width(1.dp).height(18.dp).background(Ui.Edge))
        }
        for ((m, n) in cost) MatAmount(m, n, enough = (at?.has(m) ?: 0.0) >= n - 1e-9)
    }
}

/**
 * A power gauge: how much of what's made is being used. The filled part is what's in use, the outline what's made; it
 * turns amber when nearly all is used and red when there isn't enough.
 */
@Composable
internal fun PowerGauge(made: Double, used: Double, short: Boolean, modifier: Modifier = Modifier, height: Dp = 10.dp) {
    val colour = when { short -> Ui.Bad; used > made * 0.9 -> Ui.Warn; else -> Ui.Good }
    Canvas(modifier.height(height)) {
        val r = CornerRadius(2.dp.toPx())
        val full = maxOf(made, used, 1e-6)
        drawRoundRect(Color(0x26FFFFFF), size = size, cornerRadius = r)
        drawRoundRect(colour.copy(alpha = 0.22f), size = Size(size.width * (made / full).toFloat(), size.height), cornerRadius = r)
        drawRoundRect(colour, size = Size(size.width * (minOf(used, made) / full).toFloat(), size.height), cornerRadius = r)
        if (used > made) drawRoundRect(Ui.Bad.copy(alpha = 0.55f), Offset(size.width * (made / full).toFloat(), 0f),
            Size(size.width * ((used - made) / full).toFloat(), size.height), cornerRadius = r)
    }
}

/** A thin fill bar (how full a store is). */
@Composable
internal fun FillBar(frac: Double, colour: Color, modifier: Modifier = Modifier, height: Dp = 4.dp) {
    Canvas(modifier.height(height)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(Color(0x26FFFFFF), size = size, cornerRadius = r)
        drawRoundRect(colour, size = Size(size.width * frac.toFloat().coerceIn(0f, 1f), size.height), cornerRadius = r)
    }
}

/** A rate in words: "+12 a min" (green), "−5 a min", or "steady". */
internal fun rateText(perSecond: Double): Pair<String, Color> {
    val m = perSecond * 60
    return when {
        abs(m) < 0.3 -> "steady" to Ui.InkFaint
        m > 0 -> "+${fmt(m)}/min" to Ui.Good
        else -> "−${fmt(-m)}/min" to Ui.Warn
    }
}

/** A row of choices, one lit: the store's Share / Keep / Bring here. */
@Composable
internal fun <T> Segmented(options: List<Pair<T, String>>, chosen: T, colourOf: (T) -> Color, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    val shape = cut(5.dp)
    Row(modifier.background(Color(0xCC080D15), shape).border(1.dp, Ui.Edge, shape).padding(2.dp)) {
        for ((v, label) in options) {
            val on = v == chosen
            val c = colourOf(v)
            Box(
                Modifier.weight(1f).height(30.dp).background(if (on) c.copy(alpha = 0.28f) else Color.Transparent, shape)
                    .then(if (on) Modifier.border(1.dp, c, shape) else Modifier).clickable { onPick(v) }.padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                GameText(label, size = 11.sp, weight = FontWeight.Bold, caps = true, maxLines = 1, color = if (on) Ui.Ink else Ui.InkSoft)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------- the store's choices

internal fun supplyName(s: Supply) = when (s) { Supply.SHARE -> "Share"; Supply.KEEP -> "Keep"; Supply.GATHER -> "Bring here" }

internal fun supplyColour(s: Supply) = when (s) { Supply.SHARE -> Ui.Line; Supply.KEEP -> Ui.Warn; Supply.GATHER -> Ui.Good }

internal fun supplyMeaning(s: Supply) = when (s) {
    Supply.SHARE -> "What it doesn't need goes to outposts that do."
    Supply.KEEP -> "It all stays here: none is sent out."
    Supply.GATHER -> "The others send all they can spare, up to this store's room."
}
