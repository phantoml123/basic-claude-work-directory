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
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
 * The game's look: a mission-control console laid over the base. Chakra Petch lettering, dark slate glass panels
 * with cut corners and thin cyan edge lines, outlined buttons that light up when pressed, and segmented bars. Colour is
 * kept for meaning (cyan for the console, green for good, amber for warnings, red for trouble, each research its own
 * tint); the little 3D icons (tools/models/ui_icons.py) carry the rest. Text is kept short: numbers and icons first,
 * and a tap brings up an explanation where one is needed.
 */

val GameFont = FontFamily(
    Font(R.font.chakra_regular, FontWeight.Normal),
    Font(R.font.chakra_medium, FontWeight.Medium),
    Font(R.font.chakra_semibold, FontWeight.SemiBold),
    Font(R.font.chakra_bold, FontWeight.Bold),
)

object Ui {
    /** Panel glass, top to bottom. */
    val PanelTop = Color(0xEB111A28)
    val PanelBottom = Color(0xEB090E17)
    val Card = Color(0xD9142030)
    val CardDeep = Color(0xD90C1420)
    /** The console's lines: cyan. */
    val Line = Color(0xFF4FD8FF)
    val Shine = Color(0x804FD8FF)
    val Edge = Color(0x2E8FD8FF)
    val Ink = Color(0xFFE3ECF5)
    val InkSoft = Color(0xFF8DA2B8)
    val InkFaint = Color(0xFF56687C)
    val Good = Color(0xFF4FE3A8)
    val Bad = Color(0xFFFF5F6D)
    val Warn = Color(0xFFFFB84D)
    // Button tints: the main action, the second one, and a quiet one.
    val Green = Color(0xFF3FD8B0)
    val Orange = Color(0xFFE8A04C)
    val Violet = Color(0xFF9F95FF)
    val Blue = Color(0xFF4FB4FF)
    val Grey = Color(0xFF6A7C90)
}

/** The console's cut-corner shape: top-left and bottom-right corners clipped. */
fun cut(c: Dp) = CutCornerShape(topStart = c, topEnd = 0.dp, bottomEnd = c, bottomStart = 0.dp)

/** Game lettering. [caps] spaces capitals out, for labels and buttons. */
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
    caps: Boolean = false,
) {
    androidx.compose.material3.Text(
        if (caps) text.uppercase() else text, modifier,
        style = TextStyle(fontFamily = GameFont, fontSize = size, fontWeight = weight, color = color, lineHeight = lineHeight,
            letterSpacing = if (caps) 1.2.sp else 0.2.sp),
        textAlign = align, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    )
}

/**
 * Glass with a cut-corner frame: a thin line all round and short bright ticks beside the cut corners, like a console
 * readout. [accent] tints the frame.
 */
fun Modifier.consoleFrame(corner: Dp, accent: Color? = null, fill: Brush = Brush.verticalGradient(listOf(Ui.PanelTop, Ui.PanelBottom))): Modifier {
    val shape = cut(corner)
    val line = accent ?: Ui.Line
    return this
        .background(fill, shape)
        .border(1.dp, line.copy(alpha = if (accent != null) 0.75f else 0.28f), shape)
        .drawBehind {
            val c = corner.toPx()
            val t = 2.dp.toPx()
            val len = 22.dp.toPx()
            // Ticks along the top and left edges beside the top-left cut, and the bottom and right beside the other.
            drawRect(line.copy(alpha = 0.9f), Offset(c + 3.dp.toPx(), 0f), Size(len, t))
            drawRect(line.copy(alpha = 0.9f), Offset(0f, c + 3.dp.toPx()), Size(t, len * 0.6f))
            drawRect(line.copy(alpha = 0.9f), Offset(size.width - c - 3.dp.toPx() - len, size.height - t), Size(len, t))
            drawRect(line.copy(alpha = 0.9f), Offset(size.width - t, size.height - c - 3.dp.toPx() - len * 0.6f), Size(t, len * 0.6f))
        }
}

/** A console panel. */
@Composable
fun GamePanel(
    modifier: Modifier = Modifier,
    corner: Dp = 14.dp,
    accent: Color? = null,
    padding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.consoleFrame(corner, accent).padding(padding), content = content)
}

/** A smaller readout inside a panel. */
@Composable
fun GameCard(modifier: Modifier = Modifier, accent: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = cut(8.dp)
    Column(
        modifier.background(Brush.verticalGradient(listOf(Ui.Card, Ui.CardDeep)), shape)
            .border(1.dp, accent?.copy(alpha = 0.6f) ?: Ui.Edge, shape).padding(12.dp),
        content = content,
    )
}

/**
 * A console button: dark glass outlined in [colour], lit from inside, brighter when pressed. [icon] is one of the 3D
 * icons. The label is never cut short: it shrinks to fit instead.
 */
@Composable
fun TechButton(
    text: String?,
    modifier: Modifier = Modifier,
    colour: Color = Ui.Green,
    icon: Int? = null,
    enabled: Boolean = true,
    height: Dp = 50.dp,
    textSize: TextUnit = 15.sp,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val c = if (enabled) colour else Ui.Grey
    val shape = cut(10.dp)
    val glow = if (pressed && enabled) 0.42f else 0.2f
    Row(
        modifier.heightIn(min = height)
            .background(Brush.verticalGradient(listOf(c.copy(alpha = glow), c.copy(alpha = glow * 0.35f))), shape)
            .background(Color(0x99080D15), shape)
            .border(1.dp, c.copy(alpha = if (enabled) 0.95f else 0.4f), shape)
            .clickable(source, null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon3D(icon, (height * 0.62f).coerceAtMost(34.dp), Modifier.alpha(if (enabled) 1f else 0.5f), grey = !enabled)
            if (text != null) Spacer(Modifier.width(6.dp))
        }
        if (text != null) FitText(text, textSize, if (enabled) c.lighten(0.55f) else Ui.InkFaint)
    }
}

/** One line of capitals that shrinks (rather than being cut off) when there isn't room. */
@Composable
private fun FitText(text: String, size: TextUnit, colour: Color) {
    var scale by remember(text) { mutableFloatStateOf(1f) }
    androidx.compose.material3.Text(
        text.uppercase(),
        style = TextStyle(fontFamily = GameFont, fontSize = size * scale, fontWeight = FontWeight.Bold, color = colour, letterSpacing = 1.sp),
        maxLines = 1, softWrap = false,
        onTextLayout = { if (it.hasVisualOverflow && scale > 0.6f) scale *= 0.9f },
    )
}

/** A big icon-over-label button for the bar along the bottom. */
@Composable
fun NavButton(text: String, icon: Int, modifier: Modifier = Modifier, colour: Color = Ui.Line, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shape = cut(10.dp)
    Column(
        modifier.background(Brush.verticalGradient(listOf(colour.copy(alpha = if (pressed) 0.38f else 0.16f), Color(0xCC080D15))), shape)
            .border(1.dp, colour.copy(alpha = 0.85f), shape)
            .clickable(source, null, onClick = onClick)
            .padding(top = 6.dp, bottom = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon3D(icon, 34.dp)
        FitText(text, 13.sp, colour.lighten(0.55f))
    }
}

/** For screens not yet moved over: the same as [TechButton]. */
@Composable
fun CandyButton(
    text: String?,
    modifier: Modifier = Modifier,
    colour: Color = Ui.Green,
    icon: Int? = null,
    enabled: Boolean = true,
    height: Dp = 50.dp,
    textSize: TextUnit = 15.sp,
    onClick: () -> Unit,
) = TechButton(text, modifier, colour, icon, enabled, height, textSize, onClick)

/** A small square console button (close, back, turn). */
@Composable
fun RoundButton(label: String, modifier: Modifier = Modifier, size: Dp = 38.dp, colour: Color = Ui.Line, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shape = cut(7.dp)
    Box(
        modifier.size(size)
            .background(if (pressed) colour.copy(alpha = 0.35f) else Color(0xCC0A111B), shape)
            .border(1.dp, colour.copy(alpha = 0.7f), shape)
            .clickable(source, null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { GameText(label, size = (size.value * 0.42f).sp, weight = FontWeight.Bold, color = colour.lighten(0.5f)) }
}

/** A readout on the HUD: an icon and a number (and maybe a little rate or a bar), tappable for an explanation. */
@Composable
fun HudPill(
    modifier: Modifier = Modifier,
    border: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = cut(6.dp)
    Row(
        modifier
            .background(Brush.verticalGradient(listOf(Ui.PanelTop, Ui.PanelBottom)), shape)
            .border(1.dp, border ?: Ui.Edge, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 4.dp, end = 9.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** A segmented bar, [frac] full: [colour] for the filled part, [empty] for the rest. */
@Composable
fun GameBar(frac: Double, colour: Color, modifier: Modifier = Modifier.width(44.dp), segments: Int = 8,
            empty: Color = Color(0x33FFFFFF), height: Dp = 7.dp) {
    val f = frac.toFloat().coerceIn(0f, 1f)
    androidx.compose.foundation.Canvas(modifier.height(height)) {
        val gap = 1.5.dp.toPx()
        val w = (size.width - gap * (segments - 1)) / segments
        for (i in 0 until segments) {
            val x = i * (w + gap)
            val lit = ((f * segments) - i).coerceIn(0f, 1f)
            drawRect(empty, Offset(x, 0f), Size(w, size.height))
            if (lit > 0) drawRect(colour, Offset(x, 0f), Size(w * lit, size.height))
        }
    }
}

/** An on/off switch in the console style. */
@Composable
fun TechToggle(on: Boolean, onChange: (Boolean) -> Unit) {
    val shape = cut(5.dp)
    Row(
        Modifier.background(Color(0xCC080D15), shape).border(1.dp, if (on) Ui.Good else Ui.Grey, shape).clickable { onChange(!on) }
            .padding(2.dp),
    ) {
        for (side in listOf(false, true)) {
            val lit = side == on
            Box(Modifier.width(30.dp).height(22.dp).background(if (lit) (if (on) Ui.Good else Ui.Grey).copy(alpha = 0.35f) else Color.Transparent, shape),
                contentAlignment = Alignment.Center) {
                GameText(if (side) "On" else "Off", size = 10.sp, weight = FontWeight.Bold, caps = true,
                    color = if (lit) Ui.Ink else Ui.InkFaint)
            }
        }
    }
}

/** The ★ that puts something on your saving list (lit when it's on it). */
@Composable
fun WishButton(on: Boolean, onClick: () -> Unit) {
    RoundButton(if (on) "★" else "☆", size = 36.dp, colour = if (on) Ui.Warn else Ui.Grey, onClick = onClick)
}

/** A thin upright divider between readouts in a strip. */
@Composable
fun StripDivider() = Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(22.dp).background(Ui.Edge))

// ---- 3D icons ----

/** One of the 3D icons (drawn smoothly at any size). [grey] shows it without colour (something still locked). */
@Composable
fun Icon3D(res: Int, size: Dp, modifier: Modifier = Modifier, grey: Boolean = false) {
    val bitmap = ImageBitmap.imageResource(res)
    val painter = remember(bitmap) { BitmapPainter(bitmap, filterQuality = FilterQuality.High) }
    Image(painter, null, modifier.size(size),
        colorFilter = if (grey) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.1f) }) else null)
}

/** A material's rarity colour: grey for common, yellow for rare, purple for epic (behind its icon everywhere). */
fun rarityColor(r: com.scrollrevise.app.game.Rarity): Color = when (r) {
    com.scrollrevise.app.game.Rarity.COMMON -> Color(0xFF8C95A3)
    com.scrollrevise.app.game.Rarity.RARE -> Color(0xFFFFC83D)
    com.scrollrevise.app.game.Rarity.EPIC -> Color(0xFFB45CFF)
}

/** A material's icon on its rarity's background (grey, yellow or purple). */
@Composable
fun MaterialIcon(r: Res, size: Dp, modifier: Modifier = Modifier, grey: Boolean = false) {
    val c = rarityColor(r.rarity)
    val shape = cut(size * 0.22f)
    Box(
        modifier.size(size).background(Brush.radialGradient(listOf(c.copy(alpha = 0.42f), c.copy(alpha = 0.14f))), shape)
            .border(1.dp, c.copy(alpha = 0.75f), shape),
        contentAlignment = Alignment.Center,
    ) { Icon3D(resIcon(r), size * 0.92f, grey = grey) }
}

/** A material's icon (on its rarity's background) and an amount, red when there isn't [enough]. */
@Composable
fun MaterialAmount(r: Res, text: String, enough: Boolean = true, size: Dp = 22.dp, textSize: TextUnit = 15.sp, colour: Color = Ui.Ink) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        MaterialIcon(r, size)
        Spacer(Modifier.width(3.dp))
        GameText(text, size = textSize, weight = FontWeight.SemiBold, color = if (enough) colour else Ui.Bad, maxLines = 1)
    }
}

fun resIcon(r: Res): Int = when (r) {
    Res.REGOLITH -> R.drawable.icon_regolith
    Res.ICE -> R.drawable.icon_ice
    Res.WATER -> R.drawable.icon_water
    Res.METAL -> R.drawable.icon_metal
    Res.HELIUM3 -> R.drawable.icon_helium3
    Res.FUEL -> R.drawable.icon_fuel
    Res.COMPONENTS -> R.drawable.icon_components
    Res.TITANIUM -> R.drawable.icon_titanium
    Res.LITHIUM -> R.drawable.icon_lithium
    Res.PLATINUM -> R.drawable.icon_platinum
    Res.CARBON -> R.drawable.icon_carbon
    Res.SILICON -> R.drawable.icon_silicon
    Res.ARGON -> R.drawable.icon_argon
    Res.AXIOMITE -> R.drawable.icon_axiomite
    Res.QUANTIUM -> R.drawable.icon_quantium
    Res.LOGICITE -> R.drawable.icon_logicite
}

fun researchIcon(r: Research): Int = when (r) {
    Research.BITS -> R.drawable.icon_bits
    Research.SPARKS -> R.drawable.icon_sparks
    Research.PROOFS -> R.drawable.icon_proofs
}

/**
 * Every building's picture (its model, rendered by tools/models/ui_icons.py), listed by name: the release build drops
 * resources nothing refers to, so they can't be looked up by name at run time.
 */
private val thumbs: Map<String, Int> = mapOf(
    "acid_condenser" to R.drawable.thumb_acid_condenser,
    "assembler" to R.drawable.thumb_assembler,
    "brine_well" to R.drawable.thumb_brine_well,
    "battery" to R.drawable.thumb_battery,
    "carbon_cracker" to R.drawable.thumb_carbon_cracker,
    "concentrator" to R.drawable.thumb_concentrator,
    "cryo_vault" to R.drawable.thumb_cryo_vault,
    "data_core" to R.drawable.thumb_data_core,
    "deep_bore" to R.drawable.thumb_deep_bore,
    "defence" to R.drawable.thumb_defence,
    "dredge" to R.drawable.thumb_dredge,
    "drill" to R.drawable.thumb_drill,
    "drone_bay" to R.drawable.thumb_drone_bay,
    "fission" to R.drawable.thumb_fission,
    "flux_tap" to R.drawable.thumb_flux_tap,
    "fuel_cell" to R.drawable.thumb_fuel_cell,
    "fuel_refinery" to R.drawable.thumb_fuel_refinery,
    "fusion" to R.drawable.thumb_fusion,
    "helios" to R.drawable.thumb_helios,
    "ice_miner" to R.drawable.thumb_ice_miner,
    "lab" to R.drawable.thumb_lab,
    "landing_pad" to R.drawable.thumb_landing_pad,
    "launch_pad" to R.drawable.thumb_launch_pad,
    "lift_cell" to R.drawable.thumb_lift_cell,
    "mass_driver" to R.drawable.thumb_mass_driver,
    "radiator" to R.drawable.thumb_radiator,
    "receiver" to R.drawable.thumb_receiver,
    "ring_station" to R.drawable.thumb_ring_station,
    "sabatier" to R.drawable.thumb_sabatier,
    "shipyard" to R.drawable.thumb_shipyard,
    "silicon_works" to R.drawable.thumb_silicon_works,
    "sky_foundry" to R.drawable.thumb_sky_foundry,
    "smelter" to R.drawable.thumb_smelter,
    "solar" to R.drawable.thumb_solar,
    "storage" to R.drawable.thumb_storage,
    "thermal_storage" to R.drawable.thumb_thermal_storage,
    "ti_refinery" to R.drawable.thumb_ti_refinery,
    "transmitter" to R.drawable.thumb_transmitter,
    "water_plant" to R.drawable.thumb_water_plant,
)

/** A building's picture, or null if there isn't one. */
fun buildingThumb(type: String): Int? = thumbs[type]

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
    Row(modifier.padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).background(Ui.Line, cut(2.dp)))
        Spacer(Modifier.width(6.dp))
        GameText(text, size = 14.sp, weight = FontWeight.Bold, color = Ui.Line.lighten(0.4f), caps = true)
    }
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
            GameText(title, size = 20.sp, weight = FontWeight.Bold, maxLines = 1, caps = true)
            if (sub != null) GameText(sub, size = 13.sp, color = Ui.InkSoft, maxLines = 2)
        }
        RoundButton("✕", onClick = onClose)
    }
}
