package com.scrollrevise.app.planet

import com.scrollrevise.app.game.Research
import com.scrollrevise.app.game.Rewards
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The Moon's balance simulator (docs/planet/15): a model student revises and plays the real rules ([Colony]) the way a
 * player would, from landing at Shackleton to the finished Mass Driver. Time only passes while the game is open, and the
 * game is open while you revise, so hours of play here are hours of revision.
 *
 * The player: revises the subject its next goal needs; builds what each outpost is short of (power first, then its
 * job: ice, water and fuel at the pole, mines and refining on the maria); launches satellites over the maria and scans
 * the signals they find; founds outposts on strong signals and on the deposits the scans reveal; links them with roads
 * and then hoppers; buys research in a sensible order; and builds the Mass Driver near the equator, gathering its
 * materials there.
 *
 * [report] lists when each milestone came, how research was spent, how often each outpost was short of power and any
 * long stretches with nothing new.
 */
class MoonBalance(val profile: Profile, val seed: Long) {
    data class Profile(
        val name: String,
        /** Cards a minute while revising (the old game's model student: about 1.3). */
        val cardsPerMinute: Double = 1.3,
        val accuracy: Double = 0.75,
        /** Revises whichever subject the next goal needs (otherwise the three in turn). */
        val needsDriven: Boolean = true,
        /** Looks at the game this often (seconds of play). */
        val decideEvery: Int = 10,
        /** Founds an outpost on the deposit a signal points to without waiting to scan it first. */
        val gambler: Boolean = false,
        /** Upgrades buildings and links whenever it can, rather than building more copies. */
        val upgrader: Boolean = false,
    )

    val c = Colony(seed, ColonyTest.ground).also { it.start() }
    private val rng = Random(seed * 7919 + profile.name.hashCode())

    // ------------------------------------------------------------------------------------------------ what it records

    /** Milestones: name → hours of revision when it happened. */
    val milestones = LinkedHashMap<String, Double>()
    private fun mark(name: String) { if (name !in milestones) milestones[name] = hours() }
    fun hours() = c.time / 3600

    var cards = 0; private set
    val earnedBy = Research.entries.associateWith { 0.0 }.toMutableMap()
    val spentTechs = Research.entries.associateWith { 0.0 }.toMutableMap()
    val spentBuildings = Research.entries.associateWith { 0.0 }.toMutableMap()
    /** Seconds each outpost has existed, and been short of power. */
    private val alive = HashMap<Int, Double>()
    private val shortSecs = HashMap<Int, Double>()
    /** When something new last happened (a purchase, a building, an outpost, a link, a scan), and the gaps between. */
    private var lastNew = 0.0
    val gaps = ArrayList<Pair<Double, Double>>()
    private val news = ArrayList<String>()
    var stalled: String? = null; private set
    private val log = ArrayList<String>()

    private fun happened(what: String) {
        val gap = c.time - lastNew
        if (gap >= 10 * 60) gaps += hours() to gap / 60
        lastNew = c.time
        if (log.size < 400) log += "%6.2f h  %s".format(hours(), what)
    }

    // ------------------------------------------------------------------------------------------------ revision

    private var turn = 0

    private fun card(r: Research) {
        cards++
        val x = rng.nextDouble()
        val n: Int
        var right = false
        if (x < 0.2) n = Rewards.FIRST_FACT
        else {
            val tier = rng.nextDouble().let { if (it < 0.6) com.scrollrevise.app.data.Tier.CORE else if (it < 0.9) com.scrollrevise.app.data.Tier.EXAM else com.scrollrevise.app.data.Tier.STRETCH }
            val mc = rng.nextDouble() < 0.45
            right = rng.nextDouble() < profile.accuracy
            val practice = rng.nextDouble() < 0.15
            n = if (!right) (if (mc) 0 else Rewards.WRONG) else max(1, Math.round(Rewards.base(tier) * if (practice) Rewards.PRACTICE_FACTOR else 1.0).toInt())
        }
        if (n > 0) {
            c.earn(r, n.toDouble())
            earnedBy[r] = earnedBy.getValue(r) + n
        }
        if (right) c.answeredRight()
    }

    /** The subject to revise: the one the next goals are most short of. */
    private fun subject(): Research {
        if (!profile.needsDriven) return Research.entries[(turn++ / 20) % 3]
        val need = Research.entries.associateWith { 0.0 }.toMutableMap()
        nextTechs(2).forEach { t -> t.cost.forEach { (r, n) -> need[r] = need.getValue(r) + n } }
        for (s in wanted) need[s.research] = need.getValue(s.research) + s.study
        val short = need.mapValues { (r, n) -> n - c.research.getValue(r) }
        val worst = short.maxByOrNull { it.value }!!
        if (worst.value > 0) return worst.key
        return Research.entries[(turn++ / 20) % 3]
    }

    // ------------------------------------------------------------------------------------------------ the game

    fun run(maxHours: Double = 120.0): MoonBalance {
        var cardClock = 0.0
        var tick = 0
        while (hours() < maxHours && !c.complete) {
            c.tick(5.0)
            tick += 5
            cardClock += profile.cardsPerMinute * 5 / 60
            while (cardClock >= 1) {
                cardClock -= 1
                card(subject())
            }
            observe(5.0)
            if (tick % profile.decideEvery == 0) decide()
            if (c.time - lastNew > 6 * 3600) {
                stalled = "Nothing new for 6 h at %.1f h: %s".format(hours(), state())
                break
            }
        }
        if (c.complete) mark("Mass Driver finished")
        return this
    }

    private fun observe(dt: Double) {
        for (o in c.outposts) {
            alive[o.id] = (alive[o.id] ?: 0.0) + dt
            if (o.short) shortSecs[o.id] = (shortSecs[o.id] ?: 0.0) + dt
        }
        for (n in c.news.drop(news.size)) news += n.text
        // milestones from what the rules say happened
        for (b in c.buildings) if (b.done && b.working > 0) when (b.spec) {
            Specs.ICE_MINER -> mark("First mine (ice) running")
            Specs.FUEL_REFINERY -> mark("Fuel flowing")
            Specs.ORE_MINE -> mark("Ore mine running")
            Specs.ASSEMBLER -> mark("Components made")
            Specs.HE3 -> mark("Helium-3 flowing")
            Specs.TI_MINE -> mark("Titanium flowing")
            Specs.PT_BORE -> mark("Platinum flowing")
            Specs.FISSION -> mark("Fission power")
            Specs.FUSION -> mark("Fusion power")
            else -> {}
        }
        c.buildings.firstOrNull { it.spec == Specs.MASS_DRIVER }?.let { md ->
            if (md.stage >= 1) mark("Mass Driver stage 1 done")
            if (md.stage >= 2) mark("Mass Driver stage 2 done")
        }
    }

    /** Buildings the player means to place next (one per outpost), for choosing what to revise. */
    private var wanted: List<Spec> = emptyList()

    private fun decide() {
        // now and then, look again at sites that were full (a bigger site, or something closed)
        if (c.time % 1800 < profile.decideEvery) full.clear()
        buyResearch()
        val want = ArrayList<Spec>()
        for (o in c.outposts.toList()) {
            val hubDone = c.hub(o).done
            if (!hubDone) continue
            nextBuild(o)?.let { s -> if (full[o.id] != s) { want += s; tryPlace(o, s) } }
            upgrades(o)
        }
        wanted = want
        survey()
        expand()
        links()
        massDriver()
    }

    // ------------------------------------------------------------------------------------------------ research

    /** The order a sensible player buys research in. */
    private val plan = listOf(
        "r_water", "r_smelt", "p_battery", "r_store", "r_fuel", "s_hangar", "s_launch", "l_road", "e_ore", "s_metals",
        "r_asm", "s_drill", "c_level2", "l_hopper", "c_out3", "s_he3", "e_he3", "s_drones", "s_range", "c_drones", "p_fc",
        "e_ti", "l_level2", "s_rare", "p_line", "c_out4", "p_fission", "g_md", "e_pt", "g_coils", "l_level3", "s_wide", "g_loader",
        "c_level3", "c_site", "s_fast", "p_fusion", "c_out6", "s_deep", "l_level4", "c_out8",
    )

    private fun nextTechs(n: Int): List<Tech> {
        val order = if (outOfOutposts()) listOf("c_out3", "c_out4", "c_out6", "c_out8").filter { it !in c.techs }.take(1) + plan else plan
        return order.distinct().filter { it !in c.techs }.map { Techs.get(it) }.filter { t -> t.needs.all { it in c.techs } }.take(n)
    }

    /** Every outpost used and still a resource we want and can't get. */
    private fun outOfOutposts() = c.outposts.size >= c.maxOutposts && resourcesWanted().any { !worked(it) }

    private fun buyResearch() {
        // buildings come first when one is waiting on research; then the next technology in the plan; and research in
        // the subjects the next one doesn't need goes on the next technologies that only need those
        val next = nextTechs(1).firstOrNull() ?: return
        val reserve = if (next.branch == Branch.PROJECT) Research.entries.associateWith { 0.0 }
            else Research.entries.associateWith { r -> wanted.filter { it.research == r }.sumOf { it.study } }
        fun afford(t: Tech) = t.cost.all { (r, n) -> c.research.getValue(r) - reserve.getValue(r) >= n }
        val t = if (afford(next)) next else nextTechs(40).drop(1).firstOrNull { o -> o.cost.keys.none { it in next.cost.keys } && afford(o) } ?: return
        if (c.buy(t) == null) {
            t.cost.forEach { (r, n) -> spentTechs[r] = spentTechs.getValue(r) + n }
            mark("Researched: ${t.name}")
            happened("researched ${t.name}")
            if (c.techs.containsAll(plan)) mark("All research done")
        }
    }

    // ------------------------------------------------------------------------------------------------ building

    private fun litShare(o: Outpost) = lit.getOrPut(o.id) { c.sky.litShare(o.at) }
    private val lit = HashMap<Int, Double>()

    private fun power(o: Outpost): Pair<Double, Double> {
        var gen = 0.0
        var use = 0.0
        for (b in c.buildingsAt(o)) {
            val lf = c.levelFactor(b.level)
            when {
                b.spec.solar -> gen += b.spec.power * lf * min(1.0, litShare(o) * 1.1)
                b.spec.power > 0 && !b.spec.backup -> gen += b.spec.power * lf
                b.spec.power < 0 -> use += -b.spec.power * lf
            }
        }
        return gen to use
    }

    private fun count(o: Outpost, s: Spec) = c.buildingsAt(o).count { it.spec == s }
    private fun home() = c.outposts[0]

    /** Deposits whose area reaches into this outpost's site. */
    private fun depositsAt(o: Outpost) = c.survey.revealedDeposits.filter { Geology.km(it.centre, o.at) * 1000 <= it.radiusKm * 1000 + c.siteRadius - 30 }

    private fun mineFor(r: Resource) = Specs.ALL.first { it.deposit == r && it.buildable }

    /** The next thing this outpost needs, or null. */
    private fun nextBuild(o: Outpost): Spec? {
        val bs = c.buildingsAt(o)
        // one job at a time waiting for materials per outpost
        if (bs.count { !it.done && it.spec != Specs.MASS_DRIVER && it.needs.isNotEmpty() } >= 1) return null
        if (bs.count { !it.done && it.spec != Specs.MASS_DRIVER } >= c.drones(o)) return null
        val (gen, use) = power(o)
        val night = litShare(o) < 0.85
        fun ok(s: Spec) = c.unlocked(s)
        val isHome = o == home()
        val deps = depositsAt(o)
        // what this outpost will use once its next job runs
        val job: Spec? = when {
            isHome && count(o, Specs.BORE) == 0 -> Specs.BORE
            isHome && count(o, Specs.ICE_MINER) == 0 && deps.any { it.resource == Resource.ICE } -> Specs.ICE_MINER
            ok(Specs.WATER_PLANT) && count(o, Specs.WATER_PLANT) < count(o, Specs.ICE_MINER) && count(o, Specs.ICE_MINER) > 0 -> Specs.WATER_PLANT
            ok(Specs.FUEL_REFINERY) && count(o, Specs.FUEL_REFINERY) < count(o, Specs.WATER_PLANT) -> Specs.FUEL_REFINERY
            isHome && ok(Specs.SMELTER) && count(o, Specs.SMELTER) == 0 -> Specs.SMELTER
            isHome && ok(Specs.HANGAR) && count(o, Specs.HANGAR) == 0 -> Specs.HANGAR
            isHome && ok(Specs.LAUNCH) && count(o, Specs.LAUNCH) == 0 -> Specs.LAUNCH
            isHome && ok(Specs.ASSEMBLER) && count(o, Specs.ASSEMBLER) == 0 -> Specs.ASSEMBLER
            !isHome && mineHere(o, deps) != null && (count(o, mineHere(o, deps)!!) == 0 || !wantsPort(o)) -> mineHere(o, deps)
            wantsPort(o) -> Specs.HOPPER_PORT
            !isHome && count(o, Specs.ORE_MINE) > 0 && ok(Specs.SMELTER) && count(o, Specs.SMELTER) < (count(o, Specs.ORE_MINE) + 1) / 2 -> Specs.SMELTER
            !isHome && count(o, Specs.SMELTER) > 0 && ok(Specs.ASSEMBLER) && count(o, Specs.ASSEMBLER) == 0 -> Specs.ASSEMBLER
            !isHome && count(o, Specs.ORE_MINE) + count(o, Specs.HE3) + count(o, Specs.TI_MINE) + count(o, Specs.PT_BORE) == 0 &&
                count(o, Specs.BORE) == 0 -> Specs.BORE
            ok(Specs.HOPPER_PORT) && count(o, Specs.HOPPER_PORT) == 0 && c.outposts.size > 1 -> Specs.HOPPER_PORT
            else -> null
        }
        val jobUse = if (job != null && job.power < 0) -job.power else 0.0
        // power first: enough for the next job too, with some to spare
        if (gen < (use + jobUse) * 1.2 + 0.5) {
            return when {
                ok(Specs.FUSION) && o.has(Mat.HELIUM3) > 50 && count(o, Specs.FUSION) == 0 -> Specs.FUSION
                ok(Specs.FISSION) && (night || use + jobUse > 30) -> Specs.FISSION
                // no solar where the Sun never shines (a crater floor): a fuel cell until fission comes
                litShare(o) < 0.2 -> if (ok(Specs.FUEL_CELL) && count(o, Specs.FUEL_CELL) < 2) Specs.FUEL_CELL else null
                else -> Specs.SOLAR
            }
        }
        // the night: batteries for the short dips, then a fuel cell
        if (night && use > 0) {
            if (ok(Specs.BATTERY) && count(o, Specs.BATTERY) < 2) return Specs.BATTERY
            if (ok(Specs.FUEL_CELL) && count(o, Specs.FUEL_CELL) == 0) return Specs.FUEL_CELL
        } else if (isHome && ok(Specs.BATTERY) && count(o, Specs.BATTERY) == 0) return Specs.BATTERY
        // room in the store
        val silos = if (o == mdOutpost() && c.has("g_md")) 4 else 2
        if (ok(Specs.STORAGE) && o.capacity > 0 && Mat.entries.any { it != Mat.REGOLITH && o.has(it) > o.capacity * 0.85 } && count(o, Specs.STORAGE) < silos) return Specs.STORAGE
        return job
    }

    /** A far outpost wants a Hopper Port as soon as hoppers are researched: roads over thousands of km are slow. */
    private fun wantsPort(o: Outpost) = o != home() && c.unlocked(Specs.HOPPER_PORT) && count(o, Specs.HOPPER_PORT) == 0 &&
        Geology.km(o.at, home().at) > 500

    /** A mine this outpost should add: one for each resource its site reaches (two, unless it upgrades instead). */
    private fun mineHere(o: Outpost, deps: List<Deposit>): Spec? {
        val most = if (profile.upgrader) 1 else 2
        // mines on worked-out deposits come down, to make room for ones on the deposit next door
        for (b in c.buildingsAt(o)) if (b.spec.deposit != null && b.done && (c.reserves[b.deposit] ?: 1.0) <= 0) {
            if (c.remove(b) == null) happened("knocked down a worked-out ${b.spec.name} at ${o.name}")
        }
        return deps.filter { d -> (c.reserves[d.id] ?: 1.0) > 0 }.map { mineFor(it.resource) }.distinct()
            .firstOrNull { m -> c.unlocked(m) && count(o, m) < most }
    }

    /** Saving for the great project: its next stage's research, once it can be bought. */
    private fun savingForProject() = nextTechs(1).firstOrNull()?.takeIf { it.branch == Branch.PROJECT }

    private fun tryPlace(o: Outpost, s: Spec) {
        if (c.research.getValue(s.research) < s.study) return
        // while saving for the Mass Driver, only what keeps the outposts running (power) or feeds it
        savingForProject()?.let { t -> if (s.research in t.cost && s.category != Category.POWER && s.deposit == null) return }
        // materials: only once most of them are here or coming (the drones take them as they arrive)
        val spot = spotFor(o, s)
        if (spot == null) { full[o.id] = s; return }
        full.remove(o.id)
        if (c.place(s, spot, 0.0) == null) {
            spentBuildings[s.research] = spentBuildings.getValue(s.research) + s.study
            happened("placed ${s.name} at ${o.name}")
        }
    }

    /** What didn't fit at an outpost last time (its site is full for that). */
    private val full = HashMap<Int, Spec>()

    private fun spotFor(o: Outpost, s: Spec): V3? {
        val deps = if (s.deposit != null) depositsAt(o).filter { it.resource == s.deposit } else emptyList()
        val targets = if (deps.isNotEmpty()) deps.map { if (it.drilled) it.sweetSpot else it.centre } else listOf(o.at)
        for (t in targets) {
            val from = Geology.km(t, o.at) * 1000
            // nearest to the target inside the site
            val r0 = c.siteRadius - s.foot.radius * 0.5 - 5
            val start = if (from <= r0) t else (o.at + (t - o.at) * (r0 / from)).norm()
            for (r in listOf(0.0, 60.0, 90.0, 120.0, 150.0, 190.0, 230.0, 270.0, 320.0, 380.0, 450.0, 520.0)) {
                val n = if (r == 0.0) 1 else 16
                for (k in 0 until n) {
                    val a = 2 * Math.PI * k / n
                    val p = Sky.offset(start, r * cos(a), r * sin(a))
                    if (c.check(s, p, 0.0).ok) return p
                }
            }
        }
        return null
    }

    private fun upgrades(o: Outpost) {
        if (c.maxLevel < 2) return
        if (c.buildingsAt(o).any { it.state == BuildState.UPGRADING || (!it.done && it.needs.isNotEmpty()) }) return
        val worth = listOf(Specs.ORE_MINE, Specs.SMELTER, Specs.ASSEMBLER, Specs.ICE_MINER, Specs.WATER_PLANT, Specs.FUEL_REFINERY,
            Specs.HE3, Specs.TI_MINE, Specs.PT_BORE, Specs.SOLAR, Specs.FISSION)
        val b = c.buildingsAt(o).filter { it.done && it.spec in worth && it.level < c.maxLevel }.minByOrNull { it.level * 10 + worth.indexOf(it.spec) } ?: return
        val cost = c.upgradeCost(b) ?: return
        // only when the materials are mostly in hand (or it's an upgrader)
        val have = cost.all { (m, n) -> o.has(m) >= n * (if (profile.upgrader) 0.5 else 1.5) }
        if (!have) return
        if (c.research.getValue(b.spec.research) < b.spec.studyFor(b.level + 1) + reserveFor(b.spec.research)) return
        if (savingForProject()?.cost?.containsKey(b.spec.research) == true) return
        val r = b.spec.studyFor(b.level + 1)
        if (c.upgrade(b) == null) {
            spentBuildings[b.spec.research] = spentBuildings.getValue(b.spec.research) + r
            happened("upgrading ${b.spec.name} at ${o.name} to ${b.level + 1}")
        }
    }

    private fun reserveFor(r: Research) = nextTechs(1).firstOrNull()?.cost?.get(r)?.let { it * 0.5 } ?: 0.0

    // ------------------------------------------------------------------------------------------------ survey

    private val stripTargets = Geology.MARIA.sortedBy { abs(it.first) } + Geology.HIGH_TI + Geology.COLD_TRAPS +
        (0 until 12).map { Triple(0.0, -180.0 + 30.0 * it + 15, 0.0) }

    private fun survey() {
        val sv = c.survey
        if (c.launchSites().isNotEmpty() && sv.satellites.count { !it.done } < 2) {
            val ptHunt = c.has("e_pt") && sv.geology.deposits.none { it.resource == Resource.PLATINUM }
            val focus = (listOf(Focus.METALS, Focus.HELIUM3, Focus.RARE) + (if (Resource.ICE in resourcesWanted()) listOf(Focus.ICE) else emptyList())).filter { c.focusOpen(it) }
                .minByOrNull { f -> if (ptHunt && f == Focus.RARE) -1 else sv.satellites.count { it.focus == f } * 10 + f.ordinal }
            val most = if (focus == Focus.RARE && c.has("e_pt") && sv.geology.deposits.none { it.resource == Resource.PLATINUM }) 12 else 4
            if (focus != null && sv.satellites.count { it.focus == focus } < most) {
                // a polar orbit over the next maria this focus hasn't covered
                val used = sv.satellites.filter { it.focus == focus }.map { it.normal }
                val target = stripTargets.map { (la, lo, _) -> Geology.dir(la, lo) }
                    .firstOrNull { p -> used.none { n -> abs(p.dot(n)) < 0.04 } }
                if (target != null) {
                    val normal = V3(0.0, 1.0, 0.0).cross(target).norm()
                    if (c.launch(normal, focus) == null) { mark("First satellite launched"); happened("launched a ${focus.label} satellite") }
                }
            }
        }
        // scan what's in reach: unusual signals and the focuses we want, strongest first
        for (s in sv.signals.filter { !it.scanned && !sv.scanning(it) }.sortedByDescending { it.strength.ordinal + (if (it.unusual) 3 else 0) }) {
            if (sv.scanPlan(s) == null) continue
            if (c.scan(s) == null) happened("scanning a signal")
        }
        if (c.has("s_drill")) {
            for (d in sv.geology.discoveries) if (d.noticed && !d.identified && sv.drillProgress(d) == null) c.drill(d)
            for (d in sv.revealedDeposits) if (!d.drilled && d.resource != Resource.ICE && sv.drillProgress(d) == null &&
                c.outposts.none { Geology.km(it.at, d.centre) * 1000 < d.radiusKm * 1000 }) c.drill(d)
        }
        if (sv.signals.any { it.scanned && it.found.any { d -> d.resource != Resource.ICE } }) mark("First maria deposit found")
        if (sv.geology.deposits.any { it.resource == Resource.PLATINUM }) mark("Platinum found")
    }

    // ------------------------------------------------------------------------------------------------ outposts

    private fun resourcesWanted(): List<Resource> = buildList {
        add(Resource.ORE)
        if (c.has("e_he3") || c.has("s_he3")) add(Resource.HELIUM3)
        if (c.has("e_ti") || c.has("s_rare")) add(Resource.TITANIUM)
        if (c.has("e_pt")) add(Resource.PLATINUM)
        // more ice once what's being mined is running out
        val mining = c.buildings.filter { it.spec == Specs.ICE_MINER }.map { it.deposit }.toSet()
        if (mining.isNotEmpty() && mining.all { id -> c.survey.geology.deposits.first { it.id == id }.let { c.reserveLeft(it) } < 0.35 }) add(Resource.ICE)
    }

    private fun worked(r: Resource) = c.outposts.any { o -> depositsAt(o).any { it.resource == r && (c.reserves[it.id] ?: 1.0) > 0 && c.reserveLeft(it) > 0.1 } }

    /** The best place for a new outpost: the spot whose site reaches the most (and best) deposits we want. */
    private fun bestSite(want: List<Resource>): Pair<V3, Deposit>? {
        val deps = c.survey.revealedDeposits.filter { it.resource in want && (c.reserves[it.id] ?: 1.0) > 0 && c.reserveLeft(it) > 0.3 }
        if (deps.isEmpty()) return null
        fun score(p: V3) = deps.filter { Geology.km(it.centre, p) < it.radiusKm - 0.3 }.sumOf { d ->
            (d.stars * 10 + d.size.ordinal * 4).toDouble() * (if (d.resource == want.first()) 2.0 else 1.0)
        } - abs(CubeSphere.latLon(p).first) / 10
        val spots = deps.flatMap { d -> listOf(d.centre) + (if (d.drilled) listOf(d.sweetSpot) else emptyList()) } +
            deps.flatMap { a -> deps.filter { it !== a && Geology.km(a.centre, it.centre) < a.radiusKm + it.radiusKm }.map { b -> ((a.centre + b.centre) * 0.5).norm() } }
        val best = spots.maxByOrNull { score(it) } ?: return null
        return best to deps.filter { Geology.km(it.centre, best) < it.radiusKm }.maxBy { it.stars }
    }

    /** An outpost with nothing left to do: no mine with anything left, no refining, not the Mass Driver's. */
    private fun idle(o: Outpost): Boolean {
        if (o == home() || c.closeCheck(o) != null) return false
        if (c.time - (founded[o.id] ?: 0.0) < 3 * 3600) return false
        val bs = c.buildingsAt(o)
        if (bs.any { it.spec in listOf(Specs.SMELTER, Specs.ASSEMBLER, Specs.WATER_PLANT, Specs.FUEL_REFINERY) && it.working > 0 }) return false
        return depositsAt(o).none { (c.reserves[it.id] ?: 1.0) > 0 && c.reserveLeft(it) > 0.1 }
    }
    private val founded = HashMap<Int, Double>()

    private fun expand() {
        if (c.outposts.any { !c.hub(it).done }) return
        val want = resourcesWanted().filter { !worked(it) }
        if (c.outposts.size >= c.maxOutposts) {
            // make room: close one that has nothing left to do, if there's somewhere better to go
            if (want.isEmpty() || bestSite(want) == null) return
            val spent = c.outposts.firstOrNull { idle(it) } ?: return
            val name = spent.name
            if (c.close(spent) == null) { mark("First outpost closed"); happened("closed $name") }
            return
        }
        val site = if (want.isNotEmpty()) bestSite(want) else null
        val at: V3? = when {
            site != null -> site.first
            want.isEmpty() -> null
            // nothing revealed to go for: a forward outpost on the strongest signal out of reach, near the equator
            else -> c.survey.signals.filter { !it.scanned && c.survey.scanPlan(it) == null && (it.unusual || it.focus != Focus.ICE) }
                .maxByOrNull { it.strength.ordinal * 10 + (if (it.unusual) 5 else 0) - abs(CubeSphere.latLon(it.at).first) / 5 }?.at
        }
        if (at == null) return
        val f = c.foundCheck(at)
        if (!f.ok) return
        if (c.found(at) == null) {
            spentBuildings[Research.BITS] = spentBuildings.getValue(Research.BITS) + Colony.FOUND_STUDY
            founded[c.outposts.last().id] = c.time
            mark("Outpost ${c.outposts.size} founded")
            happened("founded ${c.outposts.last().name} (${if (site != null) "on " + depositsAt(c.outposts.last()).joinToString { it.resource.label } else "forward, on a signal"})")
        }
    }

    // ------------------------------------------------------------------------------------------------ links

    /** The outposts joined to home by carrying links (built or being built). */
    private fun joinedToHome(): Set<Int> {
        val seen = hashSetOf(home().id)
        var grew = true
        while (grew) {
            grew = false
            for (l in c.links) if (l.kind != LinkKind.POWER && (l.a in seen) != (l.b in seen)) { seen += l.a; seen += l.b; grew = true }
        }
        return seen
    }

    private fun links() {
        for (o in c.outposts.drop(1)) {
            if (!c.hub(o).done) continue
            val mine = c.links.filter { (it.a == o.id || it.b == o.id) && it.kind != LinkKind.POWER }
            val joined = joinedToHome()
            if (c.has("l_hopper") && count(o, Specs.HOPPER_PORT) > 0 && mine.none { it.kind == LinkKind.HOPPER }) {
                val other = c.outposts.filter { it != o && c.hub(it).done && count(it, Specs.HOPPER_PORT) > 0 && it.id in joined }
                    .minByOrNull { Geology.km(it.at, o.at) }
                if (other != null && c.linkCheck(LinkKind.HOPPER, o, other).ok && c.buildLink(LinkKind.HOPPER, o, other) == null) {
                    mark("First hopper link"); happened("hopper link to ${o.name}")
                }
            }
            // never cut off: a road to the nearest outpost already joined to home
            if (o.id !in joinedToHome() && c.has("l_road")) {
                val near = c.outposts.filter { it != o && c.hub(it).done && it.id in joined }.minByOrNull { Geology.km(it.at, o.at) } ?: continue
                if (c.buildLink(LinkKind.ROAD, o, near) == null) { mark("First road"); happened("road from ${o.name} to ${near.name}") }
            }
        }
        for (l in c.links) if (l.built && !l.upgrading && l.load > 0.7 && l.level < c.linkMaxLevel) {
            if (c.upgradeLink(l) == null) happened("upgrading a ${l.kind.label}")
        }
    }

    // ------------------------------------------------------------------------------------------------ the great project

    private fun mdOutpost() = c.outposts.filter { abs(CubeSphere.latLon(it.at).first) <= 24 && c.hub(it).done }
        .maxByOrNull { c.buildingsAt(it).size }

    private fun massDriver() {
        if (!c.has("g_md")) return
        val md = c.buildings.firstOrNull { it.spec == Specs.MASS_DRIVER }
        if (md == null) {
            val o = mdOutpost() ?: return
            val spot = spotFor(o, Specs.MASS_DRIVER) ?: return
            if (c.place(Specs.MASS_DRIVER, spot, 0.0) == null) { mark("Mass Driver started"); happened("Mass Driver started at ${o.name}") }
            return
        }
        // (its needs bring its materials on their own; Gather would pull in everything and clog the links)
    }

    // ------------------------------------------------------------------------------------------------ reporting

    private fun state(): String = buildString {
        append("techs ${c.techs.size}/${Techs.ALL.size}; research ${c.research.map { "${it.key.label} ${it.value.toInt()}" }}; ")
        for (o in c.outposts) {
            append("\n    ${o.name} (${"%.0f".format(CubeSphere.latLon(o.at).first)}°): ")
            append(c.buildingsAt(o).groupBy { it.spec.name }.map { (n, l) -> "$n×${l.size}" + (l.firstOrNull { !it.done }?.let { " [${it.status}]" } ?: "") })
            append(" store ${o.store.filter { it.value > 0.5 }.map { "${it.key.label} ${it.value.toInt()}" }}; power ${"%.1f".format(o.made)}/${"%.1f".format(o.used)}")
        }
        append("\n    links ${c.links.map { "${it.kind.label} L${it.level} ${if (it.built) "built" else "building"} load ${"%.2f".format(it.load)}" }}")
        append("\n    signals ${c.survey.signals.size} (${c.survey.signals.count { it.scanned }} scanned), deposits revealed ${c.survey.revealedDeposits.groupBy { it.resource }.mapValues { it.value.size }}")
        val md = c.buildings.firstOrNull { it.spec == Specs.MASS_DRIVER }
        if (md != null) append("\n    Mass Driver stage ${md.stage}: ${md.status}, needs ${md.needs.map { "${it.key.label} ${it.value.toInt()}" }}")
    }

    fun report(): String = buildString {
        appendLine("### ${profile.name}, seed $seed")
        appendLine()
        appendLine("${"%.1f".format(hours())} h of revision, $cards cards" + (if (c.complete) "; the Mass Driver is finished" else "; NOT finished") +
            (stalled?.let { "\n\n**Stalled:** $it" } ?: ""))
        appendLine()
        appendLine("| Milestone | Hours |")
        appendLine("|---|---|")
        for ((k, v) in milestones) if (!k.startsWith("Researched")) appendLine("| $k | ${"%.1f".format(v)} |")
        appendLine()
        val earned = earnedBy.values.sum()
        appendLine("Research earned ${earned.toInt()} (${"%.0f".format(earned / hours())} an hour): " +
            Research.entries.joinToString { "${it.label} ${earnedBy.getValue(it).toInt()}" })
        appendLine("Spent on technologies ${spentTechs.values.sum().toInt()}, on buildings and outposts ${spentBuildings.values.sum().toInt()}; " +
            "left ${c.research.values.sum().toInt()}")
        appendLine("Research: ${c.techs.size}/${Techs.ALL.size} technologies (" +
            milestones.filterKeys { it.startsWith("Researched") }.entries.joinToString { "${it.key.removePrefix("Researched: ")} ${"%.1f".format(it.value)}" } + ")")
        appendLine("Outposts: " + c.outposts.joinToString { o ->
            "${o.name} (${"%.0f".format(CubeSphere.latLon(o.at).first)}°, ${c.buildingsAt(o).size} buildings, short of power ${"%.0f".format(100 * (shortSecs[o.id] ?: 0.0) / (alive[o.id] ?: 1.0))}%)"
        })
        appendLine("Stretches of 10+ minutes with nothing new: ${gaps.size}" + (if (gaps.isNotEmpty()) ", longest ${"%.0f".format(gaps.maxOf { it.second })} min at ${"%.1f".format(gaps.maxBy { it.second }.first)} h" else ""))
        appendLine()
        appendLine("<details><summary>State at the end</summary>\n\n```\n${state()}\n```\n</details>")
        appendLine()
    }

    fun fullLog() = log.joinToString("\n")
}
