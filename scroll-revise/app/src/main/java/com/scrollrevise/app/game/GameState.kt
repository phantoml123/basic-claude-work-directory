package com.scrollrevise.app.game

import org.json.JSONArray
import org.json.JSONObject

/** One building on the grid. (x, y) are tile coordinates with the lander at (0, 0). */
data class Placed(val id: Int, val type: String, val x: Int, val y: Int, var level: Int = 1)

/** Everything about your base that gets saved. */
class GameState {
    val research = Research.entries.associateWith { 0.0 }.toMutableMap()
    val resources = Res.entries.associateWith { 0.0 }.toMutableMap()
    /** Total research ever earned per currency (for stats). */
    val earned = Research.entries.associateWith { 0.0 }.toMutableMap()
    val buildings = mutableListOf<Placed>()
    val techs = mutableSetOf<String>()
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

    /** A brand new base: just the lander and a little regolith to get started. */
    companion object {
        const val VERSION = 1

        fun newGame(): GameState = GameState().apply {
            buildings += Placed(nextId++, "lander", 0, 0)
            resources[Res.REGOLITH] = 40.0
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
                    buildings += Placed(p.getInt("id"), p.getString("type"), p.getInt("x"), p.getInt("y"), p.getInt("level"))
                }
                val t = o.optJSONArray("techs") ?: JSONArray()
                for (i in 0 until t.length()) techs += t.getString(i)
                gridSize = o.optInt("grid", MoonData.START_GRID)
                battery = o.optDouble("battery", 0.0)
                dayTime = o.optDouble("dayTime", 0.0)
                overclockUntil = o.optLong("overclockUntil", 0L)
                correctSinceCrate = o.optInt("correctSinceCrate", 0)
                nextId = o.optInt("nextId", (buildings.maxOfOrNull { it.id } ?: 0) + 1)
                savedAt = o.optLong("savedAt", 0L)
                val f = o.optJSONArray("facts") ?: JSONArray()
                for (i in 0 until f.length()) rewardedFacts += f.getString(i)
                if (buildings.none { it.type == "lander" }) buildings += Placed(nextId++, "lander", 0, 0)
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
                buildings.forEach { put(JSONObject().put("id", it.id).put("type", it.type).put("x", it.x).put("y", it.y).put("level", it.level)) }
            })
            .put("techs", JSONArray(techs.toList()))
            .put("grid", gridSize)
            .put("battery", battery)
            .put("dayTime", dayTime)
            .put("overclockUntil", overclockUntil)
            .put("correctSinceCrate", correctSinceCrate)
            .put("nextId", nextId)
            .put("savedAt", savedAt)
            .put("facts", JSONArray(rewardedFacts.toList()))
            .toString()
    }
}
