package com.scrollrevise.app.planet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.R
import com.scrollrevise.app.game.ui.GameBar
import com.scrollrevise.app.game.ui.GamePanel
import com.scrollrevise.app.game.ui.GameText
import com.scrollrevise.app.game.ui.Icon3D
import com.scrollrevise.app.game.ui.TechButton
import com.scrollrevise.app.game.ui.Ui
import com.scrollrevise.app.game.ui.WishButton
import com.scrollrevise.app.game.ui.clock
import com.scrollrevise.app.game.ui.consoleFrame
import com.scrollrevise.app.game.ui.cut
import com.scrollrevise.app.game.ui.fmt
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * The cards for what you tap (a building, a link), the panels for what you're doing (placing a building, founding an
 * outpost, building a link) and the build tray. Every button always answers: if it can't do what it says, it says why.
 */

@Composable
internal fun BuildingCard(session: MoonSession, b: Building) {
    session.version
    val c = session.colony
    val o = c.outpost(b.outpost)
    val lvl = if (b.spec.maxLevel > 1) " · level ${b.level}" else ""
    MoonCard(b.spec.name, (o?.name ?: "") + lvl, b.spec.model, { session.pick(null) }, accent = statusColour(b.status).copy(alpha = 0.7f)) {
        when (b.state) {
            BuildState.CONSTRUCTING, BuildState.UPGRADING -> {
                val stage = if (b.spec == Specs.MASS_DRIVER) "Stage ${b.stage + 1} of 3: ${Specs.MASS_DRIVER_STAGES[b.stage.coerceAtMost(2)].name}" else null
                if (stage != null) GameText(stage, size = 12.sp, color = Ui.Line, weight = FontWeight.SemiBold)
                StatusLine(b.status.ifEmpty { "Building" })
                Spacer(Modifier.height(6.dp))
                GameBar(b.jobFraction, Ui.Line, Modifier.fillMaxWidth(), segments = 20)
                if (b.needs.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    GameText("Still to come (the drones bring it from the store as it arrives)", size = 11.sp, color = Ui.InkFaint)
                    CostRow(session, b.needs, o)
                } else GameText("${clock(b.jobSeconds() - b.progress)} of drone work left", size = 12.sp, color = Ui.InkSoft)
            }
            BuildState.RUNNING -> {
                StatusLine(b.status)
                Spacer(Modifier.height(6.dp))
                val lf = c.levelFactor(b.level)
                val r = b.spec.recipes.firstOrNull()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (r != null && (r.inputs.isNotEmpty() || r.outputs.isNotEmpty())) {
                        val stars = if (b.spec.deposit != null) b.stars.toDouble() else 1.0
                        for ((m, n) in r.inputs) { MatIcon(m, 20.dp); GameText(" ${fmt(n * lf * 60)} ${m.label.lowercase()}/min  ", size = 12.sp, color = Ui.InkSoft) }
                        if (r.inputs.isNotEmpty() && r.outputs.isNotEmpty()) GameText("→  ", size = 14.sp, color = Ui.Line)
                        for ((m, n) in r.outputs) { MatIcon(m, 20.dp); GameText(" ${fmt(n * lf * stars * 60)} ${m.label.lowercase()}/min", size = 12.sp, weight = FontWeight.SemiBold) }
                    }
                    Spacer(Modifier.weight(1f))
                    if (b.spec.power != 0.0) {
                        Icon3D(R.drawable.icon_power, 18.dp)
                        GameText((if (b.spec.power > 0) "makes " else "uses ") + fmt(abs(b.spec.power * lf)),
                            size = 12.sp, weight = FontWeight.SemiBold, color = if (b.spec.power > 0) Ui.Good else Ui.InkSoft)
                    }
                }
                if (b.spec.battery > 0) GameText("Stores ${fmt(b.spec.battery * lf)} power for when it's short", size = 12.sp, color = Ui.InkSoft)
                if (b.spec.storage > 0) GameText("Adds room for ${fmt(b.spec.storage * lf)} of every material", size = 12.sp, color = Ui.InkSoft)
                if (b.spec.deposit != null) {
                    val d = c.survey.geology.deposits.firstOrNull { it.id == b.deposit }
                    if (d != null) {
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Stars(b.stars, false, SurveyLook.of(d.resource))
                            Spacer(Modifier.width(8.dp))
                            GameText("Deposit left", size = 11.sp, color = Ui.InkFaint, caps = true)
                            Spacer(Modifier.width(4.dp))
                            GameBar(c.reserveLeft(d).coerceIn(0.0, 1.0), SurveyLook.of(d.resource), Modifier.weight(1f), segments = 12)
                        }
                    }
                }
                if (b.spec.solar) {
                    val lit = remember(b.id) { c.sky.litShare(b.at, b.horizon ?: c.sky.horizon(b.at)) }
                    GameText("In sunlight ${(lit * 100).roundToInt()}% of the lunar day", size = 12.sp, color = Ui.InkSoft)
                }
                val up = c.upgradeCost(b)
                if (up != null) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GameText("Level ${b.level + 1} (×${fmt(c.levelFactor(b.level + 1))}): ", size = 12.sp, color = Ui.InkSoft)
                        CostRow(session, up, o, b.spec.research to b.spec.studyFor(b.level + 1))
                    }
                } else if (b.spec.maxLevel > b.level) GameText("Level ${b.level + 1} needs ${if (b.level == 1) "Level 2 buildings" else "Level 3 buildings"} researched",
                    size = 12.sp, color = Ui.InkFaint)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (b.spec.maxLevel > b.level) TechButton("Upgrade", Modifier.weight(1f), colour = if (up != null) Ui.Green else Ui.Grey, height = 42.dp) {
                        if (session.act(c.upgrade(b))) session.toast("${b.spec.name}: the drones start on level ${b.level + 1}")
                    }
                    if (b.spec != Specs.HUB) {
                        TechButton(if (b.paused) "Resume" else "Pause", Modifier.weight(0.8f), colour = Ui.Blue, height = 42.dp) {
                            b.paused = !b.paused
                            session.act(null)
                            session.toast(if (b.paused) "${b.spec.name} paused: it uses no power and makes nothing" else "${b.spec.name} running again")
                        }
                        TechButton(if (b.priority) "First ✓" else "First", Modifier.weight(0.8f), colour = Ui.Violet, height = 42.dp) {
                            b.priority = !b.priority
                            session.act(null)
                            session.toast(if (b.priority) "${b.spec.name} gets power first when there isn't enough" else "${b.spec.name} shares power like the rest")
                        }
                    }
                }
            }
        }
        if (b.spec != Specs.HUB) {
            Spacer(Modifier.height(6.dp))
            var sure by remember(b.id) { mutableStateOf(false) }
            TechButton(if (sure) "Tap again to knock it down (half its materials back)" else "Knock down", Modifier.fillMaxWidth(),
                colour = if (sure) Ui.Bad else Ui.Grey, height = 36.dp, textSize = 12.sp) {
                if (sure) { if (session.act(c.remove(b))) session.toast("${b.spec.name} knocked down") } else { sure = true; session.act(null) }
            }
        }
    }
}

@Composable
internal fun LinkCard(session: MoonSession, l: Link) {
    session.version
    val c = session.colony
    val a = c.outpost(l.a)?.name ?: ""
    val b = c.outpost(l.b)?.name ?: ""
    MoonCard(l.kind.label, "$a ↔ $b", null, { session.pick(null) }, accent = linkColour(l.kind)) {
        if (!l.built || l.upgrading) {
            StatusLine(if (l.needs.isNotEmpty()) "Waiting for " + l.needs.keys.joinToString { it.label.lowercase() } else if (l.upgrading) "Upgrading" else "Building")
            Spacer(Modifier.height(6.dp))
            val total = if (l.upgrading) l.kind.buildSeconds(l.km) * 0.5 else l.kind.buildSeconds(l.km)
            GameBar(l.progress / total, Ui.Line, Modifier.fillMaxWidth(), segments = 20)
            if (l.needs.isNotEmpty()) CostRow(session, l.needs, c.outpost(c.buildEnd(l)))
        } else {
            StatusLine(if (l.load > 0.95) "Full: loads are waiting for room" else if (l.load > 0.02) "Running" else "Running · nothing to carry just now")
            Spacer(Modifier.height(6.dp))
            Row {
                Fig("Level", "${l.level}", Modifier.weight(0.6f))
                Fig("Length", "${fmt(l.km)} km", Modifier.weight(1f))
                Fig("Carries", if (l.kind == LinkKind.POWER) fmt(l.kind.capacity(l.level)) + " power" else "${fmt(l.kind.capacity(l.level) * 60)}/min", Modifier.weight(1.2f))
                Fig("Busy", "${(l.load * 100).roundToInt()}%", Modifier.weight(0.7f))
            }
            FillBar(l.load, if (l.load > 0.9) Ui.Warn else Ui.Line, Modifier.fillMaxWidth().padding(vertical = 4.dp), height = 5.dp)
            if (l.kind == LinkKind.HOPPER) Explain("Burns ${"%.2f".format(l.kind.fuelPerUnit(l.km))} fuel for every unit it carries, filling up at whichever end has more.")
            if (l.kind == LinkKind.ROAD) Explain("Loads take ${clock(l.km / l.kind.speed)} to cross.")
            if (l.kind == LinkKind.POWER) Explain("${(l.kind.delivered(l.km) * 100).roundToInt()}% of the power sent arrives.")
            if (l.level < 4) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GameText("Level ${l.level + 1}: ", size = 12.sp, color = Ui.InkSoft)
                    CostRow(session, l.kind.upgradeCost(l.km, l.level + 1), c.outpost(l.a))
                }
                Spacer(Modifier.height(6.dp))
                TechButton("Upgrade", Modifier.fillMaxWidth(), colour = if (l.level < c.linkMaxLevel) Ui.Green else Ui.Grey, height = 42.dp) {
                    if (session.act(c.upgradeLink(l))) session.toast("${l.kind.label}: upgrading to level ${l.level + 1}")
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------- tools

@Composable
internal fun PlacePanel(session: MoonSession, t: MoonSession.Tool.Place) {
    session.version
    val p = t.check
    val ok = p?.ok == true
    GamePanel(Modifier.fillMaxWidth(), corner = 12.dp, accent = if (ok) Ui.Good else if (p?.short ?: 0.0 > 0) Ui.Warn else Ui.Bad, padding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(t.spec.model, Modifier.size(56.dp, 42.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                GameText(t.spec.name, size = 16.sp, weight = FontWeight.Bold, caps = true)
                GameText(
                    when {
                        p == null -> "Finding a spot…"
                        !ok -> p.why ?: ""
                        p.stars > 0 -> "Good spot: " + "★".repeat(p.stars) + (if (p.deposit?.drilled == true && p.stars > p.deposit.stars) " (on the sweet spot)" else "") + " here"
                        p.lit != null -> "Good spot: in sunlight ${(p.lit * 100).roundToInt()}% of the lunar day"
                        else -> "Good spot at ${p.outpost?.name}"
                    },
                    size = 13.sp, color = if (ok) Ui.Good else if ((p?.short ?: 0.0) > 0) Ui.Warn else Ui.Bad, maxLines = 2,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Explain("Drag the hologram to move it; drag elsewhere to look round.")
        Spacer(Modifier.height(4.dp))
        CostRow(session, t.spec.cost.ifEmpty { Specs.MASS_DRIVER_STAGES[0].needs }, p?.outpost ?: session.focusOutpost(), t.spec.research to t.spec.study)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TechButton("Cancel", Modifier.weight(0.8f), colour = Ui.Grey, height = 46.dp) { session.cancelTool() }
            TechButton("Turn", Modifier.weight(0.7f), colour = Ui.Blue, height = 46.dp) { t.heading = (t.heading + 45.0) % 360.0; session.recheck(); session.act(null) }
            TechButton("Place", Modifier.weight(1.2f), colour = if (ok) Ui.Green else Ui.Grey, height = 46.dp) { session.confirmPlace() }
        }
    }
}

@Composable
internal fun FoundPanel(session: MoonSession, t: MoonSession.Tool.Found) {
    session.version
    val c = session.colony
    val f = t.check
    val ok = f?.ok == true
    GamePanel(Modifier.fillMaxWidth(), corner = 12.dp, accent = if (ok) Ui.Good else Ui.Bad, padding = PaddingValues(12.dp)) {
        GameText("New outpost", size = 16.sp, weight = FontWeight.Bold, caps = true)
        Explain("Turn the globe to put the ring where it should go. Its site is levelled flat wherever you put it.")
        Spacer(Modifier.height(6.dp))
        if (f != null) {
            if (ok) Row {
                Fig("Kit from", f.from?.name ?: "", Modifier.weight(1.4f))
                Fig("Distance", "${fmt(f.km)} km", Modifier.weight(0.9f))
            } else GameText(f.why ?: "", size = 13.sp, color = Ui.Bad)
            Spacer(Modifier.height(4.dp))
            CostRow(session, mapOf(Mat.METAL to Colony.KIT_METAL, Mat.FUEL to f.fuel), f.from ?: session.focusOutpost(),
                com.scrollrevise.app.game.Research.BITS to Colony.FOUND_STUDY)
            t.at?.let { at ->
                val (lat, lon) = CubeSphere.latLon(at)
                val found = c.survey.revealedDeposits.filter { Sky.metres(it.centre, at) < c.siteRadius + it.radiusKm * 1000 }
                Explain("%.1f°%s %.1f°%s".format(abs(lat), if (lat < 0) "S" else "N", abs(lon), if (lon < 0) "W" else "E") +
                    if (found.isNotEmpty()) " · its site reaches: " + found.joinToString { "${it.resource.label} " + "★".repeat(it.stars) } else " · no deposit you've found reaches here",
                    Modifier.padding(top = 4.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TechButton("Cancel", Modifier.weight(0.8f), colour = Ui.Grey, height = 46.dp) { session.cancelTool() }
            TechButton("Found it here", Modifier.weight(1.3f), colour = if (ok) Ui.Green else Ui.Grey, height = 46.dp) { session.confirmFound() }
        }
    }
}

@Composable
internal fun JoinPanel(session: MoonSession, t: MoonSession.Tool.Join) {
    session.version
    val c = session.colony
    val a = t.from?.let(c::outpost)
    val b = t.to?.let(c::outpost)
    val plan = if (a != null && b != null) c.linkCheck(t.kind, a, b) else null
    GamePanel(Modifier.fillMaxWidth(), corner = 12.dp, accent = linkColour(t.kind), padding = PaddingValues(12.dp)) {
        GameText("New ${t.kind.label.lowercase()}", size = 16.sp, weight = FontWeight.Bold, caps = true)
        GameText(when {
            a == null -> "Tap the outpost it starts from."
            b == null -> "From ${a.name}: now tap the outpost it goes to."
            else -> "${a.name} ↔ ${b.name}"
        }, size = 13.sp, color = Ui.InkSoft)
        if (plan != null) {
            Spacer(Modifier.height(6.dp))
            if (plan.ok) {
                Row {
                    Fig("Length", "${fmt(plan.km)} km", Modifier.weight(1f))
                    Fig("Builds in", clock(plan.seconds), Modifier.weight(1f))
                }
                CostRow(session, plan.cost, a)
            } else GameText(plan.why ?: "", size = 13.sp, color = Ui.Bad)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TechButton("Cancel", Modifier.weight(0.8f), colour = Ui.Grey, height = 46.dp) { session.cancelTool() }
            TechButton("Build it", Modifier.weight(1.3f), colour = if (plan?.ok == true) Ui.Green else Ui.Grey, height = 46.dp) { session.confirmLink() }
        }
    }
}

// ---------------------------------------------------------------------------------------------------- build tray

private sealed class TrayItem(val name: String) {
    class Bld(val spec: Spec) : TrayItem(spec.name)
    class Lnk(val kind: LinkKind) : TrayItem(kind.label)
    object NewOutpost : TrayItem("New outpost")
}

@Composable
internal fun BuildTray(session: MoonSession) {
    session.version
    var cat by remember { mutableStateOf(Category.POWER) }
    val o = session.focusOutpost()
    SheetFrame("Build", { session.sheet = null }, sub = o?.let { "At ${it.name} · tap something to place it" }) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (k in Category.entries) {
                val on = k == cat
                GameText(k.label, Modifier.border(1.dp, if (on) Ui.Line else Ui.Edge, cut(6.dp)).clickable { cat = k; session.act(null) }
                    .background(if (on) Ui.Line.copy(alpha = 0.15f) else Color.Transparent, cut(6.dp)).padding(horizontal = 10.dp, vertical = 7.dp),
                    size = 12.sp, weight = FontWeight.Bold, caps = true, color = if (on) Ui.Line else Ui.InkSoft)
            }
        }
        Spacer(Modifier.height(8.dp))
        val items = buildList<TrayItem> {
            for (s in Specs.ALL) if (s.buildable && s.category == cat) add(TrayItem.Bld(s))
            if (cat == Category.LOGISTICS) for (k in LinkKind.entries) add(TrayItem.Lnk(k))
            if (cat == Category.SPECIAL) add(0, TrayItem.NewOutpost)
        }
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (it in items) TrayRow(session, it, o)
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun TrayRow(session: MoonSession, item: TrayItem, o: Outpost?) {
    val c = session.colony
    val (open, why, tech) = when (item) {
        is TrayItem.Bld -> Triple(c.unlocked(item.spec), item.spec.tech?.let { "Research ${Techs.get(it).name} first" }, item.spec.tech)
        is TrayItem.Lnk -> Triple(c.has(item.kind.tech), "Research ${Techs.get(item.kind.tech).name} first", item.kind.tech)
        TrayItem.NewOutpost -> Triple(c.outposts.size < c.maxOutposts, "You have all ${c.maxOutposts} outposts you can: research more, or close one",
            listOf("c_out3", "c_out4", "c_out6", "c_out8").firstOrNull { it !in c.techs })
    }
    Row(
        Modifier.fillMaxWidth().consoleFrame(10.dp).clickable {
            if (!open) {
                session.act(why)
                return@clickable
            }
            when (item) {
                is TrayItem.Bld -> session.startPlacing(item.spec)
                is TrayItem.Lnk -> session.startLinking(item.kind)
                TrayItem.NewOutpost -> session.startFounding()
            }
        }.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val model = (item as? TrayItem.Bld)?.spec?.model ?: if (item is TrayItem.NewOutpost) "hub" else null
        Box(Modifier.alpha(if (open) 1f else 0.5f)) {
            if (model != null) Thumb(model, Modifier.size(84.dp, 63.dp).border(1.dp, Ui.Edge, cut(6.dp)))
            else Box(Modifier.size(84.dp, 63.dp).border(1.dp, Ui.Edge, cut(6.dp)), contentAlignment = Alignment.Center) {
                val k = (item as TrayItem.Lnk).kind
                Canvas(Modifier.size(60.dp, 30.dp)) {
                    drawLine(linkColour(k), center.copy(x = 4f), center.copy(x = size.width - 4f), 4.dp.toPx())
                    drawCircle(Ui.Line, 5.dp.toPx(), center.copy(x = 6f))
                    drawCircle(Ui.Line, 5.dp.toPx(), center.copy(x = size.width - 6f))
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameText(item.name, Modifier.weight(1f), size = 15.sp, weight = FontWeight.Bold, maxLines = 1, color = if (open) Ui.Ink else Ui.InkSoft)
                if (item is TrayItem.Bld) WishButton(session.wished("build:" + item.spec.id)) { session.toggleWish("build:" + item.spec.id) }
            }
            val blurb = when (item) {
                is TrayItem.Bld -> item.spec.blurb
                is TrayItem.Lnk -> when (item.kind) {
                    LinkKind.ROAD -> "Cheap and slow: carries a little. Metal by length."
                    LinkKind.HOPPER -> "Fast, anywhere: needs a Hopper Port at each end and burns fuel for every load."
                    LinkKind.POWER -> "Shares spare power between two outposts (a little is lost over distance)."
                }
                TrayItem.NewOutpost -> "Fly a kit to a new site, levelled flat wherever you choose (${c.outposts.size} of ${c.maxOutposts} outposts)."
            }
            GameText(blurb, size = 11.sp, color = Ui.InkSoft, maxLines = 3, lineHeight = 14.sp)
            Spacer(Modifier.height(3.dp))
            if (!open) Row(verticalAlignment = Alignment.CenterVertically) {
                GameText(why ?: "", Modifier.weight(1f), size = 12.sp, color = Ui.Warn, maxLines = 2)
                if (tech != null) GameText("See ›", Modifier.clickable { session.focusTech = tech; session.sheet = MoonSession.Sheet.RESEARCH; session.act(null) }
                    .padding(start = 6.dp, top = 4.dp, bottom = 4.dp), size = 12.sp, weight = FontWeight.Bold, color = Ui.Line, caps = true)
            } else when (item) {
                is TrayItem.Bld -> {
                    CostRow(session, item.spec.cost.ifEmpty { Specs.MASS_DRIVER_STAGES[0].needs }, o, item.spec.research to item.spec.study)
                    if (item.spec.deposit != null) GameText("Goes on a ${item.spec.deposit.label.lowercase()} deposit you've found", size = 11.sp, color = Ui.InkFaint)
                }
                TrayItem.NewOutpost -> CostRow(session, mapOf(Mat.METAL to Colony.KIT_METAL), o, com.scrollrevise.app.game.Research.BITS to Colony.FOUND_STUDY)
                else -> {}
            }
        }
    }
}
