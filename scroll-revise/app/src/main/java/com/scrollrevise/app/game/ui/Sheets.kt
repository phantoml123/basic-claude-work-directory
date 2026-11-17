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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import com.scrollrevise.app.R
import com.scrollrevise.app.game.Asteroid
import com.scrollrevise.app.game.RunState
import com.scrollrevise.app.game.Cost
import com.scrollrevise.app.game.GameEngine
import com.scrollrevise.app.game.GameSession
import com.scrollrevise.app.game.MoonData
import com.scrollrevise.app.game.ProjectStage
import com.scrollrevise.app.game.RelayJob
import com.scrollrevise.app.game.Res
import com.scrollrevise.app.game.Research
import com.scrollrevise.app.game.Route
import com.scrollrevise.app.game.WorldDef
import com.scrollrevise.app.game.Worlds
import kotlin.math.roundToInt

// ---- small pieces ----

@Composable
private fun Heading(text: String) = GameHeading(text)

/** A choice chip: one of several (a world, a material). */
@Composable
internal fun Pill(text: String, on: Boolean, colour: Color = Ui.Line, onClick: () -> Unit) {
    val shape = cut(5.dp)
    Box(
        Modifier.background(if (on) colour.copy(alpha = 0.22f) else Color(0xCC0A111B), shape)
            .border(1.dp, if (on) colour else Ui.Edge, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) { GameText(text, size = 12.sp, weight = FontWeight.SemiBold, color = if (on) Ui.Ink else Ui.InkSoft, caps = true, maxLines = 1) }
}

/** Plain explanatory text in a sheet. */
@Composable
private fun Note(text: String, colour: Color = Ui.InkSoft) = GameText(text, size = 13.sp, color = colour, lineHeight = 18.sp)

// ---- trade ----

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
            Note("Every base keeps running, and research is shared. Materials stay on their world unless a rocket carries them. " +
                "Trade is never needed, but it often helps.")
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
                val steps = engine.beamSteps(b)
                GameCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        WorldIcon(b.fromWorld, 22.dp)
                        GameText(" → ", size = 13.sp, color = Ui.InkSoft)
                        WorldIcon(b.toWorld, 22.dp)
                        Spacer(Modifier.width(6.dp))
                        Column(Modifier.weight(1f)) {
                            GameText(
                                if (steps == null) "Sun in the way: opens in ${GameEngine.clockText(engine.windowChange(b.fromWorld, b.toWorld))}"
                                else "${fmt(sent)} sent, ${fmt(sent * engine.beamEfficiency(b.fromWorld, b.toWorld, steps))} arrives" +
                                    if (!engine.windowOpen(b.fromWorld, b.toWorld)) " (by the relay)" else "",
                                size = 13.sp, color = if (steps == null) Ui.Warn else Ui.Ink,
                            )
                        }
                        GameText("Stop", Modifier.clickable { engine.removeBeam(b); session.changed() }.padding(6.dp), size = 12.sp,
                            color = Ui.Bad, caps = true)
                    }
                    if (engine.relayOpen()) RelaySwitch(b.viaRelay) { engine.setBeamRelay(b, it); session.changed() }
                }
            }
        }
        item { Heading("System projects") }
        item { ProjectsSection(session) }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

/** Let a route or beam go by way of the Transfer Relay when the Sun's in the way. */
@Composable
private fun RelaySwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        GameText("Use the Transfer Relay when the Sun's in the way (longer, dearer)", Modifier.weight(1f), size = 12.sp, color = Ui.InkSoft,
            lineHeight = 16.sp)
        Spacer(Modifier.width(8.dp))
        TechToggle(on, onChange)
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
    GameCard {
        Note("Beams and rockets only get through while the Sun isn't in the way" +
            (if (engine.relayOpen()) ", or by way of the Transfer Relay." else ". Plan around the gaps: a world still needs to stand on its own."))
        Spacer(Modifier.height(6.dp))
        val mine = ids.filter { it in game.worlds }
        for (i in mine.indices) for (j in i + 1 until mine.size) {
            val a = mine[i]
            val b = mine[j]
            val open = engine.windowOpen(a, b)
            val change = GameEngine.clockText(engine.windowChange(a, b))
            Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                WorldIcon(a, 20.dp)
                GameText(" ↔ ", size = 12.sp, color = Ui.InkSoft)
                WorldIcon(b, 20.dp)
                Spacer(Modifier.width(8.dp))
                GameText(if (open) "Open · shuts in $change" else "Shut · opens in $change", size = 13.sp, weight = FontWeight.SemiBold,
                    color = if (open) Ui.Good else Ui.Warn)
            }
        }
        if (mine.size < 2) Note("Found a second world to start trading.")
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
    GamePanel(Modifier.fillMaxWidth(), accent = if (here) Ui.Line else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WorldIcon(def.id, 52.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                GameText(def.name, size = 17.sp, weight = FontWeight.Bold, caps = true, color = if (founded || open) Ui.Ink else Ui.InkSoft)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    for (r in Research.entries.filter { it in def.subjects }) { Icon3D(researchIcon(r), 18.dp); Spacer(Modifier.width(2.dp)) }
                    if (founded) {
                        Spacer(Modifier.width(4.dp))
                        GameBar(engine.world(def.id).completion(), Ui.Line, Modifier.width(60.dp), segments = 10)
                        GameText("  ${(engine.world(def.id).completion() * 100).toInt()}%", size = 12.sp, color = Ui.InkSoft)
                    }
                }
            }
            when {
                here -> GameText("You're here", size = 12.sp, color = Ui.Line, caps = true)
                founded -> TechButton("Go", Modifier.width(80.dp), colour = Ui.Line, height = 40.dp) { session.switchTo(def.id); onClose() }
            }
        }
        Spacer(Modifier.height(8.dp))
        Note(if (founded || open) def.description else def.tagline)
        if (founded || open) for (l in def.limits) {
            Row(Modifier.padding(top = 6.dp)) {
                GameText(l.name, Modifier.width(70.dp), size = 12.sp, weight = FontWeight.Bold, color = Ui.Warn, caps = true)
                GameText(l.help, size = 12.sp, color = Ui.InkSoft, lineHeight = 16.sp)
            }
        }
        when {
            founded -> {
                val w = engine.world(def.id)
                val warnings = buildList {
                    if (w.rates.switchedOff > 0) add("${w.rates.switchedOff} off for lack of power")
                    if (w.def.heat != null && w.rates.speed < 0.999) add("overheating")
                    if (w.sinking()) add("sinking")
                    val knocked = w.state.buildings.count { it.damaged > 0 }
                    if (knocked > 0) add("$knocked knocked out")
                    if (w.state.capstoneDone) add("${MoonData.building(def.capstone).name} finished ✓")
                }
                GameText("${w.state.buildings.size} buildings" + warnings.joinToString("") { " · $it" }, Modifier.padding(top = 8.dp),
                    size = 12.sp, color = if (warnings.any { "off" in it || "heat" in it || "knocked" in it || "sinking" in it }) Ui.Warn else Ui.InkSoft)
            }
            flight != null -> GameText("Colony rocket on its way from ${Worlds.get(flight.from).name}: lands in ${clock(flight.secondsLeft)}.",
                Modifier.padding(top = 8.dp), size = 13.sp, color = Ui.Line)
            open -> FoundSection(session, def)
            else -> GameText("Opens when the ${def.foundNeeds.joinToString { MoonData.building(it).name }} is finished.",
                Modifier.padding(top = 8.dp), size = 12.sp, color = Ui.InkSoft)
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
    GameHeading("Found a base")
    val from = fromId?.let { id -> engine.worlds.firstOrNull { it.def.id == id } }
    if (from == null) {
        Note("Build a Launch Pad first (research Rocketry on the Moon).", Ui.Warn)
        return
    }
    CostRow(session, Cost(null, 0.0, def.foundCost), from)
    if (sources.size > 1) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (s in sources) Pill(s.def.name.removePrefix("The "), s.def.id == fromId) { fromId = s.def.id }
        }
    }
    GameText("Flight ${clock(Worlds.travelSeconds(from.def.id, def.id))}. Half the metal and regolith lands with the base.",
        Modifier.padding(top = 4.dp), size = 12.sp, color = Ui.InkSoft)
    val problem = engine.foundProblem(def, from)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
        GameText(problem ?: "Ready to launch", Modifier.weight(1f), size = 13.sp, color = if (problem == null) Ui.Good else Ui.Warn)
        TechButton("Launch", Modifier.width(110.dp), colour = Ui.Green, height = 42.dp, enabled = problem == null) {
            session.act(engine.found(def, from))
        }
    }
}

@Composable
private fun RoutesSection(session: GameSession) {
    session.watch()
    val engine = session.engine
    val game = session.game
    if (game.worlds.size < 2) {
        Note("Once you have a second world, rockets can carry materials between them: ${engine.cargoPerTrip().toInt()} a trip, burning " +
            "rocket fuel from the world they start on.")
    } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (r in game.routes.toList()) RouteRow(session, r)
        // A new route.
        var from by remember { mutableStateOf(game.active) }
        var to by remember { mutableStateOf(game.worlds.keys.firstOrNull { it != game.active } ?: game.active) }
        var res by remember { mutableStateOf(Res.METAL) }
        GameCard {
            GameText("New cargo route", size = 14.sp, weight = FontWeight.Bold, caps = true)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                GameText("From", Modifier.width(44.dp), size = 12.sp, color = Ui.InkSoft, caps = true)
                for (id in game.worlds.keys) Pill(Worlds.get(id).name.removePrefix("The "), from == id) { from = id }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                GameText("To", Modifier.width(44.dp), size = 12.sp, color = Ui.InkSoft, caps = true)
                for (id in game.worlds.keys.filter { it != from }) Pill(Worlds.get(id).name.removePrefix("The "), to == id) { to = id }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                GameText("Carry", Modifier.width(44.dp), size = 12.sp, color = Ui.InkSoft, caps = true)
                for (r in Res.entries) {
                    val shape = cut(5.dp)
                    Box(Modifier.background(if (res == r) Ui.Line.copy(alpha = 0.22f) else Color(0xCC0A111B), shape)
                        .border(1.dp, if (res == r) Ui.Line else Ui.Edge, shape).clickable { res = r }.padding(3.dp)) {
                        Icon3D(resIcon(r), 30.dp)
                    }
                }
            }
            if (from != to) {
                GameText(
                    "${engine.cargoPerTrip().toInt()} ${res.label.lowercase()} a trip · round trip ${clock(2 * Worlds.travelSeconds(from, to))} · " +
                        "${(engine.tripFuel(from, to) + Worlds.cargoFuel(from, to, engine.cargoPerTrip()) * engine.fuelFactor(from)).roundToInt()} " +
                        "fuel a full load" +
                        (if (Worlds.boilsInTransit(res)) " · ${(Worlds.TRANSIT_LOSS * Worlds.gap(from, to) * 100).roundToInt()}% boils off" else "") +
                        " · rockets free: ${engine.world(from).freeShips().coerceAtLeast(0)}",
                    Modifier.padding(top = 8.dp), size = 12.sp, color = Ui.InkSoft, lineHeight = 16.sp,
                )
            }
            Spacer(Modifier.height(8.dp))
            TechButton("Start route", Modifier.fillMaxWidth(), colour = Ui.Line, height = 42.dp, enabled = from != to) {
                session.act(engine.addRoute(from, to, res))
            }
        }
    }
}

@Composable
private fun RouteRow(session: GameSession, r: Route) {
    session.watch()
    val engine = session.engine
    val travel = engine.routeTravel(r)
    val status = when {
        r.t <= 0 -> engine.routeProblem(r) ?: "Loading"
        r.t < travel -> "Carrying ${fmt(r.carrying)}: arrives in ${clock(travel - r.t)}" + if (r.relayTrip) " (by the relay)" else ""
        else -> "Coming back: ${clock(2 * travel - r.t)}"
    }
    GameCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon3D(resIcon(r.resource), 30.dp)
            Spacer(Modifier.width(6.dp))
            WorldIcon(r.from, 20.dp)
            GameText(" → ", size = 13.sp, color = Ui.InkSoft)
            WorldIcon(r.to, 20.dp)
            Spacer(Modifier.width(8.dp))
            GameText(status, Modifier.weight(1f), size = 12.sp, lineHeight = 16.sp,
                color = if (r.t <= 0 && engine.routeProblem(r) != null) Ui.Warn else Ui.InkSoft)
            GameText("Stop", Modifier.clickable { engine.removeRoute(r); session.changed() }.padding(6.dp), size = 12.sp, color = Ui.Bad, caps = true)
        }
        if (engine.relayOpen()) RelaySwitch(r.viaRelay) { engine.setRouteRelay(r, it); session.changed() }
    }
}

// ---- system projects ----

/** What each relay's epic upgrade does. */
private fun relayUpgradeText(id: String) = when (id) {
    "asteroid_tracker" -> "it shows what kind each asteroid is before you send a rocket, and spots them twice as often."
    "transfer_relay" -> "going by way of it costs no more than going direct (fuel, time, boil-off and beam losses)."
    "weather_relay" -> "its warnings come twice as early."
    else -> ""
}

/** Each relay's job, in a few words, and the icon for what it needs from another world. */
private fun jobLine(job: RelayJob?) = when (job) {
    RelayJob.ASTEROIDS -> "Spots asteroids to mine"
    RelayJob.TRANSFER -> "Sends cargo and beams round the Sun"
    RelayJob.WEATHER -> "Warns before dust storms"
    null -> ""
}

/**
 * The great projects for the whole Solar System: the Relay Network's three satellites (start any of them; the Moon's
 * Mass Driver launches one at a time), and the ones still to come.
 */
@Composable
internal fun ProjectsSection(session: GameSession, only: String? = null) {
    session.watch()
    val engine = session.engine
    val game = session.game
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (p in MoonData.systemProjects.filter { only == null || it.id == only }) {
            val done = game.stagesDone(p.id)
            GameCard(accent = if (!p.comingSoon) Ui.Line else null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GameText(p.name, Modifier.weight(1f), size = 16.sp, weight = FontWeight.Bold, caps = true,
                        color = if (p.comingSoon) Ui.InkSoft else Ui.Ink)
                    when {
                        p.comingSoon -> GameText("Coming soon", size = 11.sp, color = Ui.Line, caps = true)
                        done >= p.stages.size -> GameText("Complete ✓", size = 11.sp, color = Ui.Good, caps = true)
                        else -> GameText("$done of ${p.stages.size} up", size = 11.sp, color = Ui.InkSoft, caps = true)
                    }
                }
                Note(p.description)
                if (!p.comingSoon && engine.currentProject() == p && !engine.projectOpen(p)) {
                    Note("Opens once the " + p.opensAfter.joinToString(" and ") { MoonData.building(it).name } + " are finished.", Ui.Warn)
                }
                if (!p.comingSoon && (engine.projectOpen(p) || done > 0)) for (stage in p.stages) RelayRow(session, stage)
            }
        }
        if (game.systemComplete && only == null) Note(
            "Everything in this version is built: the inner Solar System is one network. Keep building and upgrading as you like; " +
                "more worlds and projects are coming.", Ui.Good)
    }
}

/** One relay: what it does, and whether it's up, being launched, or ready to start. */
@Composable
private fun RelayRow(session: GameSession, stage: ProjectStage) {
    session.watch()
    val engine = session.engine
    val game = session.game
    val built = stage.id in game.stagesBuilt
    val active = game.activeStage == stage.id
    val moon = engine.world("moon")
    val import = stage.payload.keys.firstOrNull { Worlds.onlyMadeOn(it) != null }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).border(1.dp, if (built) Ui.Good.copy(alpha = 0.5f) else Ui.Edge, cut(6.dp))
        .padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon3D(researchIcon(stage.cost.research ?: Research.BITS), 30.dp)
            import?.let { Icon3D(resIcon(it), 30.dp) }
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                GameText(stage.name, size = 14.sp, weight = FontWeight.Bold)
                GameText(jobLine(stage.job), size = 12.sp, color = Ui.Line)
            }
            if (built) GameText("Up ✓", size = 12.sp, weight = FontWeight.Bold, color = Ui.Good, caps = true)
        }
        Spacer(Modifier.height(4.dp))
        when {
            built -> when (stage.job) {
                RelayJob.ASTEROIDS -> Note(engine.asteroidsNow().size.let { n ->
                    if (n == 0) "Watching. The next asteroid turns up in ${clock(maxOf(0.0, game.nextAsteroidAt - game.time))}."
                    else "$n asteroid${if (n > 1) "s" else ""} passing now: send a rocket from the map."
                })
                RelayJob.TRANSFER -> Note("Switch it on for a route or beam below (Trade).")
                RelayJob.WEATHER -> Note(engine.forecasts().firstOrNull()?.let { f ->
                    if (f.inSeconds <= 0) "${f.what} on ${Worlds.get(f.world).name} now." else
                        "Next: ${f.what.lowercase()} on ${Worlds.get(f.world).name} in ${clock(f.inSeconds)}."
                } ?: "Watching Mars (found it to get forecasts).")
                null -> {}
            }
            active -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GameText("Launch ${game.projectLaunches} of ${stage.launches}  ", size = 12.sp, color = Ui.Ink)
                    GameBar(game.projectLaunches.toDouble() / stage.launches, Ui.Line, Modifier.weight(1f), segments = 12)
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GameText("Each launch: ", size = 12.sp, color = Ui.InkSoft)
                    CostRow(session, Cost(null, 0.0, stage.payload), moon)
                }
                engine.launchProblem()?.let { GameText(it, size = 12.sp, color = Ui.Warn, lineHeight = 16.sp) }
            }
            engine.nextStage() != stage -> {
                Note(stage.description)
                Note("Comes after the ${engine.nextStage()?.name ?: "one before"}.", Ui.Warn)
            }
            else -> {
                Note(stage.description)
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    GameText("${stage.launches} launches, each: ", size = 12.sp, color = Ui.InkSoft)
                    CostRow(session, Cost(null, 0.0, stage.payload), moon)
                }
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { CostRow(session, engine.stageCost(stage), moon) }
                    TechButton(if (game.projectActive) "Busy" else "Start", Modifier.width(100.dp), colour = Ui.Green, height = 40.dp,
                        enabled = !game.projectActive && moon.canAfford(engine.stageCost(stage))) {
                        session.act(engine.startStage(stage))
                    }
                }
            }
        }
        // Built: upgrade it once with its own epic material.
        if (built) {
            val epic = engine.relayUpgradeEpic(stage.id)
            if (stage.id in game.relayUpgrades) GameText("Upgraded: " + relayUpgradeText(stage.id), Modifier.padding(top = 6.dp), size = 12.sp,
                color = Ui.Violet.lighten(0.3f), lineHeight = 16.sp)
            else if (epic != null) engine.relayUpgradeCost(stage.id)?.let { cost ->
                Note("Upgrade with ${epic.label}: " + relayUpgradeText(stage.id))
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { CostRow(session, cost, moon) }
                    TechButton("Upgrade", Modifier.width(110.dp), colour = Ui.Violet, height = 40.dp, enabled = moon.canAfford(cost)) {
                        session.act(engine.upgradeRelay(stage.id))
                    }
                }
            }
        }
    }
}

/**
 * An asteroid you've tapped on the map: when it leaves, what kind it is (once you know), and a rocket from any of your
 * worlds to go and mine it, or the rocket already on its way, waiting there ([onMine] opens the mining), or coming home.
 */
@Composable
internal fun AsteroidCard(session: GameSession, a: Asteroid, onMine: (Int) -> Unit) {
    session.watch()
    val engine = session.engine
    val game = session.game
    val run = engine.runFor(a)
    val known = engine.kindKnown(a) || (run != null && run.state != RunState.OUT)
    GamePanel(Modifier.fillMaxWidth(), accent = if (known) researchColor(a.kind.research) else Ui.Line) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (known) Icon3D(resIcon(a.kind.epic), 34.dp) else GameText("☄", size = 30.sp, color = Color(0xFFB8A894))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                GameText("Asteroid ${a.name}", size = 16.sp, weight = FontWeight.Bold, caps = true)
                GameText((if (known) a.kind.label + " (" + a.kind.research.subjectName + ")" else "Unknown kind until a rocket gets there") +
                    " · " + (if (a.size > 1.2) "large" else if (a.size < 0.9) "small" else "medium"),
                    size = 12.sp, color = if (known) researchColor(a.kind.research).lighten(0.35f) else Ui.InkSoft)
            }
            if (run == null) GameText(if (game.time < a.leaves) "Leaves in ${clock(a.leaves - game.time)}" else "Gone", size = 12.sp,
                color = Ui.InkSoft)
        }
        when (run?.state) {
            RunState.OUT -> GameText("A rocket from ${Worlds.get(run.from).name} gets there in ${clock(run.travel - run.t)}.",
                Modifier.padding(top = 8.dp), size = 13.sp, color = Ui.Good)
            RunState.WAITING -> {
                GameText("Your rocket's waiting at it. Three right ${a.kind.research.subjectName} answers break it open; " +
                    "one wrong and it gets away.", Modifier.padding(top = 8.dp), size = 13.sp, color = Ui.InkSoft, lineHeight = 17.sp)
                TechButton("Mine it", Modifier.fillMaxWidth().padding(top = 6.dp), colour = researchColor(a.kind.research), height = 44.dp) {
                    onMine(run.id)
                }
            }
            RunState.HOME -> GameText("The rocket's on its way home to ${Worlds.get(run.from).name}: back in ${clock(run.travel - run.t)}.",
                Modifier.padding(top = 8.dp), size = 13.sp, color = Ui.InkSoft)
            null -> {
                Note("Send a rocket from any world with a free one: the further its orbit from the asteroid's path, the longer and " +
                    "dearer the trip. What it mines goes to that world.")
                for (w in engine.worlds) {
                    val problem = engine.sendProblem(a, w)
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        WorldIcon(w.def.id, 28.dp)
                        Spacer(Modifier.width(6.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                GameText("${clock(engine.asteroidTravel(a, w.def.id))} out · ", size = 12.sp, color = Ui.InkSoft)
                                IconAmount(resIcon(Res.FUEL), fmt(engine.asteroidFuel(a, w.def.id)),
                                    w.state.resources.getValue(Res.FUEL) >= engine.asteroidFuel(a, w.def.id), size = 18.dp, textSize = 12.sp)
                            }
                            if (problem != null) GameText(problem, size = 11.sp, color = Ui.Warn, lineHeight = 14.sp)
                        }
                        TechButton("Send", Modifier.width(92.dp), colour = Ui.Green, height = 38.dp, enabled = problem == null) {
                            session.act(engine.sendRocket(a, w))
                        }
                    }
                }
            }
        }
    }
}
