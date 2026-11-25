package com.scrollrevise.app.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Plays the whole game (the Moon, then Mercury, Venus and Mars, then the Relay Network)
 * with a model player who revises in sessions, so the game's numbers can be checked: how long each
 * world takes, what you end up waiting for, and whether each subject is needed equally. It uses the
 * real [GameEngine]; only the player is simulated. The player is sensible, not perfect.
 */
class BalanceSim(val profile: Profile, val seed: Int = 1, val tick: Int = TICK_SECONDS) {

    /** How a player revises. */
    data class Profile(
        val name: String,
        val cardsPerMinute: Double = 1.3,
        val accuracy: Double = 0.75,
        val subjects: Map<Research, Double> = Research.entries.associateWith { 1.0 },
        val sessionMinutes: Int = 25,
        val sessionsPerDay: Int = 2,
        /** Share of cards that are new facts. */
        val factShare: Double = 0.2,
        /** Share of questions that aren't due yet (extra practice). */
        val practiceShare: Double = 0.15,
        /**
         * Revises whichever subject's research the next thing to buy needs (90% of cards; the rest
         * mixed). This is how the game is meant to be played, and what it's balanced for.
         */
        val needsDriven: Boolean = false,
        /**
         * Share of revision that goes on the finished worlds' network research (the rest on the newest
         * world). This is how the game is meant to be played: about a quarter to a third.
         */
        val networkShare: Double = 0.3,
        /** A play style, to look for strategies that beat the rest by a lot (see [Style]). */
        val style: Style = Style.NORMAL,
    )

    /** Ways of playing the building side, to check none of them is far better than the rest. */
    enum class Style {
        NORMAL,
        /** Builds more cheap copies and never upgrades. */
        SPAM,
        /** Upgrades what it has and never builds a second copy. */
        UPGRADE,
        /** Only what the great project needs: no labs, no steady growth. */
        RUSH,
        /** Research Labs first, whenever there's spare research (research snowballs). */
        LABS,
        /** Leans on other worlds: beams and cargo routes whenever they could help. */
        TRADE,
        /** Never repairs anything and never builds a Maintenance Hub. */
        NEGLECT,
        /** Ignores the network research. */
        NO_NETWORK,
        /**
         * Puts a lot into Regolith Bores, well ahead of what the base needs (the way a real player liked to: at 5.4 h of
         * revision they had six bores, two at level 3, and three level 1 Smelters).
         */
        DRILLS,
    }

    data class Event(val studyMinutes: Double, val what: String)

    private val rng = Random(seed)
    val game = GameState.newGame()
    // (Buildings fit by area rather than by searching for a real spot: much faster, and fills the circle as fully.)
    val engine = GameEngine(game).also { it.areaPlacement = true }
    var now = 1_700_000_000_000L
    var studySeconds = 0.0
        private set
    val events = mutableListOf<Event>()
    var cardsAnswered = 0

    /** Study minutes when each world was founded and when its great project was finished. */
    val founded = LinkedHashMap<String, Double>().apply { put("moon", 0.0) }
    val finished = LinkedHashMap<String, Double>()
    /** Study minutes when everything in this version was finished (the Relay Network complete). */
    var doneMinute: Double? = null

    /** Research spent, overall, per phase (the newest world at the time) and per kind of thing. */
    val spent = Research.entries.associateWith { 0.0 }.toMutableMap()
    val spentInPhase = LinkedHashMap<String, MutableMap<Research, Double>>()
    val spentOn = HashMap<String, MutableMap<Research, Double>>()
    /** Research spent in each phase, by what on (all subjects together). */
    val spentOnInPhase = HashMap<String, HashMap<String, Double>>()
    /** Research saved up (unspent) when each world was founded. */
    val bankedAt = LinkedHashMap<String, Map<Research, Double>>()
    /** What the newest world's next goal was waiting for, per phase: reason -> seconds. */
    val blocked = LinkedHashMap<String, MutableMap<String, Double>>()

    /** Per world: seconds of play, seconds with something switched off, seconds slowed by heat. */
    val worldSeconds = HashMap<String, Double>()
    val offSeconds = HashMap<String, Double>()
    val openSeconds = HashMap<String, Double>()
    val openOffSeconds = HashMap<String, Double>()
    val openNightSeconds = HashMap<String, Double>()
    val openOffNightSeconds = HashMap<String, Double>()
    /** While being built: night time that started with the batteries not full, and how full they were on average at dusk. */
    val duskCharge = HashMap<String, MutableList<Double>>()
    private val wasNight = HashMap<String, Boolean>()
    val hotSeconds = HashMap<String, Double>()
    /** Seconds the Venus city spent sinking for lack of lift. */
    var sinkSeconds = 0.0
    var launchSeconds = 0.0
    var launchWaitSeconds = 0.0
    /** While the Mass Driver waits: seconds each material was short on the Moon for the next payload. */
    private val launchShort = HashMap<Res, Double>()
    private var lastLaunchLogged = 0

    private val studyMinutes get() = studySeconds / 60
    private val m get() = engine.world("moon")

    private fun log(what: String) {
        events += Event(studyMinutes, what)
    }

    /** The phase of the game: the newest world being built up, then the Relay Network. */
    fun phase(): String = when {
        game.systemComplete -> "done"
        game.worlds["mars"]?.capstoneDone == true -> "relay"
        else -> game.worlds.keys.last()
    }

    /** The newest world (where most research goes). */
    private fun frontier(): WorldEngine = engine.world(if (phase() == "relay" || phase() == "done") "moon" else game.worlds.keys.last())

    // ---- revising ----

    private fun pickSubject(): Research {
        if (profile.needsDriven && profile.style != Style.NO_NETWORK && rng.nextDouble() < profile.networkShare) {
            networkSubject()?.let { return it }
        }
        if (profile.needsDriven && rng.nextDouble() < 0.9) neededSubject()?.let { return it }
        val total = profile.subjects.values.sum()
        var x = rng.nextDouble() * total
        for ((r, w) in profile.subjects) {
            x -= w
            if (x <= 0) return r
        }
        return profile.subjects.keys.last()
    }

    /**
     * What the other subjects go on: finishing earlier worlds (the cheapest of their open network research and
     * leftover techs), if there's anything left.
     */
    private fun networkSubject(): Research? {
        // The next relay comes first, once it's worth saving for.
        relayReady()?.let { st -> if (game.research.getValue(st.cost.research!!) < engine.stageCost(st).amount) return st.cost.research }
        val f = frontier()
        val options = SystemUpgrade.all.mapNotNull { u -> engine.systemCost(u) } +
            engine.worlds.filter { it !== f && it.state.capstoneDone }.flatMap { w -> w.def.techs.filter { w.techAvailable(it) }.map { w.techCost(it) } }
        return options.filter { it.research != null }.minByOrNull { it.amount }?.research
    }

    /** The subject of the nearest thing the player can't afford yet (on the newest world, or the Relay Network). */
    private fun neededSubject(): Research? {
        val f = frontier()
        val goals = mutableListOf<Cost>()
        if (phase() == "relay") relayNext()?.let { if (!game.projectActive) goals += engine.stageCost(it) }
        f.def.techs.filter { f.techAvailable(it) }.forEach { goals += f.techCost(it) }
        capstoneCost(f)?.let { goals += it }
        val short = goals.filter { it.research != null && game.research.getValue(it.research) < it.amount }
            .minByOrNull { it.amount - game.research.getValue(it.research!!) }
        return short?.research ?: f.def.subjects.singleOrNull()
    }

    /** This player's revision on the real cards, with the real scheduler (see [com.scrollrevise.app.data.CardLearner]). */
    private val learner by lazy { com.scrollrevise.app.data.CardLearner(REAL_PACKS, profile.accuracy, seed) }

    /**
     * One card from the subject the player chose, as the app would show it, earning what the app pays for it: a new
     * fact's reward the first time it's read, a right answer's by its tier (less as early practice), written answers by
     * their marks, a wrong typed answer a little and a wrong multiple choice nothing.
     */
    private fun answerReal(r: Research) {
        val subject = SUBJECT_OF[r] ?: return
        val shown = learner.next(subject) ?: return
        val base = when (val card = shown.card) {
            is com.scrollrevise.app.data.InfoCard -> if (shown.firstTime) Rewards.FIRST_FACT.toDouble() else 0.0
            is com.scrollrevise.app.data.QuestionCard -> {
                val correct = shown.correct == true
                if (card.isWritten) Rewards.forMarks(card, shown.before, shown.at, if (correct) card.marks else rng.nextInt(card.marks.coerceAtLeast(1))).toDouble()
                else Rewards.forAnswer(card, shown.before, shown.at, correct).toDouble()
            }
        }
        if (base > 0) earned[r] = (earned[r] ?: 0.0) + engine.earn(r, base)
        if (shown.correct == true) {
            engine.addOverclock(now)
            engine.countCorrect()
        }
    }

    private fun answerCard() {
        cardsAnswered++
        val r = pickSubject()
        if (REAL_CARDS) {
            answerReal(r)
            return
        }
        if (rng.nextDouble() < profile.factShare) {
            earned[r] = (earned[r] ?: 0.0) + engine.earn(r, Rewards.FIRST_FACT.toDouble())
            return
        }
        val correct = rng.nextDouble() < profile.accuracy
        val practice = rng.nextDouble() < profile.practiceShare
        // A wrong multiple choice answer (about half the questions) earns nothing; a wrong typed or written one a little.
        val base = if (!correct) (if (rng.nextDouble() < 0.45) 0.0 else Rewards.WRONG.toDouble())
            else Rewards.base(com.scrollrevise.app.data.Tier.CORE) * (if (practice) Rewards.PRACTICE_FACTOR else 1.0)
        earned[r] = (earned[r] ?: 0.0) + engine.earn(r, base)
        if (correct) {
            engine.addOverclock(now)
            engine.countCorrect()
        }
    }

    /** Play until the Relay Network is finished or [maxStudyHours] of revision. */
    private var nextProgress = 20.0
    private val wallStart = System.nanoTime()

    fun run(maxStudyHours: Double): BalanceSim {
        val sessionSeconds = profile.sessionMinutes * 60
        val gap = (24.0 * 3600 / profile.sessionsPerDay - sessionSeconds)
        var cardClock = 0.0
        while (studyMinutes < maxStudyHours * 60 && !game.systemComplete &&
            !(stallNote != null && studyMinutes - lastProgress > GIVE_UP_HOURS * 60)) {
            for (s in 0 until sessionSeconds step tick) {
                engine.tick(tick.toDouble(), now)
                now += tick * 1000L
                studySeconds += tick
                observe(tick.toDouble())
                cardClock += profile.cardsPerMinute * tick / 60.0
                while (cardClock >= 1) {
                    cardClock -= 1
                    answerCard()
                }
                // (A player looks things over about every ten seconds of play.)
                if (s % DECIDE_SECONDS < tick) decide()
                if (game.systemComplete) break
            }
            if (game.systemComplete) break
            // Away until the next session: nothing happens on the bases meanwhile (time only passes while the game is open).
            now += (gap * 1000).toLong()
            if (PROGRESS && studyMinutes / 60 >= nextProgress) {
                nextProgress += 20
                println("progress ${profile.name.take(28)}: ${(studyMinutes / 60).toInt()} h revised, ${(System.nanoTime() - wallStart) / 1_000_000_000} s, " +
                    "worlds ${game.worlds.keys}, buildings ${engine.worlds.sumOf { it.state.buildings.size }}")
            }
            checkMilestones()
            decide()
        }
        checkMilestones()
        return this
    }

    private fun observe(dt: Double) {
        for (w in engine.worlds) {
            val id = w.def.id
            worldSeconds[id] = (worldSeconds[id] ?: 0.0) + dt
            if (w.rates.switchedOff > 0) offSeconds[id] = (offSeconds[id] ?: 0.0) + dt
            if (id !in finished) {
                openSeconds[id] = (openSeconds[id] ?: 0.0) + dt
                if (w.rates.switchedOff > 0) openOffSeconds[id] = (openOffSeconds[id] ?: 0.0) + dt
                val night = w.def.light.isNight(w.state.dayTime)
                if (night) {
                    openNightSeconds[id] = (openNightSeconds[id] ?: 0.0) + dt
                    if (w.rates.switchedOff > 0) openOffNightSeconds[id] = (openOffNightSeconds[id] ?: 0.0) + dt
                    if (wasNight[id] == false && w.batteryCap() > 0) duskCharge.getOrPut(id) { mutableListOf() } += w.state.battery / w.batteryCap()
                }
                wasNight[id] = night
            }
            if (w.def.heat != null && w.rates.speed < 0.999) hotSeconds[id] = (hotSeconds[id] ?: 0.0) + dt
            if (w.def.lift != null && w.state.sink > 0.01) sinkSeconds += dt
        }
        if (game.projectActive) {
            launchSeconds += dt
            if (engine.launchProblem() != null) {
                launchWaitSeconds += dt
                engine.activeStage()?.payload?.forEach { (r, n) ->
                    if (m.state.resources.getValue(r) < n - 1e-9) launchShort[r] = (launchShort[r] ?: 0.0) + dt
                }
            }
        }
        if (game.launchesTotal / 10 > lastLaunchLogged / 10) {
            lastLaunchLogged = game.launchesTotal
            log("${game.launchesTotal} launches")
        }
        checkMilestones()
    }

    private fun checkMilestones() {
        for ((id, w) in game.worlds) {
            if (id !in founded) {
                founded[id] = studyMinutes
                bankedAt[id] = game.research.toMap()
                log("FOUNDED ${Worlds.get(id).name}")
            }
            if (w.capstoneDone && id !in finished) {
                finished[id] = studyMinutes
                log("FINISHED ${Worlds.get(id).name}")
            }
        }
        if (game.systemComplete && doneMinute == null) {
            doneMinute = studyMinutes
            log("SWARM COMPLETE")
        }
    }

    // ---- spending, tracked ----

    /** Do [action] (null = done), counting the research it spent under [what]. */
    /** The newest world's goals, worked out once per moment of play and again after anything is done (they're costly). */
    private var goalsAt = Long.MIN_VALUE to -1
    private var goalsCache: List<Cost> = emptyList()
    private var actions = 0
    private fun frontierGoals(): List<Cost> {
        val key = now to actions
        if (goalsAt != key) {
            goalsCache = goals(frontier())
            goalsAt = key
        }
        return goalsCache
    }

    private fun act(what: String, action: () -> String?): Boolean {
        val before = game.research.toMap()
        val stockBefore = game.worlds.mapValues { it.value.resources.toMap() }
        if (action() != null) return false
        actions++
        recordEffort(what, before, stockBefore)
        val ph = spentInPhase.getOrPut(phase()) { Research.entries.associateWith { 0.0 }.toMutableMap() }
        val on = spentOn.getOrPut(what) { Research.entries.associateWith { 0.0 }.toMutableMap() }
        val kind = what.substringBefore(' ').let { w -> if (w == "build" || w == "upgrade") what else w }
        val byKind = spentOnInPhase.getOrPut(phase()) { HashMap() }
        for (r in Research.entries) {
            val d = before.getValue(r) - game.research.getValue(r)
            if (d > 0) {
                spent[r] = spent.getValue(r) + d
                ph[r] = ph.getValue(r) + d
                on[r] = on.getValue(r) + d
                byKind[kind] = (byKind[kind] ?: 0.0) + d
            }
        }
        log(what)
        return true
    }

    // ---- effort: where each world's research goes, what materials cost, and effort per purchase ----

    /** Research spent on each world while it was newest, by kind of effort (see [category]). */
    private val effort = HashMap<String, HashMap<String, Double>>()
    /** Per world: minutes of production that purchases' materials took, and minutes of revision their research took. */
    private val materialMinutes = HashMap<String, Double>()
    private val researchMinutes = HashMap<String, Double>()
    /** Per world and material: research spent on what makes it, and how much was made. */
    private val spentMaking = HashMap<String, HashMap<Res, Double>>()
    private val made = HashMap<String, HashMap<Res, Double>>()
    /** When the newest world (or the Relay) last moved on: a tech, a great project stage, a relay stage, a new world. */
    private var lastProgress = 0.0
    /** Stretches with no progress for [STALL_HOURS] or more: phase, when it began and how long (hours). */
    val stalls = mutableListOf<Triple<String, Double, Double>>()
    private var stallNote: String? = null

    private val techById by lazy { Worlds.all.flatMap { it.techs }.associateBy { it.id } }

    private val producers = setOf("drill", "smelter", "ice_miner", "water_plant", "fuel_refinery", "sabatier", "silicon_works",
        "acid_condenser", "carbon_cracker", "dredge", "storage", "lab", "assembler", "ti_refinery", "brine_well", "deep_bore")
    private val energy = setOf("solar", "battery", "fusion", "fission", "concentrator", "fuel_cell", "receiver", "transmitter", "flux_tap")
    private val challenge = setOf("radiator", "thermal_storage", "lift_cell", "drone_bay", "defence", "cryo_vault")
    private val logistics = setOf("launch_pad", "landing_pad")

    private fun buildingCategory(id: String): String {
        val t = MoonData.building(id)
        return when {
            t.isProject -> "progress"
            id in producers -> "materials"
            id in energy -> "energy"
            id in challenge -> "challenge"
            id in logistics -> "logistics"
            else -> "progress"
        }
    }

    /** The kind of effort an action is: progress, materials, energy, the world's own challenge, or logistics. */
    private fun category(what: String): String {
        val word = what.substringBefore(' ')
        val rest = what.substringAfter(' ', "")
        return when (word) {
            "build", "upgrade" -> buildingCategory(rest)
            "tech" -> techById[rest]?.let { t ->
                when {
                    t.radius != null -> "progress"
                    t.unlocksBuilding != null -> buildingCategory(t.unlocksBuilding)
                    t.productionBonus > 0 || t.buildingBonus != null -> "materials"
                    t.powerSaving > 0 -> "energy"
                    t.sunShade > 0 || t.defenceBonus > 0 || t.repairBonus > 0 || t.droneSpeedBonus > 0 || t.extraDroneSlots > 0 || t.acidCut > 0 || t.sublimationCut > 0 -> "challenge"
                    else -> "progress"
                }
            } ?: "progress"
            "drones" -> "challenge"
            "great", "network", "relay", "colony" -> "progress"
            else -> "logistics"
        }
    }

    private fun recordEffort(what: String, research: Map<Research, Double>, stock: Map<String, Map<Res, Double>>) {
        val ph = phase()
        val cat = category(what)
        val word = what.substringBefore(' ')
        if (word in setOf("tech", "great", "relay", "colony", "network") || (word == "build" && MoonData.building(what.substringAfter(' ')).isProject)) {
            lastProgress = studyMinutes
        }
        val spentNow = Research.entries.associateWith { r -> (research.getValue(r) - game.research.getValue(r)).coerceAtLeast(0.0) }
        val total = spentNow.values.sum()
        if (total > 0) effort.getOrPut(ph) { HashMap() }.let { it[cat] = (it[cat] ?: 0.0) + total }
        if (word !in setOf("build", "upgrade", "tech", "great")) return
        // Minutes of revision the research took, at the rate this player earns each subject.
        val resMin = spentNow.entries.sumOf { (r, n) -> n / max(1e-4, (earned[r] ?: 0.0) / studySeconds.coerceAtLeast(60.0)) } / 60
        // Minutes of production the materials took, on the world that paid (its slowest material).
        var matMin = 0.0
        for ((id, before) in stock) {
            val w = engine.world(id)
            val income = incomes(w)
            for ((r, n) in before) {
                val paid = n - w.state.resources.getValue(r)
                if (paid > 1e-9) matMin = max(matMin, min(600.0, paid / max(1e-4, income[r] ?: 0.0) / 60))
            }
            // Research on what makes a material counts towards that material's cost.
            if (word == "build" || word == "upgrade") {
                val t = MoonData.building(what.substringAfter(' '))
                if (t.produces.isNotEmpty() && total > 0 && stock.size >= 1 && id == frontier().def.id) {
                    val m = spentMaking.getOrPut(ph) { HashMap() }
                    for (r in t.produces.keys) m[r] = (m[r] ?: 0.0) + total / t.produces.size
                }
            }
        }
        materialMinutes[ph] = (materialMinutes[ph] ?: 0.0) + matMin
        researchMinutes[ph] = (researchMinutes[ph] ?: 0.0) + resMin
    }

    /** Count what the newest world made (every ten seconds of play), and watch for stalls. */
    private fun recordMade() {
        val f = frontier()
        val m = made.getOrPut(phase()) { HashMap() }
        for ((r, n) in incomes(f)) if (n > 0) m[r] = (m[r] ?: 0.0) + n * 10
        val idle = studyMinutes - lastProgress
        if (idle >= STALL_HOURS * 60 && stallNote == null) {
            stallNote = phase()
            stalls += Triple(phase(), lastProgress / 60, 0.0)
        }
        if (stallNote != null && idle < STALL_HOURS * 60) {
            val (p, at, _) = stalls.removeAt(stalls.size - 1)
            stalls += Triple(p, at, studyMinutes / 60 - at)
            stallNote = null
        }
    }

    /** Minutes of revision invested in making 100 of each material on [id] (only materials it made over 50 of). */
    fun materialCost(id: String): Map<Res, Double> {
        val perMinute = earned.values.sum() / (studySeconds / 60).coerceAtLeast(1.0)
        val m = made[id] ?: return emptyMap()
        return (spentMaking[id] ?: emptyMap()).filter { (r, _) -> (m[r] ?: 0.0) > 50 }
            .mapValues { (r, n) -> n / max(1e-4, perMinute) / (m.getValue(r) / 100) }
    }

    /** Shares of [id]'s research by kind of effort. */
    fun effortShares(id: String): Map<String, Double> {
        val e = effort[id] ?: return emptyMap()
        val tot = e.values.sum().coerceAtLeast(1.0)
        return e.mapValues { it.value / tot }
    }

    /** Minutes of production for purchases' materials over minutes of revision for their research, on [id]. */
    fun effortRatio(id: String) = (materialMinutes[id] ?: 0.0) / (researchMinutes[id] ?: 1.0).coerceAtLeast(1.0)

    /**
     * Research the newest world is saving for: its cheapest techs and its great project's next stage.
     * Other things only spend what's left over beyond this.
     */
    private fun reserve(r: Research): Double {
        val f = frontier()
        if (phase() == "relay") return relayNext()?.let(engine::stageCost)?.takeIf { it.research == r && !game.projectActive }?.amount ?: 0.0
        var need = relayReady()?.let(engine::stageCost)?.takeIf { it.research == r }?.amount ?: 0.0
        f.def.techs.filter { f.techAvailable(it) }.map { f.techCost(it) }.filter { it.research == r }.minByOrNull { it.amount }?.let { need += it.amount }
        capstoneCost(f)?.takeIf { it.research == r }?.let { need = max(need, it.amount) }
        return need
    }

    /** All the research in [r] the newest world still has to do, and its great project's next stage (not once the Relay is open). */
    private fun stillNeeded(r: Research): Double {
        if (phase() == "relay" || phase() == "done") return 0.0
        val f = frontier()
        return f.def.techs.filter { it.id !in f.state.techs }.map { f.techCost(it) }.filter { it.research == r }.sumOf { it.amount } +
            (capstoneCost(f)?.takeIf { it.research == r }?.amount ?: 0.0)
    }

    /** While true, even the newest world only spends what's left over beyond its next research. */
    private var thrifty = false
    /** Spending savings on more production, to cut a long wait for materials short (so they aren't held back). */
    private var investing = false

    /**
     * Spend only what's left over beyond the newest world's next research, except for small things
     * (at most a tenth of it): a real player saves for the big goal but still buys the odd upgrade.
     */
    private fun spare(r: Research, amount: Double, frontierSpend: Boolean): Boolean {
        val have = game.research.getValue(r)
        if (have < amount - 1e-9) return false
        if (frontierSpend && !thrifty) {
            // Spending to keep the newest world going is fine, but never into what its next goal (a tech or a great
            // project stage) needs in this subject: that's kept for it, as a player saving up would. (Buying the goal
            // itself is always fine: see [affordable].)
            val next = frontierGoals().firstOrNull { it.research == r && it.amount > 0 } ?: return true
            return have - amount >= next.amount - 1e-9
        }
        val goal = reserve(r)
        // Someone revising every subject evenly keeps the newest world's subject for the newest world's research (the
        // whole of its tree, not just the next tech) rather than steady growth there or anything on the older worlds.
        val keep = if (!profile.needsDriven) max(goal, stillNeeded(r)) else goal
        return have - amount >= keep - 1e-9 || amount <= 0.1 * goal
    }

    /**
     * Can [w] pay [cost] now, without eating into what it's saving for? (Buying a goal itself, the next tech or great
     * project stage, is what the saving was for: that's always fine, or every goal would wait for twice its price.)
     */
    /** Putting up the first of something just unlocked: it doesn't wait for the next goal's research to be kept back. */
    private var eager = false

    private fun affordable(w: WorldEngine, cost: Cost, frontierSpend: Boolean) =
        w.canAfford(cost) && (cost.research == null || (frontierSpend && w === frontier() && (eager || cost in frontierGoals())) ||
            spare(cost.research, cost.amount, frontierSpend)) && !materialsHeld(w, cost)

    /**
     * Materials the newest world is saving up for its next tech or great project (like the regolith for a
     * bigger survey): once it has half of what that needs, it stops spending them on anything else.
     */
    private fun materialsHeld(w: WorldEngine, cost: Cost): Boolean {
        if (investing || w !== frontier() || cost.resources.isEmpty()) return false
        val goals = w.def.techs.filter { w.techAvailable(it) }.map { w.techCost(it) } + listOfNotNull(capstoneCost(w))
        if (cost in goals) return false
        // (Never a Launch Pad: without one nothing it makes can be shipped where it's needed, like silicon for the Relay.)
        if (w.buildCost(MoonData.building("launch_pad")) == cost) return false
        // (Only for goals that fit in storage: otherwise saving up would block the depots it needs.)
        val room = 0.8 * w.storageCap()
        // The next goal whose research is already in hand: everything it's short of is saved for it.
        val next = goals.firstOrNull { g -> g.resources.any { (r, n) -> w.state.resources.getValue(r) < n } }
        if (next != null && (next.research == null || game.research.getValue(next.research) >= next.amount) &&
            next.resources.all { it.value <= room / 0.8 } && cost.resources.any { (r, _) -> w.state.resources.getValue(r) < (next.resources[r] ?: 0.0) }) {
            // (Except more of what makes something it's short of: that's how it gets there.)
            val type = MoonData.buildings.firstOrNull { w.buildCost(it) == cost || w.state.buildings.any { p -> p.type == it.id && w.upgradeCost(p) == cost } }
            // (Nor power or batteries while buildings are going without, nor storage: a base that can't run its machines
            // never gets anywhere. Saving up, it doesn't grow its power for a bigger night than it has now.)
            val dark = w.offCount() > 0 || dayPowerSpare(w) < 0
            val keeps = type != null && ((dark && (type.isGenerator || type.batteryCapacity > 0)) || type.storage > 0 ||
                type.produces.keys.any { (next.resources[it] ?: 0.0) > w.state.resources.getValue(it) })
            if (!keeps) return true
        }
        for ((r, n) in cost.resources) {
            val need = goals.mapNotNull { it.resources[r] }.filter { it > 0 && it <= room }.minOrNull() ?: continue
            val have = w.state.resources.getValue(r)
            if (have >= 0.5 * need && have - n < need) return true
        }
        return false
    }

    // ---- building ----

    /** A free spot for [type]: the nearest to the middle, trying it straight and turned a quarter (for long ones). */
    private fun freeSpot(w: WorldEngine, type: BuildingType, others: List<Placed> = w.state.buildings): Triple<Double, Double, Double>? {
        // (The same base gives the same answer: remember it until something's built, moved or taken down, or the circle grows.
        // A full base is searched many times a step otherwise.)
        if (engine.areaPlacement) return w.spotByArea(type, others)?.let { Triple(it.first, it.second, 0.0) }
        val mine = others === w.state.buildings
        val sig = if (mine) baseSig(w) else null
        if (mine) spots[w.def.id to type.shape]?.let { (k, v) -> if (k == sig) return v }
        var found: Triple<Double, Double, Double>? = null
        for (angle in if (type.shape.round) listOf(0.0) else listOf(0.0, PI / 2)) {
            Placement.freeSpot(type.shape, w.state.radius, others, angle)?.let { found = Triple(it.first, it.second, angle) }
            if (found != null) break
        }
        if (mine) spots[w.def.id to type.shape] = sig to found
        return found
    }

    private val spots = HashMap<Pair<String, Footprint>, Pair<Any?, Triple<Double, Double, Double>?>>()

    private fun count(w: WorldEngine, id: String) = w.state.buildings.count { it.type == id }

    private fun tryBuild(w: WorldEngine, id: String, frontierSpend: Boolean = w === frontier()): Boolean {
        val type = MoonData.building(id)
        if (!w.allowed(type) || !w.isUnlocked(type)) return false
        if (type.unique && count(w, id) > 0) return false
        if (!affordable(w, w.buildCost(type), frontierSpend)) return false
        // A full base makes room for what the Relay's imports need, as a player would.
        // (And for the world's great project: no player leaves that unbuilt for want of a patch of ground.)
        val spot = freeSpot(w, type) ?: if ((id in makeRoomFor || id == w.def.capstone) && makeRoom(w, type)) freeSpot(w, type) else null
        if (spot == null) return false
        return act("build $id") { w.build(id, spot.first, spot.second, spot.third) }
    }

    private val makeRoomFor = setOf("launch_pad", "silicon_works", "sabatier", "carbon_cracker")

    /** Kinds a player would take down a spare of to make room: easy to replace, and there are others like it. */
    private val expendable = setOf("storage", "solar", "battery", "lab", "drill")

    /**
     * Clear a spot for [type] on a full base by taking down the fewest, lowest-level spare buildings (never the last of
     * a kind), and get half their materials back.
     */
    private fun makeRoom(w: WorldEngine, type: BuildingType): Boolean {
        // (Once it's found there's no way, it doesn't look again until the base changes.)
        val sig = baseSig(w)
        if (noRoom[w.def.id to type.shape] == sig) return false
        // One spare first, then two (the cheapest to lose: lowest levels).
        val spares = w.state.buildings.filter { it.type in expendable && count(w, it.type) > 1 }.sortedBy { it.level }
        var best: List<Placed>? = null
        var bestCost = Double.MAX_VALUE
        for (a in spares.indices) {
            val cost = spares[a].level + 1.0
            if (cost < bestCost && freeSpot(w, type, w.state.buildings - setOf(spares[a])) != null) {
                bestCost = cost
                best = listOf(spares[a])
            }
        }
        // Placing by area: take down the cheapest spares (never the last of a kind) until there's room, eight at most
        // (the lowest levels first, and of those the biggest).
        if (best == null && engine.areaPlacement) {
            val left = HashMap<String, Int>()
            val taken = mutableListOf<Placed>()
            for (p in spares.sortedWith(compareBy<Placed> { it.level }.thenByDescending { it.shape.area })) {
                if ((left.getOrPut(p.type) { count(w, p.type) }) <= 1) continue
                left[p.type] = left.getValue(p.type) - 1
                taken += p
                if (w.roomByArea(type, others = w.state.buildings - taken.toSet())) { best = taken; break }
                if (taken.size >= 8) break
            }
        }
        // Otherwise clear a patch: try spots all over the base and take down whatever's in the way, as long as it's
        // something there's more than one of (the cheap kinds count for less), and no kind is left with none.
        if (best == null && !engine.areaPlacement) {
            val r = w.state.radius
            val step = 0.35
            var y = -r
            while (y <= r) {
                var x = -r
                while (x <= r) {
                    for (angle in if (type.shape.round) listOf(0.0) else listOf(0.0, PI / 2)) {
                        if (!Placement.inside(type.shape, x, y, angle, r)) continue
                        val hit = w.state.buildings.filter { Placement.overlaps(type.shape, x, y, angle, it.shape, it.x, it.y, it.angle) }
                        if (hit.isEmpty()) continue
                        if (hit.any { val t = MoonData.building(it.type); t.isProject || t.unique || it.type == "drone_bay" }) continue
                        if (hit.groupBy { it.type }.any { (t, l) -> count(w, t) - l.size < 1 }) continue
                        val cost = hit.sumOf { (it.level + 1.0) * (if (it.type in expendable) 1.0 else 3.0) }
                        if (cost < bestCost) {
                            bestCost = cost
                            best = hit
                        }
                    }
                    x += step
                }
                y += step
            }
        }
        val gone = best ?: run {
            noRoom[w.def.id to type.shape] = sig
            return false
        }
        gone.forEach { w.demolish(it) }
        return freeSpot(w, type) != null
    }

    private val noRoom = HashMap<Pair<String, Footprint>, Any>()

    /** What a base looks like on the ground: its circle and where every building is (and what it is and its level). */
    private fun baseSig(w: WorldEngine): Any = Triple(w.state.radius, w.state.buildings.size,
        w.state.buildings.fold(17L) { h, p -> h * 31 + p.id * 7 + (p.x * 1000).toLong() + (p.y * 1000).toLong() * 3 + (p.angle * 1000).toLong() * 5 + p.level * 11 })

    private fun tryUpgrade(w: WorldEngine, p: Placed, frontierSpend: Boolean = w === frontier()): Boolean {
        val cost = w.upgradeCost(p) ?: return false
        if (!affordable(w, cost, frontierSpend) || w.computeLeft(p) > 0) return false
        val what = if (MoonData.building(p.type).isProject) "great projects" else "upgrade ${p.type}"
        return act(what) { w.upgrade(p, pickSpec(w, p)) }
    }

    /**
     * The specialisation a sensible player picks at levels 3 and 6: the power saver when power is short, the lighter
     * one when Venus is sinking, the tougher one if it never repairs, and otherwise whichever does more.
     */
    private fun pickSpec(w: WorldEngine, p: Placed): String? {
        val choices = Specs.choices(p.type, p.level + 1)
        if (choices.isEmpty()) return null
        val shortOfPower = w.rates.switchedOff > 0 || dayPowerSpare(w) < 3
        return when {
            shortOfPower && choices.any { it.power < 1 } -> choices.first { it.power < 1 }
            w.sinking() && choices.any { it.weight < 1 } -> choices.first { it.weight < 1 }
            profile.style == Style.NEGLECT && choices.any { it.wear < 1 } -> choices.first { it.wear < 1 }
            else -> choices.first()
        }.id
    }

    /**
     * More of a building's output: build another or upgrade the lowest-level one, whichever gives more
     * per research spent (waiting if it isn't affordable yet, as a careful player would).
     */
    private fun growth(w: WorldEngine, id: String, depth: Int = 0): Boolean {
        val type = MoonData.building(id)
        if (!w.allowed(type) || !w.isUnlocked(type)) return false
        // (The first of something the Relay's imports need can always go up: a full base makes room for it.)
        val canBuild = (freeSpot(w, type) != null || (id in makeRoomFor && count(w, id) == 0)) && !(type.unique && count(w, id) > 0)
        val up = w.state.buildings.filter { it.type == id && w.upgradeCost(it) != null }.minByOrNull { it.level }
        val newValue = if (canBuild) 1.0 / max(1.0, w.buildCost(type).amount) else 0.0
        val upValue = up?.let { p ->
            val gain = BuildingType.levelFactor(p.level + 1) - BuildingType.levelFactor(p.level)
            gain / max(1.0, w.upgradeCost(p)!!.amount)
        } ?: 0.0
        return when {
            newValue == 0.0 && upValue == 0.0 -> false
            profile.style == Style.SPAM -> if (canBuild) tryBuild(w, id) else up?.let { tryUpgrade(w, it) } ?: false
            profile.style == Style.UPGRADE && count(w, id) > 0 -> up?.let { tryUpgrade(w, it) } ?: false
            // (The better buy first; if that's blocked, the other.)
            newValue >= upValue -> tryBuild(w, id) || (up != null && tryUpgrade(w, up))
            else -> tryUpgrade(w, up!!) || (canBuild && tryBuild(w, id)) || partsFor(w, w.upgradeCost(up)!!, depth)
        }
    }

    /** Upgrades past level 1 take components, and later a rare material: when that's all that's short, make some. */
    private fun partsFor(w: WorldEngine, cost: Cost, depth: Int): Boolean {
        if (depth >= 2) return false
        val short = cost.resources.entries.firstOrNull { (r, n) -> r in PARTS && w.state.resources.getValue(r) < n } ?: return false
        if ((w.rates.perSecond[short.key] ?: 0.0) * 1200 >= short.value - w.state.resources.getValue(short.key)) return false
        return produce(w, short.key, depth + 1)
    }

    private fun capstoneCost(w: WorldEngine): Cost? {
        val type = MoonData.building(w.def.capstone)
        if (!w.isUnlocked(type) || w.state.capstoneDone) return null
        val p = w.state.buildings.firstOrNull { it.type == type.id } ?: return w.buildCost(type)
        return w.upgradeCost(p)
    }

    // ---- power, heat, vaults, defences ----

    private fun nightSeconds(w: WorldEngine): Double {
        val l = w.def.light
        val night = (0 until l.cycleSeconds.toInt() step 2).count { l.isNight(it.toDouble()) } * 2.0
        return max(night, if (w.def.stormEvery > 0) w.def.stormLength else 0.0)
    }

    /** Can a fuelled generator run (it has fuel, or fuel coming in)? */
    private fun fuelled(w: WorldEngine, p: Placed): Boolean = MoonData.building(p.type).fuelPerPower.keys.all { r ->
        w.state.resources.getValue(r) > 30 || (w.rates.perSecond[r] ?: 0.0) > 0.02
    }

    /** Power to spare in full sun, counting fuelled generators only if they have fuel. */
    private fun dayPowerSpare(w: WorldEngine): Double {
        // (Beamed power doesn't count: the transfer window shuts, so a base plans for its own power.)
        val made = w.state.buildings.filter { fuelled(w, it) && !MoonData.building(it.type).receiver }.sumOf { w.output(it, w.def.sunlight) }
        return made - w.state.buildings.sumOf { w.demand(it) }
    }

    /** Power needed through the night (or a dust storm) beyond steady sources. */
    private fun nightNeed(w: WorldEngine): Double {
        val steady = w.state.buildings.filter { !MoonData.building(it.type).solar && !MoonData.building(it.type).receiver && fuelled(w, it) }
            .sumOf { w.output(it, 0.0) }
        return max(0.0, w.state.buildings.sumOf { w.demand(it) } - steady) * nightSeconds(w)
    }

    /** Add power in whichever way is cheapest here (research per unit of power). */
    private fun morePower(w: WorldEngine, night: Boolean): Boolean {
        val options = mutableListOf<Pair<String, Double>>()
        fun consider(id: String, perUnit: Double) {
            val t = MoonData.building(id)
            if (!w.allowed(t) || !w.isUnlocked(t) || perUnit <= 0) return
            options += id to w.buildCost(t).amount / perUnit
        }
        val stormy = if (w.def.stormEvery > 0) 0.7 else 1.0
        if (!night) {
            consider("solar", 5.0 * w.def.sunlight * stormy)
            consider("concentrator", 24.0 * w.def.sunlight * stormy)
        }
        consider("fission", 12.0)
        consider("flux_tap", 60.0)
        // (Water made, before any boils off.)
        val waterMade = (w.rates.perSecond[Res.WATER] ?: 0.0) + (w.rates.boilOff[Res.WATER] ?: 0.0)
        val waterOk = w.state.resources.getValue(Res.WATER) > 60 || waterMade > 0.2
        val fissionHere = w.allowed(MoonData.building("fission")) && w.isUnlocked(MoonData.building("fission"))
        // Fuel cells burn water: only worth it with water to spare (or no steady alternative).
        if (waterOk && (!fissionHere || w.state.resources.getValue(Res.WATER) > 200 || waterMade > 0.5)) consider("fuel_cell", 10.0)
        val heliumOk = w.state.resources.getValue(Res.HELIUM3) > 20 || (w.rates.perSecond[Res.HELIUM3] ?: 0.0) > 0.01
        if (heliumOk) consider("fusion", 40.0)
        // Fusion with no helium-3 coming in: fetch some.
        if (!heliumOk && count(w, "fusion") > 0 && produce(w, Res.HELIUM3)) return true
        for ((id, _) in options.sortedBy { it.second }) if (growth(w, id)) return true
        // Fuel cells need water: make some.
        if (!waterOk && !fissionHere && w.isUnlocked(MoonData.building("fuel_cell")) && w.allowed(MoonData.building("fuel_cell"))) {
            return produce(w, Res.WATER, 0)
        }
        return false
    }

    /** Keep the base in repair: a Drone Bay of maintenance drones once it's established, and hand repairs when they fall behind. */
    private fun keepRepaired(w: WorldEngine): Boolean {
        if (profile.style == Style.NEGLECT) return false
        val bay = MoonData.building("drone_bay")
        // Buildings wearing out with no drones to fix them: work towards a Drone Bay.
        if (w.allowed(bay) && !w.isUnlocked(bay) && w.state.buildings.size >= 8 && w.failing().isNotEmpty() &&
            unlockTowards(w, "drone_bay")) return true
        if (w.allowed(bay) && w.isUnlocked(bay)) {
            val bays = w.state.buildings.filter { it.type == "drone_bay" }
            if (bays.isEmpty() && w.state.buildings.size >= 10 && tryBuild(w, "drone_bay")) return true
            if (bays.isNotEmpty() && w.failing().any { w.canCollapse(it) }) {
                // Another drone if a bay has room, else a bigger bay.
                val room = bays.firstOrNull { w.dronesOf(it).size < w.droneSlots(it) }
                if (room != null) {
                    if (affordable(w, w.nextDroneCost(), w === frontier()) && act("drones") { w.buyDrone(room) }) return true
                } else if (growth(w, "drone_bay")) return true
            }
        }
        // By hand: the most valuable badly worn building first.
        val worst = w.state.buildings.filter { it.condition < 0.4 && w.canCollapse(it) }.maxByOrNull { it.level }
        if (worst != null && w.canAfford(w.repairCost(worst))) {
            w.repairNow(worst)
            repairs++
            return true
        }
        return false
    }

    var repairs = 0
    /** Research earned so far, by subject (for how long the next goal's research will take). */
    private val earned = HashMap<Research, Double>()
    /**
     * Waiting for materials alone (the next goal's research was in hand but not its materials): the stretch going on
     * now, every stretch so far (seconds) and the time spent so, by phase.
     */
    private var materialsAloneNow = 0.0
    private var materialsAlonePhase = ""
    /** What each wait for materials alone was for (phase and material, seconds). */
    private val materialsAloneFor = HashMap<String, Double>()
    private val investTried = HashMap<Res, Int>()
    private val investDone = HashMap<Res, Int>()
    private val materialsAloneWaits = HashMap<String, MutableList<Double>>()
    private val matTicks = HashMap<String, Int>()
    private val matShort = HashMap<String, Int>()
    private val fullTicks = HashMap<String, Int>()
    /** Time each material sat full, by phase. */
    private val fullBy = HashMap<String, HashMap<Res, Int>>()

    /** Share of the time the newest world's next goal was short of materials, and its regolith or metal storage was full. */
    fun materialsShort(id: String) = (matShort[id] ?: 0).toDouble() / (matTicks[id] ?: 1).coerceAtLeast(1)
    fun storageFull(id: String) = (fullTicks[id] ?: 0).toDouble() / (matTicks[id] ?: 1).coerceAtLeast(1)

    /** The [q] quantile (0..1) of the waits for materials alone on [id], in minutes (0 if there were none). */
    fun materialsWaitQuantile(id: String, q: Double): Double =
        materialsAloneWaits[id]?.sorted()?.let { if (it.isEmpty()) 0.0 else it[((it.size - 1) * q).toInt()] / 60 } ?: 0.0

    /** The longest wait for materials alone on [id], in minutes. */
    fun longestMaterialsWait(id: String) = (materialsAloneWaits[id]?.maxOrNull() ?: 0.0) / 60

    /** Share of the time on [id] spent waiting for materials alone. */
    fun materialsAloneShare(id: String) = (materialsAloneWaits[id]?.sum() ?: 0.0) / 10 / (matTicks[id] ?: 1).coerceAtLeast(1)

    /**
     * Everything on the newest world you could buy (techs, new buildings, upgrades, the great project's next stage), and
     * what's stopping each one, counted every ten seconds by phase: [affordable, research only, materials only, both].
     * And for the ones held up by materials alone, how many minutes of production away they are.
     */
    private val shop = HashMap<String, LongArray>()
    private val shopGap = HashMap<String, MutableList<Double>>()
    /** Of the things not yet affordable, how many need more than storage holds. */
    private val shopTooBig = HashMap<String, Long>()
    /** Which materials held purchases up (a count per material short, by phase). */
    private val shopShortOf = HashMap<String, HashMap<Res, Long>>()

    /** The phase, split into the first and second half of a world's chapter (by the hours it's expected to take). */
    private fun half(): String {
        val ph = phase()
        val start = founded[ph] ?: return ph
        return ph + if (studyMinutes - start < 20 * 60) " early" else " late"
    }

    private fun recordShop(f: WorldEngine) {
        val costs = ArrayList<Cost>()
        for (t in f.def.techs) if (f.techAvailable(t)) costs += f.techCost(t)
        for (id in f.def.buildings) {
            val t = MoonData.building(id)
            if (t.isProject || !f.isUnlocked(t) || (t.unique && count(f, id) > 0)) continue
            costs += f.buildCost(t)
        }
        for (p in f.state.buildings) if (!MoonData.building(p.type).isProject) f.upgradeCost(p)?.let { costs += it }
        capstoneCost(f)?.let { costs += it }
        val counts = shop.getOrPut(phase()) { LongArray(4) }
        val halves = shop.getOrPut(half()) { LongArray(4) }
        val shortOf = shopShortOf.getOrPut(phase()) { HashMap() }
        val income = incomes(f)
        val cap = f.storageCap()
        for (c in costs) {
            if (c.resources.values.any { it > cap + 1e-9 }) shopTooBig[phase()] = (shopTooBig[phase()] ?: 0) + 1
            val research = c.research == null || game.research.getValue(c.research) >= c.amount - 1e-9
            val materials = c.resources.all { (r, n) -> f.state.resources.getValue(r) >= n - 1e-9 }
            val k = if (research && materials) 0 else if (materials) 1 else if (research) 2 else 3
            counts[k]++
            halves[k]++
            if (!materials) for ((r, n) in c.resources) if (f.state.resources.getValue(r) < n - 1e-9) shortOf[r] = (shortOf[r] ?: 0) + 1
            if (research && !materials) {
                val s = c.resources.maxOf { (r, n) -> max(0.0, n - f.state.resources.getValue(r)) / max(1e-4, income[r] ?: 0.0) }
                shopGap.getOrPut(phase()) { mutableListOf() } += min(600.0, s / 60)
            }
        }
    }

    /** Of the things on [id] you couldn't buy yet: the share short of research, and the share short of materials. */
    fun shopShares(id: String): Pair<Double, Double> {
        val c = shop[id] ?: return 0.0 to 0.0
        val stuck = (c[1] + c[2] + c[3]).coerceAtLeast(1).toDouble()
        return (c[1] + c[3]) / stuck to (c[2] + c[3]) / stuck
    }

    private fun endMaterialsWait() {
        if (materialsAloneNow > 0) materialsAloneWaits.getOrPut(materialsAlonePhase) { mutableListOf() } += materialsAloneNow
        materialsAloneNow = 0.0
    }

    /** What [w] makes of each material a second now. */
    private fun incomes(w: WorldEngine): Map<Res, Double> = w.rates.perSecond

    /** The material [goal] is most short of on [w], and seconds of production to make it up (capped at ten hours). */
    private fun materialsWait(w: WorldEngine, goal: Cost): Pair<Res, Double>? {
        val rates = incomes(w)
        return goal.resources.mapNotNull { (r, n) ->
            val short = n - w.state.resources.getValue(r)
            if (short <= 1e-9) null else r to min(36_000.0, short / max(1e-4, rates[r] ?: 0.0))
        }.maxByOrNull { it.second }
    }

    /** Seconds of revision until [goal]'s research is in hand, at the rate this player has been earning it. */
    private fun researchWait(goal: Cost): Double {
        val r = goal.research ?: return 0.0
        val short = goal.amount - game.research.getValue(r)
        if (short <= 0) return 0.0
        val perSecond = (earned[r] ?: 0.0) / studySeconds.coerceAtLeast(60.0)
        return short / max(1e-4, perSecond)
    }

    /** Would the base's radiators fall well short of the heat it makes at noon (the Sun's and its own work)? */
    private fun coolingShort(w: WorldEngine): Boolean {
        val h = w.def.heat ?: return false
        val shade = w.def.techs.filter { it.id in w.state.techs }.sumOf { it.sunShade }
        val sun = h.sunPerTile * GameEngine.SUN_HEAT * w.state.buildings.sumOf { it.shape.area } * (1 - shade).coerceAtLeast(0.0)
        val dayShed = h.baseShed + w.state.buildings.sumOf { w.coolingOf(it) }
        return dayShed < 0.8 * (sun + w.workHeat())
    }

    internal fun nightNeedFor(w: WorldEngine) = nightNeed(w)
    internal fun dayPowerSpareFor(w: WorldEngine) = dayPowerSpare(w)

    private fun keepRunning(w: WorldEngine): Boolean {
        // Venus: lift ahead of weight (sinking slows everything and wears it out).
        if (w.def.lift != null && w.liftTotal() < w.weight() * 1.15 + 3) {
            // (Keeping the city up is what Venus is about: it comes before saving up for the next goal.)
            eager = true
            try {
                if (growth(w, "lift_cell")) return true
            } finally {
                eager = false
            }
        }
        if (keepRepaired(w)) return true
        // Power ahead of demand (so nothing switches off), and enough for the night. While buildings are going without,
        // that comes before saving up for the next goal (a dark base gets nowhere).
        eager = w.rates.switchedOff > 0 || w.offCount() > 0
        try {
            // (Buildings off at night are a matter for batteries, below: more solar wouldn't help.)
            val night = w.def.light.isNight(w.state.dayTime)
            if (dayPowerSpare(w) < 3 || (w.rates.switchedOff > 0 && !night)) {
                if (morePower(w, night = false)) return true
            }
            if (w.batteryCap() < nightNeed(w)) {
                if (growth(w, "thermal_storage")) return true
                if (growth(w, "battery")) return true
                if (morePower(w, night = true)) return true
            }
        } finally {
            eager = false
        }
        // Mercury: shed the heat, ahead of what the base will make at noon (a careful player cools before growing).
        if (w.def.heat != null && (coolingShort(w) || w.rates.speed < 0.999 || w.state.heat > 0.6 * w.heatBuffer())) {
            // (Keeping ahead of the heat is what Mercury is about: it comes before saving up for the next goal.)
            eager = true
            try {
                if (growth(w, "radiator") || unlockTowards(w, "radiator")) return true
            } finally {
                eager = false
            }
        }
        // Ceres: turrets against meteors, vaults to save up ice, water and fuel.
        if (w.def.impacts != null && w.state.buildings.size > 4 && w.defenceChance() < 0.8) {
            if (growth(w, "defence")) return true
        }
        if (w.def.sublimation != null) {
            // Fuel cells burn water: keep a store of it safe from boiling off.
            if (count(w, "fuel_cell") > 0 && w.vaultCap() < 150 && growth(w, "cryo_vault")) return true
            val need = goals(w).flatMap { g -> g.resources.filter { w.boilsOff(it.key) }.values }.maxOrNull() ?: 0.0
            if (w.vaultCap() < need * 0.9 && growth(w, "cryo_vault")) return true
        }
        return false
    }

    // ---- what each world is working towards ----

    internal fun goals(w: WorldEngine): List<Cost> {
        val out = mutableListOf<Cost>()
        val front = w === frontier()
        if (front) {
            w.def.techs.filter { w.techAvailable(it) }.sortedBy { w.techCost(it).amount }.take(3).forEach { out += w.techCost(it) }
            capstoneCost(w)?.let { out += it }
        }
        // Cooling first on a hot world: save for the next radiator before anything else.
        if (w.def.heat != null && coolingShort(w)) {
            val rad = MoonData.building("radiator")
            if (w.isUnlocked(rad) && freeSpot(w, rad) != null) out.add(0, w.buildCost(rad))
        }
        // A world that will launch the next colony rocket.
        nextWorld()?.let { next ->
            if (sourceFor(next) === w) {
                // (And the Launch Pad it goes from, first, once the world's open: save its research too.)
                val pad = MoonData.building("launch_pad")
                if (engine.isOpen(next) && w.shipCapacity() == 0 && w.isUnlocked(pad)) out += w.buildCost(pad)
                out += Cost(null, 0.0, next.foundCost)
            }
        }
        // Rockets on routes from here need fuel.
        if (game.routes.any { it.from == w.def.id }) out += Cost(null, 0.0, mapOf(Res.FUEL to 2 * engine.tripFuel(w.def.id, "mars")))
        // The Moon launches the Relay Network.
        if (w.def.id == "moon" && engine.projectOpen()) relayNext()?.let { st ->
            out += Cost(null, 0.0, st.payload.mapValues { it.value * 8 })
        }
        // A world that makes something the next Relay stages need from it (carbon, silicon, argon) saves it up to ship.
        relayImports(w)?.let { out += it }
        // A goal that won't fit in the store: more storage comes first (another silo or a bigger one, whichever's cheaper).
        val room = 0.95 * w.storageCap()
        if (out.any { g -> g.resources.values.any { it > room } }) moreStorage(w)?.let { out.add(0, it) }
        return out
    }

    /** What more room in the store costs on [w] next: another Storage Silo or the next level of the smallest. */
    private fun moreStorage(w: WorldEngine): Cost? {
        val t = MoonData.building("storage")
        if (!w.allowed(t) || !w.isUnlocked(t)) return null
        val build = if (freeSpot(w, t) != null) w.buildCost(t) else null
        val up = w.state.buildings.filter { it.type == "storage" }.mapNotNull { w.upgradeCost(it) }.minByOrNull { it.amount }
        return listOfNotNull(build, up).minByOrNull { it.amount }
    }

    /** What the next two Relay stages need that only [w] makes (up to what it can store), or null. */
    private fun relayImports(w: WorldEngine): Cost? {
        if (w.def.id == "moon" || !engine.projectOpen()) return null
        val p = engine.currentProject() ?: return null
        val need = HashMap<Res, Double>()
        for (st in (listOfNotNull(engine.activeStage()) + engine.stagesLeft()).distinct().take(2)) for ((r, n) in st.totalPayload) {
            if (Worlds.onlyMadeOn(r)?.id == w.def.id) need[r] = (need[r] ?: 0.0) + n
        }
        if (need.isEmpty()) return null
        return Cost(null, 0.0, need.mapValues { min(it.value, 0.8 * w.storageCap()) })
    }

    /** Research towards unlocking [building] on [w]: the tech that unlocks it, or the first missing tech before it. */
    private fun unlockTowards(w: WorldEngine, building: String): Boolean {
        val tech = w.def.techs.firstOrNull { it.unlocksBuilding == building } ?: return false
        fun next(t: Tech): Tech? = if (t.id in w.state.techs) null
            else t.requires.mapNotNull { id -> w.def.techs.firstOrNull { it.id == id } }.firstNotNullOfOrNull { next(it) } ?: t
        val t = next(tech) ?: return false
        return w.techAvailable(t) && affordable(w, w.techCost(t), frontierSpend = true) && act("tech ${t.id}") { w.research(t) }
    }

    private fun recordWaiting() {
        val f = frontier()
        // Materials, measured on their own: how often the next goal is short of them, and how often storage is full.
        goals(f).firstOrNull()?.let { g ->
            matTicks[phase()] = (matTicks[phase()] ?: 0) + 1
            if (g.resources.any { (r, n) -> f.state.resources.getValue(r) < n - 1e-9 }) matShort[phase()] = (matShort[phase()] ?: 0) + 1
        }
        recordShop(f)
        val cap = f.storageCap()
        fullTicks[phase()] = (fullTicks[phase()] ?: 0) + if (listOf(Res.REGOLITH, Res.METAL).any { f.state.resources.getValue(it) >= cap - 1 }) 1 else 0
        val fb = fullBy.getOrPut(phase()) { HashMap() }
        for (r in Res.entries) if (f.state.resources.getValue(r) >= cap - 1) fb[r] = (fb[r] ?: 0) + 1
        val g = goals(f).firstOrNull()
        if (g == null || f.canAfford(g) || (g.research != null && game.research.getValue(g.research) < g.amount)) endMaterialsWait()
        if (g == null) return
        val reason = when {
            f.canAfford(g) -> return
            g.research != null && game.research.getValue(g.research) < g.amount -> "research (${g.research.label})"
            else -> "materials (" + g.resources.filter { (r, n) -> f.state.resources.getValue(r) < n }.keys.joinToString { it.label } + ")"
        }
        if (reason.startsWith("materials")) {
            if (materialsAloneNow == 0.0) materialsAlonePhase = phase()
            materialsAloneNow += 10
            val key = phase() + " " + reason.removePrefix("materials ")
            materialsAloneFor[key] = (materialsAloneFor[key] ?: 0.0) + 10
        }
        val b = blocked.getOrPut(phase()) { HashMap() }
        b[reason] = (b[reason] ?: 0.0) + 10
    }

    /** The resource most holding up a world's goals (by time to save up), or null. */
    private fun bottleneck(w: WorldEngine): Res? {
        var worst: Res? = null
        var worstTime = 0.0
        val rates = w.rates.perSecond
        for (g in goals(w)) for ((r, n) in g.resources) {
            val short = n - w.state.resources.getValue(r)
            if (short <= 0) continue
            val time = short / max(1e-3, rates[r] ?: 0.0)
            if (time > worstTime) {
                worstTime = time
                worst = r
            }
        }
        return worst
    }

    /** Make more of [r] on [w]: build or upgrade something that makes it (unlocking it first if need be). */
    private fun produce(w: WorldEngine, r: Res, depth: Int = 0): Boolean {
        if (depth > 2) return false
        val makers = w.def.buildings.map(MoonData::building).filter { (it.produces[r] ?: 0.0) > 0 && w.isUnlocked(it) }
        if (makers.isEmpty() && depth <= 1) w.def.buildings.firstOrNull { (MoonData.building(it).produces[r] ?: 0.0) > 0 }
            ?.let { if (unlockTowards(w, it)) return true }
        for (t in makers) {
            // Its inputs first, if they're short.
            for ((input, _) in t.consumes) {
                if (w.state.resources.getValue(input) < w.inputReserve() + 20 && (w.rates.perSecond[input] ?: 0.0) <= 0.05 &&
                    produce(w, input, depth + 1)) return true
            }
            if (growth(w, t.id, depth + 1)) return true
        }
        return false
    }

    /**
     * Pause refineries that use up something a goal is saving for (unless the goal's short of what they make too), and
     * start them again once it isn't: as a player saving up regolith switches the Smelters off.
     */
    private fun managePauses(w: WorldEngine) {
        // (Counting the next of whatever makes the material most holding things up: saving to build more of it.)
        val makers = bottleneck(w)?.let { r -> w.def.buildings.map(MoonData::building).filter { (it.produces[r] ?: 0.0) > 0 && w.isUnlocked(it) } }
        // One goal at a time: the first the base can't yet afford.
        val goal = goals(w).firstOrNull { g -> g.resources.any { (r, n) -> w.state.resources.getValue(r) < n } }
        val costs = listOfNotNull(goal) + makers.orEmpty().map { w.buildCost(it) }
        val short = costs.flatMap { g -> g.resources.filter { (r, n) -> w.state.resources.getValue(r) < n }.keys }.toSet()
        // Stuck (nothing new for a few hours) with the base badly short of power: what's well stocked and not needed now
        // is switched off, so the power goes where it's needed, as a player does who notices the base has gone dark and
        // nothing is moving (the bores and smelters filling full stores aren't what matters). Only then: a base that's a
        // little short, or still getting somewhere, builds more power instead, as it should.
        val dark = w.rates.powered < DARK && studyMinutes - lastProgress > STUCK_HOURS * 60
        for (p in w.state.buildings) {
            val t = MoonData.building(p.type)
            // (Never before there's a little of what it makes in store: upgrades need components, say.)
            val buffer = max(40.0, 0.05 * w.storageCap())
            val idle = dark && t.power < 0 && !t.isProject && t.produces.isNotEmpty() && t.produces.keys.none { it in short } &&
                t.produces.keys.all { w.state.resources.getValue(it) >= 4 * buffer }
            if (t.consumes.isEmpty()) {
                if (t.produces.isNotEmpty() && !t.isProject) p.paused = idle
                continue
            }
            p.paused = idle || t.consumes.keys.any { it in short } && t.produces.keys.none { it in short } &&
                t.produces.keys.all { w.state.resources.getValue(it) >= buffer }
            // And force on a refinery that makes what the goal is short of, so it uses its inputs below the usual reserve
            // (as a player does when the Assemblers sit idle for want of metal above the reserve).
            // (Not when what it uses up is short too: then the reserve is what lets that build up.)
            // (Or when what it makes has all but run out: components for upgrades, say.)
            p.forced = !p.paused && t.consumes.keys.none { it in short } &&
                t.produces.keys.any { it in short || w.state.resources.getValue(it) < buffer }
        }
    }

    /** One step for one world: research, its great project, keeping it running, growing it. */
    private fun worldStep(w: WorldEngine): Boolean {
        managePauses(w)
        val front = w === frontier()
        // A hot world that's overheating: cool it before anything else, rebuilding and repairs included (everything wears
        // out four times as fast while it's too hot, so they'd only be lost again).
        if (w.def.heat != null && (w.rates.speed < 0.999 || w.state.heat > 0.8 * w.heatBuffer())) {
            eager = true
            try {
                if (growth(w, "radiator") || unlockTowards(w, "radiator")) return true
            } finally {
                eager = false
            }
        }
        // A world that makes something the Relay Network needs (Mercury's silicon) ships it: its first Launch Pad comes
        // before more growth, or the whole game waits on it.
        if (w.shipCapacity() == 0 && relayImports(w) != null &&
            (tryBuild(w, "launch_pad", frontierSpend = true) || unlockTowards(w, "launch_pad"))) return true
        // Just unlocked something? Put one up (logistics buildings are placed when they're needed).
        for (t in w.def.techs) {
            val b = t.unlocksBuilding ?: continue
            if (b == w.def.capstone || b in setOf("transmitter", "receiver", "launch_pad", "defence", "cryo_vault", "radiator", "landing_pad",
                    "silicon_works", "drone_bay", "deep_bore", "ti_refinery", "brine_well")) continue
            if (t.id in w.state.techs && count(w, b) == 0) {
                // (The first of something new goes up as soon as it can, even with research the next goal will want.)
                eager = true
                try {
                    if (tryBuild(w, b)) return true
                } finally {
                    eager = false
                }
            }
        }
        // Research whatever's affordable, cheapest first (other worlds only with what's left over).
        for (t in w.def.techs.filter { w.techAvailable(it) }.sortedBy { w.techCost(it).amount }) {
            if (affordable(w, w.techCost(t), front) && act("tech ${t.id}") { w.research(t) }) return true
        }
        // The great project, stage by stage.
        if (front) {
            val type = MoonData.building(w.def.capstone)
            if (w.isUnlocked(type) && count(w, type.id) == 0 && tryBuild(w, type.id)) return true
            w.state.buildings.firstOrNull { it.type == type.id }?.let { if (tryUpgrade(w, it)) return true }
        }
        if (keepRunning(w)) return true
        // A drill-heavy player keeps adding Regolith Bores and upgrading them, ahead of everything but the next tech.
        if (profile.style == Style.DRILLS && w.allowed(MoonData.building("drill")) &&
            w.state.buildings.filter { it.type == "drill" }.sumOf { it.level } < 2 + w.state.techs.size * 0.8 && growth(w, "drill")) return true
        // Research Labs (everything goes faster with more research).
        val labTarget = when (profile.style) {
            Style.RUSH -> 0
            Style.LABS -> Int.MAX_VALUE
            else -> 1 + w.state.techs.size / 6
        }
        if (front && w.state.buildings.filter { it.type == "lab" }.sumOf { it.level } < labTarget && growth(w, "lab")) return true
        // Storage when a goal needs more room than there is.
        val needRoom = goals(w).flatMap { it.resources.values }.maxOrNull() ?: 0.0
        if (needRoom > w.storageCap() * 0.95) {
            if (growth(w, "storage")) return true
        }
        // A long wait for materials (longer than the research will take, and over ten minutes): more production now,
        // even with research the goal needs, as a sensible player would.
        if (front) goals(w).firstOrNull()?.let { g ->
            materialsWait(w, g)?.let { (r, s) ->
                // (Not while short of power: more machines would only make that worse.)
                if (s > max(LONG_MATERIALS_WAIT, researchWait(g)) && dayPowerSpare(w) >= 3 && w.rates.switchedOff == 0) {
                    investing = true
                    investTried[r] = (investTried[r] ?: 0) + 1
                    try {
                        if (produce(w, r)) {
                            investDone[r] = (investDone[r] ?: 0) + 1
                            return true
                        }
                    } finally {
                        investing = false
                    }
                }
            }
        }
        // More of whatever's holding things up, and otherwise steady growth: with spare research only.
        thrifty = true
        try {
            bottleneck(w)?.let { r -> if (produce(w, r)) return true }
            if (profile.style != Style.RUSH) {
                for (id in listOf("drill", "ice_miner", "smelter", "water_plant", "dredge")) {
                    if (count(w, id) < (if (id == "drill") 2 else 1) && growth(w, id)) return true
                }
            }
        } finally {
            thrifty = false
        }
        return false
    }

    // ---- between worlds ----

    private val order = Worlds.playable.map { it.id }.filter { it != "moon" }

    private fun nextWorld(): WorldDef? = order.map(Worlds::get).firstOrNull { !engine.founded(it.id) && !engine.inFlightTo(it.id) }
        ?.takeIf { engine.isOpen(it) || it.foundNeeds.all { n -> game.worlds.values.any { w -> w.def.capstone == n } } }

    /** Where the next colony rocket will launch from: the Moon until somewhere closer can do it. */
    private fun sourceFor(next: WorldDef): WorldEngine? {
        val pads = engine.worlds.filter { w -> w.allowed(MoonData.building("launch_pad")) && w.isUnlocked(MoonData.building("launch_pad")) }
        return pads.firstOrNull { w -> w.canAfford(Cost(null, 0.0, next.foundCost)) } ?: pads.firstOrNull { it.def.id == "moon" } ?: pads.firstOrNull()
    }

    private fun tryFound(): Boolean {
        val next = nextWorld() ?: return false
        if (!engine.isOpen(next)) return false
        val src = sourceFor(next) ?: return false
        if (src.shipCapacity() == 0 && tryBuild(src, "launch_pad", frontierSpend = true)) return true
        if (src.freeShips() <= 0) {
            game.routes.firstOrNull { it.from == src.def.id }?.let { engine.removeRoute(it); return true }
        }
        if (engine.foundProblem(next, src) == null) return act("colony rocket") { engine.found(next, src) }
        return false
    }

    /**
     * Rockets and beams: power beamed from Mercury to worlds short of it, and cargo routes to the
     * newest world for materials it's short of.
     */
    /** When each cargo route was set up, and when one to a world for a material was last stopped (study minutes). */
    private val routeStarted = HashMap<Int, Double>()
    private val routeStopped = HashMap<Pair<String, Res>, Double>()

    private fun logistics(): Boolean {
        val mercury = game.worlds["mercury"]?.let { engine.world("mercury") }
        // Power beams from Mercury.
        if (mercury != null && mercury.isUnlocked(MoonData.building("transmitter"))) {
            for (w in engine.worlds.filter { it.def.id != "mercury" && it.allowed(MoonData.building("receiver")) }) {
                if (!w.isUnlocked(MoonData.building("receiver"))) continue
                // (A trader beams whenever it could help, but not out of Mercury while Mercury is what it's building.)
                val keen = profile.style == Style.TRADE && mercury !== frontier()
                val short = keen || w.rates.switchedOff > 0 || dayPowerSpare(w) < 3 || w.batteryCap() < nightNeed(w)
                if (!short) continue
                val free = w.state.buildings.firstOrNull { rx -> MoonData.building(rx.type).receiver && game.beams.none { it.toWorld == w.def.id && it.receiverId == rx.id } }
                val tx = mercury.state.buildings.firstOrNull { t -> t.type == "transmitter" && game.beams.none { it.fromWorld == "mercury" && it.transmitterId == t.id } }
                if (free != null && tx != null) return act("beam") { engine.addBeam("mercury", tx, w.def.id, free) }
                if (free == null) {
                    // Upgrade a linked pair before building another.
                    val linked = game.beams.firstOrNull { it.toWorld == w.def.id }
                    if (linked != null) {
                        val rx = w.state.buildings.first { it.id == linked.receiverId }
                        val t = mercury.state.buildings.first { it.id == linked.transmitterId }
                        if (rx.level <= t.level && rx.level < 5 && tryUpgrade(w, rx, frontierSpend = w === frontier())) return true
                        if (t.level < rx.level && tryUpgrade(mercury, t, frontierSpend = mercury === frontier())) return true
                    }
                    if (tryBuild(w, "receiver", frontierSpend = w === frontier())) return true
                } else if (tryBuild(mercury, "transmitter", frontierSpend = mercury === frontier())) return true
            }
        }
        // Cargo routes to the newest world, and to the Moon for the relay it's launching (or launches next).
        val front = frontier()
        val targets = listOfNotNull(front, m.takeIf { it !== front && engine.projectOpen() && relayNext() != null })
        for (f in targets) for (g in goals(f)) for ((r, n) in g.resources) {
            if (f.state.resources.getValue(r) >= n) continue
            val ownRate = f.rates.perSecond[r] ?: 0.0
            if (profile.style != Style.TRADE && ownRate * 1800 >= n - f.state.resources.getValue(r)) continue // it'll make enough itself soon
            if (game.routes.any { it.to == f.def.id && it.resource == r }) continue
            // (Not straight back after stopping one: a player doesn't flip a route on and off.)
            if (studyMinutes - (routeStopped[f.def.id to r] ?: -1e9) < ROUTE_MIN_MINUTES) continue
            // (Never from a world that's short of it for its own goals: it would only be shipping away what it's saving.)
            val supplier = engine.worlds.filter { it !== f && it.state.resources.getValue(r) >= min(200.0, n) && !needsItself(it, r) }
                .maxByOrNull { it.state.resources.getValue(r) }
            if (supplier == null) {
                // Nobody has any: start making it on a world that can (platinum from the Moon's Deep Core Bore, say).
                val maker = engine.worlds.firstOrNull { o -> o !== f && o.def.buildings.any { (MoonData.building(it).produces[r] ?: 0.0) > 0 } &&
                    (o.rates.perSecond[r] ?: 0.0) <= 0.0 }
                if (maker != null && produce(maker, r)) return true
                continue
            }
            if (supplier.shipCapacity() == 0) {
                if (tryBuild(supplier, "launch_pad", frontierSpend = true) || unlockTowards(supplier, "launch_pad")) return true
                continue
            }
            if (supplier.freeShips() <= 0) {
                if (supplier.state.buildings.firstOrNull { it.type == "launch_pad" }?.let { tryUpgrade(supplier, it, frontierSpend = true) } == true) return true
                continue
            }
            if (supplier.state.resources.getValue(Res.FUEL) < engine.tripFuel(supplier.def.id, f.def.id)) {
                if (produce(supplier, Res.FUEL)) return true
                continue
            }
            if (act("cargo route") { engine.addRoute(supplier.def.id, f.def.id, r) }) {
                game.routes.lastOrNull()?.let { routeStarted[it.id] = studyMinutes }
                return true
            }
        }
        // Stop routes nobody needs any more (frees the rocket).
        for (route in game.routes.toList()) {
            val to = engine.world(route.to)
            val needed = goals(to).any { g -> (g.resources[route.resource] ?: 0.0) > to.state.resources.getValue(route.resource) }
            // (Nor once the world it comes from is short of it itself.)
            val robbing = needsItself(engine.world(route.from), route.resource)
            // (A route runs for an hour at least once it's set up.)
            if ((!needed || robbing) && route.t <= 0 && studyMinutes - (routeStarted[route.id] ?: -1e9) >= ROUTE_MIN_MINUTES) {
                engine.removeRoute(route)
                routeStopped[route.to to route.resource] = studyMinutes
                return true
            }
        }
        return false
    }

    /** Is [w] short of [r] for one of its own goals? */
    private fun needsItself(w: WorldEngine, r: Res) = goals(w).any { g -> (g.resources[r] ?: 0.0) > w.state.resources.getValue(r) }

    /** The relay being launched, or the one to start next (they go up in order: Tracker, Transfer, Weather). */
    private fun relayNext(): ProjectStage? = engine.activeStage() ?: engine.nextStage()

    /**
     * The next relay, once a player would save for it while building up the newest world: the world that makes its rare
     * material has finished its great project (so its subject is one the network share goes on).
     */
    private fun relayReady(): ProjectStage? {
        if (!engine.projectOpen() || game.projectActive) return null
        val st = engine.nextStage() ?: return null
        val maker = st.payload.keys.firstNotNullOfOrNull { Worlds.onlyMadeOn(it)?.id } ?: return st
        return st.takeIf { game.worlds[maker]?.capstoneDone == true }
    }

    /** The Olympus AI fully charged: fabricate whatever the newest world is shortest of (metal if nothing). */
    private fun fabricateStep(): Boolean {
        if (!engine.aiReady()) return false
        val f = frontier()
        val r = bottleneck(f)?.takeIf { it in GameEngine.FABRICATE_LOAD } ?: Res.METAL
        return act("fabricate") { engine.fabricate(f.def.id, r) }
    }

    /**
     * Once the Asteroid Tracker is up: send a rocket after any asteroid passing, from whichever world can reach it most
     * cheaply and still keep some fuel back for its cargo routes; and mine any a rocket is waiting at (three answers,
     * each right as often as this player gets things right).
     */
    private fun asteroidStep(): Boolean {
        engine.waitingRuns().firstOrNull()?.let { run ->
            val allRight = (0 until 3).all { rng.nextDouble() < profile.accuracy }
            if (act(if (allRight) "mine asteroids" else "asteroids escaped") { engine.mine(run.id, allRight); null }) return true
        }
        for (a in engine.asteroidsNow()) {
            val from = engine.worlds.filter { w -> engine.sendProblem(a, w) == null &&
                w.state.resources.getValue(Res.FUEL) >= engine.asteroidFuel(a, w.def.id) + 100 }
                .minByOrNull { engine.asteroidFuel(a, it.def.id) } ?: continue
            if (act("send rockets to asteroids") { engine.sendRocket(a, from) }) return true
        }
        return false
    }

    private fun relayStep(): Boolean {
        if (game.projectActive || !engine.projectOpen()) return false
        val stage = relayNext() ?: return false
        if (!m.canAfford(engine.stageCost(stage))) return false
        return act("relay network stages") { engine.startStage(stage) }
    }

    /** Network research on the finished worlds, cheapest first, from what isn't being saved for the newest world. */
    private fun systemStep(): Boolean {
        if (!engine.systemOpen() || profile.style == Style.NO_NETWORK) return false
        for (u in SystemUpgrade.all.sortedBy { engine.systemCost(it)?.amount ?: Double.MAX_VALUE }) {
            val cost = engine.systemCost(u) ?: continue
            if (spare(u.research, cost.amount, frontierSpend = false) && act("network research") { engine.buySystem(u) }) return true
        }
        return false
    }

    private fun decide() {
        // A player looks at the newest world (so that's where supply crates land).
        game.active = frontier().def.id
        recordWaiting()
        recordMade()
        repeat(16) {
            val f = frontier()
            val did = tryFound() || worldStep(f) || relayStep() || asteroidStep() || fabricateStep() ||
                engine.worlds.filter { it !== f }.any { worldStep(it) } || logistics() || systemStep()
            if (!did) return
        }
    }

    // ---- results ----

    private fun hours(minutes: Double?) = minutes?.let { "%.1f h".format(it / 60) } ?: "–"

    fun worldHours(id: String): Double? {
        val end = finished[id] ?: return null
        val start = founded[id] ?: return null
        return (end - start) / 60
    }

    fun totalHours() = studyMinutes / 60

    fun report(): String = buildString {
        val completion = engine.worlds.joinToString { "${it.def.name} ${(it.completion() * 100).toInt()}%" }
        val p = profile
        appendLine("### ${p.name}" + if (seed != 1) " (seed $seed)" else "")
        appendLine()
        appendLine("${p.cardsPerMinute} cards a minute, ${(p.accuracy * 100).toInt()}% right, ${p.sessionsPerDay} sessions of " +
            "${p.sessionMinutes} min a day.")
        appendLine()
        val hours = studyMinutes / 60
        appendLine("- Revision: ${"%.1f".format(hours)} h (${cardsAnswered} cards), " +
            "${"%.0f".format(hours * 60 / (p.sessionMinutes * p.sessionsPerDay))} days")
        appendLine()
        appendLine("| World | Founded at | Finished at | Took | Research saved up when founded | Spent while it was newest (B / S / P) | Short of power | Waiting for |")
        appendLine("|---|---|---|---|---|---|---|---|")
        for (id in Worlds.playable.map { it.id }) {
            val ph = spentInPhase[id]
            val tot = ph?.values?.sum() ?: 0.0
            val waits = blocked[id]
            val waitTot = waits?.values?.sum() ?: 0.0
            appendLine("| ${Worlds.get(id).name} | ${hours(founded[id])} | ${hours(finished[id])} | " +
                "${worldHours(id)?.let { "%.1f h".format(it) } ?: "–"} | " +
                "${bankedAt[id]?.let { b -> Research.entries.joinToString(" / ") { b.getValue(it).toInt().toString() } } ?: "–"} | " +
                (ph?.let { Research.entries.joinToString(" / ") { r -> "%.0f%%".format(100 * it.getValue(r) / max(1.0, tot)) } } ?: "–") + " | " +
                "${"%.0f".format(100 * (offSeconds[id] ?: 0.0) / max(1.0, worldSeconds[id] ?: 0.0))}%" +
                (if (id == "mercury") ", overheated ${"%.0f".format(100 * (hotSeconds[id] ?: 0.0) / max(1.0, worldSeconds[id] ?: 0.0))}%" else "") + " | " +
                (waits?.entries?.sortedByDescending { it.value }?.take(2)?.joinToString { "${it.key} ${"%.0f".format(100 * it.value / max(1.0, waitTot))}%" } ?: "–") + " |")
        }
        val marsDone = finished["mars"]
        appendLine("| Relay Network | ${hours(marsDone)} | ${hours(doneMinute)} | " +
            "${if (doneMinute != null && marsDone != null) "%.1f h".format((doneMinute!! - marsDone) / 60) else "–"} | – | " +
            (spentInPhase["relay"]?.let { ph -> val tot = ph.values.sum(); Research.entries.joinToString(" / ") { r -> "%.0f%%".format(100 * ph.getValue(r) / max(1.0, tot)) } } ?: "–") +
            " | Mass Driver waiting ${"%.0f".format(100 * launchWaitSeconds / max(1.0, launchSeconds))}%" +
            launchShort.entries.sortedByDescending { it.value }.joinToString(prefix = " (", postfix = ")") {
                "${it.key.label} ${"%.0f".format(100 * it.value / max(1.0, launchSeconds))}%" } + " | – |")
        appendLine()
        if (doneMinute == null && engine.projectOpen()) {
            val st = relayNext()
            appendLine("- Relay stuck: ${game.stagesDone("relay")} of ${MoonData.project("relay").stages.size} up, next ${st?.name}, " +
                "under way ${game.projectActive} (launch ${game.projectLaunches}); ${engine.launchProblem() ?: "no launch problem"}")
            appendLine("- Routes: " + game.routes.joinToString { "${it.from}→${it.to} ${it.resource.label} (${engine.routeProblem(it) ?: "flying"})" }.ifEmpty { "none" })
            for (w in engine.worlds) appendLine("  - ${w.def.name}: " + Res.entries.joinToString { "${it.label} ${w.state.resources.getValue(it).toInt()}" } +
                "; pads ${w.shipCapacity()} (free ${w.freeShips()}), store ${w.storageCap().toInt()}, " +
                "silicon works ${w.state.buildings.count { it.type == "silicon_works" }}, sabatier ${w.state.buildings.count { it.type == "sabatier" }}, " +
                "crackers ${w.state.buildings.count { it.type == "carbon_cracker" }}")
        }
        appendLine("- Research spent overall: " + spent.entries.joinToString { "${it.key.label} ${it.value.toInt()}" } +
            " (" + spent.values.sum().let { tot -> spent.entries.joinToString(" / ") { "%.0f%%".format(100 * it.value / max(1.0, tot)) } } + ")")
        appendLine("- Network research: " + SystemUpgrade.all.joinToString { "${it.name} ${engine.upgradeLevel(it)}" })
        appendLine("- Worlds complete at the end: $completion")
        game.worlds["venus"]?.let { appendLine("- Venus: sinking ${"%.0f".format(100 * sinkShare())}% of the time") }
        appendLine("- Materials: " + Worlds.playable.joinToString { w -> "${w.name} short ${"%.0f".format(100 * materialsShort(w.id))}%, " +
            "storage full ${"%.0f".format(100 * storageFull(w.id))}%" })
        endMaterialsWait()
        val hourly = perHour().dropLast(1)
        appendLine("- Pacing: first building after ${"%.1f".format(firstBuildMinutes() ?: -1.0)} min; " +
            "${"%.1f".format(hourly.average())} new things an hour; three empty hours in a row ${hourly.windowed(3).count { w -> w.all { it == 0 } }} " +
            "times, four ${hourly.windowed(4).count { w -> w.all { it == 0 } }}")
        appendLine("- What stops a purchase (of the things on the newest world not yet affordable: short of research / short of " +
            "materials; and those short of materials alone, median minutes of production away): " +
            Worlds.playable.filter { shop.containsKey(it.id) }.joinToString { w ->
                val (r, m) = shopShares(w.id)
                val gaps = shopGap[w.id]?.sorted()
                "${w.name} ${"%.0f".format(100 * r)}% / ${"%.0f".format(100 * m)}%, " +
                    "${"%.0f".format(gaps?.let { if (it.isEmpty()) 0.0 else it[it.size / 2] } ?: 0.0)} min"
            })
        appendLine("- What stops a purchase, early (first 20 h) and late in each world (research / materials): " +
            shop.keys.filter { it.contains(' ') }.sorted().joinToString { k ->
                val (r, m) = shopShares(k)
                "$k ${"%.0f".format(100 * r)}% / ${"%.0f".format(100 * m)}%"
            } + "; materials short most: " + shopShortOf.entries.joinToString("; ") { (ph, m) ->
                val tot = m.values.sum().coerceAtLeast(1)
                "$ph " + m.entries.sortedByDescending { it.value }.take(4).joinToString(" ") { "${it.key.label} ${"%.0f".format(100.0 * it.value / tot)}%" }
            })
        appendLine("- Effort (share of each world's research: progress / materials / energy / its challenge / logistics; " +
            "then minutes of production for purchases' materials per minute of revision for their research): " +
            effort.keys.filter { it != "done" }.joinToString("; ") { id ->
                val s = effortShares(id)
                fun pc(k: String) = "%.0f".format(100 * (s[k] ?: 0.0))
                "$id ${pc("progress")} / ${pc("materials")} / ${pc("energy")} / ${pc("challenge")} / ${pc("logistics")}%, " +
                    "${"%.2f".format(effortRatio(id))}×"
            })
        appendLine("- What materials cost (minutes of revision invested in making 100): " + made.keys.filter { it != "done" }.joinToString("; ") { id ->
            "$id " + materialCost(id).entries.sortedByDescending { it.value }.joinToString(" ") { "${it.key.label} ${"%.1f".format(it.value)}" }
        })
        appendLine("- Stalls (no progress for $STALL_HOURS h or more): " + (if (stalls.isEmpty()) "none" else
            stalls.joinToString { (p, at, h) -> "$p at ${"%.0f".format(at)} h for ${if (h > 0) "%.0f h".format(h) else "the rest of the run"}" }))
        appendLine("- Storage (full, and things to buy that need more than it holds): " +
            Worlds.playable.filter { shop.containsKey(it.id) }.joinToString { w ->
                val c = shop.getValue(w.id)
                val stuck = (c[1] + c[2] + c[3]).coerceAtLeast(1)
                val ticks = (matTicks[w.id] ?: 1).coerceAtLeast(1)
                "${w.name} full ${"%.0f".format(100 * storageFull(w.id))}% (" +
                    (fullBy[w.id] ?: emptyMap()).entries.sortedByDescending { it.value }.take(4)
                        .joinToString(" ") { "${it.key.label} ${"%.0f".format(100.0 * it.value / ticks)}%" } +
                    "), too big ${"%.0f".format(100.0 * (shopTooBig[w.id] ?: 0) / stuck)}%"
            })
        appendLine("- Waits for materials alone were for: " + materialsAloneFor.entries.sortedByDescending { it.value }.take(8)
            .joinToString { "${it.key} ${"%.0f".format(it.value / 60)} min" } +
            "; production bought to cut a long wait (tried / done): " + investTried.entries.joinToString { "${it.key.label} ${it.value} / ${investDone[it.key] ?: 0}" })
        appendLine("- Research by world (what it went on, biggest first): " + spentOnInPhase.entries.joinToString("; ") { (ph, m) ->
            val tot = m.values.sum().coerceAtLeast(1.0)
            "$ph " + m.entries.sortedByDescending { it.value }.take(6).joinToString { "${it.key} ${"%.0f".format(100 * it.value / tot)}%" }
        })
        appendLine("- Waiting for materials alone (the research in hand): share of the time; each wait median / 90% / longest: " +
            Worlds.playable.filter { matTicks.containsKey(it.id) }.joinToString { w ->
                "${w.name} ${"%.0f".format(100 * materialsAloneShare(w.id))}%; " +
                    "${"%.0f".format(materialsWaitQuantile(w.id, 0.5))} / ${"%.0f".format(materialsWaitQuantile(w.id, 0.9))} / " +
                    "${"%.0f".format(longestMaterialsWait(w.id))} min"
            })
        appendLine("- Relays started at: " + events.filter { it.what == "relay network stages" }.joinToString { "%.1f h".format(it.studyMinutes / 60) } +
            "; asteroids spotted ${game.asteroidsSpotted}, mined ${game.asteroidsMined}, escaped ${game.asteroidsEscaped}")
        appendLine("- Buildings lost (worn down and collapsed): " + game.worlds.entries.joinToString { "${Worlds.get(it.key).name} ${it.value.lost}" } +
            "; hand repairs: $repairs")
        for (w in engine.worlds) {
            appendLine("- ${w.def.name}: " + w.state.buildings.groupBy { it.type }.entries.joinToString { (t, l) ->
                "${l.size} ${MoonData.building(t).name} (lv ${l.joinToString("/") { it.level.toString() }})" } +
                ", ${w.state.drones.size} drones, radius ${w.state.radius}")
        }
        appendLine()
        appendLine("Research spent on (Bits / Sparks / Proofs):")
        appendLine()
        for ((k, v) in spentOn.entries.groupBy({ it.key.substringBefore(' ').let { w -> if (w == "build" || w == "upgrade") it.key else w } }, { it.value })
            .mapValues { (_, l) -> Research.entries.associateWith { r -> l.sumOf { it.getValue(r) } } }
            .entries.sortedByDescending { e -> e.value.values.sum() }.take(25)) {
            appendLine("- $k: " + Research.entries.joinToString(" / ") { v.getValue(it).toInt().toString() })
        }
        appendLine()
        appendLine("New things per hour of revision: " + perHour().joinToString())
        appendLine()
    }

    /** Things gained (research, builds, upgrades, drones) in each hour of revision. */
    fun perHour(): List<Int> = (0..(studyMinutes / 60).toInt()).map { h -> events.count { (it.studyMinutes / 60).toInt() == h } }

    fun firstBuildMinutes() = events.firstOrNull { it.what.startsWith("build") }?.studyMinutes

    fun spentShares(): Map<Research, Double> {
        val tot = spent.values.sum()
        return spent.mapValues { it.value / max(1.0, tot) }
    }

    fun lostTotal() = game.worlds.values.sumOf { it.lost }

    fun offShare(id: String) = (offSeconds[id] ?: 0.0) / max(1.0, worldSeconds[id] ?: 0.0)
    fun hotShare(id: String) = (hotSeconds[id] ?: 0.0) / max(1.0, worldSeconds[id] ?: 0.0)
    fun sinkShare() = sinkSeconds / max(1.0, worldSeconds["venus"] ?: 0.0)

    /** While [id] was the newest world: the share of research spent in subjects other than its own. */
    fun otherShare(id: String): Double {
        val own = Worlds.get(id).subjects.singleOrNull() ?: return 0.0
        val ph = spentInPhase[id] ?: return 0.0
        return 1 - ph.getValue(own) / max(1.0, ph.values.sum())
    }

    init {
        bankedAt["moon"] = game.research.toMap()
    }

    companion object {
        /** Seconds of waiting for materials that's worth more production even at the goal's expense. */
        const val LONG_MATERIALS_WAIT = 600.0
        /** What upgrades take besides the usual: components, then a rare material. */
        val PARTS = setOf(Res.COMPONENTS, Res.TITANIUM, Res.LITHIUM, Res.PLATINUM)
        /** Hours of revision with no progress (no tech, great project stage, relay stage or new world) that count as stuck. */
        const val STALL_HOURS = 10.0
        /** Hours stuck after which the run gives up. */
        const val GIVE_UP_HOURS = 30.0

        /** Seconds of play the game is run forward at a time (the game itself runs every frame; this is plenty for balance). */
        val TICK_SECONDS = System.getenv("SIM_TICK")?.toIntOrNull() ?: 2

        /** Revise the real cards with the real scheduler (the default; SIM_REAL_CARDS=0 for the old fixed mix). */
        val REAL_CARDS = System.getenv("SIM_REAL_CARDS") != "0"
        /** How short of power (the share supplied) a base gets before the player switches off what's well stocked (DARK to try others). */
        val DARK = System.getenv("DARK")?.toDoubleOrNull() ?: 0.5
        /** How long with nothing new before the player looks for what's holding the base up (switching off for power). */
        const val STUCK_HOURS = 4.0

        val REAL_PACKS by lazy { com.scrollrevise.app.data.CardLearner.realPacks() }
        /** Each research subject's packs' subject name. */
        val SUBJECT_OF by lazy {
            Research.entries.associateWith { r -> REAL_PACKS.map { it.subject }.distinct().firstOrNull { Research.forSubject(it) == r } }
        }
        /** SIM_PROGRESS=1: print each player's progress every 20 hours of revision (to see which runs are slow). */
        private val PROGRESS = System.getenv("SIM_PROGRESS") != null
        /** How often the simulated player looks things over and decides what to do, in seconds of play. */
        const val DECIDE_SECONDS = 10

        /** A cargo route runs at least this long once set up, and isn't set up again this soon after it's stopped. */
        const val ROUTE_MIN_MINUTES = 60.0

        val PROFILES = listOf(
            Profile("Main: revises what the next thing needs, about a third of it for the network", needsDriven = true),
            Profile("Keen: quick and accurate", cardsPerMinute = 1.6, accuracy = 0.9, needsDriven = true),
            Profile("Finding it hard", cardsPerMinute = 1.0, accuracy = 0.6, needsDriven = true),
            Profile("All three subjects evenly, whatever the game needs"),
            // Different ways of playing the building side: none should be far better than the rest.
            Profile("Spams cheap buildings, never upgrades", needsDriven = true, style = Style.SPAM),
            Profile("Only upgrades, never builds a second", needsDriven = true, style = Style.UPGRADE),
            Profile("Rushes the great projects", needsDriven = true, style = Style.RUSH),
            Profile("Research Labs first", needsDriven = true, style = Style.LABS),
            Profile("Trades between worlds whenever it could help", needsDriven = true, style = Style.TRADE),
            Profile("Never repairs", needsDriven = true, style = Style.NEGLECT),
            Profile("Ignores network research", needsDriven = true, style = Style.NO_NETWORK),
            Profile("Half its revision on network research", needsDriven = true, networkShare = 0.5),
            Profile("Puts a lot into drills", needsDriven = true, style = Style.DRILLS),
        )
    }
}
