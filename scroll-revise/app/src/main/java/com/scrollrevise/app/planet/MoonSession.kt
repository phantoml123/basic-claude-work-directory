package com.scrollrevise.app.planet

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.scrollrevise.app.AppGraph
import com.scrollrevise.app.data.CardProgress
import com.scrollrevise.app.data.InfoCard
import com.scrollrevise.app.data.QuestionCard
import com.scrollrevise.app.game.Price
import com.scrollrevise.app.game.Research
import com.scrollrevise.app.game.Rewards
import com.scrollrevise.app.game.SavingItem
import com.scrollrevise.app.game.StudyHost
import com.scrollrevise.app.game.Toast
import com.scrollrevise.app.game.ui.Ui
import com.scrollrevise.app.game.ui.researchIcon
import org.json.JSONObject
import java.io.File
import kotlin.math.roundToInt

/** What the screen can ask of the 3D view. */
interface MoonNav {
    val inBase: Boolean
    val baseOutpost: Int
    fun enterBase(o: Outpost)
    fun enterGlobe()
    fun lookAt(at: V3)
    fun panTo(at: V3)
    /** The ground in the middle of the screen. */
    fun centre(): V3?
}

/**
 * The Moon game while it's open: the [Colony], its save, research from Study, the notification chips, and what the player
 * is in the middle of doing ([tool]: placing a building, founding an outpost, linking two). Compose reads [version] so
 * the screen redraws as things change.
 */
class MoonSession(context: Context, private val graph: AppGraph?, val terrain: MoonTerrain) : StudyHost {
    private val file = File(context.filesDir, "planet/moon.json")
    val ground = Ground { d, finest -> terrain.height(d.x, d.y, d.z, finest) }
    val colony: Colony = load()
    override var version by mutableIntStateOf(0); private set
    override val toasts = mutableStateListOf<Toast>()
    private var toastId = 0L
    private val recentChoices = ArrayList<Boolean>()
    private var saveClock = 0.0
    var nav: MoonNav? = null

    /** What's picked on the screen (survey items are picked in [lab]). */
    sealed interface Pick {
        data class Bld(val id: Int) : Pick
        data class Out(val id: Int) : Pick
        data class Lnk(val id: Int) : Pick
    }
    var picked by mutableStateOf<Pick?>(null); private set

    /** What the player is in the middle of. */
    sealed class Tool {
        class Place(val spec: Spec) : Tool() {
            var heading by mutableDoubleStateOf(0.0)
            var at by mutableStateOf<V3?>(null)
            var check by mutableStateOf<Colony.Placement?>(null)
        }
        class Found : Tool() {
            var at by mutableStateOf<V3?>(null)
            var check by mutableStateOf<Colony.Founding?>(null)
        }
        class Join(val kind: LinkKind) : Tool() {
            var from by mutableStateOf<Int?>(null)
            var to by mutableStateOf<Int?>(null)
        }
    }
    var tool by mutableStateOf<Tool?>(null)

    /** A sheet over the view: the build tray, research, Study, an outpost's store and power, every store, or the survey. */
    enum class Sheet { BUILD, RESEARCH, STUDY, OUTPOST, STORES, SURVEY }
    var sheet by mutableStateOf<Sheet?>(null)
    /** The outpost the OUTPOST sheet shows. */
    var sheetOutpost by mutableStateOf<Int?>(null)

    fun openOutpost(o: Outpost) {
        sheetOutpost = o.id
        colony.focus = o.id
        sheet = Sheet.OUTPOST
        version++
    }

    /** A notification chip (survey ones come from [lab]). */
    class Chip(val id: Long, val text: String, val colour: Color, val news: News, val time: Double)
    val chips = mutableStateListOf<Chip>()
    private var chipNo = 0L
    var clock = 0.0; private set

    val lab: SurveyLab = SurveyLab(colony.survey, { d -> terrain.height(d.x, d.y, d.z, 4000.0) }, Actions()).also { it.layer = SurveyLab.Layer.SURVEY }

    // ------------------------------------------------------------------------------------------------ saving

    private fun load(): Colony {
        val saved = runCatching { ColonySave.fromJson(JSONObject(file.readText()), ground) }.getOrNull()
        if (saved != null) return saved
        return Colony(System.currentTimeMillis() % 1_000_000L, ground).also { it.start() }
    }

    fun save() {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "moon.json.tmp")
        tmp.writeText(ColonySave.toJson(colony).toString())
        tmp.renameTo(file)
    }

    // ------------------------------------------------------------------------------------------------ time

    fun tick(realSeconds: Double) {
        val dt = realSeconds.coerceIn(0.0, 0.5)
        clock += dt
        colony.tick(dt)
        lab.tick(dt)
        for (e in colony.surveyEvents) lab.handle(e)
        colony.surveyEvents.clear()
        for (n in colony.news) if (n.kind != News.Kind.SURVEY) chip(n)
        colony.news.clear()
        chips.removeAll { clock - it.time > CHIP_SECONDS }
        // what's picked may have gone (a building removed)
        when (val p = picked) {
            is Pick.Bld -> if (colony.building(p.id) == null) picked = null
            is Pick.Lnk -> if (colony.link(p.id) == null) picked = null
            else -> {}
        }
        saveClock += dt
        if (saveClock > 30) { saveClock = 0.0; runCatching { save() } }
        // the screen's figures refresh four times a second (a tap refreshes them at once, through act)
        uiClock += dt
        if (uiClock >= 0.25) {
            uiClock = 0.0
            (tool as? Tool.Place)?.let { if (it.at != null) recheck() }
            version++
        }
    }
    private var uiClock = 0.0

    private fun chip(n: News) {
        val c = when (n.kind) { News.Kind.GOOD -> Ui.Good; News.Kind.WARN -> Ui.Warn; News.Kind.INFO -> Ui.Line; News.Kind.SURVEY -> SurveyLook.Ice }
        chips.add(0, Chip(chipNo++, n.text, c, n, clock))
        while (chips.size > 3) chips.removeAt(chips.size - 1)
    }

    fun dismiss(c: Chip) { chips.remove(c) }

    fun toast(text: String, research: Research? = null) {
        toasts += Toast(toastId++, text, research)
        if (toasts.size > 4) toasts.removeAt(0)
    }

    /** Do something; say why not if it can't be done. */
    fun act(why: String?): Boolean {
        if (why != null) toast(why)
        version++
        return why == null
    }

    // ------------------------------------------------------------------------------------------------ picking

    fun pick(p: Pick?) {
        picked = p
        if (p != null) lab.select(null)
        if (p is Pick.Out) colony.focus = p.id
        if (p is Pick.Bld) colony.building(p.id)?.let { colony.focus = it.outpost }
    }

    /** The outpost the bars show: the one picked or looked at. */
    fun focusOutpost(): Outpost? = colony.outpost(colony.focus) ?: colony.outposts.firstOrNull()

    // ------------------------------------------------------------------------------------------------ tools

    /** Start placing a building: in the base view of the outpost in focus (flying down there if needed). */
    fun startPlacing(spec: Spec) {
        sheet = null
        pick(null)
        val n = nav
        if (n != null && !n.inBase) focusOutpost()?.let { n.enterBase(it) }
        tool = Tool.Place(spec)
    }

    fun startFounding() {
        sheet = null
        pick(null)
        nav?.let { if (it.inBase) it.enterGlobe() }
        tool = Tool.Found()
    }

    fun startLinking(kind: LinkKind, from: Outpost? = null) {
        sheet = null
        pick(null)
        nav?.let { if (it.inBase) it.enterGlobe() }
        tool = Tool.Join(kind).also { t -> from?.let { t.from = it.id } }
        version++
    }

    /** The technology the research tree opens on (the one you came to see). */
    var focusTech by mutableStateOf<String?>(null)

    fun closeOutpost(o: Outpost) {
        val name = o.name
        val n = nav
        if (n != null && n.inBase && n.baseOutpost == o.id) n.enterGlobe()
        if (act(colony.close(o))) {
            sheet = null
            pick(null)
            toast("$name closed: its store went to the nearest outpost")
            runCatching { save() }
        }
    }

    fun cancelTool() { tool = null; version++ }

    /** Each frame while a tool is out: where it's pointing (the middle of the screen) and what that would mean. */
    fun aim(centre: V3?) {
        when (val t = tool) {
            is Tool.Place -> {
                // it starts on the nearest free ground to the middle of the view, then stays where it's dragged to
                if (t.at == null && centre != null) {
                    t.at = freeSpot(t.spec, centre) ?: centre
                    recheck()
                }
            }
            is Tool.Found -> {
                // only when the view has moved (a check every frame would redraw the panel every frame)
                val was = t.at
                if (centre != null && (was == null || Sky.metres(was, centre) > 500.0)) {
                    t.at = centre
                    t.check = colony.foundCheck(centre)
                }
            }
            else -> {}
        }
    }

    /** The nearest spot to [near] where [spec] fits (the research may still be short), or null. */
    fun freeSpot(spec: Spec, near: V3): V3? {
        val o = colony.outposts.minByOrNull { Sky.metres(it.at, near) } ?: return null
        val from = if (Sky.metres(o.at, near) <= colony.siteRadius) near else o.at
        for (r in listOf(0.0, 50.0, 80.0, 110.0, 140.0, 170.0, 200.0, 240.0, 280.0, 320.0, 380.0, 440.0, 500.0)) {
            val n = if (r == 0.0) 1 else 16
            for (k in 0 until n) {
                val a = 2 * Math.PI * k / n
                val p = Sky.offset(from, r * kotlin.math.cos(a), r * kotlin.math.sin(a))
                val c = colony.check(spec, p, 0.0)
                if (c.ok || c.short > 0) return p
            }
        }
        return null
    }

    /** Whether the building being placed can go where its hologram is. */
    fun recheck() {
        val t = tool as? Tool.Place ?: return
        t.check = t.at?.let { colony.check(t.spec, it, t.heading) }
    }

    fun confirmPlace() {
        val t = tool as? Tool.Place ?: return
        val at = t.at ?: run { act("Move the view to choose a spot"); return }
        if (act(colony.place(t.spec, at, t.heading))) {
            toast("${t.spec.name} placed: drones are on it")
            tool = null
            runCatching { save() }
        }
    }

    fun confirmFound() {
        val t = tool as? Tool.Found ?: return
        val at = t.at ?: run { act("Turn the globe to choose a spot"); return }
        if (act(colony.found(at))) {
            tool = null
            colony.outposts.lastOrNull()?.let { colony.focus = it.id }
            runCatching { save() }
        }
    }

    /** With the link tool out, tapping an outpost picks one end and then the other. */
    fun tapOutpostForLink(o: Outpost) {
        val t = tool as? Tool.Join ?: return
        if (t.from == null || t.to != null) { t.from = o.id; t.to = null } else if (o.id != t.from) t.to = o.id
        version++
    }

    fun confirmLink() {
        val t = tool as? Tool.Join ?: return
        val a = t.from?.let(colony::outpost) ?: run { act("Tap the outpost it starts from"); return }
        val b = t.to?.let(colony::outpost) ?: run { act("Tap the outpost it goes to"); return }
        if (act(colony.buildLink(t.kind, a, b))) {
            toast("${t.kind.label} under way")
            tool = null
            runCatching { save() }
        }
    }

    // ------------------------------------------------------------------------------------------------ survey, in the game

    private inner class Actions : SurveyActions {
        override fun scan(sig: Signal) = colony.scan(sig)
        override fun drill(d: Deposit) = colony.drill(d)
        override fun drill(d: Discovery) = colony.drill(d)
        override fun launch(normal: V3, focus: Focus) = colony.launch(normal, focus)
        override fun refocus(sat: Satellite, f: Focus) = colony.refocus(sat, f)
        override fun focusOpen(f: Focus) = colony.focusOpen(f)
        override fun canLaunch() = colony.launchSites().isNotEmpty()
        override fun hangarName(h: Hangar) = colony.outpost(colony.hangarOf[h.id] ?: 0)?.name ?: "Hangar ${h.id}"
        override fun launchNote(): String {
            val site = colony.launchSites().firstOrNull()?.name ?: "a Launch Complex"
            return "${Colony.SAT_METAL.toInt()} metal and ${Colony.SAT_FUEL.toInt()} fuel from $site"
        }

        override fun buildMine(d: Deposit) {
            val spec = Specs.ALL.firstOrNull { it.deposit == d.resource } ?: return
            if (!colony.unlocked(spec)) { toast("Research the ${spec.name} first"); return }
            val want = if (d.drilled) d.sweetSpot else d.centre
            val o = colony.outposts.filter { Sky.metres(it.at, d.centre) <= colony.siteRadius + d.radiusKm * 1000 }
                .minByOrNull { Sky.metres(it.at, d.centre) }
            lab.select(null)
            if (o == null) {
                // no site reaches it: found an outpost on it (the plan shows where, and what it costs)
                startFounding()
                (tool as? Tool.Found)?.let { it.at = want; it.check = colony.foundCheck(want) }
                nav?.lookAt(want)
                toast("No outpost reaches this deposit: found one on it, then build the ${spec.name}")
                return
            }
            colony.focus = o.id
            nav?.enterBase(o)
            // its hologram goes on the sweet spot if drilled (else the middle), pulled inside the site if it's beyond it
            val r = colony.siteRadius - spec.foot.radius * 0.5 - 5
            val dist = Sky.metres(o.at, want)
            val spot = if (dist <= r) want else (o.at + (want - o.at) * (r / dist)).norm()
            tool = Tool.Place(spec).also { it.at = spot; it.check = colony.check(spec, spot, 0.0) }
        }
    }


    // ------------------------------------------------------------------------------------------------ research from revision (StudyHost)

    override fun research(r: Research) = colony.research.getValue(r)

    private fun give(r: Research, base: Int, why: String? = null) {
        if (base <= 0) return
        colony.earn(r, base.toDouble())
        toast("+$base ${r.label}" + (why?.let { " · $it" } ?: ""), r)
        version++
    }

    private fun researchOf(subject: String) = Research.forSubject(subject)

    override fun rewardFact(card: InfoCard) {
        val graph = graph ?: return
        val r = researchOf(graph.subjectOf(card)) ?: return
        if (!colony.rewardedFacts.add(card.id)) return
        give(r, Rewards.FIRST_FACT, "new fact")
    }

    private fun answeredRight() {
        colony.answeredRight()?.let { crate ->
            toast("Supply crate! " + crate.entries.joinToString(", ") { "+${it.value.roundToInt()} ${it.key.label.lowercase()}" })
        }
    }

    override fun rewardAnswer(card: QuestionCard, before: CardProgress, correct: Boolean) {
        val graph = graph ?: return
        val r = researchOf(graph.subjectOf(card)) ?: return
        var guessing = false
        if (card.isMultipleChoice) {
            val was = Rewards.guessing(recentChoices)
            recentChoices += correct
            while (recentChoices.size > Rewards.GUESS_WINDOW) recentChoices.removeAt(0)
            guessing = Rewards.guessing(recentChoices)
            if (guessing && !was) toast("Multiple choice is paused: guesses don't earn research. Take your time and it comes back.")
            if (!guessing && was) toast("Multiple choice is earning research again.")
        }
        give(r, Rewards.forAnswer(card, before, graph.cardClock, correct, guessing),
            if (!correct) "keep going" else if (Rewards.isPractice(before, graph.cardClock)) "practice" else null)
        if (correct) answeredRight()
    }

    override fun rewardMarks(card: QuestionCard, before: CardProgress, marks: Int, paid: Int): Int {
        val graph = graph ?: return paid
        val r = researchOf(graph.subjectOf(card)) ?: return paid
        val total = Rewards.forMarks(card, before, graph.cardClock, marks)
        if (total > paid) {
            give(r, total - paid, "$marks/${card.marks} marks")
            if (marks >= card.marks && paid < total) answeredRight()
        }
        return maxOf(total, paid)
    }

    override fun overclockLeft(nowMs: Long) = (colony.overclockUntil - colony.time).coerceAtLeast(0.0)
    override val correctSinceCrate get() = colony.correctSinceCrate
    override val crateEvery get() = Colony.CRATE_EVERY

    // ------------------------------------------------------------------------------------------------ the saving list

    fun wished(key: String) = key in colony.wishes

    fun toggleWish(key: String) {
        if (!colony.wishes.add(key)) { colony.wishes.remove(key); toast("Taken off your saving list") }
        else toast("Added to your saving list (shown in Study)")
        version++
    }

    override fun saving(): List<SavingItem> {
        val o = focusOutpost()
        return colony.wishes.mapNotNull { key ->
            val (kind, id) = key.split(":", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
            when (kind) {
                "tech" -> runCatching { Techs.get(id) }.getOrNull()?.takeIf { it.id !in colony.techs }?.let { t ->
                    SavingItem(key, t.name, null, t.cost.map { (r, n) -> Price(researchIcon(r), colony.research.getValue(r), n) })
                }
                "build" -> runCatching { Specs.get(id) }.getOrNull()?.let { s ->
                    SavingItem(key, s.name, null, s.cost.map { (m, n) -> Price(matIcon(m), o?.has(m) ?: 0.0, n) })
                }
                else -> null
            }
        }
    }

    override fun forget(item: SavingItem) {
        colony.wishes.remove(item.key)
        version++
    }

    companion object {
        const val CHIP_SECONDS = 9.0
    }
}
