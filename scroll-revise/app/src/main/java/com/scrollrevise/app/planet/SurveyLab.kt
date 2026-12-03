package com.scrollrevise.app.planet

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import kotlin.math.acos
import kotlin.math.max

/** What each resource and survey focus looks like on the globe (no orange anywhere). */
object SurveyLook {
    val Ice = Color(0xFF6FD6FF)
    val Metals = Color(0xFF6F96FF)
    val Helium = Color(0xFF4FE3A8)
    val Rare = Color(0xFFB59CFF)
    val Platinum = Color(0xFFE9F0F7)
    val Unusual = Color(0xFFF08CFF)
    val Nothing = Color(0xFF7D8A99)

    fun of(f: Focus?): Color = when (f) {
        Focus.ICE -> Ice
        Focus.METALS -> Metals
        Focus.HELIUM3 -> Helium
        Focus.RARE -> Rare
        null -> Unusual
    }

    fun of(r: Resource): Color = when (r) {
        Resource.ICE -> Ice
        Resource.ORE -> Metals
        Resource.HELIUM3 -> Helium
        Resource.TITANIUM -> Rare
        Resource.PLATINUM -> Platinum
    }
}

/** What the survey's cards do when they're in the game (scans cost fuel, launches cost materials, and so on). */
interface SurveyActions {
    fun scan(sig: Signal): String?
    fun drill(d: Deposit): String?
    fun drill(d: Discovery): String?
    fun launch(normal: V3, focus: Focus): String?
    fun refocus(sat: Satellite, f: Focus): String?
    fun focusOpen(f: Focus): Boolean
    fun canLaunch(): Boolean
    fun hangarName(h: Hangar): String
    /** Start building the right mine on a deposit (or say why it can't be). */
    fun buildMine(d: Deposit)
    /** Where a launch takes its cost from, for the strip panel ("50 metal and 30 fuel from Shackleton Base"). */
    fun launchNote(): String
}

/**
 * The survey layer's state on the planet screen (docs/planet/02-surveying.md, "On screen"): the [Survey] itself, what's
 * selected, the strip being dragged, and the notification chips. [tick] runs it in real time (times [speed] on the test
 * screen); [version] changes every tick so the cards redraw.
 *
 * [ground] gives the ground's height (m) under a direction, so marks sit on the terrain when you're close (null while
 * the terrain is still loading).
 */
class SurveyLab(val survey: Survey, val ground: (V3) -> Double?, val actions: SurveyActions?) {
    /** The test screen's own survey (it runs the survey itself, sped up). */
    constructor(seed: Long = 7L, ground: (V3) -> Double? = { 0.0 }, setUp: Boolean = true) :
        this(Survey(Geology.moon(seed), seed = seed), ground, null) {
        if (setUp) setUpLab()
    }

    sealed interface Sel {
        data class Sat(val id: Int) : Sel
        data class Sig(val id: Int) : Sel
        data class Dep(val id: Int) : Sel
        data class Disc(val id: Int) : Sel
        data class Hang(val id: Int) : Sel
    }

    enum class Layer { TERRAIN, SURVEY }

    /** A strip being placed: moving [sat], or a new satellite if it's null. */
    class Edit(val sat: Satellite?, val normal: V3, val focus: Focus)

    class Chip(val id: Long, val text: String, val colour: Color, val at: V3?, val sel: Sel?, val time: Double)

    var version by mutableIntStateOf(0); private set
    /** Seconds of real time since the screen opened (for animation). */
    var clock = 0.0; private set
    var speed by mutableIntStateOf(30)
    var selected by mutableStateOf<Sel?>(null)
    var layer by mutableStateOf(Layer.SURVEY)
    var editing by mutableStateOf<Edit?>(null); private set
    /** Why the last action couldn't happen (shown on the card until the selection changes). */
    var refusal by mutableStateOf<String?>(null)
    val chips = mutableStateListOf<Chip>()
    private var chipNo = 0L
    /** When each signal was found (clock), for the ping that marks a new one. */
    val born = HashMap<Int, Double>()
    private val heights = HashMap<V3, Double>()
    val hangarNames = HashMap<Int, String>()
    /** The last frame's camera (for actions that start from the middle of the view). */
    var lastView: GlobeView? = null


    /**
     * The test screen's starting point: hangars at Shackleton and in Mare Tranquillitatis (two drones each), a polar
     * satellite that has mapped its strip for ice, an equatorial one part-way round looking for metals, one ice signal
     * already scanned and another being scanned.
     */
    private fun setUpLab() {
        survey.upgrades = survey.upgrades.copy(dronesPerHangar = 2)
        hangarNames[survey.addHangar(Geology.dir(-89.45, 135.0)).id] = "Shackleton"
        hangarNames[survey.addHangar(Geology.dir(8.6, 31.0)).id] = "Tranquillitatis"
        survey.launch(Survey.orbitNormal(88.0, 30.0), Focus.ICE)
        quietly(Survey.STRIP_SECONDS)
        val home = survey.hangars[0]
        val ice = survey.signals.filter { it.focus == Focus.ICE && survey.scanPlan(it)?.first == home }
            .sortedByDescending { it.strength.ordinal }
        ice.getOrNull(0)?.let { survey.scan(it); quietly(Survey.SCAN_MAX + 1) }
        survey.launch(Survey.orbitNormal(12.0, 340.0), Focus.METALS)
        quietly(Survey.STRIP_SECONDS * 0.42)
        ice.getOrNull(1)?.let { survey.scan(it); quietly(Survey.SCAN_MIN * 0.4) }
    }

    private fun quietly(seconds: Double) {
        var left = seconds
        while (left > 0) {
            val dt = minOf(10.0, left)
            survey.advance(dt).filterIsInstance<SurveyEvent.SignalFound>().forEach { born[it.signal.id] = -100.0 }
            left -= dt
        }
    }

    /** The ground point (metres, planet space) under a direction, on the terrain. [keep] remembers the height (for
     *  points drawn every frame in the same place). */
    fun onGround(d: V3, lift: Double = 0.0, keep: Boolean = true): V3 {
        val h = heights[d] ?: ground(d)?.also { if (keep) { if (heights.size > 50_000) heights.clear(); heights[d] = it } } ?: 0.0
        return d * (GlobeView.R + h + lift)
    }

    fun hangarName(h: Hangar) = actions?.hangarName(h) ?: hangarNames[h.id] ?: "Outpost ${h.id}"

    /** The ground in the middle of the view. */
    fun viewCentre(): V3 = lastView?.let { it.pick(it.width / 2, it.height / 2) ?: it.eye.norm() } ?: Geology.dir(-35.0, 20.0)

    // ------------------------------------------------------------------------------------------------ time

    fun tick(realSeconds: Double) {
        val dt = realSeconds.coerceIn(0.0, 0.25)
        clock += dt
        // in the game, the game runs the survey and hands its events to [handle]
        if (actions == null) for (e in survey.advance(dt * speed)) handle(e)
        chips.removeAll { clock - it.time > CHIP_SECONDS }
        version++
    }

    /** What happened in the survey: pings for new signals, and chips for what finished. */
    fun handle(e: SurveyEvent) {
        when (e) {
            is SurveyEvent.SignalFound -> born[e.signal.id] = clock
            is SurveyEvent.StripMapped -> {
                val s = survey.satellites.first { it.id == e.satellite }
                chip("Strip mapped · ${e.signals} signal${if (e.signals == 1) "" else "s"}", SurveyLook.of(s.focus), survey.track(s, 0.98), Sel.Sat(s.id))
            }
            is SurveyEvent.ScanDone -> {
                val n = e.deposits.size
                val text = when {
                    n > 0 && e.unusual != null -> "Scan done · $n deposit${if (n == 1) "" else "s"} and something unusual"
                    n > 0 -> "Scan done · $n deposit${if (n == 1) "" else "s"}"
                    e.unusual != null -> "Scan done · something unusual"
                    else -> "Scan done · nothing there"
                }
                val colour = if (n > 0) SurveyLook.of(e.deposits.first().resource) else if (e.unusual != null) SurveyLook.Unusual else SurveyLook.Nothing
                val sel: Sel = if (n == 1) Sel.Dep(e.deposits[0].id) else if (n == 0 && e.unusual != null) Sel.Disc(e.unusual.id) else Sel.Sig(e.signal.id)
                chip(text, colour, e.signal.at, sel)
            }
            is SurveyEvent.DrillDone -> {
                e.platinum?.let { chip("Platinum deposit found", SurveyLook.Platinum, it.centre, Sel.Dep(it.id)) }
                e.discovery?.let { chip(shortName(it.kind) + " identified", SurveyLook.Unusual, it.centre, Sel.Disc(it.id)) }
                e.deposit?.let { chip("Sweet spot found · ★ +1", SurveyLook.of(it.resource), it.sweetSpot, Sel.Dep(it.id)) }
            }
        }
    }

    /** Show a notification chip (tapping it selects [sel] and flies to [at]). */
    fun chip(text: String, colour: Color, at: V3?, sel: Sel?) {
        chips.add(0, Chip(chipNo++, text, colour, at, sel, clock))
        while (chips.size > 3) chips.removeAt(chips.size - 1)
    }

    fun dismiss(c: Chip) { chips.remove(c) }

    // ------------------------------------------------------------------------------------------------ actions

    fun select(s: Sel?) {
        if (s != selected) refusal = null
        selected = s
    }

    fun scan(sig: Signal) { refusal = actions?.scan(sig) ?: survey.scan(sig)?.why; version++ }
    fun drill(d: Deposit) { refusal = if (actions != null) actions.drill(d) else survey.drill(d)?.why; version++ }
    fun drill(d: Discovery) { refusal = if (actions != null) actions.drill(d) else survey.drill(d)?.why; version++ }
    fun refocus(sat: Satellite, f: Focus) {
        refusal = if (actions != null) actions.refocus(sat, f) else { if (sat.focus != f) survey.refocus(sat, f); null }
        version++
    }
    fun focusOpen(f: Focus) = actions?.focusOpen(f) ?: true

    val canLaunch get() = actions?.canLaunch() ?: true

    /** Start placing a new satellite's strip, through [through] (the middle of the view) and running north there. */
    fun startLaunch(through: V3) {
        val east = V3(0.0, 1.0, 0.0).cross(through).let { if (it.length() < 1e-6) V3(1.0, 0.0, 0.0) else it.norm() }
        editing = Edit(null, east, Focus.ICE)
        selected = null
    }


    fun editFocus(f: Focus) { editing?.let { editing = Edit(it.sat, it.normal, f) } }

    /** Swing the strip being placed by the turn that takes ground point [a] to [b] (a drag on the globe). */
    fun dragEdit(a: V3, b: V3) {
        val e = editing ?: return
        val axis = a.cross(b)
        if (axis.length() < 1e-9) return
        val ang = acos(a.dot(b).coerceIn(-1.0, 1.0))
        editing = Edit(e.sat, Quat.axisAngle(axis, ang).rotate(e.normal).norm(), e.focus)
    }

    fun confirmEdit() {
        val e = editing ?: return
        if (actions != null) {
            val why = actions.launch(e.normal, e.focus)
            refusal = why
            if (why != null) { version++; return }
            survey.satellites.lastOrNull()?.let { selected = Sel.Sat(it.id) }
        } else {
            val s = survey.launch(e.normal, e.focus)
            selected = Sel.Sat(s.id)
        }
        editing = null
        version++
    }

    fun cancelEdit() { editing = null }

    // ------------------------------------------------------------------------------------------------ lookups

    fun satellite(id: Int) = survey.satellites.firstOrNull { it.id == id }
    fun signal(id: Int) = survey.signals.firstOrNull { it.id == id }
    fun deposit(id: Int) = survey.geology.deposits.firstOrNull { it.id == id }
    fun discovery(id: Int) = survey.geology.discoveries.firstOrNull { it.id == id }
    fun hangar(id: Int) = survey.hangars.firstOrNull { it.id == id }

    /** Where the satellite is drawn round its orbit (0 → 1): at the sweep while mapping, otherwise just circling. */
    fun satAngle(s: Satellite): Double = when {
        !s.done -> s.progress
        else -> (s.id * 0.37 + clock / 90.0) % 1.0
    }

    /** Where a selection is on the globe (for flying there). */
    fun whereIs(s: Sel): V3? = when (s) {
        is Sel.Sat -> satellite(s.id)?.let { survey.track(it, satAngle(it)) }
        is Sel.Sig -> signal(s.id)?.at
        is Sel.Dep -> deposit(s.id)?.centre
        is Sel.Disc -> discovery(s.id)?.centre
        is Sel.Hang -> hangar(s.id)?.at
    }

    /** What a tap at a screen point hit, nearest first: satellites, then signals, deposits, discoveries and hangars. */
    fun hit(v: GlobeView, x: Float, y: Float, dp: Float): Sel? {
        if (layer != Layer.SURVEY) return null
        var best: Sel? = null
        var bestD = Float.MAX_VALUE
        fun consider(s: Sel, p: V3, reach: Float, onGround: Boolean = true) {
            if (onGround && !v.facing(p)) return
            if (!onGround && !v.inSight(p)) return
            val o = v.project(p) ?: return
            val d = kotlin.math.hypot(o.x - x, o.y - y)
            if (d <= reach && d < bestD) { best = s; bestD = d }
        }
        for (s in survey.satellites) consider(Sel.Sat(s.id), survey.track(s, satAngle(s)) * (GlobeView.R + SAT_ALT), 26 * dp, onGround = false)
        if (best != null) return best
        for (g in survey.signals) {
            if (g.scanned && g.found.isNotEmpty()) continue
            val p = onGround(g.at)
            consider(Sel.Sig(g.id), p, max(20 * dp, v.pxPerKm(p) * Survey.SIGNAL_SPREAD_KM.toFloat() * 0.8f))
        }
        for (d in survey.revealedDeposits) {
            val p = onGround(d.centre)
            consider(Sel.Dep(d.id), p, max(20 * dp, v.pxPerKm(p) * d.radiusKm.toFloat()))
        }
        for (d in survey.geology.discoveries) if (d.noticed) consider(Sel.Disc(d.id), onGround(d.centre), 22 * dp)
        for (h in survey.hangars) consider(Sel.Hang(h.id), onGround(h.at), 22 * dp)
        return best
    }

    companion object {
        const val MAX_SATELLITES = 4
        /** How high the satellites are drawn (m): high enough to stand clear of the ground from orbit. */
        const val SAT_ALT = 110_000.0
        const val CHIP_SECONDS = 9.0

        fun shortName(o: Oddity) = when (o) {
            Oddity.ASTEROID_REMAINS -> "Asteroid remains"
            Oddity.LAVA_TUBE -> "Lava tube"
            Oddity.ICE_POCKET -> "Ice pocket"
        }

        fun clockText(seconds: Double): String {
            val s = seconds.toInt().coerceAtLeast(0)
            return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
        }
    }
}
