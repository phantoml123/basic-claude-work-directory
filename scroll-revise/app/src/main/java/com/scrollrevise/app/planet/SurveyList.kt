package com.scrollrevise.app.planet

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.scrollrevise.app.game.ui.GameBar
import com.scrollrevise.app.game.ui.GameText
import com.scrollrevise.app.game.ui.TechButton
import com.scrollrevise.app.game.ui.Ui
import com.scrollrevise.app.game.ui.cut
import com.scrollrevise.app.game.ui.fmt
import kotlin.math.roundToInt

/*
 * The survey as a list of things to do: the next step first (lit), then the satellites, the signals waiting to be
 * scanned (and why a far one can't be yet), the deposits found (with the mine to build on each, or the outpost to found
 * by it), and anything unusual to test-drill. Every action is one tap from here.
 */

/** What the survey suggests next, in a sentence, and the one tap that does it. */
private class Step(val text: String, val button: String, val act: () -> Unit)

private fun nextStep(session: MoonSession, launch: () -> Unit, show: (V3) -> Unit): Step? {
    val c = session.colony
    val sv = c.survey
    val scannable = sv.signals.filter { !it.scanned && !sv.scanning(it) }.mapNotNull { g -> sv.scanPlan(g)?.let { g to it } }
        .filter { (_, p) -> sv.dronesFree(p.first) > 0 }.maxByOrNull { (g, _) -> g.strength.ordinal + if (g.unusual) 3 else 0 }
    if (scannable != null) return Step("Scan the ${strengthWord(scannable.first)} ${signalWord(scannable.first)} in reach of ${hangarName(c, scannable.second.first)}",
        "Scan it") { session.act(c.scan(scannable.first)) }
    val mine = sv.revealedDeposits.filter { d -> c.unlocked(mineSpec(d)) && c.buildings.none { it.deposit == d.id } && (c.reserves[d.id] ?: 1.0) > 0 }
        .sortedByDescending { it.stars }.firstOrNull { reach(c, it) != null }
    if (mine != null) return Step("A ${mine.resource.label.lowercase()} deposit (${"★".repeat(mine.stars)}) is in reach of ${reach(c, mine)!!.name}: build the ${mineSpec(mine).name} on it",
        "Build it") { session.lab.actions?.buildMine(mine); session.sheet = null }
    val drill = sv.geology.discoveries.firstOrNull { it.noticed && !it.identified && sv.drillProgress(it) == null }
    if (drill != null && c.has("s_drill")) return Step("Something unusual has been spotted: test-drill it to see what it is", "Drill it") { session.act(c.drill(drill)) }
    if (c.launchSites().isNotEmpty() && sv.satellites.none { !it.done }) return Step("No satellite is mapping: launch one over ground you haven't seen", "Launch", launch)
    val far = sv.signals.filter { !it.scanned && sv.scanPlan(it) == null }.maxByOrNull { it.strength.ordinal }
    if (far != null) return Step("The ${strengthWord(far)} signal there is out of your drones' reach: found an outpost near it to scan it", "Show me") { show(far.at) }
    if (c.launchSites().isEmpty()) return Step(if (c.has("s_launch")) "Build a Launch Complex to put survey satellites up" else
        "Research the Launch Complex to put survey satellites up", if (c.has("s_launch")) "Build it" else "Research") {
        if (c.has("s_launch")) session.startPlacing(Specs.LAUNCH) else { session.focusTech = "s_launch"; session.sheet = MoonSession.Sheet.RESEARCH }
    }
    return null
}

private fun strengthWord(g: Signal) = when (g.strength) { Strength.STRONG -> "strong"; Strength.CLEAR -> "clear"; Strength.FAINT -> "faint" }
private fun signalWord(g: Signal) = if (g.unusual) "unusual signal" else "${g.focus?.label?.lowercase() ?: ""} signal"
private fun hangarName(c: Colony, h: Hangar) = c.outpost(c.hangarOf[h.id] ?: 0)?.name ?: "your hangar"
private fun mineSpec(d: Deposit) = Specs.ALL.first { it.deposit == d.resource && it.buildable }

/** The outpost whose site reaches a deposit, if one does. */
private fun reach(c: Colony, d: Deposit) = c.outposts.firstOrNull { Sky.metres(it.at, d.centre) <= c.siteRadius + d.radiusKm * 1000 }

@Composable
internal fun SurveySheet(session: MoonSession, launch: () -> Unit, show: (V3) -> Unit) {
    session.version
    val c = session.colony
    val sv = c.survey
    SheetFrame("Survey", { session.sheet = null }, tall = true,
        sub = "${sv.satellites.size} satellite${if (sv.satellites.size == 1) "" else "s"} · ${sv.signals.count { !it.scanned }} signals to scan · " +
            "${sv.revealedDeposits.size} deposits found") {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            val step = nextStep(session, launch, show)
            if (step != null) {
                Column(Modifier.fillMaxWidth().background(Ui.Good.copy(alpha = 0.12f), cut(8.dp)).border(1.dp, Ui.Good, cut(8.dp)).padding(10.dp)) {
                    GameText("Next", size = 11.sp, weight = FontWeight.Bold, color = Ui.Good, caps = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GameText(step.text, Modifier.weight(1f), size = 14.sp, weight = FontWeight.SemiBold, lineHeight = 18.sp)
                        Spacer(Modifier.width(8.dp))
                        TechButton(step.button, colour = Ui.Green, height = 40.dp, textSize = 12.sp) { step.act() }
                    }
                }
            }

            SectionHead("Satellites")
            if (sv.satellites.isEmpty()) Explain("None yet. A satellite maps a strip round the Moon and marks signals where there may be something underground.")
            for (s in sv.satellites) Item(
                title = "Satellite ${s.id} · ${s.focus.label}",
                sub = if (s.done) "Strip mapped: ${sv.signals.count { sv.inStrip(s, it.at) && (it.focus == s.focus || it.unusual) }} signals found on it"
                    else "Mapping its strip: ${(s.progress * 100).roundToInt()}%",
                colour = SurveyLook.of(s.focus), progress = if (s.done) null else s.progress,
            ) {
                TechButton("Show", colour = Ui.Line, height = 34.dp, textSize = 11.sp) { show(sv.track(s, session.lab.satAngle(s))) }
            }
            Spacer(Modifier.height(4.dp))
            TechButton("Launch a satellite", Modifier.fillMaxWidth(), colour = if (c.launchSites().isNotEmpty()) Ui.Blue else Ui.Grey, height = 40.dp, textSize = 12.sp) {
                if (c.launchSites().isEmpty()) session.act(if (c.has("s_launch")) "Build a Launch Complex first" else "Research the Launch Complex first")
                else launch()
            }
            Explain("Costs ${Colony.SAT_METAL.toInt()} metal and ${Colony.SAT_FUEL.toInt()} fuel from a Launch Complex. You choose where its strip goes, and what it looks for.",
                Modifier.padding(top = 4.dp))

            SectionHead("Signals")
            val signals = sv.signals.filter { !it.scanned }.sortedWith(compareByDescending<Signal> { sv.scanPlan(it) != null }.thenByDescending { it.strength.ordinal })
            if (signals.isEmpty()) Explain("No signals waiting. Satellites find them as they map.")
            for (g in signals.take(30)) {
                val plan = sv.scanPlan(g)
                val scanning = sv.scanProgress(g)
                val near = sv.nearestHangar(g.at)
                Item(
                    title = "${strengthWord(g).replaceFirstChar { it.uppercase() }} ${signalWord(g)}",
                    sub = when {
                        scanning != null -> "Being scanned: ${clockText(scanning.left)} left"
                        plan != null -> "In reach of ${hangarName(c, plan.first)} (${Geology.km(plan.first.at, g.at).roundToInt()} km): a ${(plan.second / 60).roundToInt()} min scan"
                        near != null -> "${fmt(near.second)} km from ${hangarName(c, near.first)}: too far for its drones (${sv.upgrades.droneRangeKm.roundToInt()} km). Found an outpost nearer."
                        else -> "No hangar yet"
                    },
                    colour = g.focus?.let { SurveyLook.of(it) } ?: Ui.Warn, progress = scanning?.done,
                ) {
                    if (scanning == null && plan != null) TechButton("Scan", colour = Ui.Green, height = 34.dp, textSize = 11.sp) { session.act(c.scan(g)) }
                    Spacer(Modifier.width(4.dp))
                    TechButton("Show", colour = Ui.Line, height = 34.dp, textSize = 11.sp) { show(g.at) }
                }
            }
            if (signals.size > 30) Explain("…and ${signals.size - 30} more on the globe.")

            SectionHead("Deposits found")
            if (sv.revealedDeposits.isEmpty()) Explain("None yet. Scanning a signal shows what's really there.")
            for (d in sv.revealedDeposits.sortedByDescending { it.stars }) {
                val spec = mineSpec(d)
                val minedBy = c.buildings.filter { it.deposit == d.id }
                val o = reach(c, d)
                val left = c.reserveLeft(d)
                Item(
                    title = "${d.resource.label} · ${"★".repeat(d.stars)}${"☆".repeat((5 - d.stars).coerceAtLeast(0))} · ${d.size.label.lowercase()}",
                    sub = when {
                        left <= 0 -> "Worked out"
                        minedBy.isNotEmpty() -> "Mined by ${minedBy.size} ${spec.name}${if (minedBy.size > 1) "s" else ""} at ${c.outpost(minedBy[0].outpost)?.name} · ${(left * 100).roundToInt()}% left"
                        !c.unlocked(spec) -> "Research the ${spec.name} to mine it"
                        o != null -> "In reach of ${o.name}" + if (d.drilled) " · sweet spot found (★ +1 there)" else ""
                        else -> "No outpost reaches it: found one on it" + if (d.drilled) " · sweet spot found" else ""
                    },
                    colour = SurveyLook.of(d.resource),
                ) {
                    if (left > 0 && c.has("s_drill") && !d.drilled && sv.drillProgress(d) == null)
                        TechButton("Drill", colour = Ui.Violet, height = 34.dp, textSize = 11.sp) { session.act(c.drill(d)) }
                    if (left > 0) {
                        Spacer(Modifier.width(4.dp))
                        TechButton(if (o != null) "Mine" else "Outpost", colour = Ui.Green, height = 34.dp, textSize = 11.sp) {
                            if (!c.unlocked(spec)) { session.act("Research the ${spec.name} first"); return@TechButton }
                            session.sheet = null
                            session.lab.actions?.buildMine(d)
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    TechButton("Show", colour = Ui.Line, height = 34.dp, textSize = 11.sp) { show(d.centre) }
                }
            }

            val odd = sv.geology.discoveries.filter { it.noticed }
            if (odd.isNotEmpty()) {
                SectionHead("Unusual finds")
                for (d in odd) {
                    val pr = sv.drillProgress(d)
                    Item(
                        title = if (d.identified) SurveyLab.shortName(d.kind) else "Something unusual",
                        sub = when {
                            d.identified -> d.kind.label
                            pr != null -> "Test drill: ${clockText(pr.left)} left"
                            c.has("s_drill") -> "Test-drill it to find out what it is"
                            else -> "Research the Test drill to find out what it is"
                        },
                        colour = Ui.Warn, progress = pr?.done,
                    ) {
                        if (!d.identified && pr == null) TechButton("Drill", colour = Ui.Violet, height = 34.dp, textSize = 11.sp) { session.act(c.drill(d)) }
                        Spacer(Modifier.width(4.dp))
                        TechButton("Show", colour = Ui.Line, height = 34.dp, textSize = 11.sp) { show(d.centre) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

private fun clockText(s: Double) = SurveyLab.clockText(s)

/** One row in the survey list: a colour mark, a title and a line under it, an optional progress bar, and its buttons. */
@Composable
private fun Item(title: String, sub: String, colour: Color, progress: Double? = null, buttons: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).background(Color(0x40080D15), cut(6.dp)).border(1.dp, Ui.Edge, cut(6.dp)).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp, 30.dp).background(colour))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            GameText(title, size = 13.sp, weight = FontWeight.Bold, maxLines = 1)
            GameText(sub, size = 11.sp, color = Ui.InkSoft, lineHeight = 14.sp, maxLines = 3)
            if (progress != null) GameBar(progress, colour, Modifier.fillMaxWidth().padding(top = 3.dp), segments = 12)
        }
        Spacer(Modifier.width(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(0.dp), verticalAlignment = Alignment.CenterVertically, content = buttons)
    }
}
