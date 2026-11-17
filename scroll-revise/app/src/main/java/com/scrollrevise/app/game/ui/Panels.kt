package com.scrollrevise.app.game.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.scrollrevise.app.R
import com.scrollrevise.app.game.Drone
import com.scrollrevise.app.game.GameEngine
import com.scrollrevise.app.game.GameSession
import com.scrollrevise.app.game.MoonData
import com.scrollrevise.app.game.Placed
import com.scrollrevise.app.game.Spec
import com.scrollrevise.app.game.Specs
import com.scrollrevise.app.game.WorldEngine
import com.scrollrevise.app.game.Worlds
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * One number about a building, with its icon: what it makes or uses, its power, storage and so on. Shown as chips on
 * the building's card, and compared before and after an upgrade.
 */
private class Stat(val icon: Int?, val label: String, val value: Double, val unit: String = "", val lowerIsBetter: Boolean = false,
                   val percent: Boolean = false, val whole: Boolean = false, val sign: String = "", val caption: String = "")

/** Everything about [q] (a building as it is, or as it would be after an upgrade) that an upgrade can change. */
private fun stats(w: WorldEngine, q: Placed): List<Stat> {
    val t = MoonData.building(q.type)
    val out = mutableListOf<Stat>()
    // Materials come in slowly, so they're counted a minute at a time (power, which is quick, stays per second).
    t.produces.keys.forEach { r -> out += Stat(resIcon(r), "${r.label} made", w.makes(q, r) * 60, "/min", sign = "+") }
    t.consumes.keys.forEach { r -> out += Stat(resIcon(r), "${r.label} used", w.uses(q, r) * 60, "/min", lowerIsBetter = true, sign = "−") }
    if (t.isGenerator) {
        val made = t.power * w.outputFactor(q) * (if (t.solar) w.def.sunlight else 1.0)
        out += Stat(R.drawable.icon_power, "Power made", made, "/s", sign = "+", caption = if (t.solar) "in sun" else "")
        t.fuelPerPower.forEach { (r, n) ->
            out += Stat(resIcon(r), "${r.label} burned at full power", n * 60 * made * w.fuelUseOf(q, r), "/min", lowerIsBetter = true, sign = "−")
        }
    }
    if (t.isConsumer && !t.isProject && t.beam == 0.0) out += Stat(R.drawable.icon_power, "Power used", w.powerUseOf(q), "/s", lowerIsBetter = true, sign = "−")
    if (t.batteryCapacity > 0) out += Stat(R.drawable.icon_battery, "Power stored", w.batteryOf(q), caption = "stored")
    if (t.storage > 0) out += Stat(buildingThumb("storage"), "Storage", w.storageOf(q), sign = "+", caption = "storage")
    if (t.cooling > 0) out += Stat(R.drawable.icon_heat, "Heat shed", w.coolingOf(q), "/s", sign = "−", caption = "heat")
    if (t.heatBuffer > 0 && w.def.heat != null) out += Stat(R.drawable.icon_heat, "Heat soaked up", w.heatBufferOf(q), caption = "soaks")
    if (t.vault > 0) out += Stat(R.drawable.icon_ice, "Kept from boiling off", w.vaultOf(q), caption = "kept safe")
    if (t.lift > 0) out += Stat(R.drawable.icon_lift, "Lift", w.liftOf(q), sign = "+", caption = "lift")
    if (t.beam > 0) out += Stat(R.drawable.icon_power, if (t.receiver) "Catches up to" else "Beams up to", w.beamCapacity(q), "/s",
        caption = if (t.receiver) "catches" else "beams")
    if (t.repairRate > 0) out += Stat(R.drawable.icon_upkeep, "Repairs", w.repairOf(q), "/h", caption = "repairs")
    if (t.productionBonus > 0) out += Stat(R.drawable.icon_upkeep, "Speed-up for every building here", t.productionBonus * q.level * w.effectOf(q),
        percent = true, sign = "+", caption = "speed here")
    if (t.cargoBonus > 0) out += Stat(buildingThumb("drone_bay"), "Bigger drone loads", t.cargoBonus * q.level * w.effectOf(q), percent = true,
        sign = "+", caption = "drone loads")
    if (t.defence > 0) out += Stat(buildingThumb("defence"), "Chance to stop each rock", w.turretChance(q), percent = true, caption = "aim")
    if (t.droneSlots > 0) out += Stat(buildingThumb("drone_bay"), "Drones", w.droneSlots(q).toDouble(), whole = true, caption = "drones")
    if (t.padShips > 0) out += Stat(buildingThumb("launch_pad"), "Rockets", (t.padShips + q.level - 1 + w.extraSlots(q)).toDouble(), whole = true,
        caption = "rockets")
    out += Stat(R.drawable.icon_upkeep, "Wear", w.wearOf(q) / MoonData.building(q.type).wearFactor, "×", lowerIsBetter = true, caption = "wear")
    if (w.def.lift != null) out += Stat(R.drawable.icon_lift, "Weight", w.weightOf(q), lowerIsBetter = true, caption = "weight")
    return out
}

private fun Stat.text(v: Double) = when {
    percent -> "${(v * 100).roundToInt()}%"
    whole -> v.roundToInt().toString()
    else -> fmt(v) + unit
}

/** A building's numbers as chips: an icon and a value each. Wear is left out unless a specialisation changed it. */
@OptIn(ExperimentalLayoutApi::class)
@androidx.compose.runtime.NonSkippableComposable
@Composable
private fun StatChips(w: WorldEngine, p: Placed) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (s in stats(w, p)) {
            if (s.label == "Wear" && kotlin.math.abs(s.value - 1) < 1e-6) continue
            if (s.label == "Upkeep" && s.value <= 0) continue
            Row(
                Modifier.background(Ui.CardDeep, cut(5.dp)).border(1.dp, Ui.Edge, cut(5.dp))
                    .padding(start = 3.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                s.icon?.let { Icon3D(it, 26.dp) }
                GameText(s.sign + s.text(s.value), size = 14.sp, weight = FontWeight.Bold,
                    color = if (s.sign == "−" || s.lowerIsBetter) Ui.InkSoft else Ui.Ink)
                if (s.caption.isNotEmpty()) GameText(" ${s.caption}", size = 12.sp, color = Ui.InkFaint)
            }
        }
    }
}

/** What an upgrade changes: chips going from the old number to the new, green where it's better and amber where it's worse. */
@OptIn(ExperimentalLayoutApi::class)
@androidx.compose.runtime.NonSkippableComposable
@Composable
private fun Changes(w: WorldEngine, before: Placed, after: Placed) {
    val a = stats(w, before)
    val b = stats(w, after)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((x, y) in a.zip(b)) {
            if (kotlin.math.abs(x.value - y.value) < 1e-6 * maxOf(1.0, kotlin.math.abs(x.value))) continue
            val better = (y.value > x.value) != x.lowerIsBetter
            val c = if (better) Ui.Good else Ui.Warn
            Row(
                Modifier.background(c.copy(alpha = 0.12f), cut(5.dp)).border(1.dp, c.copy(alpha = 0.5f), cut(5.dp))
                    .padding(start = 3.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                x.icon?.let { Icon3D(it, 22.dp) }
                GameText("${x.text(x.value)} → ${y.text(y.value)}", size = 13.sp, weight = FontWeight.SemiBold, color = c)
            }
        }
    }
}

private fun Placed.upgraded(spec: Spec? = null): Placed {
    val last = !MoonData.building(type).isProject && level + 1 == MoonData.building(type).maxLevel && Specs.final(type) != null
    return copy(level = level + 1, specs = (specs + listOfNotNull(spec?.id, if (last) Specs.FINAL else null)).toMutableList())
}

/** Is it working, and if not, why not. */
private fun status(w: WorldEngine, p: Placed): Pair<String, Color>? {
    val t = MoonData.building(p.type)
    return when {
        p.damaged > 0 -> "Knocked out by a meteor: back in ${clock(p.damaged / (1 + w.techs().sumOf { it.repairBonus }))}" to Ui.Bad
        w.mostlyUnpowered(p) -> "Off: not enough power" to Ui.Bad
        w.partlyUnpowered(p) -> "Short of power: it only runs part of the time" to Ui.Warn
        w.rates.speed < 0.999 && t.produces.isNotEmpty() -> "Slowed to ${(w.rates.speed * 100).roundToInt()}% by the heat" to Ui.Warn
        t.consumes.any { (r, _) -> w.state.resources.getValue(r) < 0.05 } -> "Waiting for " +
            t.consumes.keys.filter { w.state.resources.getValue(it) < 0.05 }.joinToString(" and ") { it.label } to Ui.Warn
        t.produces.isNotEmpty() && t.produces.keys.all { w.state.resources.getValue(it) >= w.storageCap() - 0.5 } ->
            "Storage full: build a Storage Depot" to Ui.Warn
        else -> null
    }
}

/** Level pips: filled up to the building's level (or its stages, for a great project). */
@Composable
private fun LevelPips(level: Int, max: Int, project: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        GameText(if (project) "Stage $level/$max" else "Lv $level", size = 13.sp, weight = FontWeight.SemiBold, color = Ui.InkSoft)
        Spacer(Modifier.width(6.dp))
        for (i in 1..max) {
            val on = i <= level
            val choice = !project && i in Specs.LEVELS
            val c = if (choice) Ui.Violet else Ui.Good
            Box(Modifier.padding(end = 3.dp).size(width = 12.dp, height = if (choice) 10.dp else 6.dp)
                .background(if (on) c else Color(0x22FFFFFF), cut(2.dp)).border(1.dp, if (choice) c.copy(alpha = 0.8f) else Color.Transparent, cut(2.dp)))
        }
    }
}

@Composable
internal fun BuildingPanel(session: GameSession, p: Placed, onMove: () -> Unit, onClose: () -> Unit, onWorlds: () -> Unit) {
    session.watch()
    val w = session.world
    val t = MoonData.building(p.type)
    var confirmRemove by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var previewing by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    if (choosing) SpecDialog(session, p) { choosing = false }
    GamePanel(Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            buildingThumb(t.id)?.let { Icon3D(it, 56.dp) }
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                GameText(t.name, size = 18.sp, weight = FontWeight.Bold, maxLines = 1)
                LevelPips(p.level, t.maxLevel, t.isProject)
                val chosen = w.specsOf(p)
                if (chosen.isNotEmpty()) Row(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (sp in chosen) Badge(sp.name, Ui.Violet)
                }
            }
            if (p.type != "lander") {
                RoundButton("⋯", size = 34.dp, colour = if (more) Ui.Line else Ui.Grey) { more = !more }
                Spacer(Modifier.width(6.dp))
            }
            RoundButton("?", size = 34.dp, colour = if (about) Ui.Line else Ui.Grey) { about = !about }
            Spacer(Modifier.width(6.dp))
            RoundButton("✕", size = 34.dp, onClick = onClose)
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (about) GameText(t.description, size = 14.sp, color = Ui.InkSoft, lineHeight = 19.sp)
            if (more) MoreRow(session, w, p, onMove = onMove, onRemove = { confirmRemove = true })
            status(w, p)?.let { (text, colour) ->
                Row(Modifier.fillMaxWidth().background(colour.copy(alpha = 0.14f), cut(6.dp)).border(1.dp, colour.copy(alpha = 0.4f), cut(6.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    GameText("⚠ $text", size = 14.sp, weight = FontWeight.SemiBold, color = colour)
                }
            }
            StatChips(w, p)
            ConditionRow(session, w, p)
            when {
                t.droneSlots > 0 -> DroneSection(session, p)
                t.padShips > 0 -> PadSection(session, p, onWorlds)
                t.beam > 0 && !t.receiver -> TransmitterSection(session, p)
                t.receiver -> ReceiverSection(session, p)
                t.isProject -> ProjectSection(session, p, onWorlds)
                p.type == "solar" && w.hasStorms() -> Row(verticalAlignment = Alignment.CenterVertically) {
                    GameText(
                        if (w.state.fold > 0.999) "Folded away from the dust" else if (w.state.foldArrays) "Folding…"
                        else "Fold the arrays for a dust storm", Modifier.weight(1f), size = 14.sp,
                    )
                    TechToggle(w.state.foldArrays) { w.setFolded(it); session.changed() }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        val cost = w.upgradeCost(p)
        if (cost != null) {
            val choices = Specs.choices(p.type, p.level + 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val wish = com.scrollrevise.app.game.Wishlist.upgradeWish(w, p)
                WishButton(com.scrollrevise.app.game.Wishlist.has(session.game, wish)) { session.toggleWish(wish) }
                Spacer(Modifier.width(6.dp))
                Box(Modifier.weight(1f)) { CostRow(session, cost) }
                TechButton(
                    when {
                        t.isProject -> "Build stage"
                        choices.isNotEmpty() -> "Specialise"
                        w.isFinalStep(p) -> "Final level"
                        else -> "Upgrade"
                    },
                    Modifier.width(150.dp), colour = when {
                        choices.isNotEmpty() -> Ui.Violet
                        w.isFinalStep(p) -> rarityColor(com.scrollrevise.app.game.Rarity.EPIC)
                        else -> Ui.Green
                    }, height = 46.dp,
                    enabled = w.canAfford(cost) && w.computeLeft(p) <= 0,
                ) {
                    when {
                        choices.isNotEmpty() -> choosing = true
                        t.isProject -> session.act(w.upgrade(p))
                        else -> previewing = true
                    }
                }
            }
        } else if (!t.isProject) {
            GameText("Fully upgraded", size = 14.sp, color = Ui.Good, weight = FontWeight.SemiBold)
        }
    }
    if (previewing) {
        // What the upgrade changes, before you spend anything.
        GameDialog(onDismiss = { previewing = false }) {
            GameText(if (w.isFinalStep(p)) "Final level" else "Upgrade to level ${p.level + 1}", size = 19.sp, weight = FontWeight.Bold,
                caps = true)
            Spacer(Modifier.height(8.dp))
            if (w.isFinalStep(p)) Specs.final(p.type)?.let { fin ->
                val epic = rarityColor(com.scrollrevise.app.game.Rarity.EPIC)
                Column(Modifier.fillMaxWidth().background(epic.copy(alpha = 0.16f), cut(6.dp)).border(1.dp, epic.copy(alpha = 0.6f), cut(6.dp))
                    .padding(10.dp)) {
                    GameText(fin.name, size = 16.sp, weight = FontWeight.Bold, color = epic.lighten(0.35f))
                    GameText(fin.description + " Its last level takes epic material from asteroids.", size = 13.sp, color = Ui.InkSoft,
                        lineHeight = 17.sp)
                }
                Spacer(Modifier.height(8.dp))
            }
            Changes(w, p, p.upgraded())
            Spacer(Modifier.height(10.dp))
            w.upgradeCost(p)?.let { CostRow(session, it) }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TechButton("Cancel", Modifier.weight(1f), colour = Ui.Grey, height = 44.dp) { previewing = false }
                TechButton("Upgrade", Modifier.weight(1f), colour = Ui.Green, height = 44.dp,
                    enabled = w.upgradeCost(p)?.let(w::canAfford) == true) {
                    session.act(w.upgrade(p))
                    previewing = false
                }
            }
        }
    }
    if (confirmRemove) {
        GameDialog(onDismiss = { confirmRemove = false }) {
            GameText("Remove the ${t.name}?", size = 20.sp, weight = FontWeight.Bold)
            GameText("You get half its materials back, but not the research.", size = 15.sp, color = Ui.InkSoft, lineHeight = 20.sp)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TechButton("Keep it", Modifier.weight(1f), colour = Ui.Grey, height = 44.dp) { confirmRemove = false }
                TechButton("Remove", Modifier.weight(1f), colour = Ui.Bad, height = 44.dp) {
                    session.act(w.demolish(p)); confirmRemove = false; onClose()
                }
            }
        }
    }
}

/** The less-used things, behind the ⋯ button: move it, remove it, and give it power first when there isn't enough. */
@Composable
private fun MoreRow(session: GameSession, w: WorldEngine, p: Placed, onMove: () -> Unit, onRemove: () -> Unit) {
    session.watch()
    val t = MoonData.building(p.type)
    GameCard(Modifier.fillMaxWidth()) {
        if (t.isConsumer && !t.isProject) Row(verticalAlignment = Alignment.CenterVertically) {
            Icon3D(R.drawable.icon_power, 24.dp)
            GameText("Power first when it's short", Modifier.weight(1f), size = 13.sp)
            TechToggle(p.priority) { p.priority = it; session.changed() }
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TechButton("Move", Modifier.weight(1f), colour = Ui.Blue, height = 38.dp, textSize = 13.sp, onClick = onMove)
            if (!t.isProject) TechButton("Remove", Modifier.weight(1f), colour = Ui.Bad, height = 38.dp, textSize = 13.sp, onClick = onRemove)
        }
    }
}

/** A dialog in the game's style. */
@Composable
internal fun GameDialog(onDismiss: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        GamePanel(Modifier.fillMaxWidth(), content = content)
    }
}

/**
 * How worn a building is, shown only once it's worth repairing: a bar and the Repair button with its price. Nothing is
 * repaired, or paid for, until you tap it.
 */
@androidx.compose.runtime.NonSkippableComposable
@Composable
private fun ConditionRow(session: GameSession, w: WorldEngine, p: Placed) {
    if (!w.needsRepair(p)) return
    val c = p.condition
    val colour = when {
        c >= 0.67 -> Ui.Good
        c >= 0.34 -> Ui.Warn
        else -> Ui.Bad
    }
    val cost = w.repairCost(p)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon3D(R.drawable.icon_upkeep, 24.dp)
        GameBar(c, colour, Modifier.width(80.dp))
        GameText("  ${(c * 100).roundToInt()}%", size = 14.sp, weight = FontWeight.SemiBold, color = colour)
        Spacer(Modifier.weight(1f))
        TechButton("Repair ${fmt(cost.resources.getValue(com.scrollrevise.app.game.Res.METAL))}", Modifier.width(140.dp),
            colour = Ui.Warn, icon = R.drawable.icon_metal, height = 38.dp, textSize = 13.sp, enabled = w.canAfford(cost)) {
            session.act(w.repairNow(p))
        }
    }
}

// ---- drones ----

@Composable
private fun DroneSection(session: GameSession, bay: Placed) {
    session.watch()
    val w = session.world
    var picking by remember { mutableStateOf<Drone?>(null) }
    val drones = w.dronesOf(bay)
    GameText("Drones ${drones.size}/${w.droneSlots(bay)}", size = 15.sp, weight = FontWeight.Bold)
    for (d in drones) {
        val site = d.target?.let(w::deposit)
        GameCard(Modifier.fillMaxWidth().clickable { picking = d }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon3D(buildingThumb("drone_bay") ?: R.drawable.icon_build, 30.dp)
                if (d.hurt > 0) {
                    GameText("Storm damage: repaired in ${clock(d.hurt)}", Modifier.weight(1f), size = 14.sp, color = Ui.Bad)
                } else if (site == null) {
                    GameText(if (d.home != null) "Sheltering: send it back out after the storm" else "Parked: tap to send it out",
                        Modifier.weight(1f), size = 14.sp, color = Ui.Warn)
                } else {
                    MaterialIcon(site.resource, 26.dp)
                    val trip = w.trip(d)?.second ?: 1.0
                    GameText("${site.name}  +${fmt(w.load(site) / trip * 60)}/min", Modifier.weight(1f), size = 14.sp)
                }
                GameText("Change", size = 13.sp, color = Ui.Good, weight = FontWeight.SemiBold)
            }
        }
    }
    if (w.hasStorms() && drones.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val out = w.dronesOut()
        val parked = w.dronesParked()
        if (out > 0) TechButton("Call drones home", Modifier.weight(1f), colour = Ui.Line, height = 40.dp, textSize = 13.sp) {
            w.recallDrones(); session.changed()
        }
        if (parked > 0) TechButton("Send them back out", Modifier.weight(1f), colour = Ui.Good, height = 40.dp, textSize = 13.sp) {
            w.sendDronesOut(); session.changed()
        }
    }
    if (drones.size < w.droneSlots(bay)) {
        val cost = w.nextDroneCost()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { CostRow(session, cost) }
            CandyButton("Buy drone", Modifier.width(140.dp), colour = Ui.Green, height = 42.dp, textSize = 15.sp, enabled = w.canAfford(cost)) {
                session.act(w.buyDrone(bay))
            }
        }
    }
    picking?.let { d ->
        GameDialog(onDismiss = { picking = null }) {
            GameText("Send the drone to…", size = 20.sp, weight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (site in w.visibleDeposits()) {
                    val gone = w.exhausted(site)
                    val dist = hypot(site.x - bay.centreX, site.y - bay.centreY)
                    GameCard(Modifier.fillMaxWidth().clickable(enabled = !gone) { w.setTarget(d, site.id); session.changed(); picking = null },
                        accent = if (d.target == site.id) Ui.Good else null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MaterialIcon(site.resource, 32.dp, grey = gone)
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1f)) {
                                GameText(site.name, size = 15.sp, weight = FontWeight.SemiBold, color = if (gone) Ui.InkFaint else Ui.Ink)
                                GameText(if (gone) "Used up" else "${fmt(w.load(site))} a load · ${fmt(dist)} tiles" +
                                    (w.remaining(site)?.let { " · ${fmt(it)} left" } ?: ""), size = 12.sp, color = Ui.InkSoft)
                            }
                        }
                    }
                }
                if (w.def.deposits.any { it.observatory > w.observatoryLevel() }) {
                    GameText("An Observatory would find more sites.", size = 12.sp, color = Ui.Line)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CandyButton("Park it", Modifier.weight(1f), colour = Ui.Grey, height = 44.dp) { w.setTarget(d, null); session.changed(); picking = null }
                CandyButton("Cancel", Modifier.weight(1f), colour = Ui.Grey, height = 44.dp) { picking = null }
            }
        }
    }
}

// ---- rockets ----

@Composable
private fun PadSection(session: GameSession, pad: Placed, onWorlds: () -> Unit) {
    session.watch()
    val w = session.world
    val routes = session.game.routes.filter { it.from == w.def.id }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon3D(buildingThumb("launch_pad") ?: R.drawable.icon_build, 30.dp)
        GameText("Rockets: ${w.shipsInUse()} busy of ${w.shipCapacity()}", Modifier.weight(1f), size = 14.sp)
    }
    for (r in routes) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MaterialIcon(r.resource, 24.dp)
            GameText("→ ${Worlds.get(r.to).name}" + (session.engine.routeProblem(r)?.let { "  ($it)" } ?: ""), size = 13.sp, color = Ui.InkSoft)
        }
    }
    CandyButton("Worlds and cargo", Modifier.fillMaxWidth(), colour = Ui.Blue, icon = R.drawable.icon_map, height = 42.dp, textSize = 15.sp,
        onClick = onWorlds)
}

// ---- power beams ----

@Composable
private fun TransmitterSection(session: GameSession, tx: Placed) {
    session.watch()
    val engine = session.engine
    val w = session.world
    val beam = session.game.beams.firstOrNull { it.fromWorld == w.def.id && it.transmitterId == tx.id }
    if (beam != null) {
        val sent = w.demand(tx)
        val eff = engine.beamEfficiency(w.def.id, beam.toWorld)
        Row(verticalAlignment = Alignment.CenterVertically) {
            WorldIcon(beam.toWorld, 28.dp)
            Spacer(Modifier.width(6.dp))
            GameText(
                if (engine.windowOpen(w.def.id, beam.toWorld)) "${fmt(sent)} → ${fmt(sent * eff)} arrives (${(eff * 100).roundToInt()}%)"
                else "Sun in the way: opens in ${GameEngine.clockText(engine.windowChange(w.def.id, beam.toWorld))}",
                Modifier.weight(1f), size = 14.sp, color = if (engine.windowOpen(w.def.id, beam.toWorld)) Ui.Ink else Ui.Warn,
            )
        }
        CandyButton("Stop beaming", Modifier.fillMaxWidth(), colour = Ui.Bad, height = 40.dp, textSize = 15.sp) {
            engine.removeBeam(beam); session.changed()
        }
    } else {
        val receivers = engine.worlds.filter { it !== w }.flatMap { o ->
            o.state.buildings.filter { MoonData.building(it.type).receiver && session.game.beams.none { b -> b.toWorld == o.def.id && b.receiverId == it.id } }
                .map { o to it }
        }
        if (receivers.isEmpty()) {
            GameText("Build a Power Receiver on another world to beam power to it.", size = 13.sp, color = Ui.Warn)
        } else {
            for ((o, rx) in receivers) {
                CandyButton("Beam to ${o.def.name}", Modifier.fillMaxWidth(), colour = Ui.Blue, height = 42.dp, textSize = 15.sp) {
                    session.act(engine.addBeam(w.def.id, tx, o.def.id, rx))
                }
            }
        }
    }
}

@Composable
private fun ReceiverSection(session: GameSession, rx: Placed) {
    session.watch()
    val w = session.world
    val beam = session.game.beams.firstOrNull { it.toWorld == w.def.id && it.receiverId == rx.id }
    if (beam == null) {
        GameText("Nothing beaming here yet: link it from a Power Transmitter on another world.", size = 13.sp, color = Ui.Warn)
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WorldIcon(beam.fromWorld, 28.dp)
            Spacer(Modifier.width(6.dp))
            GameText("Catching ${fmt(w.output(rx))} power from ${Worlds.get(beam.fromWorld).name}", size = 14.sp)
        }
    }
}

// ---- great projects ----

@Composable
private fun ProjectSection(session: GameSession, p: Placed, onWorlds: () -> Unit) {
    session.watch()
    val w = session.world
    val t = MoonData.building(p.type)
    val left = w.computeLeft(p)
    when {
        left > 0 && w.isWorking(p) -> GameText("Compiling stage ${p.level}: ${clock(left)} left", size = 14.sp, color = Ui.Blue.lighten(0.3f))
        left > 0 -> GameText("Compiling stopped: it needs power. ${clock(left)} left.", size = 14.sp, color = Ui.Bad)
        w.state.capstoneDone -> GameText("Finished! " + nextWorldText(p.type), size = 14.sp, color = Ui.Good, lineHeight = 19.sp)
        else -> GameText("${t.maxLevel - p.level} more stage${if (t.maxLevel - p.level > 1) "s" else ""} to finish it", size = 14.sp, color = Ui.InkSoft)
    }
    if (p.type == "data_core") AiSection(session, p)
    if (p.type == "mass_driver" && w.state.capstoneDone) {
        CandyButton("Worlds and projects", Modifier.fillMaxWidth(), colour = Ui.Blue, icon = R.drawable.icon_map, height = 42.dp, textSize = 15.sp,
            onClick = onWorlds)
    }
}

private fun nextWorldText(capstone: String): String =
    Worlds.playable.firstOrNull { capstone in it.foundNeeds }?.let { "${it.name} is open: send a colony rocket from a Launch Pad." }
        ?: "The Relay Network is open: start it from the map."

/** The two specialisations on offer at this upgrade, side by side, to pick one. */
@Composable
private fun SpecDialog(session: GameSession, p: Placed, onClose: () -> Unit) {
    session.watch()
    val w = session.world
    val t = MoonData.building(p.type)
    val choices = Specs.choices(p.type, p.level + 1)
    val cost = w.upgradeCost(p)
    GameDialog(onDismiss = onClose) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            buildingThumb(t.id)?.let { Icon3D(it, 52.dp) }
            Column(Modifier.weight(1f)) {
                GameText("${t.name}: level ${p.level + 1}", size = 19.sp, weight = FontWeight.Bold)
                GameText("Pick one. It's for good.", size = 13.sp, color = Ui.InkSoft)
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.heightIn(max = 470.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (sp in choices) {
                GameCard(Modifier.fillMaxWidth(), accent = Ui.Violet) {
                    GameText(sp.name, size = 18.sp, weight = FontWeight.Bold)
                    GameText(sp.description, size = 13.sp, color = Ui.InkSoft, lineHeight = 17.sp)
                    Spacer(Modifier.height(6.dp))
                    Changes(w, p, p.upgraded(sp))
                    Spacer(Modifier.height(8.dp))
                    CandyButton("Choose", Modifier.fillMaxWidth(), colour = Ui.Violet, height = 44.dp, textSize = 16.sp,
                        enabled = cost != null && w.canAfford(cost)) { session.act(w.upgrade(p, sp.id)); onClose() }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        cost?.let { CostRow(session, it) }
        Spacer(Modifier.height(8.dp))
        CandyButton("Not now", Modifier.fillMaxWidth(), colour = Ui.Grey, height = 42.dp, textSize = 15.sp, onClick = onClose)
    }
}

