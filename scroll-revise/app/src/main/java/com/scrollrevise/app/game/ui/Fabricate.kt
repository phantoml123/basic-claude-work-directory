package com.scrollrevise.app.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.game.GameEngine
import com.scrollrevise.app.game.GameSession
import com.scrollrevise.app.game.Placed
import kotlin.math.roundToInt

/**
 * The Olympus Data Core's AI, on its card: its charge (Mars's spare power fills it) and, once it's full, the button to
 * fabricate a load of a basic material.
 */
@androidx.compose.runtime.NonSkippableComposable
@Composable
internal fun AiSection(session: GameSession, p: Placed) {
    session.watch()
    val engine = session.engine
    val w = session.world
    var picking by remember { mutableStateOf(false) }
    if (engine.aiStages() == 0) {
        GameText("Its AI wakes once the first stage has compiled: then it soaks up Mars's spare power, and fully charged it " +
            "can fabricate a load of any basic material at any of your bases.", size = 13.sp, color = Ui.InkSoft, lineHeight = 17.sp)
        return
    }
    val frac = session.game.aiCharge / GameEngine.AI_CHARGE
    Row(verticalAlignment = Alignment.CenterVertically) {
        GameText("AI charge", size = 13.sp, weight = FontWeight.SemiBold, caps = true)
        Spacer(Modifier.width(8.dp))
        GameBar(frac, Ui.Violet, Modifier.weight(1f), segments = 20, empty = androidx.compose.ui.graphics.Color(0x40B8C2CC), height = 9.dp)
        Spacer(Modifier.width(8.dp))
        GameText("${(frac * 100).roundToInt()}%", size = 13.sp, weight = FontWeight.Bold, color = Ui.Violet.lighten(0.3f))
    }
    val intake = w.aiIntake
    GameText(
        when {
            engine.aiReady() -> "Fully charged: fabricate a load of any basic material, at any base."
            w.computeLeft(p) > 0 -> "Compiling a stage: it charges again once that's done."
            p.damaged > 0 -> "Knocked out: it charges again once it's repaired."
            intake > 0.01 -> "Charging from spare power: +${fmt(intake)}/s" + (if (p.priority) " (before the batteries)" else " (after the batteries are full)")
            else -> "Waiting for spare power: it charges from what's left once " +
                (if (p.priority) "everything's running." else "the batteries are full (or give it power first).")
        },
        size = 13.sp, color = if (engine.aiReady()) Ui.Good else Ui.InkSoft, lineHeight = 17.sp,
    )
    if (engine.aiReady()) TechButton("Fabricate", Modifier.fillMaxWidth(), colour = Ui.Violet, height = 44.dp) { picking = true }
    if (picking) FabricateDialog(session) { picking = false }
}

/** Pick a base and a basic material: the AI's full charge becomes one load of it there. */
@Composable
internal fun FabricateDialog(session: GameSession, onClose: () -> Unit) {
    session.watch()
    val engine = session.engine
    var target by remember { mutableStateOf(session.world.def.id) }
    GameDialog(onDismiss = onClose) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GameText("Fabricate", Modifier.weight(1f), size = 19.sp, weight = FontWeight.Bold, caps = true)
            RoundButton("✕", size = 32.dp, onClick = onClose)
        }
        GameText("The Olympus AI turns its full charge into one load of a basic material, delivered to the base you pick.",
            size = 13.sp, color = Ui.InkSoft, lineHeight = 17.sp)
        Spacer(Modifier.height(10.dp))
        // Which base.
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (id in engine.game.worlds.keys) {
                val on = id == target
                Row(
                    Modifier.background(if (on) Ui.Violet.copy(alpha = 0.25f) else Ui.CardDeep, cut(6.dp))
                        .border(1.dp, if (on) Ui.Violet else Ui.Edge, cut(6.dp)).clickable { target = id }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WorldIcon(id, 22.dp)
                    Spacer(Modifier.width(4.dp))
                    GameText(engine.world(id).def.name, size = 13.sp, weight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        // Which material: what you'd get, and how much of it fits.
        val w = engine.world(target)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((r, _) in GameEngine.FABRICATE_LOAD) {
                val load = engine.fabricateLoad(r)
                val room = (w.storageCap() - w.state.resources.getValue(r)).coerceAtLeast(0.0)
                val fits = minOf(load, room)
                Row(
                    Modifier.fillMaxWidth().background(Ui.CardDeep, cut(6.dp)).border(1.dp, Ui.Edge, cut(6.dp))
                        .clickable(enabled = fits >= 1) {
                            session.fabricate(target, r)
                            onClose()
                        }.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon3D(resIcon(r), 30.dp)
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        GameText(r.label, size = 14.sp, weight = FontWeight.SemiBold)
                        GameText("You have ${fmt(w.state.resources.getValue(r))} of ${fmt(w.storageCap())}", size = 11.sp, color = Ui.InkFaint)
                    }
                    GameText(
                        if (fits < load - 0.5) "+${fmt(fits)} (room for ${fmt(fits)} of ${fmt(load)})" else "+${fmt(load)}",
                        size = 14.sp, weight = FontWeight.Bold, color = if (fits >= 1) Ui.Good else Ui.InkFaint,
                    )
                }
            }
        }
    }
}
