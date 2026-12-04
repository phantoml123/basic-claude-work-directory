package com.scrollrevise.app.planet

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.R
import com.scrollrevise.app.game.ui.GameText
import com.scrollrevise.app.game.ui.Icon3D
import com.scrollrevise.app.game.ui.TechButton
import com.scrollrevise.app.game.ui.Ui
import com.scrollrevise.app.game.ui.clock
import com.scrollrevise.app.game.ui.consoleFrame
import com.scrollrevise.app.game.ui.cut
import com.scrollrevise.app.game.ui.fmt
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * An outpost's power and store, said plainly: the console at the top of the base view (power in use against power made,
 * the batteries, the day and night, and each material by name with how full its store is and which way it's going),
 * the outpost's own sheet (where its power comes from and goes, each material's store and whether it's shared, kept or
 * brought here, what's on the way and how it's linked), and the Moon's stores side by side.
 */

// ---------------------------------------------------------------------------------------------------- what to show

/** The materials worth showing for an outpost: what it holds, makes, uses or is waiting for, and anything not shared. */
internal fun relevantMats(c: Colony, o: Outpost): List<Mat> = Mat.entries.filter { m ->
    o.has(m) >= 0.5 || o.supply[m] != Supply.SHARE || c.buildingsAt(o).any { b ->
        (b.needs[m] ?: 0.0) > 0 || b.spec.recipes.any { m in it.inputs || m in it.outputs }
    } || c.shipments.any { it.to == o.id && it.mat == m }
}

/** Is the outpost joined to any other by a built road or hopper link? */
internal fun linked(c: Colony, o: Outpost) =
    c.links.any { it.built && it.kind != LinkKind.POWER && (it.a == o.id || it.b == o.id) }

/** The outpost's state in a few words, and its colour: the most pressing thing first. */
internal fun outpostState(c: Colony, o: Outpost): Pair<String, Color> {
    val bs = c.buildingsAt(o)
    if (!c.hub(o).done) return "Hub landing" to Ui.Line
    if (c.outposts.size > 1 && !linked(c, o) && o != c.outposts.first()) return "Not linked: nothing can reach it" to Ui.Bad
    if (o.short) return "Short of power: work is slowed" to Ui.Bad
    bs.firstOrNull { !it.done && it.needs.isNotEmpty() }?.let { return "Waiting for ${it.needs.keys.first().label.lowercase()}" to Ui.Warn }
    val full = Mat.entries.firstOrNull { m -> o.capacity > 0 && o.has(m) >= o.capacity - 0.5 && bs.any { b -> b.done && b.spec.recipes.any { m in it.outputs } } }
    if (full != null) return "${full.label} store full" to Ui.Warn
    if (bs.any { !it.done }) return "Building" to Ui.Line
    return "Running" to Ui.Good
}

/** Day or night at the outpost, in words: "Daylight · dusk in 1:12:00". */
@Composable
private fun DayLine(c: Colony, o: Outpost, version: Int) {
    val (lit, change) = remember(version / 4, o.id) { c.dayClock(o) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon3D(if (lit) R.drawable.icon_day else R.drawable.icon_night, 18.dp)
        Spacer(Modifier.width(4.dp))
        GameText(
            (if (lit) "Daylight" else "Night") + (change?.let { " · ${if (lit) "dusk" else "dawn"} in ${clock(it)}" } ?: if (lit) " · never sets here" else " · never rises here"),
            size = 12.sp, color = if (lit) Ui.Ink else Ui.InkSoft, maxLines = 1,
        )
    }
}

// ---------------------------------------------------------------------------------------------------- the console

/**
 * The base view's console: the outpost's name and state, its power in use against power made, its batteries, the day,
 * and each material it deals in by name, with how full its store is and which way it's going. Tap it for the outpost's
 * sheet.
 */
@Composable
internal fun OutpostConsole(session: MoonSession, o: Outpost) {
    val v = session.version
    val c = session.colony
    val (state, stateColour) = outpostState(c, o)
    Column(
        Modifier.fillMaxWidth().consoleFrame(8.dp, stateColour.copy(alpha = 0.6f)).clickable { session.openOutpost(o) }
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GameText(o.name, size = 13.sp, weight = FontWeight.Bold, color = Ui.Line, caps = true, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(8.dp))
            Canvas(Modifier.size(7.dp)) { drawCircle(stateColour) }
            Spacer(Modifier.width(4.dp))
            GameText(state, size = 12.sp, weight = FontWeight.SemiBold, color = stateColour, maxLines = 1, modifier = Modifier.weight(1f))
            GameText("Details ›", size = 11.sp, color = Ui.InkSoft, caps = true)
        }
        Spacer(Modifier.height(5.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon3D(R.drawable.icon_power, 18.dp)
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1.3f)) {
                GameText("Power: using ${fmt(o.used)} of ${fmt(o.made + o.imported.coerceAtLeast(0.0))}", size = 11.sp, color = Ui.InkSoft, maxLines = 1)
                PowerGauge(o.made, o.used, o.short, Modifier.fillMaxWidth().padding(top = 2.dp), height = 7.dp)
            }
            Spacer(Modifier.width(10.dp))
            Icon3D(R.drawable.icon_battery, 18.dp)
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(0.8f)) {
                val f = if (o.batteryCap > 0) o.charge / o.batteryCap else 0.0
                GameText(if (o.batteryCap > 0) "Batteries ${(f * 100).roundToInt()}%" else "No batteries", size = 11.sp, color = Ui.InkSoft, maxLines = 1)
                FillBar(f, Ui.Good, Modifier.fillMaxWidth().padding(top = 2.dp), height = 7.dp)
            }
        }
        Spacer(Modifier.height(4.dp))
        DayLine(c, o, v)
        Spacer(Modifier.height(5.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (m in relevantMats(c, o)) MatChip(o, m)
        }
    }
}

/** One material on the console: its icon and name, how much, which way it's going and how full its store is. */
@Composable
private fun MatChip(o: Outpost, m: Mat) {
    val n = o.has(m)
    val cap = o.capacity.coerceAtLeast(1.0)
    val full = n >= cap - 0.5
    val tr = o.trend.getValue(m)
    Column(Modifier.background(Color(0x66080D15), cut(5.dp)).border(1.dp, if (full) Ui.Warn.copy(alpha = 0.7f) else Ui.Edge, cut(5.dp))
        .padding(horizontal = 6.dp, vertical = 4.dp).widthIn(min = 64.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MatIcon(m, 18.dp)
            Spacer(Modifier.width(4.dp))
            GameText(m.label, size = 10.sp, weight = FontWeight.Bold, caps = true, color = Ui.InkSoft, maxLines = 1)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            GameText(fmt(n), size = 13.sp, weight = FontWeight.Bold, color = if (full) Ui.Warn else Ui.Ink)
            if (abs(tr) * 60 >= 0.3) GameText(if (tr > 0) " ▲" else " ▼", size = 10.sp, color = if (tr > 0) Ui.Good else Ui.Warn)
            if (o.supply[m] != Supply.SHARE) GameText(" · ${supplyName(o.supply.getValue(m)).lowercase()}", size = 9.sp, color = supplyColour(o.supply.getValue(m)), maxLines = 1)
        }
        FillBar(n / cap, if (full) Ui.Warn else matColour(m), Modifier.width(56.dp).padding(top = 2.dp), height = 3.dp)
    }
}

// ---------------------------------------------------------------------------------------------------- the outpost's sheet

/** Everything about one outpost: power, store, deliveries and links, with what each choice does spelled out. */
@Composable
internal fun OutpostSheet(session: MoonSession, o: Outpost) {
    session.version
    val c = session.colony
    val nav = session.nav
    val (lat, lon) = CubeSphere.latLon(o.at)
    val makes = c.roles(o)
    SheetFrame(o.name, { session.sheet = null }, tall = true,
        sub = "%.1f°%s %.1f°%s · %d buildings".format(abs(lat), if (lat < 0) "S" else "N", abs(lon), if (lon < 0) "W" else "E", c.buildingsAt(o).size) +
            if (makes.isNotEmpty()) " · makes " + makes.joinToString { it.label.lowercase() } else "") {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            val (state, col) = outpostState(c, o)
            StatusLine(state)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (nav != null && (!nav.inBase || nav.baseOutpost != o.id)) TechButton("Go to base", Modifier.weight(1f), colour = Ui.Green, height = 42.dp) {
                    session.sheet = null; session.pick(null); nav.enterBase(o)
                }
                TechButton(if (o.priority) "First in line ✓" else "Put first in line", Modifier.weight(1f), colour = Ui.Violet, height = 42.dp) {
                    o.priority = !o.priority
                    session.act(null)
                    session.toast(if (o.priority) "${o.name}'s needs are met first" else "${o.name} waits its turn like the rest")
                }
            }
            Explain("First in line: when there isn't enough to go round, this outpost's needs are met before the others'.", Modifier.padding(top = 4.dp))

            PowerSection(session, o)
            StoreSection(session, o)
            DeliveriesSection(session, o)
            LinksSection(session, o)

            SectionHead("Close")
            var sure by remember(o.id) { mutableStateOf(false) }
            val why = c.closeCheck(o)
            Explain(why ?: "Closing it flies its store, and half of what its buildings cost, to the nearest outpost, and frees a place " +
                "for a new one somewhere better. The research it cost isn't returned.")
            Spacer(Modifier.height(6.dp))
            TechButton(if (sure) "Tap again to close ${o.name}" else "Close this outpost", Modifier.fillMaxWidth(), colour = if (sure) Ui.Bad else Ui.Grey,
                height = 40.dp, textSize = 12.sp) {
                if (why != null) session.act(why) else if (sure) session.closeOutpost(o) else { sure = true; session.act(null) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PowerSection(session: MoonSession, o: Outpost) {
    val c = session.colony
    SectionHead("Power")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Fig("Made", fmt(o.made), Modifier.weight(1f), Ui.Good)
        Fig("In use", fmt(o.used), Modifier.weight(1f), if (o.short) Ui.Bad else Ui.Ink)
        Fig("Spare", fmt(o.made - o.used).let { if (o.made < o.used) "none" else it }, Modifier.weight(1f))
        if (o.imported > 0.05) Fig("By power line", "+" + fmt(o.imported), Modifier.weight(1.2f), Ui.Line)
    }
    PowerGauge(o.made, o.used, o.short, Modifier.fillMaxWidth().padding(vertical = 4.dp), height = 12.dp)
    Explain(when {
        o.short -> "Not enough power: every building that uses it is slowed. Build power, or pause something."
        o.used > o.made * 0.9 -> "Nearly all its power is in use: the next building that needs power will slow everything."
        else -> "Enough power, with some to spare."
    }, colour = if (o.short) Ui.Bad else Ui.InkSoft)
    Spacer(Modifier.height(6.dp))
    // where it comes from and goes, building by building
    val groups = c.buildingsAt(o).filter { it.done && (it.spec.power != 0.0 || it.spec.battery > 0) }.groupBy { it.spec }
    for ((spec, list) in groups.entries.sortedByDescending { it.key.power }) {
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumb(spec.model, Modifier.size(34.dp, 26.dp).border(1.dp, Ui.Edge, cut(4.dp)))
            Spacer(Modifier.width(8.dp))
            GameText(spec.name + if (list.size > 1) " ×${list.size}" else "", Modifier.weight(1f), size = 13.sp, maxLines = 1)
            val text = when {
                spec.solar -> {
                    val made = list.sumOf { if (it.paused) 0.0 else spec.power * c.levelFactor(it.level) * it.lit }
                    "+${fmt(made)} " + if (list.all { it.lit <= 0 }) "(in shadow)" else "(sunlight ${(list.map { it.lit }.average() * 100).roundToInt()}%)"
                }
                spec.backup -> "standby (+${fmt(list.sumOf { spec.power * c.levelFactor(it.level) })} if short)"
                spec.power > 0 -> "+${fmt(list.sumOf { spec.power * c.levelFactor(it.level) })}"
                spec.battery > 0 -> "stores ${fmt(list.sumOf { spec.battery * c.levelFactor(it.level) })}"
                else -> "−${fmt(list.filter { !it.paused && it.working > 0 }.sumOf { -spec.power * c.levelFactor(it.level) })}"
            }
            GameText(text, size = 12.sp, weight = FontWeight.SemiBold, color = if (spec.power > 0) Ui.Good else Ui.InkSoft, maxLines = 1)
        }
    }
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon3D(R.drawable.icon_battery, 20.dp)
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            val f = if (o.batteryCap > 0) o.charge / o.batteryCap else 0.0
            GameText(if (o.batteryCap > 0) "Batteries ${fmt(o.charge)} of ${fmt(o.batteryCap)} (${(f * 100).roundToInt()}%)" else "No batteries yet",
                size = 12.sp, color = Ui.InkSoft)
            FillBar(f, Ui.Good, Modifier.fillMaxWidth().padding(top = 2.dp), height = 6.dp)
        }
    }
    Spacer(Modifier.height(4.dp))
    DayLine(c, o, session.version)
}

@Composable
private fun StoreSection(session: MoonSession, o: Outpost) {
    val c = session.colony
    var all by remember(o.id) { mutableStateOf(false) }
    SectionHead("Store · room for ${fmt(o.capacity)} of each") {
        GameText(if (all) "Fewer" else "All", Modifier.clickable { all = !all; session.act(null) }.padding(start = 8.dp), size = 11.sp,
            weight = FontWeight.Bold, caps = true, color = Ui.Line)
    }
    Explain("Each material can be shared, kept, or brought here:")
    for (s in Supply.entries) Row(Modifier.padding(start = 4.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        GameText(supplyName(s), Modifier.width(78.dp), size = 11.sp, weight = FontWeight.Bold, caps = true, color = supplyColour(s))
        Explain(supplyMeaning(s), Modifier.weight(1f))
    }
    Spacer(Modifier.height(6.dp))
    val mats = if (all) Mat.entries else relevantMats(c, o).ifEmpty { listOf(Mat.REGOLITH, Mat.METAL) }
    for (m in mats) StoreRow(session, o, m)
    if (!all) GameText("Tap All to see every material", size = 11.sp, color = Ui.InkFaint, modifier = Modifier.padding(top = 4.dp))
}

/** One material in the store: how much of how much room, which way it's going, and Share / Keep / Bring here. */
@Composable
private fun StoreRow(session: MoonSession, o: Outpost, m: Mat) {
    val n = o.has(m)
    val cap = o.capacity.coerceAtLeast(1.0)
    val (rate, rateCol) = rateText(o.trend.getValue(m))
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).background(Color(0x40080D15), cut(6.dp)).border(1.dp, Ui.Edge, cut(6.dp)).padding(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MatIcon(m, 26.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GameText(m.label, size = 14.sp, weight = FontWeight.Bold, maxLines = 1)
                    Spacer(Modifier.width(8.dp))
                    GameText(rate, size = 11.sp, color = rateCol)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FillBar(n / cap, if (n >= cap - 0.5) Ui.Warn else matColour(m), Modifier.weight(1f), height = 5.dp)
                    Spacer(Modifier.width(8.dp))
                    GameText("${fmt(n)} / ${fmt(cap)}", size = 12.sp, weight = FontWeight.SemiBold, color = if (n >= cap - 0.5) Ui.Warn else Ui.Ink)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Segmented(Supply.entries.map { it to supplyName(it) }, o.supply.getValue(m), ::supplyColour, Modifier.fillMaxWidth()) { s ->
            if (o.supply[m] != s) {
                o.supply[m] = s
                session.act(null)
                session.toast("${m.label} at ${o.name}: ${supplyName(s).lowercase()}. ${supplyMeaning(s)}")
            }
        }
    }
}

@Composable
private fun DeliveriesSection(session: MoonSession, o: Outpost) {
    val c = session.colony
    val coming = c.shipments.filter { it.to == o.id }
    val going = c.shipments.filter { it.from == o.id }
    val building = c.buildingsAt(o).filter { !it.done && it.needs.isNotEmpty() }
    SectionHead("On the way")
    if (coming.isEmpty() && going.isEmpty() && building.isEmpty()) { Explain("Nothing on the way right now."); return }
    for (s in coming.groupBy { it.from to it.mat }.values) {
        val from = c.outpost(s.first().from)?.name ?: "?"
        val left = s.minOf { it.seconds - it.elapsed }
        DeliveryRow(s.first().mat, s.sumOf { it.amount }, "from $from", "arrives in ${clock(left)}", Ui.Good)
    }
    for (s in going.groupBy { it.to to it.mat }.values) {
        val to = c.outpost(s.first().to)?.name ?: "?"
        DeliveryRow(s.first().mat, s.sumOf { it.amount }, "to $to", "on its way", Ui.InkSoft)
    }
    for (b in building) Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        GameText("${b.spec.name} still needs ", size = 12.sp, color = Ui.InkSoft)
        for ((m, n) in b.needs) { MatAmount(m, n, enough = false, size = 16.dp, text = 12.sp); Spacer(Modifier.width(6.dp)) }
    }
}

@Composable
private fun DeliveryRow(m: Mat, n: Double, where: String, whenText: String, colour: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        GameText(if (colour == Ui.Good) "↓" else "↑", size = 14.sp, weight = FontWeight.Bold, color = colour)
        Spacer(Modifier.width(6.dp))
        MatIcon(m, 18.dp)
        GameText(" ${fmt(n)} ${m.label.lowercase()} $where", Modifier.weight(1f), size = 12.sp, maxLines = 1)
        GameText(whenText, size = 11.sp, color = Ui.InkSoft)
    }
}

@Composable
private fun LinksSection(session: MoonSession, o: Outpost) {
    val c = session.colony
    val mine = c.links.filter { it.a == o.id || it.b == o.id }
    SectionHead("Links")
    if (mine.isEmpty()) {
        Explain(if (c.outposts.size > 1) "Not linked to any outpost: nothing can be sent here or from here. Build a road (or a hopper link) to the nearest one." else
            "Your only outpost: links join outposts so they can share.", colour = if (c.outposts.size > 1) Ui.Warn else Ui.InkSoft)
        if (c.outposts.size > 1) {
            Spacer(Modifier.height(6.dp))
            TechButton("Link it with a road", Modifier.fillMaxWidth(), colour = Ui.Blue, height = 40.dp) {
                session.sheet = null
                session.startLinking(LinkKind.ROAD, from = o)
            }
        }
        return
    }
    for (l in mine) {
        val other = c.outpost(l.other(o.id))?.name ?: "?"
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable { session.sheet = null; session.pick(MoonSession.Pick.Lnk(l.id)) },
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(18.dp, 4.dp).background(linkColour(l.kind)))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                GameText("${l.kind.label} to $other", size = 13.sp, weight = FontWeight.SemiBold, maxLines = 1)
                GameText(if (!l.built) "being built" else "level ${l.level} · ${fmt(l.km)} km · ${(l.load * 100).roundToInt()}% busy", size = 11.sp, color = Ui.InkSoft)
            }
            if (l.built && l.kind != LinkKind.POWER) FillBar(l.load, if (l.load > 0.9) Ui.Warn else Ui.Line, Modifier.width(60.dp), height = 5.dp)
        }
    }
}

// ---------------------------------------------------------------------------------------------------- every store

/** The Moon's outposts side by side: each one's state and power, and its stores, material by material. */
@Composable
internal fun StoresSheet(session: MoonSession) {
    session.version
    val c = session.colony
    val mats = Mat.entries.filter { m -> c.outposts.any { it.has(m) >= 0.5 } }
    SheetFrame("Outposts and stores", { session.sheet = null }, sub = "${c.outposts.size} of ${c.maxOutposts} outposts · " +
        "${c.shipments.size} deliveries on the way · tap an outpost for its details") {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (o in c.outposts) {
                val (state, col) = outpostState(c, o)
                Column(Modifier.fillMaxWidth().consoleFrame(8.dp, col.copy(alpha = 0.5f)).clickable { session.openOutpost(o) }.padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GameText(o.name, Modifier.weight(1f), size = 14.sp, weight = FontWeight.Bold, caps = true, maxLines = 1)
                        Canvas(Modifier.size(7.dp)) { drawCircle(col) }
                        Spacer(Modifier.width(4.dp))
                        GameText(state, size = 11.sp, color = col, maxLines = 1)
                    }
                    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon3D(R.drawable.icon_power, 16.dp)
                        GameText(" using ${fmt(o.used)} of ${fmt(o.made)}", size = 11.sp, color = Ui.InkSoft)
                        Spacer(Modifier.width(8.dp))
                        PowerGauge(o.made, o.used, o.short, Modifier.width(70.dp), height = 6.dp)
                        Spacer(Modifier.width(12.dp))
                        val roles = c.roles(o)
                        if (roles.isNotEmpty()) GameText("makes " + roles.joinToString { it.label.lowercase() }, size = 11.sp, color = Ui.InkSoft, maxLines = 1)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (m in mats) {
                            val n = o.has(m)
                            Column(Modifier.width(58.dp).alpha(if (n >= 0.5) 1f else 0.35f), horizontalAlignment = Alignment.CenterHorizontally) {
                                MatIcon(m, 20.dp)
                                GameText(m.label, size = 9.sp, weight = FontWeight.Bold, caps = true, color = Ui.InkSoft, maxLines = 1)
                                GameText(if (n >= 0.5) fmt(n) else "–", size = 12.sp, weight = FontWeight.SemiBold, align = TextAlign.Center,
                                    color = if (o.supply[m] != Supply.SHARE) supplyColour(o.supply.getValue(m)) else Ui.Ink)
                                FillBar(n / o.capacity.coerceAtLeast(1.0), matColour(m), Modifier.fillMaxWidth().padding(top = 2.dp), height = 3.dp)
                            }
                        }
                    }
                }
            }
            if (mats.isNotEmpty()) Explain("Amounts in amber are kept at that outpost, in green brought there; the rest are shared.")
            Spacer(Modifier.height(12.dp))
        }
    }
}
