package com.scrollrevise.app.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.scrollrevise.app.game.BuildingType
import com.scrollrevise.app.game.Drone
import com.scrollrevise.app.game.GameEngine
import com.scrollrevise.app.game.GameSession
import com.scrollrevise.app.game.MoonData
import com.scrollrevise.app.game.Placed
import com.scrollrevise.app.game.Spec
import com.scrollrevise.app.game.Specs
import com.scrollrevise.app.game.WorldEngine
import com.scrollrevise.app.game.Worlds
import com.scrollrevise.app.ui.Palette
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
internal fun EmptyTilePanel(onBuild: () -> Unit, onClose: () -> Unit) {
    PanelBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Empty tile", color = Palette.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("Close", color = Palette.TextMuted) }
            Button(onClick = onBuild, shape = RoundedCornerShape(12.dp)) { Text("Build here") }
        }
    }
}

/** What a building does at its level, here. */
private fun describe(w: WorldEngine, p: Placed): String {
    val t = MoonData.building(p.type)
    val f = BuildingType.levelFactor(p.level) * (1 + w.typeBonus(p.type))
    val parts = mutableListOf<String>()
    t.produces.forEach { (r, n) -> parts += "+${fmt(n * f)} ${r.label}/s" }
    t.consumes.forEach { (r, n) -> parts += "−${fmt(n * f)} ${r.label}/s" }
    if (t.isGenerator) parts += "+${fmt(w.output(p, if (t.solar) w.def.sunlight else 1.0))} power" + if (t.solar) " in full sun" else ""
    t.fuelPerPower.forEach { (r, n) -> parts += "burns ${fmt(n * 60 * w.output(p))} ${r.label}/min at full power" }
    val use = w.demand(p)
    if (use > 0) parts += "uses ${fmt(use)} power"
    if (t.batteryCapacity > 0) parts += "stores ${fmt(t.batteryCapacity * f)} power"
    if (t.storage > 0) parts += "+${fmt(t.storage * f)} storage"
    if (t.productionBonus > 0) parts += "+${(t.productionBonus * p.level * 100).roundToInt()}% speed for every building here"
    if (t.cargoBonus > 0) parts += "+${(t.cargoBonus * p.level * 100).roundToInt()}% drone loads"
    if (t.cooling > 0) parts += "sheds ${fmt(t.cooling * f)} heat/s (${fmt(t.cooling * f * (w.def.heat?.darkBoost ?: 1.0))} at night)"
    if (t.heatBuffer > 0 && w.def.heat != null) parts += "soaks up ${fmt(t.heatBuffer * BuildingType.levelFactor(p.level))} heat"
    if (t.vault > 0) parts += "keeps ${fmt(t.vault * f)} of each safe from boiling off"
    if (t.defence > 0) parts += "${(w.turretChance(p) * 100).roundToInt()}% chance to stop each rock"
    if (t.beam > 0 && !t.receiver) parts += "beams up to ${fmt(w.beamCapacity(p))} power"
    if (t.receiver) parts += "catches up to ${fmt(w.beamCapacity(p))} power"
    if (t.padShips > 0) parts += "${t.padShips + p.level - 1} rocket" + if (t.padShips + p.level - 1 > 1) "s" else ""
    return parts.joinToString(" · ")
}

/** One number about a building, for comparing it before and after an upgrade. */
private class Stat(val label: String, val value: Double, val unit: String = "", val lowerIsBetter: Boolean = false,
                   val percent: Boolean = false, val whole: Boolean = false)

/** Everything an upgrade or a specialisation can change about [q] (a building as it is, or as it would be). */
private fun stats(w: WorldEngine, q: Placed): List<Stat> {
    val t = MoonData.building(q.type)
    val out = mutableListOf<Stat>()
    t.produces.keys.forEach { r -> out += Stat("${r.label} made", w.makes(q, r), "/s") }
    t.consumes.keys.forEach { r -> out += Stat("${r.label} used", w.uses(q, r), "/s", lowerIsBetter = true) }
    if (t.isGenerator) {
        val made = t.power * w.outputFactor(q) * (if (t.solar) w.def.sunlight else 1.0)
        out += Stat("Power made" + if (t.solar) " in full sun" else "", made)
        t.fuelPerPower.forEach { (r, n) -> out += Stat("${r.label} burned at full power", n * 60 * made * w.fuelUseOf(q), "/min", lowerIsBetter = true) }
    }
    if (t.isConsumer && !t.isProject && t.beam == 0.0) out += Stat("Power used", w.powerUseOf(q), lowerIsBetter = true)
    if (t.batteryCapacity > 0) out += Stat("Power stored", w.batteryOf(q))
    if (t.storage > 0) out += Stat("Storage", w.storageOf(q))
    if (t.cooling > 0) out += Stat("Heat shed", w.coolingOf(q), "/s")
    if (t.heatBuffer > 0 && w.def.heat != null) out += Stat("Heat soaked up", w.heatBufferOf(q))
    if (t.vault > 0) out += Stat("Kept from boiling off", w.vaultOf(q))
    if (t.lift > 0) out += Stat("Lift", w.liftOf(q))
    if (t.beam > 0) out += Stat(if (t.receiver) "Catches up to" else "Beams up to", w.beamCapacity(q), " power")
    if (t.repairRate > 0) out += Stat("Repairs", w.repairOf(q), " buildings/h")
    if (t.productionBonus > 0) out += Stat("Speed-up for every building here", t.productionBonus * q.level * w.effectOf(q), percent = true)
    if (t.cargoBonus > 0) out += Stat("Bigger drone loads", t.cargoBonus * q.level * w.effectOf(q), percent = true)
    if (t.defence > 0) out += Stat("Chance to stop each rock", w.turretChance(q), percent = true)
    if (t.droneSlots > 0) out += Stat("Drones", w.droneSlots(q).toDouble(), whole = true)
    if (t.padShips > 0) out += Stat("Rockets", (t.padShips + q.level - 1 + w.extraSlots(q)).toDouble(), whole = true)
    out += Stat("Upkeep", w.upkeepOf(q), " metal/h", lowerIsBetter = true)
    out += Stat("Wears out", w.wearOf(q) / t.wearFactor, "× as fast", lowerIsBetter = true)
    if (w.def.lift != null) out += Stat("Weight", w.weightOf(q), lowerIsBetter = true)
    return out
}

private fun Stat.text(v: Double) = when {
    percent -> "${(v * 100).roundToInt()}%"
    whole -> v.roundToInt().toString()
    else -> fmt(v) + unit
}

/** What changes between [before] and [after], one line each, green for better and amber for worse. */
@androidx.compose.runtime.NonSkippableComposable
@Composable
private fun Changes(w: WorldEngine, before: Placed, after: Placed) {
    val a = stats(w, before)
    val b = stats(w, after)
    for ((x, y) in a.zip(b)) {
        if (kotlin.math.abs(x.value - y.value) < 1e-6 * maxOf(1.0, kotlin.math.abs(x.value))) continue
        val better = (y.value > x.value) != x.lowerIsBetter
        Text("${x.label}: ${x.text(x.value)} → ${y.text(y.value)}", color = if (better) Palette.Accent else Palette.Partial,
            fontSize = 12.sp, lineHeight = 16.sp)
    }
}

private fun Placed.upgraded(spec: Spec? = null) = copy(level = level + 1, specs = (specs + listOfNotNull(spec?.id)).toMutableList())

/** Is it working, and if not, why not. */
private fun status(w: WorldEngine, p: Placed): Pair<String, androidx.compose.ui.graphics.Color>? {
    val t = MoonData.building(p.type)
    return when {
        p.damaged > 0 -> "Knocked out by a meteor: working again in ${clock(p.damaged / (1 + w.techs().sumOf { it.repairBonus }))}" to Palette.Wrong
        !w.isPowered(p) -> "Off: not enough power. Turn on Priority to give it power first." to Palette.Wrong
        w.rates.speed < 0.999 && t.produces.isNotEmpty() -> "Slowed to ${(w.rates.speed * 100).roundToInt()}% by the heat" to Palette.Partial
        t.consumes.any { (r, _) -> w.state.resources.getValue(r) < 0.05 } -> "Waiting for " +
            t.consumes.keys.filter { w.state.resources.getValue(it) < 0.05 }.joinToString(" and ") { it.label } to Palette.Partial
        t.produces.isNotEmpty() && t.produces.keys.all { w.state.resources.getValue(it) >= w.storageCap() - 0.5 } ->
            "Storage full: build a Storage Depot" to Palette.Partial
        else -> null
    }
}

@Composable
internal fun BuildingPanel(session: GameSession, p: Placed, onMove: () -> Unit, onClose: () -> Unit, onWorlds: () -> Unit) {
    session.watch()
    val w = session.world
    val t = MoonData.building(p.type)
    var confirmRemove by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    if (choosing) SpecDialog(session, p) { choosing = false }
    PanelBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t.name, color = Palette.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            val levelText = if (t.isProject) "Stage ${p.level} of ${t.maxLevel}" else "Level ${p.level}" + if (p.level >= t.maxLevel) " (max)" else ""
            Text(levelText, color = Palette.TextMuted, fontSize = 13.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("Close", color = Palette.TextMuted) }
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Text(t.description, color = Palette.TextMuted, fontSize = 13.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(4.dp))
            Text(describe(w, p), color = Palette.Text, fontSize = 13.sp, lineHeight = 18.sp)
            val chosen = w.specsOf(p)
            if (chosen.isNotEmpty()) Text("Specialised: " + chosen.joinToString(" · ") { it.name }, color = Palette.Info,
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
            status(w, p)?.let { (text, colour) ->
                Spacer(Modifier.height(4.dp))
                Text(text, color = colour, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            ConditionLine(w, p)
            if (w.needsRepair(p)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Repair it by hand", color = Palette.TextMuted, fontSize = 12.sp)
                        CostRow(session, w.repairCost(p))
                    }
                    Button(onClick = { session.act(w.repairNow(p)) }, enabled = w.canAfford(w.repairCost(p)),
                        shape = RoundedCornerShape(12.dp)) { Text("Repair") }
                }
            }
            if (w.demand(p) > 0 || (p.priority && t.isConsumer)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Priority power", color = Palette.Text, fontSize = 14.sp)
                        Text("When there isn't enough to go round, this gets power first.", color = Palette.TextMuted, fontSize = 12.sp)
                    }
                    Switch(checked = p.priority, onCheckedChange = { p.priority = it; session.changed() })
                }
            }
            when {
                t.droneSlots > 0 -> DroneSection(session, p)
                t.padShips > 0 -> PadSection(session, p, onWorlds)
                t.beam > 0 && !t.receiver -> TransmitterSection(session, p)
                t.receiver -> ReceiverSection(session, p)
                t.isProject -> ProjectSection(session, p, onWorlds)
                t.defence > 0 -> Text(
                    "All your turrets together stop ${(w.defenceChance() * 100).roundToInt()}% of rocks: each one misses " +
                        "on its own, so the chance they all miss is multiplied.",
                    color = Palette.TextMuted, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        val cost = w.upgradeCost(p)
        if (cost != null) {
            val choices = Specs.choices(p.type, p.level + 1)
            if (!t.isProject && choices.isEmpty()) {
                Text("Upgrade to level ${p.level + 1}:", color = Palette.TextMuted, fontSize = 12.sp)
                Changes(w, p, p.upgraded())
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            t.isProject -> "Build stage ${p.level + 1}"
                            choices.isNotEmpty() -> "Level ${p.level + 1}: choose how to specialise it"
                            else -> "Cost"
                        },
                        color = if (choices.isNotEmpty()) Palette.Info else Palette.TextMuted, fontSize = 12.sp,
                    )
                    CostRow(session, cost)
                }
                Button(
                    onClick = { if (choices.isNotEmpty()) choosing = true else session.act(w.upgrade(p)) },
                    enabled = w.canAfford(cost) && w.computeLeft(p) <= 0,
                    shape = RoundedCornerShape(12.dp),
                ) { Text(if (t.isProject) "Build" else if (choices.isNotEmpty()) "Choose…" else "Upgrade") }
            }
            if (!t.isProject && choices.isEmpty()) Specs.nextChoiceLevel(p.type, p.level + 1)?.let { lvl ->
                val next = Specs.choices(p.type, lvl)
                Text("At level $lvl you choose: ${next.joinToString(" or ") { it.name }}.", color = Palette.TextMuted, fontSize = 12.sp)
            }
        }
        if (p.type != "lander") {
            Row {
                TextButton(onClick = onMove) { Text("Move") }
                if (!t.isProject) TextButton(onClick = { confirmRemove = true }) { Text("Remove", color = Palette.Wrong) }
            }
        }
    }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Remove the ${t.name}?") },
            text = { Text("You get half its resources back, but not the research.") },
            confirmButton = {
                TextButton(onClick = { session.act(w.demolish(p)); confirmRemove = false; onClose() }) { Text("Remove", color = Palette.Wrong) }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } },
        )
    }
}

/** How worn a building is, and why it's wearing. */
@androidx.compose.runtime.NonSkippableComposable
@Composable
private fun ConditionLine(w: WorldEngine, p: Placed) {
    val c = p.condition
    val colour = when {
        c >= 0.67 -> Palette.Accent
        c >= 0.34 -> Palette.Partial
        else -> Palette.Wrong
    }
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Condition ${(c * 100).roundToInt()}%", color = colour, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(8.dp))
        Meter(c, colour, 80.dp)
    }
    val why = buildList {
        if (w.def.inStorm(w.state.age)) add("the dust storm is wearing it four times as fast")
        if (w.def.heat != null && w.rates.speed < 0.999) add("overheating wears it four times as fast")
        if (w.rates.upkeepPaid < 0.999) add("there isn't enough metal for upkeep")
    }
    val repairing = w.repairCapacity() > 0
    Text(
        (if (why.isNotEmpty()) "Wearing faster: " + why.joinToString("; ") + ". " else "") +
            (if (repairing) "The Maintenance Hub repairs it." else if (c < 0.34 && MoonData.building(p.type).isProject.not() && p.type != "lander")
                "If it wears right down it collapses." else ""),
        color = Palette.TextMuted, fontSize = 12.sp, lineHeight = 17.sp,
    )
}

// ---- drones ----

@Composable
private fun DroneSection(session: GameSession, bay: Placed) {
    session.watch()
    val w = session.world
    var picking by remember { mutableStateOf<Drone?>(null) }
    val drones = w.dronesOf(bay)
    Spacer(Modifier.height(6.dp))
    Text("Drones (${drones.size} of ${w.droneSlots(bay)})", color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    for ((i, d) in drones.withIndex()) {
        val site = d.target?.let(w::deposit)
        Row(
            Modifier.fillMaxWidth().padding(vertical = 3.dp).background(CardBg, RoundedCornerShape(10.dp))
                .clickable { picking = d }.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Drone ${i + 1}", color = Palette.Text, fontSize = 13.sp, modifier = Modifier.width(64.dp))
            if (site == null) {
                Text("Parked: tap to send it out", color = Palette.Partial, fontSize = 13.sp, modifier = Modifier.weight(1f))
            } else {
                Dot(resColor(site.resource), 9.dp)
                Spacer(Modifier.width(5.dp))
                val trip = w.trip(d)?.second ?: 1.0
                Text("${site.name}: +${fmt(w.load(site) / trip * 60)} ${site.resource.label}/min", color = Palette.Text, fontSize = 13.sp,
                    modifier = Modifier.weight(1f))
            }
            Text("Change", color = Palette.Accent, fontSize = 12.sp)
        }
    }
    if (drones.size < w.droneSlots(bay)) {
        val cost = w.nextDroneCost()
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Another drone", color = Palette.TextMuted, fontSize = 12.sp)
                CostRow(session, cost)
            }
            Button(onClick = { session.act(w.buyDrone(bay)) }, enabled = w.canAfford(cost), shape = RoundedCornerShape(12.dp)) { Text("Buy") }
        }
    }
    picking?.let { d ->
        AlertDialog(
            onDismissRequest = { picking = null },
            title = { Text("Send the drone to…") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (site in w.visibleDeposits()) {
                        val gone = w.exhausted(site)
                        val dist = hypot(site.x - bay.centreX, site.y - bay.centreY)
                        Column(
                            Modifier.fillMaxWidth().background(if (d.target == site.id) Palette.Accent.copy(alpha = 0.15f) else CardBg, RoundedCornerShape(10.dp))
                                .clickable(enabled = !gone) { w.setTarget(d, site.id); session.changed(); picking = null }
                                .padding(10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Dot(resColor(site.resource), 9.dp)
                                Spacer(Modifier.width(6.dp))
                                Text(site.name, color = if (gone) Palette.TextMuted else Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                            val left = w.remaining(site)?.let { " · ${fmt(it)} left" } ?: ""
                            Text(
                                if (gone) "Used up" else "${site.resource.label} · ${fmt(dist)} tiles away · " +
                                    "${fmt(w.load(site))} a load$left",
                                color = Palette.TextMuted, fontSize = 12.sp,
                            )
                        }
                    }
                    if (w.def.deposits.any { it.observatory > w.observatoryLevel() }) {
                        Text("An Observatory would find more sites.", color = Palette.Info, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { w.setTarget(d, null); session.changed(); picking = null }) { Text("Park it") } },
            dismissButton = { TextButton(onClick = { picking = null }) { Text("Cancel") } },
        )
    }
}

// ---- rockets ----

@Composable
private fun PadSection(session: GameSession, pad: Placed, onWorlds: () -> Unit) {
    session.watch()
    val w = session.world
    val routes = session.game.routes.filter { it.from == w.def.id }
    Spacer(Modifier.height(6.dp))
    Text(
        "Rockets here: ${w.shipsInUse()} busy of ${w.shipCapacity()}. Every trip burns rocket fuel from this world.",
        color = Palette.Text, fontSize = 13.sp,
    )
    for (r in routes) {
        Text("→ ${Worlds.get(r.to).name}: ${r.resource.label}" + (session.engine.routeProblem(r)?.let { " ($it)" } ?: ""),
            color = Palette.TextMuted, fontSize = 12.sp)
    }
    TextButton(onClick = onWorlds) { Text("Found bases and plan cargo routes ›") }
}

// ---- power beams ----

@Composable
private fun TransmitterSection(session: GameSession, tx: Placed) {
    session.watch()
    val engine = session.engine
    val w = session.world
    val beam = session.game.beams.firstOrNull { it.fromWorld == w.def.id && it.transmitterId == tx.id }
    Spacer(Modifier.height(6.dp))
    if (beam != null) {
        val to = engine.world(beam.toWorld)
        val sent = w.demand(tx)
        val eff = engine.beamEfficiency(w.def.id, beam.toWorld)
        if (engine.windowOpen(w.def.id, beam.toWorld)) {
            Text(
                "Beaming ${fmt(sent)} power to ${to.def.name}: ${(eff * 100).roundToInt()}% arrives (${fmt(sent * eff)}). " +
                    "The window closes in ${GameEngine.clockText(engine.windowChange(w.def.id, beam.toWorld))}.",
                color = Palette.Text, fontSize = 13.sp,
            )
        } else {
            Text(
                "Linked to ${to.def.name}, but the Sun's in the way: the transfer window opens in " +
                    "${GameEngine.clockText(engine.windowChange(w.def.id, beam.toWorld))}. ${to.def.name} is on its own until then.",
                color = Palette.Partial, fontSize = 13.sp,
            )
        }
        TextButton(onClick = { engine.removeBeam(beam); session.changed() }) { Text("Stop beaming", color = Palette.Wrong) }
    } else {
        val receivers = engine.worlds.filter { it !== w }.flatMap { o ->
            o.state.buildings.filter { MoonData.building(it.type).receiver && session.game.beams.none { b -> b.toWorld == o.def.id && b.receiverId == it.id } }
                .map { o to it }
        }
        if (receivers.isEmpty()) {
            Text("Not beaming. Build a Power Receiver on another world to send power to it.", color = Palette.Partial, fontSize = 13.sp)
        } else {
            Text("Beam this world's power to:", color = Palette.Text, fontSize = 13.sp)
            for ((o, rx) in receivers) {
                TextButton(onClick = { session.act(engine.addBeam(w.def.id, tx, o.def.id, rx)) }) {
                    Text("${o.def.name}'s Power Receiver (catches ${fmt(o.beamCapacity(rx))})")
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
    Spacer(Modifier.height(6.dp))
    if (beam == null) {
        Text("Nothing beaming here yet. Link it from a Power Transmitter on another world.", color = Palette.Partial, fontSize = 13.sp)
    } else {
        Text("Catching ${fmt(w.output(rx))} power from ${Worlds.get(beam.fromWorld).name}.", color = Palette.Text, fontSize = 13.sp)
    }
}

// ---- great projects ----

@Composable
private fun ProjectSection(session: GameSession, p: Placed, onWorlds: () -> Unit) {
    session.watch()
    val w = session.world
    val t = MoonData.building(p.type)
    Spacer(Modifier.height(6.dp))
    val left = w.computeLeft(p)
    when {
        left > 0 && w.isWorking(p) -> Text("Compiling stage ${p.level}: ${clock(left)} left (it needs its power the whole time).",
            color = Palette.Info, fontSize = 13.sp)
        left > 0 -> Text("Compiling has stopped: it needs ${fmt(w.demand(p).coerceAtLeast(-t.power * p.level))} power to run. " +
            "${clock(left)} left.", color = Palette.Wrong, fontSize = 13.sp)
        w.state.capstoneDone -> Text("Finished! " + nextWorldText(p.type), color = Palette.Accent, fontSize = 13.sp)
        else -> Text("${t.maxLevel - p.level} more stage${if (t.maxLevel - p.level > 1) "s" else ""} to finish it.", color = Palette.TextMuted, fontSize = 13.sp)
    }
    if (p.type == "mass_driver" && w.state.capstoneDone) TextButton(onClick = onWorlds) { Text("Rockets, worlds and system projects ›") }
}

private fun nextWorldText(capstone: String): String =
    Worlds.playable.firstOrNull { capstone in it.foundNeeds }?.let { "${it.name} is open: send a colony rocket from a Launch Pad." }
        ?: "The Relay Network is open: launch it from the Moon's Mass Driver (see Worlds)."

/** The two specialisations on offer at this upgrade: what each does, side by side, to pick one. */
@Composable
private fun SpecDialog(session: GameSession, p: Placed, onClose: () -> Unit) {
    session.watch()
    val w = session.world
    val t = MoonData.building(p.type)
    val choices = Specs.choices(p.type, p.level + 1)
    val cost = w.upgradeCost(p)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("${t.name}: level ${p.level + 1}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Pick one. It's for good: this ${t.name} keeps it.", color = Palette.TextMuted, fontSize = 13.sp)
                for (sp in choices) {
                    Column(
                        Modifier.fillMaxWidth().background(Palette.Surface, RoundedCornerShape(14.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(sp.name, color = Palette.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(sp.description, color = Palette.TextMuted, fontSize = 13.sp, lineHeight = 17.sp)
                        Changes(w, p, p.upgraded(sp))
                        Button(
                            onClick = { session.act(w.upgrade(p, sp.id)); onClose() },
                            enabled = cost != null && w.canAfford(cost),
                            shape = RoundedCornerShape(12.dp), modifier = Modifier.padding(top = 4.dp),
                        ) { Text("Choose ${sp.name}") }
                    }
                }
                cost?.let { CostRow(session, it) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onClose) { Text("Not now") } },
    )
}
