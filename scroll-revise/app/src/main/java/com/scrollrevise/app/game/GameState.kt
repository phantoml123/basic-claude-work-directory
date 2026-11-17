package com.scrollrevise.app.game

import org.json.JSONArray
import org.json.JSONObject

/**
 * One building on a world's grid. (x, y) is its corner tile (lowest x and y) with the lander at (0, 0);
 * a [rotated] building swaps its width and height.
 */
data class Placed(
    val id: Int, val type: String, val x: Int, val y: Int, var level: Int = 1, val rotated: Boolean = false,
    /** Gets power before everything else when there isn't enough to go round. */
    var priority: Boolean = false,
    /** Seconds until a building knocked out by a meteor is working again (0 = fine). */
    var damaged: Double = 0.0,
    /** How sound it is, 0..1: it wears down until you repair it (or a Maintenance Hub does); at 0 it collapses. */
    var condition: Double = 1.0,
    /** The specialisations picked at levels 3 and 6 (see [Specs]). */
    val specs: MutableList<String> = mutableListOf(),
) {
    val w get() = if (rotated) MoonData.building(type).h else MoonData.building(type).w
    val h get() = if (rotated) MoonData.building(type).w else MoonData.building(type).h
    fun covers(tx: Int, ty: Int) = tx in x until x + w && ty in y until y + h
    fun tiles(): List<Pair<Int, Int>> = (x until x + w).flatMap { tx -> (y until y + h).map { ty -> tx to ty } }
    /** The middle of the footprint, in tiles. */
    val centreX get() = x + (w - 1) / 2.0
    val centreY get() = y + (h - 1) / 2.0
}

/**
 * A cargo drone. It lives on a Drone Bay ([bayId]) and, when given a [target] site, keeps flying
 * there and back; [t] is how far through the current round trip it is, in seconds.
 */
data class Drone(
    val id: Int, val bayId: Int, var target: String? = null, var t: Double = 0.0,
    /** Seconds of repairs left after being caught out in a dust storm (0 = fine). */
    var hurt: Double = 0.0,
    /** Where it was working before it was called home (so it can be sent back out). */
    var home: String? = null,
)

/**
 * A cargo route: a rocket from [from]'s Launch Pad keeps carrying [resource] to [to] and coming back.
 * [t] is seconds into the round trip (0 = waiting to load), [carrying] what's on board.
 */
data class Route(
    val id: Int, val from: String, val to: String, val resource: Res, var t: Double = 0.0, var carrying: Double = 0.0,
    /** Go by way of the Transfer Relay when the Sun's in the way (your choice; it costs more). */
    var viaRelay: Boolean = false,
    /** The trip under way is going by way of the Transfer Relay. */
    var relayTrip: Boolean = false,
)

/** A power beam from a Transmitter on one world to a Receiver on another. */
data class Beam(
    val id: Int, val fromWorld: String, val transmitterId: Int, val toWorld: String, val receiverId: Int,
    /** Bounce it off the Transfer Relay when the Sun's in the way (your choice; less arrives). */
    var viaRelay: Boolean = false,
)

/** A colony rocket on its way to found a base on [to]. */
data class Flight(val id: Int, val from: String, val to: String, var secondsLeft: Double, val cargo: Map<Res, Double>)

/**
 * A comet the Comet Watch has spotted. It can be caught from [appears] until [leaves] (game time); [ring] is
 * how far out it passes, in the same steps as the worlds (0 = Mercury's orbit, 2 = the Earth's), and [angle]
 * where round the Sun. A catch brings back [ice] and [carbon].
 */
/** The three kinds of asteroid: its three questions are in its subject, and it holds that subject's epic material. */
enum class AsteroidKind(val label: String, val research: Research) {
    MATHSTEROID("Mathsteroid", Research.PROOFS),
    PHYSICOID("Physicoid", Research.SPARKS),
    COMPUTOID("Computoid", Research.BITS);

    val epic: Res get() = research.epic
}

/**
 * An asteroid the Asteroid Tracker has spotted, passing through between [appears] and [leaves] (at [ring], out from the
 * Sun). Its [kind] is only known once a rocket gets there (or with the Tracker upgraded). [size] scales what's inside.
 */
data class Asteroid(
    val id: Int, val name: String, val appears: Double, val leaves: Double, val ring: Double, val angle: Double,
    val kind: AsteroidKind, val size: Double, var claimed: Boolean = false,
)

/** Where a mining rocket is: flying out, waiting at the asteroid for you to mine it, or on its way home. */
enum class RunState { OUT, WAITING, HOME }

/**
 * A rocket from [from] out to mine an asteroid: [t] seconds into the [travel]-second flight out, then waiting there until
 * it's mined (three right answers) or escapes, then [travel] seconds home.
 */
data class AsteroidRun(
    val id: Int, val asteroidId: Int, val name: String, val kind: AsteroidKind, val size: Double, val from: String,
    val travel: Double, var t: Double = 0.0, var state: RunState = RunState.OUT,
)

/** Everything on one world. */
class WorldState(val id: String) {
    val resources = Res.entries.associateWith { 0.0 }.toMutableMap()
    val buildings = mutableListOf<Placed>()
    val drones = mutableListOf<Drone>()
    val techs = mutableSetOf<String>()
    /** How much has been taken from sites that can run out. */
    val mined = mutableMapOf<String, Double>()
    var gridSize = MoonData.START_GRID
    var battery = 0.0
    /** Seconds into the world's day. */
    var dayTime = 0.0
    /** Seconds the great project has run since its last stage (the Mars Data Core has to compile). */
    var projectCompute = 0.0
    /** This world's great project is finished. */
    var capstoneDone = false
    /** Mercury: heat the base has soaked up. */
    var heat = 0.0
    /** Venus: how far the city has sunk for lack of lift, 0 (up in the mild air) to 1 (deep in the heat and acid). */
    var sink = 0.0
    /** Seconds this world has been running (storms and meteor showers keep time by it). */
    var age = 0.0
    /** Ceres: the meteors' dice, and how many rocks have hit or been shot down (the 3D view shows each). */
    var rng = 0x2545F4914F6CDD1DL
    var hits = 0
    var stopped = 0
    /** Buildings that wore down to nothing and collapsed. */
    var lost = 0
    /** Mars: you've asked for the Solar Arrays to be folded away (for a dust storm). */
    var foldArrays = false
    /** How far folded they are, 0 (open) to 1 (folded flat): it takes [GameEngine.FOLD_SECONDS] either way. */
    var fold = 0.0
    /** A storm was blowing last tick (so the front's arrival can be spotted). */
    var stormBlowing = false

    val def get() = Worlds.get(id)

    fun toJson(): JSONObject {
        fun <E : Enum<E>> map(m: Map<E, Double>) = JSONObject().apply { m.forEach { (k, v) -> put(k.name, v) } }
        return JSONObject()
            .put("resources", map(resources))
            .put("buildings", JSONArray().apply {
                buildings.forEach {
                    put(JSONObject().put("id", it.id).put("type", it.type).put("x", it.x).put("y", it.y).put("level", it.level)
                        .put("rot", it.rotated).put("pri", it.priority).put("dmg", it.damaged).put("cond", it.condition)
                        .put("specs", JSONArray(it.specs)))
                }
            })
            .put("drones", JSONArray().apply {
                drones.forEach {
                    put(JSONObject().put("id", it.id).put("bay", it.bayId).put("target", it.target ?: "").put("t", it.t)
                        .put("hurt", it.hurt).put("home", it.home ?: ""))
                }
            })
            .put("techs", JSONArray(techs.toList()))
            .put("mined", JSONObject().apply { mined.forEach { (k, v) -> put(k, v) } })
            .put("grid", gridSize)
            .put("battery", battery)
            .put("dayTime", dayTime)
            .put("compute", projectCompute)
            .put("done", capstoneDone)
            .put("heat", heat)
            .put("sink", sink)
            .put("age", age)
            .put("rng", rng)
            .put("hits", hits)
            .put("stopped", stopped)
            .put("lost", lost)
            .put("foldArrays", foldArrays)
            .put("fold", fold)
            .put("storm", stormBlowing)
    }

    companion object {
        fun fromJson(id: String, o: JSONObject): WorldState = WorldState(id).apply {
            o.optJSONObject("resources")?.let { m -> Res.entries.forEach { if (m.has(it.name)) resources[it] = m.getDouble(it.name) } }
            val b = o.optJSONArray("buildings") ?: JSONArray()
            for (i in 0 until b.length()) {
                val p = b.getJSONObject(i)
                val type = p.getString("type")
                if (MoonData.buildings.none { it.id == type }) continue
                buildings += Placed(p.getInt("id"), type, p.getInt("x"), p.getInt("y"), p.getInt("level"), p.optBoolean("rot"),
                    p.optBoolean("pri"), p.optDouble("dmg", 0.0), p.optDouble("cond", 1.0),
                    p.optJSONArray("specs")?.let { a -> MutableList(a.length()) { a.getString(it) } } ?: mutableListOf())
            }
            val d = o.optJSONArray("drones") ?: JSONArray()
            for (i in 0 until d.length()) {
                val p = d.getJSONObject(i)
                drones += Drone(p.getInt("id"), p.getInt("bay"), p.optString("target").ifEmpty { null }, p.optDouble("t", 0.0),
                    p.optDouble("hurt", 0.0), p.optString("home").ifEmpty { null })
            }
            val t = o.optJSONArray("techs") ?: JSONArray()
            for (i in 0 until t.length()) techs += t.getString(i)
            o.optJSONObject("mined")?.let { m -> m.keys().forEach { mined[it] = m.getDouble(it) } }
            gridSize = o.optInt("grid", MoonData.START_GRID)
            battery = o.optDouble("battery", 0.0)
            dayTime = o.optDouble("dayTime", 0.0)
            projectCompute = o.optDouble("compute", 0.0)
            capstoneDone = o.optBoolean("done", o.optBoolean("complete", false))
            heat = o.optDouble("heat", 0.0)
            sink = o.optDouble("sink", 0.0)
            age = o.optDouble("age", 0.0)
            rng = o.optLong("rng", rng)
            hits = o.optInt("hits", 0)
            stopped = o.optInt("stopped", 0)
            lost = o.optInt("lost", 0)
            foldArrays = o.optBoolean("foldArrays", false)
            fold = o.optDouble("fold", 0.0)
            stormBlowing = o.optBoolean("storm", false)
            drones.removeAll { dr -> buildings.none { it.id == dr.bayId } }
        }

        /** A new base: a lander and the world's starting supplies. */
        fun founded(id: String, nextId: () -> Int): WorldState = WorldState(id).apply {
            buildings += Placed(nextId(), "lander", 0, 0)
            def.startResources.forEach { (r, n) -> resources[r] = n }
            dayTime = def.light.cycleSeconds * 0.15
        }
    }
}

/** Everything about your game that gets saved: shared research, every world, and what links them. */
class GameState {
    val research = Research.entries.associateWith { 0.0 }.toMutableMap()
    /** Total research ever earned per currency (for stats). */
    val earned = Research.entries.associateWith { 0.0 }.toMutableMap()
    /** The worlds with a base, in the order they were founded. */
    val worlds = LinkedHashMap<String, WorldState>()
    /** The world on screen (and where supply crates land). */
    var active = "moon"
    val routes = mutableListOf<Route>()
    val beams = mutableListOf<Beam>()
    val flights = mutableListOf<Flight>()
    /** Wall-clock time (ms) until which production is boosted. */
    var overclockUntil = 0L
    var correctSinceCrate = 0
    var nextId = 1
    var savedAt = 0L
    /** The Olympus Data Core's charge (Mars's spare power): full, its AI can fabricate one load of a material. */
    var aiCharge = 0.0
    /** Facts that have already paid their first-read reward. */
    val rewardedFacts = mutableSetOf<String>()
    /** Solar System upgrades: id to level. */
    val upgrades = mutableMapOf<String, Int>()
    /** What you're saving up for (see [Wishlist]). */
    val wishes = mutableListOf<Wish>()
    /** System project stages that are finished (by stage id), the one being launched now (paid for), and its launches so far. */
    val stagesBuilt = mutableSetOf<String>()
    var activeStage: String? = null
    val projectActive get() = activeStage != null
    var projectLaunches = 0
    var launchTimer = 0.0
    /** Relays upgraded with their epic material (by stage id). */
    val relayUpgrades = mutableSetOf<String>()
    /** Every launch ever (the 3D view watches this to show each one). */
    var launchesTotal = 0
    /** Seconds the Solar System has been running: the planets' orbits, and so the transfer windows, follow it. */
    var time = 0.0
    /** Asteroids the Asteroid Tracker has spotted (passing now), and rockets out mining them. */
    val asteroids = mutableListOf<Asteroid>()
    val asteroidRuns = mutableListOf<AsteroidRun>()
    /** When the Tracker spots the next one (game time; below 0 until it's up); how many it has spotted, mined and lost. */
    var nextAsteroidAt = -1.0
    var asteroidsSpotted = 0
    var asteroidsMined = 0
    var asteroidsEscaped = 0

    /** Recent multiple choice answers, right or wrong (newest last), for spotting guessing. */
    val recentChoices = mutableListOf<Boolean>()

    fun stagesDone(id: String) = MoonData.systemProjects.firstOrNull { it.id == id }?.stages?.count { it.id in stagesBuilt } ?: 0

    /** Is the relay with this job up? */
    fun hasRelay(job: RelayJob) = MoonData.project("relay").stages.any { it.job == job && it.id in stagesBuilt }

    /** Everything in this version is finished (every system project, and Mars's great project): free play from here. */
    val systemComplete get() = MoonData.systemProjects.filter { !it.comingSoon }.all { stagesDone(it.id) >= it.stages.size } &&
        worlds["mars"]?.capstoneDone == true
    val moon get() = worlds.getValue("moon")
    fun newId() = nextId++

    /**
     * A save from when the Relay Network was seven satellites in a set order: the Venus, Mars and Mercury relays
     * (the 2nd, 4th and 6th) became the Transfer, Weather and Comet relays. One of the others half-launched is
     * refunded (its research comes back).
     */
    internal fun oldRelays(done: Int, active: Boolean) {
        val now = mapOf(1 to "transfer_relay", 3 to "weather_relay", 5 to "asteroid_tracker")
        for (i in 0 until done) now[i]?.let { stagesBuilt += it }
        if (!active) return
        val id = now[done]
        if (id != null && id !in stagesBuilt) {
            activeStage = id
            projectLaunches = projectLaunches.coerceAtMost(MoonData.project("relay").stages.first { it.id == id }.launches - 1)
        } else {
            val refund = mapOf(0 to (Research.BITS to 700.0), 2 to (Research.SPARKS to 800.0), 4 to (Research.PROOFS to 840.0),
                6 to (Research.BITS to 900.0))
            refund[done]?.let { (r, n) -> research[r] = research.getValue(r) + n }
            projectLaunches = 0
        }
    }

    companion object {
        const val VERSION = 3
        /** A little research of each kind to start with, so you can unlock and build something straight away. */
        const val START_RESEARCH = 30.0

        fun newGame(): GameState = GameState().apply {
            worlds["moon"] = WorldState.founded("moon", ::newId)
            Research.entries.forEach { research[it] = START_RESEARCH }
        }

        fun fromJson(text: String): GameState {
            val o = JSONObject(text)
            return GameState().apply {
                fun readMap(key: String, into: MutableMap<Research, Double>) {
                    val m = o.optJSONObject(key) ?: return
                    for (e in Research.entries) if (m.has(e.name)) into[e] = m.getDouble(e.name)
                }
                readMap("research", research)
                readMap("earned", earned)
                val ws = o.optJSONObject("worlds")
                if (ws == null) {
                    // A save from before there were other worlds: it's all the Moon.
                    worlds["moon"] = WorldState.fromJson("moon", o)
                } else {
                    // In the order they were founded.
                    val order = o.optJSONArray("order")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
                    for (id in (order + Worlds.all.map { it.id }).distinct()) {
                        if (Worlds.all.none { it.id == id }) continue
                        ws.optJSONObject(id)?.let { worlds[id] = WorldState.fromJson(id, it) }
                    }
                }
                if ("moon" !in worlds) worlds["moon"] = WorldState.founded("moon") { nextId++ }
                active = o.optString("active", "moon").takeIf { it in worlds } ?: "moon"
                o.optJSONArray("routes")?.let { a ->
                    for (i in 0 until a.length()) {
                        val r = a.getJSONObject(i)
                        routes += Route(r.getInt("id"), r.getString("from"), r.getString("to"), Res.valueOf(r.getString("res")),
                            r.optDouble("t"), r.optDouble("carrying"), r.optBoolean("viaRelay"), r.optBoolean("relayTrip"))
                    }
                }
                o.optJSONArray("beams")?.let { a ->
                    for (i in 0 until a.length()) {
                        val b = a.getJSONObject(i)
                        beams += Beam(b.getInt("id"), b.getString("from"), b.getInt("tx"), b.getString("to"), b.getInt("rx"),
                            b.optBoolean("viaRelay"))
                    }
                }
                o.optJSONArray("flights")?.let { a ->
                    for (i in 0 until a.length()) {
                        val f = a.getJSONObject(i)
                        val cargo = f.optJSONObject("cargo")?.let { m -> Res.entries.filter { m.has(it.name) }.associateWith { m.getDouble(it.name) } }
                        flights += Flight(f.getInt("id"), f.getString("from"), f.getString("to"), f.getDouble("left"), cargo ?: emptyMap())
                    }
                }
                overclockUntil = o.optLong("overclockUntil", 0L)
                correctSinceCrate = o.optInt("correctSinceCrate", 0)
                val maxId = worlds.values.flatMap { w -> w.buildings.map { it.id } + w.drones.map { it.id } }.maxOrNull() ?: 0
                nextId = maxOf(o.optInt("nextId", 1), maxId + 1)
                savedAt = o.optLong("savedAt", 0L)
                aiCharge = o.optDouble("aiCharge", 0.0)
                // (The Comet Watch became the Asteroid Tracker.)
                fun renamed(id: String) = if (id == "comet_watch") "asteroid_tracker" else id
                o.optJSONArray("built")?.let { a -> for (i in 0 until a.length()) stagesBuilt += renamed(a.getString(i)) }
                o.optJSONArray("relayUpgrades")?.let { a -> for (i in 0 until a.length()) relayUpgrades += a.getString(i) }
                activeStage = o.optString("activeStage").ifEmpty { null }?.let(::renamed)
                projectLaunches = o.optInt("projectLaunches", 0)
                o.optJSONObject("projects")?.let { m -> if (!o.has("built")) oldRelays(m.optInt("relay", 0), o.optBoolean("projectActive")) }
                o.optJSONArray("asteroids")?.let { a ->
                    for (i in 0 until a.length()) {
                        val c = a.getJSONObject(i)
                        asteroids += Asteroid(c.getInt("id"), c.getString("name"), c.getDouble("appears"), c.getDouble("leaves"),
                            c.getDouble("ring"), c.getDouble("angle"), AsteroidKind.valueOf(c.getString("kind")), c.getDouble("size"),
                            c.optBoolean("claimed"))
                    }
                }
                o.optJSONArray("asteroidRuns")?.let { a ->
                    for (i in 0 until a.length()) {
                        val c = a.getJSONObject(i)
                        asteroidRuns += AsteroidRun(c.getInt("id"), c.getInt("asteroid"), c.getString("name"),
                            AsteroidKind.valueOf(c.getString("kind")), c.getDouble("size"), c.getString("from"), c.getDouble("travel"),
                            c.getDouble("t"), RunState.valueOf(c.getString("state")))
                    }
                }
                // (A save from the comet days: the Tracker starts spotting asteroids from now.)
                nextAsteroidAt = o.optDouble("nextAsteroidAt", if (o.has("nextCometAt")) o.optDouble("nextCometAt", -1.0) else -1.0)
                asteroidsSpotted = o.optInt("asteroidsSpotted", o.optInt("cometsSpotted", 0))
                asteroidsMined = o.optInt("asteroidsMined", 0)
                asteroidsEscaped = o.optInt("asteroidsEscaped", 0)
                o.optJSONArray("recentChoices")?.let { a -> for (i in 0 until a.length()) recentChoices += a.getBoolean(i) }
                launchTimer = o.optDouble("launchTimer", 0.0)
                launchesTotal = o.optInt("launchesTotal", 0)
                time = o.optDouble("time", 0.0)
                o.optJSONObject("upgrades")?.let { m -> m.keys().forEach { k -> if (SystemUpgrade.all.any { it.id == k }) upgrades[k] = m.getInt(k) } }
                o.optJSONArray("wishes")?.let { a ->
                    for (i in 0 until a.length()) {
                        val x = a.getJSONObject(i)
                        wishes += Wish(x.getString("kind"), x.getString("world"), x.getString("id"), x.optInt("level"), x.optInt("have"))
                    }
                }
                val f = o.optJSONArray("facts") ?: JSONArray()
                for (i in 0 until f.length()) rewardedFacts += f.getString(i)
                worlds.values.forEach { w -> if (w.buildings.none { it.type == "lander" }) w.buildings += Placed(nextId++, "lander", 0, 0) }
                beams.removeAll { b -> worlds[b.fromWorld]?.buildings?.none { it.id == b.transmitterId } != false ||
                    worlds[b.toWorld]?.buildings?.none { it.id == b.receiverId } != false }
            }
        }
    }

    fun toJson(): String {
        fun map(m: Map<Research, Double>) = JSONObject().apply { m.forEach { (k, v) -> put(k.name, v) } }
        return JSONObject()
            .put("v", VERSION)
            .put("research", map(research))
            .put("earned", map(earned))
            .put("worlds", JSONObject().apply { worlds.forEach { (id, w) -> put(id, w.toJson()) } })
            .put("order", JSONArray(worlds.keys.toList()))
            .put("active", active)
            .put("routes", JSONArray().apply {
                routes.forEach { put(JSONObject().put("id", it.id).put("from", it.from).put("to", it.to).put("res", it.resource.name)
                    .put("t", it.t).put("carrying", it.carrying).put("viaRelay", it.viaRelay).put("relayTrip", it.relayTrip)) }
            })
            .put("beams", JSONArray().apply {
                beams.forEach { put(JSONObject().put("id", it.id).put("from", it.fromWorld).put("tx", it.transmitterId)
                    .put("to", it.toWorld).put("rx", it.receiverId).put("viaRelay", it.viaRelay)) }
            })
            .put("flights", JSONArray().apply {
                flights.forEach { f ->
                    put(JSONObject().put("id", f.id).put("from", f.from).put("to", f.to).put("left", f.secondsLeft)
                        .put("cargo", JSONObject().apply { f.cargo.forEach { (r, n) -> put(r.name, n) } }))
                }
            })
            .put("overclockUntil", overclockUntil)
            .put("correctSinceCrate", correctSinceCrate)
            .put("nextId", nextId)
            .put("savedAt", savedAt)
            .put("aiCharge", aiCharge)
            .put("built", JSONArray(stagesBuilt.toList()))
            .put("relayUpgrades", JSONArray(relayUpgrades.toList()))
            .put("activeStage", activeStage ?: "")
            .put("projectLaunches", projectLaunches)
            .put("asteroids", JSONArray().apply {
                asteroids.forEach { c ->
                    put(JSONObject().put("id", c.id).put("name", c.name).put("appears", c.appears).put("leaves", c.leaves)
                        .put("ring", c.ring).put("angle", c.angle).put("kind", c.kind.name).put("size", c.size).put("claimed", c.claimed))
                }
            })
            .put("asteroidRuns", JSONArray().apply {
                asteroidRuns.forEach { c ->
                    put(JSONObject().put("id", c.id).put("asteroid", c.asteroidId).put("name", c.name).put("kind", c.kind.name)
                        .put("size", c.size).put("from", c.from).put("travel", c.travel).put("t", c.t).put("state", c.state.name))
                }
            })
            .put("nextAsteroidAt", nextAsteroidAt)
            .put("asteroidsSpotted", asteroidsSpotted)
            .put("asteroidsMined", asteroidsMined)
            .put("asteroidsEscaped", asteroidsEscaped)
            .put("recentChoices", JSONArray(recentChoices))
            .put("launchTimer", launchTimer)
            .put("launchesTotal", launchesTotal)
            .put("time", time)
            .put("facts", JSONArray(rewardedFacts.toList()))
            .put("upgrades", JSONObject().apply { upgrades.forEach { (k, v) -> put(k, v) } })
            .put("wishes", JSONArray().apply {
                wishes.forEach { put(JSONObject().put("kind", it.kind).put("world", it.world).put("id", it.id).put("level", it.level).put("have", it.have)) }
            })
            .toString()
    }
}
