package com.scrollrevise.app.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import com.scrollrevise.app.game.BuildingType
import com.scrollrevise.app.game.Cost
import com.scrollrevise.app.game.GameSession
import com.scrollrevise.app.game.MoonData
import com.scrollrevise.app.game.Res
import com.scrollrevise.app.game.Research
import com.scrollrevise.app.game.Route
import com.scrollrevise.app.game.SystemUpgrade
import com.scrollrevise.app.game.Tech
import com.scrollrevise.app.game.WorldDef
import com.scrollrevise.app.game.Worlds
import com.scrollrevise.app.ui.Palette
import kotlin.math.roundToInt

// ---- building ----

@Composable
internal fun BuildSheet(session: GameSession, at: Pair<Int, Int>?, onClose: () -> Unit, onPick: (BuildingType) -> Unit) {
    session.watch()
    val w = session.world
    val types = w.def.buildings.filter { it != "lander" }.map(MoonData::building)
        .sortedBy { if (w.isUnlocked(it)) 0 else 1 }
    SheetFrame(if (at == null) "Build on ${w.def.name}" else "Build on this tile", onClose) {
        if (w.def.subjects.size == 1) {
            val r = w.def.subjects.first()
            Text("Everything here is paid for in ${r.label} (${r.subjectName}).", color = researchColor(r), fontSize = 13.sp,
                modifier = Modifier.padding(bottom = 8.dp))
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(types, key = { it.id }) { t ->
                val unlocked = w.isUnlocked(t)
                val tech = w.def.techs.firstOrNull { it.unlocksBuilding == t.id }
                val cost = w.buildCost(t)
                val count = w.state.buildings.count { it.type == t.id }
                val done = t.unique && count > 0
                Column(
                    Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(16.dp))
                        .clickable(enabled = unlocked && !done && w.canAfford(cost)) { onPick(t) }
                        .padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        cost.research?.let { ResearchIcon(it, 18.dp) }
                        Spacer(Modifier.width(8.dp))
                        Text(t.name, color = if (unlocked) Palette.Text else Palette.TextMuted, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f))
                        if (t.w * t.h > 1) Text("${t.w}×${t.h}  ", color = Palette.TextMuted, fontSize = 12.sp)
                        if (count > 0) Text("You have $count", color = Palette.TextMuted, fontSize = 12.sp)
                    }
                    Text(t.description, color = Palette.TextMuted, fontSize = 13.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(6.dp))
                    when {
                        !unlocked -> Text("Unlock it in Research: ${tech?.name ?: "?"}", color = Palette.Partial, fontSize = 13.sp)
                        done -> Text("Built", color = Palette.Accent, fontSize = 13.sp)
                        else -> CostRow(session, cost)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ResearchSheet(session: GameSession, onClose: () -> Unit) {
    session.watch()
    val w = session.world
    val techs = w.def.techs.sortedWith(
        compareBy<Tech>({ if (it.id in w.state.techs) 2 else if (w.techAvailable(it)) 0 else 1 }, { w.techCost(it).amount }),
    )
    SheetFrame("Research on ${w.def.name}", onClose) {
        Text("${(w.completion() * 100).toInt()}% complete", color = worldColor(w.def.id), fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 4.dp))
        Text(
            if (w.def.subjects.size == 1) "${w.def.name} only takes ${w.def.subjects.first().label}: revise " +
                "${w.def.subjects.first().subjectName} to build here. Research is shared by all your worlds."
            else "Each research costs one kind: Bits from Computer Science, Sparks from Physics, Proofs from Maths.",
            color = Palette.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp),
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val network = session.engine.networkResearch(w.def.id)
            if (network.isNotEmpty()) {
                item {
                    Text("For the whole network", color = Palette.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("${w.def.name}'s great project is done, so it can help every other world: these work everywhere. " +
                        "Finish them and the techs below to complete ${w.def.name}.", color = Palette.TextMuted, fontSize = 13.sp,
                        lineHeight = 18.sp)
                }
                items(network, key = { it.id }) { u -> SystemUpgradeRow(session, u) }
                item { Text("${w.def.name}", color = Palette.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp)) }
            }
            items(techs, key = { it.id }) { t ->
                val done = t.id in w.state.techs
                val available = w.techAvailable(t)
                Column(Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(16.dp)).padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        w.techCost(t).research?.let { ResearchIcon(it, 18.dp) }
                        Spacer(Modifier.width(8.dp))
                        Text(t.name, color = if (done) Palette.TextMuted else Palette.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f))
                        if (done) Text("Done ✓", color = Palette.Accent, fontSize = 13.sp)
                    }
                    Text(t.description, color = Palette.TextMuted, fontSize = 13.sp)
                    if (!done) {
                        Spacer(Modifier.height(6.dp))
                        if (available) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) { CostRow(session, w.techCost(t)) }
                                Button(onClick = { session.act(w.research(t)) }, enabled = w.canAfford(w.techCost(t)),
                                    shape = RoundedCornerShape(12.dp)) { Text("Research") }
                            }
                        } else {
                            Text("Needs: " + t.requires.filter { it !in w.state.techs }
                                .joinToString { id -> w.def.techs.firstOrNull { it.id == id }?.name ?: id },
                                color = Palette.Partial, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemUpgradeRow(session: GameSession, u: SystemUpgrade) {
    session.watch()
    val engine = session.engine
    val level = engine.upgradeLevel(u)
    val cost = engine.systemCost(u)
    Column(Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(16.dp)).border(1.dp, researchColor(u.research).copy(alpha = 0.3f),
        RoundedCornerShape(16.dp)).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ResearchIcon(u.research, 18.dp)
            Spacer(Modifier.width(8.dp))
            Text(u.name, color = Palette.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("Level $level of ${u.maxLevel}", color = Palette.TextMuted, fontSize = 12.sp)
        }
        Text("Each level: " + u.description.replaceFirstChar { it.lowercase() }, color = Palette.TextMuted, fontSize = 13.sp)
        if (cost != null) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { CostRow(session, cost) }
                Button(onClick = { session.act(engine.buySystem(u)) }, enabled = session.game.research.getValue(u.research) >= cost.amount,
                    shape = RoundedCornerShape(12.dp)) { Text(if (level == 0) "Buy" else "Level ${level + 1}") }
            }
        }
    }
}

// ---- worlds, rockets and the swarm ----

@Composable
private fun Heading(text: String) {
    Text(text, color = Palette.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
}

@Composable
internal fun Pill(text: String, on: Boolean, colour: Color = Palette.Accent, onClick: () -> Unit) {
    Text(
        text, color = if (on) Palette.Text else Palette.TextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .background(if (on) colour.copy(alpha = 0.22f) else Color(0xFF16181E), RoundedCornerShape(20.dp))
            .border(1.dp, if (on) colour else GlassLine, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    )
}

/**
 * Moving things between worlds: when each pair's transfer window is open, cargo routes, power beams,
 * and the system projects. The Trade tab of the Solar System map.
 */
@Composable
internal fun TradeList(session: GameSession) {
    session.watch()
    val engine = session.engine
    val game = session.game
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(
                "Every base you found keeps running, and you can switch between them on the map. Research is shared; " +
                    "materials stay on their world unless a rocket carries them. Trade is never needed, but it often helps.",
                color = Palette.TextMuted, fontSize = 13.sp, lineHeight = 18.sp,
            )
        }
        item { Heading("Transfer windows") }
        item { OrbitsSection(session) }
        item { Heading("Cargo routes") }
        item { RoutesSection(session) }
        if (game.beams.isNotEmpty()) {
            item { Heading("Power beams") }
            items(game.beams.toList(), key = { it.id }) { b ->
                val tx = game.worlds[b.fromWorld]?.buildings?.firstOrNull { it.id == b.transmitterId }
                val sent = tx?.let { engine.world(b.fromWorld).demand(it) } ?: 0.0
                Row(Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(12.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${Worlds.get(b.fromWorld).name} → ${Worlds.get(b.toWorld).name}: ${fmt(sent)} sent, " +
                            "${fmt(sent * engine.beamEfficiency(b.fromWorld, b.toWorld))} arrives" +
                            (if (engine.windowOpen(b.fromWorld, b.toWorld)) "" else " (window shut: opens in " +
                                "${com.scrollrevise.app.game.GameEngine.clockText(engine.windowChange(b.fromWorld, b.toWorld))})"),
                        color = Palette.Text, fontSize = 13.sp, modifier = Modifier.weight(1f),
                    )
                    Text("Stop", color = Palette.Wrong, fontSize = 13.sp, modifier = Modifier.clickable { engine.removeBeam(b); session.changed() }.padding(6.dp))
                }
            }
        }
        item { Heading("System projects") }
        item { ProjectsSection(session) }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

/**
 * The worlds on their orbits round the Sun, and when each pair can beam power or send rockets: only
 * while the Sun isn't between them.
 */
@Composable
private fun OrbitsSection(session: GameSession) {
    session.watch()
    val engine = session.engine
    val game = session.game
    val ids = listOf("mercury", "venus", "moon", "mars")
    Column(Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(190.dp)) {
            val c = center
            val maxR = kotlin.math.min(size.width, size.height) / 2 - 10.dp.toPx()
            drawCircle(Color(0xFFFFD27A), 9.dp.toPx(), c)
            drawCircle(Color(0x33FFD27A), 15.dp.toPx(), c)
            ids.forEachIndexed { i, id ->
                val r = maxR * (0.3f + 0.7f * i / (ids.size - 1f))
                drawCircle(Color(0x26FFFFFF), r, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                val a = Worlds.orbitAngle(id, game.time)
                val pos = androidx.compose.ui.geometry.Offset(c.x + (kotlin.math.cos(a) * r).toFloat(), c.y + (kotlin.math.sin(a) * r).toFloat())
                val mine = id in game.worlds
                drawCircle(worldColor(id).copy(alpha = if (mine) 1f else 0.35f), (if (mine) 6 else 4).dp.toPx(), pos)
            }
        }
        Text("Beams and rockets only get through while the Sun isn't in the way. Plan around the gaps: a world " +
            "still needs to stand on its own when its window shuts.", color = Palette.TextMuted, fontSize = 12.sp, lineHeight = 17.sp)
        val mine = ids.filter { it in game.worlds }
        for (i in mine.indices) for (j in i + 1 until mine.size) {
            val a = mine[i]
            val b = mine[j]
            val open = engine.windowOpen(a, b)
            val change = com.scrollrevise.app.game.GameEngine.clockText(engine.windowChange(a, b))
            Row(verticalAlignment = Alignment.CenterVertically) {
                WorldGlobe(a, 12.dp)
                Text(" ↔ ", color = Palette.TextMuted, fontSize = 12.sp)
                WorldGlobe(b, 12.dp)
                Spacer(Modifier.width(6.dp))
                Text("${Worlds.get(a).name.substringBefore(",")} and ${Worlds.get(b).name.substringBefore(",")}: ",
                    color = Palette.Text, fontSize = 13.sp)
                Text(if (open) "open, shuts in $change" else "shut, opens in $change",
                    color = if (open) Palette.Accent else Palette.Partial, fontSize = 13.sp)
            }
        }
    }
}

@Composable
internal fun WorldCard(session: GameSession, def: WorldDef, onClose: () -> Unit) {
    session.watch()
    val engine = session.engine
    val game = session.game
    val founded = def.id in game.worlds
    val here = game.active == def.id
    val flight = game.flights.firstOrNull { it.to == def.id }
    val open = engine.isOpen(def)
    Column(
        Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(16.dp))
            .border(1.dp, if (here) worldColor(def.id) else Color.Transparent, RoundedCornerShape(16.dp)).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WorldGlobe(def.id, 30.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(def.name, color = if (founded || open) Palette.Text else Palette.TextMuted, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    for (r in Research.entries.filter { it in def.subjects }) { ResearchIcon(r, 12.dp); Spacer(Modifier.width(3.dp)) }
                    if (def.limits.isNotEmpty()) {
                        Spacer(Modifier.width(4.dp))
                        Text("Limits: " + def.limits.joinToString { it.name }, color = Palette.Partial, fontSize = 12.sp)
                    }
                }
            }
            when {
                here -> Text("You're here · ${(engine.world(def.id).completion() * 100).toInt()}%", color = worldColor(def.id), fontSize = 13.sp)
                founded -> Column(horizontalAlignment = Alignment.End) {
                    Button(onClick = { session.switchTo(def.id); onClose() }, shape = RoundedCornerShape(12.dp)) { Text("Go") }
                    Text("${(engine.world(def.id).completion() * 100).toInt()}% complete", color = Palette.TextMuted, fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(if (founded || open) def.description else def.tagline, color = Palette.TextMuted, fontSize = 13.sp, lineHeight = 18.sp)
        if (founded || open) for (l in def.limits) {
            Text("${l.name}: ${l.help}", color = Palette.Text.copy(alpha = 0.85f), fontSize = 12.sp, lineHeight = 17.sp,
                modifier = Modifier.padding(top = 4.dp))
        }
        when {
            founded -> {
                val w = engine.world(def.id)
                val warnings = buildList {
                    if (w.rates.switchedOff > 0) add("${w.rates.switchedOff} switched off for lack of power")
                    if (w.def.heat != null && w.rates.speed < 0.999) add("overheating")
                    if (w.sinking()) add("sinking for lack of lift")
                    val knocked = w.state.buildings.count { it.damaged > 0 }
                    if (knocked > 0) add("$knocked knocked out by meteors")
                    if (w.state.capstoneDone) add("${MoonData.building(def.capstone).name} finished ✓")
                }
                Text("${w.state.buildings.size} buildings" + warnings.joinToString("") { " · $it" },
                    color = if (warnings.any { "off" in it || "heat" in it || "meteor" in it || "sinking" in it }) Palette.Partial else Palette.TextMuted,
                    fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
            flight != null -> Text("Colony rocket on its way from ${Worlds.get(flight.from).name}: lands in ${clock(flight.secondsLeft)}.",
                color = Palette.Info, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            open -> FoundSection(session, def)
            else -> Text("Opens when the ${def.foundNeeds.joinToString { MoonData.building(it).name }} is finished.",
                color = Palette.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun FoundSection(session: GameSession, def: WorldDef) {
    session.watch()
    val engine = session.engine
    val sources = engine.worlds.filter { it.shipCapacity() > 0 }
    var fromId by remember(def.id) { mutableStateOf(sources.firstOrNull { engine.foundProblem(def, it) == null }?.def?.id ?: sources.firstOrNull()?.def?.id) }
    Spacer(Modifier.height(8.dp))
    Text("Found a base: a colony rocket carries a lander and supplies. It needs:", color = Palette.Text, fontSize = 13.sp)
    val from = fromId?.let { id -> engine.worlds.firstOrNull { it.def.id == id } }
    if (from == null) {
        Text("A Launch Pad first (research Rocketry on the Moon).", color = Palette.Partial, fontSize = 13.sp)
        return
    }
    CostRow(session, Cost(null, 0.0, def.foundCost), from)
    if (sources.size > 1) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("From ", color = Palette.TextMuted, fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterVertically))
            for (s in sources) Pill(s.def.name, s.def.id == fromId, worldColor(s.def.id)) { fromId = s.def.id }
        }
    }
    Text("Flight: ${clock(Worlds.travelSeconds(from.def.id, def.id))}. Half of the metal and regolith arrives with the lander.",
        color = Palette.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
    val problem = engine.foundProblem(def, from)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
        Text(problem ?: "Ready to launch!", color = if (problem == null) Palette.Accent else Palette.Partial, fontSize = 13.sp,
            modifier = Modifier.weight(1f))
        Button(onClick = { session.act(engine.found(def, from)) }, enabled = problem == null, shape = RoundedCornerShape(12.dp)) {
            Text("Launch")
        }
    }
}

@Composable
private fun RoutesSection(session: GameSession) {
    session.watch()
    val engine = session.engine
    val game = session.game
    if (game.worlds.size < 2) {
        Text("Once you have a second world, rockets can carry materials between them: each one takes ${engine.cargoPerTrip().toInt()} " +
            "a trip and burns rocket fuel from the world it starts on.", color = Palette.TextMuted, fontSize = 13.sp, lineHeight = 18.sp)
    } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (r in game.routes.toList()) RouteRow(session, r)
        // A new route.
        var from by remember { mutableStateOf(game.active) }
        var to by remember { mutableStateOf(game.worlds.keys.firstOrNull { it != game.active } ?: game.active) }
        var res by remember { mutableStateOf(Res.METAL) }
        Column(Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("New cargo route", color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("From", color = Palette.TextMuted, fontSize = 13.sp, modifier = Modifier.width(40.dp))
                for (id in game.worlds.keys) Pill(Worlds.get(id).name.substringBefore(","), from == id, worldColor(id)) { from = id }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("To", color = Palette.TextMuted, fontSize = 13.sp, modifier = Modifier.width(40.dp))
                for (id in game.worlds.keys.filter { it != from }) Pill(Worlds.get(id).name.substringBefore(","), to == id, worldColor(id)) { to = id }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Carry", color = Palette.TextMuted, fontSize = 13.sp, modifier = Modifier.width(40.dp))
                for (r in Res.entries) Pill(r.label, res == r, resColor(r)) { res = r }
            }
            if (from != to) {
                Text(
                    "${engine.cargoPerTrip().toInt()} ${res.label} a trip · round trip ${clock(2 * Worlds.travelSeconds(from, to))} · " +
                        "${(engine.tripFuel(from, to) + Worlds.cargoFuel(from, to, engine.cargoPerTrip()) * engine.fuelFactor()).roundToInt()} " +
                        "rocket fuel from ${Worlds.get(from).name} for a full load" +
                        (if (Worlds.boilsInTransit(res)) " · ${(Worlds.TRANSIT_LOSS * Worlds.gap(from, to) * 100).roundToInt()}% boils off on the way" else "") +
                        " · only while the transfer window is open · rockets free there: ${engine.world(from).freeShips().coerceAtLeast(0)}",
                    color = Palette.TextMuted, fontSize = 12.sp, lineHeight = 17.sp,
                )
            }
            OutlinedButton(onClick = { session.act(engine.addRoute(from, to, res)) }, enabled = from != to, shape = RoundedCornerShape(12.dp)) {
                Text("Start route")
            }
        }
    }
}

@Composable
private fun RouteRow(session: GameSession, r: Route) {
    session.watch()
    val engine = session.engine
    val travel = Worlds.travelSeconds(r.from, r.to)
    val status = when {
        r.t <= 0 -> engine.routeProblem(r) ?: "Loading"
        r.t < travel -> "Carrying ${fmt(r.carrying)}: arrives in ${clock(travel - r.t)}"
        else -> "Coming back: ${clock(2 * travel - r.t)}"
    }
    Row(Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(12.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Dot(resColor(r.resource), 10.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text("${Worlds.get(r.from).name} → ${Worlds.get(r.to).name}: ${r.resource.label}", color = Palette.Text, fontSize = 14.sp)
            Text(status, color = if (r.t <= 0 && engine.routeProblem(r) != null) Palette.Partial else Palette.TextMuted, fontSize = 12.sp)
        }
        Text("Stop", color = Palette.Wrong, fontSize = 13.sp, modifier = Modifier.clickable { engine.removeRoute(r); session.changed() }.padding(6.dp))
    }
}

/** A world that isn't in this version yet. */
@Composable
private fun ComingSoonCard(name: String, tagline: String) {
    Column(Modifier.fillMaxWidth().background(CardBg.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, color = Palette.TextMuted, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("Coming soon", color = Palette.Info, fontSize = 12.sp)
        }
        Text(tagline, color = Palette.TextMuted.copy(alpha = 0.8f), fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

/**
 * The great projects for the whole Solar System: the one under way (launched from the Moon's Mass
 * Driver, a payload at a time), the finished ones, and the ones still to come.
 */
@Composable
internal fun ProjectsSection(session: GameSession) {
    session.watch()
    val engine = session.engine
    val game = session.game
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (p in MoonData.systemProjects) {
            val done = game.stagesDone(p.id)
            val current = engine.currentProject() == p
            Column(
                Modifier.fillMaxWidth().background(if (p.comingSoon) CardBg.copy(alpha = 0.5f) else CardBg, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(p.name, color = if (p.comingSoon) Palette.TextMuted else Palette.Text, fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    when {
                        p.comingSoon -> Text("Coming soon", color = Palette.Info, fontSize = 12.sp)
                        done >= p.stages.size -> Text("Finished ✓", color = Palette.Accent, fontSize = 12.sp)
                        else -> Text("$done of ${p.stages.size} stages", color = Palette.TextMuted, fontSize = 12.sp)
                    }
                }
                Text(p.description, color = Palette.TextMuted, fontSize = 13.sp, lineHeight = 18.sp)
                val stage = if (current) engine.nextStage() else null
                if (stage != null) when {
                    !engine.projectOpen(p) -> Text(
                        "Opens once the " + p.opensAfter.joinToString(" and ") { MoonData.building(it).name } + " are finished.",
                        color = Palette.Partial, fontSize = 13.sp,
                    )
                    game.projectActive -> {
                        Text("${stage.name}: launch ${game.projectLaunches} of ${stage.launches}", color = Palette.Text, fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold)
                        Meter(game.projectLaunches.toDouble() / stage.launches, Palette.Accent, 200.dp)
                        Text("Each launch takes from the Moon:", color = Palette.TextMuted, fontSize = 12.sp)
                        CostRow(session, Cost(null, 0.0, stage.payload), engine.world("moon"))
                        engine.launchProblem()?.let { Text(it, color = Palette.Partial, fontSize = 13.sp) }
                    }
                    else -> {
                        Text("Next: ${stage.name}", color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(stage.description, color = Palette.TextMuted, fontSize = 12.sp)
                        Text("${stage.launches} launches from the Moon's Mass Driver, each taking:", color = Palette.TextMuted, fontSize = 12.sp)
                        CostRow(session, Cost(null, 0.0, stage.payload), engine.world("moon"))
                        val imports = stage.payload.keys.mapNotNull { r -> Worlds.onlyMadeOn(r)?.let { "${r.label.lowercase()} from ${it.name}" } }
                        if (imports.isNotEmpty()) Text("Needs " + imports.joinToString(", ") + ": send it to the Moon by cargo route " +
                            "(the Trade tab on the map).", color = Palette.Info, fontSize = 12.sp, lineHeight = 16.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { CostRow(session, engine.stageCost(stage), engine.world("moon")) }
                            Button(onClick = { session.act(engine.startStage()) }, enabled = engine.world("moon").canAfford(engine.stageCost(stage)),
                                shape = RoundedCornerShape(12.dp)) { Text("Start") }
                        }
                    }
                }
            }
        }
        if (game.systemComplete) Text(
            "Everything in this version is built: the inner Solar System is one network. Keep building and upgrading as you " +
                "like (your revision keeps paying research); more worlds and projects are coming soon.",
            color = Palette.Accent, fontSize = 13.sp, lineHeight = 18.sp,
        )
    }
}
