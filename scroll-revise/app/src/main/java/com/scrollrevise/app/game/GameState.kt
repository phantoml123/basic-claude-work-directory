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
    /** How sound it is, 0..1: it wears down and repairs itself with power and upkeep; at 0 it collapses. */
    var condition: Double = 1.0,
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
data class Drone(val id: Int, val bayId: Int, var target: String? = null, var t: Double = 0.0)

/**
 * A cargo route: a rocket from [from]'s Launch Pad keeps carrying [resource] to [to] and coming back.
 * [t] is seconds into the round trip (0 = waiting to load), [carrying] what's on board.
 */
data class Route(val id: Int, val from: String, val to: String, val resource: Res, var t: Double = 0.0, var carrying: Double = 0.0)

/** A power beam from a Transmitter on one world to a Receiver on another. */
data class Beam(val id: Int, val fromWorld: String, val transmitterId: Int, val toWorld: String, val receiverId: Int)

/** A colony rocket on its way to found a base on [to]. */
data class Flight(val id: Int, val from: String, val to: String, var secondsLeft: Double, val cargo: Map<Res, Double>)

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

    val def get() = Worlds.get(id)

    fun toJson(): JSONObject {
        fun <E : Enum<E>> map(m: Map<E, Double>) = JSONObject().apply { m.forEach { (k, v) -> put(k.name, v) } }
        return JSONObject()
            .put("resources", map(resources))
            .put("buildings", JSONArray().apply {
                buildings.forEach {
                    put(JSONObject().put("id", it.id).put("type", it.type).put("x", it.x).put("y", it.y).put("level", it.level)
                        .put("rot", it.rotated).put("pri", it.priority).put("dmg", it.damaged).put("cond", it.condition))
                }
            })
            .put("drones", JSONArray().apply {
                drones.forEach { put(JSONObject().put("id", it.id).put("bay", it.bayId).put("target", it.target ?: "").put("t", it.t)) }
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
                    p.optBoolean("pri"), p.optDouble("dmg", 0.0), p.optDouble("cond", 1.0))
            }
            val d = o.optJSONArray("drones") ?: JSONArray()
            for (i in 0 until d.length()) {
                val p = d.getJSONObject(i)
                drones += Drone(p.getInt("id"), p.getInt("bay"), p.optString("target").ifEmpty { null }, p.optDouble("t", 0.0))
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
    /** Facts that have already paid their first-read reward. */
    val rewardedFacts = mutableSetOf<String>()
    /** Solar System upgrades: id to level. */
    val upgrades = mutableMapOf<String, Int>()
    /** System projects: stages finished of each; whether the current one's next stage is paid for; its launches so far. */
    val projectStages = mutableMapOf<String, Int>()
    var projectActive = false
    var projectLaunches = 0
    var launchTimer = 0.0
    /** Every launch ever (the 3D view watches this to show each one). */
    var launchesTotal = 0
    /** Seconds the Solar System has been running: the planets' orbits, and so the transfer windows, follow it. */
    var time = 0.0

    /**
     * Time away the bases have already caught up on today (catch-up is shared out across the day, so
     * opening the game many times doesn't beat coming back twice): which day, and seconds used.
     */
    var offlineDay = 0L
    var offlineUsed = 0.0
    /** Recent multiple choice answers, right or wrong (newest last), for spotting guessing. */
    val recentChoices = mutableListOf<Boolean>()
    /** The subjects (research names) of recent answers that earned something, newest last: the mixed practice bonus. */
    val recentSubjects = mutableListOf<String>()

    fun stagesDone(id: String) = projectStages[id] ?: 0

    /** Every system project in this version is finished: free play from here. */
    val systemComplete get() = MoonData.systemProjects.filter { !it.comingSoon }.all { stagesDone(it.id) >= it.stages.size }
    val moon get() = worlds.getValue("moon")
    fun newId() = nextId++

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
                            r.optDouble("t"), r.optDouble("carrying"))
                    }
                }
                o.optJSONArray("beams")?.let { a ->
                    for (i in 0 until a.length()) {
                        val b = a.getJSONObject(i)
                        beams += Beam(b.getInt("id"), b.getString("from"), b.getInt("tx"), b.getString("to"), b.getInt("rx"))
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
                o.optJSONObject("projects")?.let { m -> m.keys().forEach { k -> projectStages[k] = m.getInt(k) } }
                projectActive = o.optBoolean("projectActive", false)
                projectLaunches = o.optInt("projectLaunches", 0)
                offlineDay = o.optLong("offlineDay", 0L)
                offlineUsed = o.optDouble("offlineUsed", 0.0)
                o.optJSONArray("recentChoices")?.let { a -> for (i in 0 until a.length()) recentChoices += a.getBoolean(i) }
                o.optJSONArray("recentSubjects")?.let { a -> for (i in 0 until a.length()) recentSubjects += a.getString(i) }
                launchTimer = o.optDouble("launchTimer", 0.0)
                launchesTotal = o.optInt("launchesTotal", 0)
                time = o.optDouble("time", 0.0)
                o.optJSONObject("upgrades")?.let { m -> m.keys().forEach { k -> if (SystemUpgrade.all.any { it.id == k }) upgrades[k] = m.getInt(k) } }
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
                    .put("t", it.t).put("carrying", it.carrying)) }
            })
            .put("beams", JSONArray().apply {
                beams.forEach { put(JSONObject().put("id", it.id).put("from", it.fromWorld).put("tx", it.transmitterId)
                    .put("to", it.toWorld).put("rx", it.receiverId)) }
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
            .put("projects", JSONObject().apply { projectStages.forEach { (k, v) -> put(k, v) } })
            .put("projectActive", projectActive)
            .put("projectLaunches", projectLaunches)
            .put("offlineDay", offlineDay)
            .put("offlineUsed", offlineUsed)
            .put("recentChoices", JSONArray(recentChoices))
            .put("recentSubjects", JSONArray(recentSubjects))
            .put("launchTimer", launchTimer)
            .put("launchesTotal", launchesTotal)
            .put("time", time)
            .put("facts", JSONArray(rewardedFacts.toList()))
            .put("upgrades", JSONObject().apply { upgrades.forEach { (k, v) -> put(k, v) } })
            .toString()
    }
}
