package com.scrollrevise.app.game

import org.json.JSONArray
import org.json.JSONObject

/**
 * One building on the grid. (x, y) is its corner tile (lowest x and y) with the lander at (0, 0);
 * a [rotated] building swaps its width and height.
 */
data class Placed(val id: Int, val type: String, val x: Int, val y: Int, var level: Int = 1, val rotated: Boolean = false) {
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

/** Everything about your base that gets saved. */
class GameState {
    val research = Research.entries.associateWith { 0.0 }.toMutableMap()
    val resources = Res.entries.associateWith { 0.0 }.toMutableMap()
    /** Total research ever earned per currency (for stats). */
    val earned = Research.entries.associateWith { 0.0 }.toMutableMap()
    val buildings = mutableListOf<Placed>()
    val drones = mutableListOf<Drone>()
    val techs = mutableSetOf<String>()
    /** How much has been taken from sites that can run out. */
    val mined = mutableMapOf<String, Double>()
    var gridSize = MoonData.START_GRID
    var battery = 0.0
    /** Seconds into the current lunar day. */
    var dayTime = 0.0
    /** Wall-clock time (ms) until which production is boosted. */
    var overclockUntil = 0L
    var correctSinceCrate = 0
    var nextId = 1
    var savedAt = 0L
    /** Facts that have already paid their first-read reward. */
    val rewardedFacts = mutableSetOf<String>()
    /** The Mass Driver is finished: this part of the Moon is done. */
    var regionComplete = false

    companion object {
        const val VERSION = 2

        /** A brand new base: just the lander and a little regolith to get started. */
        /** A little research of each kind to start with, so you can unlock and build something straight away. */
        const val START_RESEARCH = 20.0

        fun newGame(): GameState = GameState().apply {
            buildings += Placed(nextId++, "lander", 0, 0)
            resources[Res.REGOLITH] = 40.0
            Research.entries.forEach { research[it] = START_RESEARCH }
            dayTime = Daylight.CYCLE_SECONDS * 0.15
        }

        fun fromJson(text: String): GameState {
            val o = JSONObject(text)
            return GameState().apply {
                fun <E : Enum<E>> readMap(key: String, into: MutableMap<E, Double>, values: Array<E>) {
                    val m = o.optJSONObject(key) ?: return
                    for (e in values) if (m.has(e.name)) into[e] = m.getDouble(e.name)
                }
                readMap("research", research, Research.entries.toTypedArray())
                readMap("resources", resources, Res.entries.toTypedArray())
                readMap("earned", earned, Research.entries.toTypedArray())
                val b = o.optJSONArray("buildings") ?: JSONArray()
                for (i in 0 until b.length()) {
                    val p = b.getJSONObject(i)
                    val type = p.getString("type")
                    if (MoonData.buildings.none { it.id == type }) continue
                    buildings += Placed(p.getInt("id"), type, p.getInt("x"), p.getInt("y"), p.getInt("level"), p.optBoolean("rot"))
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
                overclockUntil = o.optLong("overclockUntil", 0L)
                correctSinceCrate = o.optInt("correctSinceCrate", 0)
                nextId = o.optInt("nextId", (buildings.maxOfOrNull { it.id } ?: 0) + 1)
                savedAt = o.optLong("savedAt", 0L)
                regionComplete = o.optBoolean("complete", false)
                val f = o.optJSONArray("facts") ?: JSONArray()
                for (i in 0 until f.length()) rewardedFacts += f.getString(i)
                if (buildings.none { it.type == "lander" }) buildings += Placed(nextId++, "lander", 0, 0)
                drones.removeAll { dr -> buildings.none { it.id == dr.bayId } }
            }
        }
    }

    fun toJson(): String {
        fun <E : Enum<E>> map(m: Map<E, Double>) = JSONObject().apply { m.forEach { (k, v) -> put(k.name, v) } }
        return JSONObject()
            .put("v", VERSION)
            .put("research", map(research))
            .put("resources", map(resources))
            .put("earned", map(earned))
            .put("buildings", JSONArray().apply {
                buildings.forEach {
                    put(JSONObject().put("id", it.id).put("type", it.type).put("x", it.x).put("y", it.y).put("level", it.level)
                        .put("rot", it.rotated))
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
            .put("overclockUntil", overclockUntil)
            .put("correctSinceCrate", correctSinceCrate)
            .put("nextId", nextId)
            .put("savedAt", savedAt)
            .put("complete", regionComplete)
            .put("facts", JSONArray(rewardedFacts.toList()))
            .toString()
    }
}
