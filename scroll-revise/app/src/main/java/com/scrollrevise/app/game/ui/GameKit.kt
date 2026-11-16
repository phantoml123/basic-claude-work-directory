package com.scrollrevise.app.game.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.R
import com.scrollrevise.app.game.Res
import com.scrollrevise.app.game.Research

/*
 * The game's look: rounded Fredoka lettering, chunky glossy panels and "candy" buttons that squash when pressed, and
 * little 3D icons rendered in the same toy style as the buildings (tools/models/ui_icons.py). Text is kept short:
 * numbers and icons first, and a tap brings up an explanation where one is needed.
 */

val GameFont = FontFamily(
    Font(R.font.fredoka_regular, FontWeight.Normal),
    Font(R.font.fredoka_medium, FontWeight.Medium),
    Font(R.font.fredoka_semibold, FontWeight.SemiBold),
    Font(R.font.fredoka_bold, FontWeight.Bold),
)

object Ui {
    val PanelTop = Color(0xF22B3354)
    val PanelBottom = Color(0xF2181D33)
    val Card = Color(0xFF232A47)
    val CardDeep = Color(0xFF1A2038)
    val Shine = Color(0x55FFFFFF)
    val Edge = Color(0x22FFFFFF)
    val Ink = Color(0xFFF5F3FF)
    val InkSoft = Color(0xFFAAB2D4)
    val InkFaint = Color(0xFF6E779C)
    val Good = Color(0xFF6BE39A)
    val Bad = Color(0xFFFF6B6B)
    val Warn = Color(0xFFFFC857)
    val Green = Color(0xFF39C877)
    val Orange = Color(0xFFFF8A3D)
    val Violet = Color(0xFF8E6BFF)
    val Blue = Color(0xFF4C8DFF)
    val Grey = Color(0xFF59607A)
}

/** Game lettering. */
@Composable
fun GameText(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 15.sp,
    weight: FontWeight = FontWeight.Medium,
    color: Color = Ui.Ink,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    lineHeight: TextUnit = TextUnit.Unspecified,
) {
    androidx.compose.material3.Text(
        text, modifier,
        style = TextStyle(fontFamily = GameFont, fontSize = size, fontWeight = weight, color = color, lineHeight = lineHeight),
        textAlign = align, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    )
}

/** A rounded, glossy panel: a navy gradient with a light top edge, like a plastic toy console. */
@Composable
fun GamePanel(
    modifier: Modifier = Modifier,
    corner: Dp = 22.dp,
    accent: Color? = null,
    padding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(corner)
    Column(
        modifier
            .shadow(12.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .background(Brush.verticalGradient(listOf(Ui.PanelTop, Ui.PanelBottom)), shape)
            .border(1.5.dp, Brush.verticalGradient(listOf(accent?.copy(alpha = 0.9f) ?: Ui.Shine, Ui.Edge)), shape)
            .padding(padding),
        content = content,
    )
}

/** A smaller rounded card inside a panel. */
@Composable
fun GameCard(modifier: Modifier = Modifier, accent: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.background(Brush.verticalGradient(listOf(Ui.Card, Ui.CardDeep)), shape)
            .border(1.dp, accent?.copy(alpha = 0.7f) ?: Ui.Edge, shape).padding(12.dp),
        content = content,
    )
}

/**
 * A chunky "candy" button: glossy colour with a darker lip under it, that squashes down when pressed. [icon] is one of
 * the 3D icons.
 */
@Composable
fun CandyButton(
    text: String?,
    modifier: Modifier = Modifier,
    colour: Color = Ui.Green,
    icon: Int? = null,
    enabled: Boolean = true,
    height: Dp = 54.dp,
    textSize: TextUnit = 17.sp,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val c = if (enabled) colour else Ui.Grey
    val lip = if (pressed && enabled) 1.dp else 4.dp
    val shape = RoundedCornerShape(16.dp)
    Box(modifier.heightIn(min = height + 4.dp).clickable(source, null, enabled = enabled, onClick = onClick)) {
        Box(Modifier.fillMaxWidth().height(height).offset(y = 4.dp).background(c.darken(0.45f), shape))
        Row(
            Modifier.fillMaxWidth().height(height).offset(y = 4.dp - lip)
                .background(Brush.verticalGradient(listOf(c.lighten(0.22f), c, c.darken(0.12f))), shape)
                .border(1.5.dp, Brush.verticalGradient(listOf(Color(0x88FFFFFF), Color.Transparent)), shape)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon3D(icon, height * 0.72f, Modifier.alpha(if (enabled) 1f else 0.6f))
                if (text != null) Spacer(Modifier.width(6.dp))
            }
            if (text != null) GameText(text, size = textSize, weight = FontWeight.Bold, color = if (enabled) Color.White else Color(0xFFD0D3E0),
                maxLines = 1)
        }
    }
}

/** A small round button (close, back, turn). */
@Composable
fun RoundButton(label: String, modifier: Modifier = Modifier, size: Dp = 40.dp, colour: Color = Ui.Card, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        modifier.size(size).scale(if (pressed) 0.92f else 1f)
            .shadow(6.dp, CircleShape)
            .background(Brush.verticalGradient(listOf(colour.lighten(0.15f), colour.darken(0.2f))), CircleShape)
            .border(1.5.dp, Brush.verticalGradient(listOf(Ui.Shine, Color.Transparent)), CircleShape)
            .clickable(source, null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { GameText(label, size = (size.value * 0.45f).sp, weight = FontWeight.Bold) }
}

/** A pill on the HUD: an icon and a number (and maybe a little rate or a bar), tappable for an explanation. */
@Composable
fun HudPill(
    modifier: Modifier = Modifier,
    border: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .shadow(6.dp, shape)
            .background(Brush.verticalGradient(listOf(Ui.PanelTop, Ui.PanelBottom)), shape)
            .border(1.5.dp, border ?: Ui.Edge, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 4.dp, end = 11.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** A bar, [frac] full. */
@Composable
fun GameBar(frac: Double, colour: Color, modifier: Modifier = Modifier.width(44.dp)) {
    Box(modifier.height(8.dp).background(Color(0x40000000), RoundedCornerShape(4.dp))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(frac.toFloat().coerceIn(0f, 1f))
            .background(Brush.verticalGradient(listOf(colour.lighten(0.3f), colour)), RoundedCornerShape(4.dp)))
    }
}

// ---- 3D icons ----

/** One of the 3D icons (drawn smoothly at any size). [grey] shows it without colour (something still locked). */
@Composable
fun Icon3D(res: Int, size: Dp, modifier: Modifier = Modifier, grey: Boolean = false) {
    val bitmap = ImageBitmap.imageResource(res)
    val painter = remember(bitmap) { BitmapPainter(bitmap, filterQuality = FilterQuality.High) }
    Image(painter, null, modifier.size(size),
        colorFilter = if (grey) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.1f) }) else null)
}

fun resIcon(r: Res): Int = when (r) {
    Res.REGOLITH -> R.drawable.icon_regolith
    Res.ICE -> R.drawable.icon_ice
    Res.WATER -> R.drawable.icon_water
    Res.METAL -> R.drawable.icon_metal
    Res.HELIUM3 -> R.drawable.icon_helium3
    Res.FUEL -> R.drawable.icon_fuel
    Res.CARBON -> R.drawable.icon_carbon
    Res.SILICON -> R.drawable.icon_silicon
    Res.ARGON -> R.drawable.icon_argon
}

fun researchIcon(r: Research): Int = when (r) {
    Research.BITS -> R.drawable.icon_bits
    Research.SPARKS -> R.drawable.icon_sparks
    Research.PROOFS -> R.drawable.icon_proofs
}

private val thumbs = HashMap<String, Int>()

/** A building's picture (its model, rendered), or null if there isn't one. */
fun buildingThumb(type: String): Int? = thumbs.getOrPut(type) {
    runCatching { R.drawable::class.java.getField("thumb_$type").getInt(null) }.getOrDefault(0)
}.takeIf { it != 0 }

private val globes = HashMap<String, ImageBitmap?>()

/** A world's little globe, from the Solar System map's pictures. */
fun worldGlobe(context: Context, id: String): ImageBitmap? = globes.getOrPut(id) {
    runCatching { context.assets.open("game/map/$id.png").use { BitmapFactory.decodeStream(it).asImageBitmap() } }.getOrNull()
}

/** A world's globe as an icon. */
@Composable
fun WorldIcon(id: String, size: Dp) {
    val context = LocalContext.current
    val bmp = remember(id) { worldGlobe(context, id) }
    if (bmp != null) {
        val painter = remember(bmp) { BitmapPainter(bmp, filterQuality = FilterQuality.High) }
        Image(painter, null, Modifier.size(size))
    } else {
        WorldGlobe(id, size)
    }
}

/** A cost or amount: a 3D icon and a number, red where you're short. */
@Composable
fun IconAmount(icon: Int, text: String, enough: Boolean = true, size: Dp = 22.dp, textSize: TextUnit = 15.sp, colour: Color = Ui.Ink) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon3D(icon, size)
        Spacer(Modifier.width(2.dp))
        GameText(text, size = textSize, weight = FontWeight.SemiBold, color = if (enough) colour else Ui.Bad, maxLines = 1)
    }
}

/** A section heading inside a panel. */
@Composable
fun GameHeading(text: String, modifier: Modifier = Modifier) {
    GameText(text, modifier.padding(top = 6.dp, bottom = 4.dp), size = 18.sp, weight = FontWeight.Bold)
}

/** A sheet's title bar: an icon, a title, and a round close button. */
@Composable
fun SheetTitle(title: String, icon: Int?, onClose: () -> Unit, sub: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        if (icon != null) {
            Icon3D(icon, 40.dp)
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f)) {
            GameText(title, size = 22.sp, weight = FontWeight.Bold, maxLines = 1)
            if (sub != null) GameText(sub, size = 13.sp, color = Ui.InkSoft, maxLines = 1)
        }
        RoundButton("✕", onClick = onClose)
    }
}
