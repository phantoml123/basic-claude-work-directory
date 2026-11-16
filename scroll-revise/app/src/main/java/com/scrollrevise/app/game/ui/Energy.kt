package com.scrollrevise.app.game.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.R
import com.scrollrevise.app.game.GameSession
import com.scrollrevise.app.game.MoonData
import com.scrollrevise.app.game.WorldEngine
import kotlin.math.roundToInt

/** Where the batteries are heading: charging (seconds until full) or draining (seconds until empty), or neither. */
internal data class BatteryTrend(val charging: Boolean, val draining: Boolean, val seconds: Double)

internal fun batteryTrend(w: WorldEngine): BatteryTrend {
    val net = w.rates.powerMade - w.rates.powerUsed
    val cap = w.batteryCap()
    val stored = w.state.battery
    return when {
        net > 0.01 && stored < cap - 0.5 -> BatteryTrend(true, false, (cap - stored) / net)
        net < -0.01 && stored > 0.5 -> BatteryTrend(false, true, stored / -net)
        else -> BatteryTrend(false, false, 0.0)
    }
}

/**
 * Power on this world, all in one place: what's making it and what's using it (by kind of building), the batteries and
 * where they're heading, and what the night will bring.
 */
@Composable
internal fun EnergyDialog(session: GameSession, onClose: () -> Unit) {
    session.watch()
    val w = session.world
    val rates = w.rates
    val made = rates.powerMade
    val used = rates.powerUsed
    val spare = made - used
    GameDialog(onDismiss = onClose) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon3D(R.drawable.icon_power, 34.dp)
            GameText("Power", Modifier.weight(1f).padding(start = 6.dp), size = 19.sp, weight = FontWeight.Bold, caps = true)
            RoundButton("✕", size = 32.dp, onClick = onClose)
        }
        Spacer(Modifier.height(8.dp))
        // The headline: making, using, and what's left over.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Figure("Making", "${fmt(made)}/s", Ui.Good)
            Figure("Using", "${fmt(used)}/s", Ui.Ink)
            val off = w.offCount()
            Figure(if (off > 0) "Short" else "Spare", if (off > 0) "$off off" else "${fmt(spare.coerceAtLeast(0.0))}/s",
                if (off > 0) Ui.Bad else Ui.Good)
        }
        Spacer(Modifier.height(10.dp))
        // The batteries.
        val cap = w.batteryCap()
        val trend = batteryTrend(w)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon3D(R.drawable.icon_battery, 26.dp)
            GameBar(w.state.battery / cap, if (w.state.battery / cap < 0.2) Ui.Bad else Color(0xFFFFD23F), Modifier.width(90.dp), segments = 10,
                empty = Color(0x40B8C2CC))
            GameText("  ${fmt(w.state.battery)} of ${fmt(cap)}", size = 13.sp, color = Ui.InkSoft)
        }
        GameText(
            when {
                trend.charging -> "▲ Charging"
                trend.draining -> "▼ Draining"
                w.state.battery >= cap - 0.5 -> "Full"
                else -> "Holding steady"
            },
            Modifier.padding(top = 2.dp), size = 13.sp, weight = FontWeight.SemiBold,
            color = if (trend.draining) Ui.Warn else Ui.InkSoft,
        )
        // The night (or a dust storm): solar stops, so only steady sources and the batteries are left.
        if (w.state.buildings.any { MoonData.building(it.type).solar }) {
            val steady = w.state.buildings.filter { !MoonData.building(it.type).solar }.sumOf { w.output(it, 0.0) }
            val gap = used - steady
            val night = w.def.light.isNight(w.state.dayTime)
            GameText(
                when {
                    gap <= 0.01 -> "At night: your steady power covers everything."
                    else -> "At night: ${fmt(gap)}/s short without solar, so the batteries last about ${clock(w.state.battery / gap)}" +
                        (if (night) "." else " (night falls in ${clock(w.def.light.untilChange(w.state.dayTime))}).")
                },
                Modifier.padding(top = 6.dp), size = 13.sp, color = if (gap > 0.01) Ui.Warn else Ui.InkSoft, lineHeight = 17.sp,
            )
        }
        // Mars: spare power filling the Olympus AI's charge.
        if (w.aiIntake > 0.01) GameText("Olympus AI: charging from spare power, +${fmt(w.aiIntake)}/s " +
            "(${(100 * session.game.aiCharge / com.scrollrevise.app.game.GameEngine.AI_CHARGE).roundToInt()}% charged).",
            Modifier.padding(top = 6.dp), size = 13.sp, color = Ui.Violet.lighten(0.3f), lineHeight = 17.sp)
        Spacer(Modifier.height(10.dp))
        Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // What makes power, by kind of building.
            val makers = w.state.buildings.filter { val t = MoonData.building(it.type); t.isGenerator || t.receiver }.groupBy { it.type }
            if (makers.isNotEmpty()) GameHeading("Making")
            for ((type, list) in makers) {
                val t = MoonData.building(type)
                val now = list.sumOf { w.output(it) }
                Line(type, "${t.name}${if (list.size > 1) " ×${list.size}" else ""}",
                    when {
                        t.dispatchable -> "up to ${fmt(now)}/s"
                        else -> "+${fmt(now)}/s"
                    },
                    when {
                        t.dispatchable -> "backup: burns " + t.fuelPerPower.keys.joinToString(" and ") { it.label.lowercase() } + " only when needed"
                        t.solar && now < 0.01 -> "no sun right now"
                        else -> null
                    }, Ui.Good)
            }
            // What uses it.
            val users = w.state.buildings.filter { w.demand(it) > 0 }.groupBy { it.type }
            if (users.isNotEmpty()) GameHeading("Using")
            for ((type, list) in users.entries.sortedByDescending { e -> e.value.sumOf { w.demand(it) } }) {
                val t = MoonData.building(type)
                val off = list.count { w.mostlyUnpowered(it) }
                Line(type, "${t.name}${if (list.size > 1) " ×${list.size}" else ""}", "−${fmt(list.sumOf { w.demand(it) })}/s",
                    if (off > 0) "$off switched off" else null, if (off > 0) Ui.Bad else Ui.Ink)
            }
        }
        Spacer(Modifier.height(8.dp))
        GameText("Power is made and used every second, all the time. Spare power fills the batteries; when you use more " +
            "than you make, they cover the gap, and when they're empty the least important buildings switch off. To keep one " +
            "running, give it power first (its ⋯ menu).", size = 12.sp, color = Ui.InkFaint, lineHeight = 16.sp)
    }
}

@Composable
private fun Figure(label: String, value: String, colour: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        GameText(value, size = 20.sp, weight = FontWeight.Bold, color = colour)
        GameText(label, size = 11.sp, color = Ui.InkSoft, caps = true)
    }
}

@Composable
private fun Line(type: String, name: String, amount: String, note: String?, colour: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        buildingThumb(type)?.let { Icon3D(it, 30.dp) }
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            GameText(name, size = 13.sp, weight = FontWeight.SemiBold, maxLines = 1)
            if (note != null) GameText(note, size = 11.sp, color = if (colour == Ui.Bad) Ui.Bad else Ui.InkFaint, maxLines = 1)
        }
        GameText(amount, size = 14.sp, weight = FontWeight.Bold, color = colour)
    }
}
