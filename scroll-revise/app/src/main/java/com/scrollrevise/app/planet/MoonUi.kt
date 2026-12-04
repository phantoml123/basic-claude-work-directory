package com.scrollrevise.app.planet

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.R
import com.scrollrevise.app.game.ui.GameText
import com.scrollrevise.app.game.ui.Icon3D
import com.scrollrevise.app.game.ui.Ui
import com.scrollrevise.app.game.ui.cut
import com.scrollrevise.app.game.ui.fmt

/** Each material's 3D icon (ore uses the regolith one, tinted blue: it's what's left of the old game's icons). */
fun matIcon(m: Mat): Int = when (m) {
    Mat.REGOLITH -> R.drawable.icon_regolith
    Mat.ORE -> R.drawable.icon_regolith
    Mat.ICE -> R.drawable.icon_ice
    Mat.WATER -> R.drawable.icon_water
    Mat.METAL -> R.drawable.icon_metal
    Mat.FUEL -> R.drawable.icon_fuel
    Mat.COMPONENTS -> R.drawable.icon_components
    Mat.HELIUM3 -> R.drawable.icon_helium3
    Mat.TITANIUM -> R.drawable.icon_titanium
    Mat.PLATINUM -> R.drawable.icon_platinum
}

/** Each material's colour (for loads on links and role dots). No orange anywhere. */
fun matColour(m: Mat): Color = when (m) {
    Mat.REGOLITH -> Color(0xFFA9A6A0)
    Mat.ORE -> Color(0xFF6F96FF)
    Mat.ICE -> Color(0xFFBFE9FF)
    Mat.WATER -> Color(0xFF4FB0FF)
    Mat.METAL -> Color(0xFFC9D1DC)
    Mat.FUEL -> Color(0xFF9F95FF)
    Mat.COMPONENTS -> Color(0xFF8FD3C8)
    Mat.HELIUM3 -> Color(0xFF4FE3A8)
    Mat.TITANIUM -> Color(0xFFA9C4DE)
    Mat.PLATINUM -> Color(0xFFE9F0F7)
}

/** A material's icon on its rarity's background (grey common, yellow rare). */
@Composable
fun MatIcon(m: Mat, size: Dp, modifier: Modifier = Modifier) {
    val c = if (m.rare) Color(0xFFFFC83D) else Color(0xFF8C95A3)
    val shape = cut(size * 0.22f)
    Box(
        modifier.size(size).background(Brush.radialGradient(listOf(c.copy(alpha = 0.38f), c.copy(alpha = 0.12f))), shape)
            .border(1.dp, c.copy(alpha = 0.7f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (m == Mat.ORE) Image(painterResource(matIcon(m)), null, Modifier.size(size * 0.92f),
            colorFilter = ColorFilter.tint(Color(0xFF6F96FF), androidx.compose.ui.graphics.BlendMode.Modulate))
        else Icon3D(matIcon(m), size * 0.92f)
    }
}

/** A material and an amount: red when short. */
@Composable
fun MatAmount(m: Mat, n: Double, enough: Boolean = true, size: Dp = 20.dp, text: TextUnit = 13.sp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        MatIcon(m, size)
        Spacer(Modifier.width(3.dp))
        GameText(fmt(n), size = text, weight = FontWeight.SemiBold, color = if (enough) Ui.Ink else Ui.Bad, maxLines = 1)
    }
}

/** A building's picture (from its render). */
fun thumb(model: String): Int = when (model) {
    "hub" -> R.drawable.thumb_hub
    "solar" -> R.drawable.thumb_solar
    "battery" -> R.drawable.thumb_battery
    "fuel_cell" -> R.drawable.thumb_fuel_cell
    "fission" -> R.drawable.thumb_fission
    "fusion" -> R.drawable.thumb_fusion
    "bore" -> R.drawable.thumb_bore
    "ice_miner" -> R.drawable.thumb_ice_miner
    "he3" -> R.drawable.thumb_he3
    "smelter" -> R.drawable.thumb_smelter
    "water_plant" -> R.drawable.thumb_water_plant
    "assembler" -> R.drawable.thumb_assembler
    "storage" -> R.drawable.thumb_storage
    "launch" -> R.drawable.thumb_launch
    "survey_hangar" -> R.drawable.thumb_survey_hangar
    "hopper_port" -> R.drawable.thumb_hopper_port
    else -> R.drawable.thumb_mass_driver
}

@Composable
fun Thumb(model: String, modifier: Modifier) {
    Image(painterResource(thumb(model)), null, modifier, contentScale = ContentScale.Crop)
}

fun linkColour(k: LinkKind): Color = when (k) {
    LinkKind.ROAD -> Color(0xFFC9D3DE)
    LinkKind.HOPPER -> Color(0xFF9F95FF)
    LinkKind.POWER -> Color(0xFF7CFFB0)
}
