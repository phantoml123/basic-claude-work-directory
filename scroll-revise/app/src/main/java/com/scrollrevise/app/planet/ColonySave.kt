package com.scrollrevise.app.planet

import com.scrollrevise.app.game.Research
import org.json.JSONArray
import org.json.JSONObject

/** The Moon game to and from JSON (the save file). The geology comes back from the seed; everything you did is stored. */
object ColonySave {
    const val VERSION = 1

    private fun v(p: V3) = JSONArray().put(p.x).put(p.y).put(p.z)
    private fun v(a: JSONArray) = V3(a.getDouble(0), a.getDouble(1), a.getDouble(2))
    private fun mats(m: Map<Mat, Double>) = JSONObject().also { o -> for ((k, n) in m) if (n != 0.0) o.put(k.name, n) }
    private fun mats(o: JSONObject, into: MutableMap<Mat, Double>) {
        for (k in o.keys()) runCatching { Mat.valueOf(k) }.getOrNull()?.let { into[it] = o.getDouble(k) }
    }

    fun toJson(c: Colony): JSONObject {
        val o = JSONObject()
        o.put("version", VERSION)
        o.put("seed", c.seed)
        o.put("time", c.time)
        o.put("overclock", c.overclockUntil)
        o.put("crate", c.correctSinceCrate)
        o.put("focus", c.focus)
        o.put("complete", c.complete)
        o.put("next", c.nextIdForSave())
        o.put("techs", JSONArray(c.techs.toList()))
        o.put("wishes", JSONArray(c.wishes.toList()))
        o.put("facts", JSONArray(c.rewardedFacts.toList()))
        o.put("research", JSONObject().also { r -> for ((k, n) in c.research) r.put(k.name, n) })
        o.put("earned", JSONObject().also { r -> for ((k, n) in c.earned) r.put(k.name, n) })
        o.put("reserves", JSONObject().also { r -> for ((k, n) in c.reserves) r.put(k.toString(), n) })
        o.put("hangarOf", JSONObject().also { r -> for ((k, n) in c.hangarOf) r.put(k.toString(), n) })
        o.put("outposts", JSONArray().also { a ->
            for (p in c.outposts) a.put(JSONObject().put("id", p.id).put("name", p.name).put("at", v(p.at)).put("store", mats(p.store))
                .put("supply", JSONObject().also { s -> for ((k, n) in p.supply) if (n != Supply.SHARE) s.put(k.name, n.name) })
                .put("priority", p.priority).put("charge", p.charge).put("ground", p.ground))
        })
        o.put("buildings", JSONArray().also { a ->
            for (b in c.buildings) a.put(JSONObject().put("id", b.id).put("spec", b.spec.id).put("outpost", b.outpost).put("at", v(b.at))
                .put("heading", b.heading).put("ground", b.ground).put("level", b.level).put("state", b.state.name)
                .put("progress", b.progress).put("needs", mats(b.needs)).put("paused", b.paused).put("priority", b.priority)
                .put("deposit", b.deposit).put("stars", b.stars).put("stage", b.stage))
        })
        o.put("links", JSONArray().also { a ->
            for (l in c.links) a.put(JSONObject().put("id", l.id).put("kind", l.kind.name).put("a", l.a).put("b", l.b).put("km", l.km)
                .put("level", l.level).put("built", l.built).put("progress", l.progress).put("needs", mats(l.needs)).put("upgrading", l.upgrading))
        })
        o.put("shipments", JSONArray().also { a ->
            for (s in c.shipments) a.put(JSONObject().put("from", s.from).put("to", s.to).put("mat", s.mat.name).put("amount", s.amount)
                .put("path", JSONArray(s.path)).put("seconds", s.seconds).put("elapsed", s.elapsed))
        })
        o.put("survey", c.survey.save())
        return o
    }

    fun fromJson(o: JSONObject, terrain: Ground): Colony {
        val c = Colony(o.getLong("seed"), terrain)
        c.time = o.getDouble("time")
        c.overclockUntil = o.optDouble("overclock", 0.0)
        c.correctSinceCrate = o.optInt("crate", 0)
        c.focus = o.optInt("focus", 1)
        c.complete = o.optBoolean("complete", false)
        c.setNextIdFromSave(o.getInt("next"))
        o.getJSONArray("techs").let { a -> for (i in 0 until a.length()) c.techs += a.getString(i) }
        o.optJSONArray("wishes")?.let { a -> for (i in 0 until a.length()) c.wishes += a.getString(i) }
        o.optJSONArray("facts")?.let { a -> for (i in 0 until a.length()) c.rewardedFacts += a.getString(i) }
        o.getJSONObject("research").let { r -> for (k in r.keys()) c.research[Research.valueOf(k)] = r.getDouble(k) }
        o.getJSONObject("earned").let { r -> for (k in r.keys()) c.earned[Research.valueOf(k)] = r.getDouble(k) }
        o.getJSONObject("reserves").let { r -> for (k in r.keys()) c.reserves[k.toInt()] = r.getDouble(k) }
        o.getJSONObject("hangarOf").let { r -> for (k in r.keys()) c.hangarOf[k.toInt()] = r.getInt(k) }
        val ps = o.getJSONArray("outposts")
        for (i in 0 until ps.length()) {
            val p = ps.getJSONObject(i)
            val op = Outpost(p.getInt("id"), p.getString("name"), v(p.getJSONArray("at")))
            mats(p.getJSONObject("store"), op.store)
            p.getJSONObject("supply").let { s -> for (k in s.keys()) op.supply[Mat.valueOf(k)] = Supply.valueOf(s.getString(k)) }
            op.priority = p.getBoolean("priority")
            op.charge = p.getDouble("charge")
            op.ground = if (p.has("ground")) p.getDouble("ground") else c.siteHeight(op.at)
            c.outposts += op
        }
        val bs = o.getJSONArray("buildings")
        for (i in 0 until bs.length()) {
            val j = bs.getJSONObject(i)
            val spec = runCatching { Specs.get(j.getString("spec")) }.getOrNull() ?: continue
            val b = Building(j.getInt("id"), spec, j.getInt("outpost"), v(j.getJSONArray("at")), j.getDouble("heading"), j.getDouble("ground"))
            b.level = j.getInt("level")
            b.state = BuildState.valueOf(j.getString("state"))
            b.progress = j.getDouble("progress")
            mats(j.getJSONObject("needs"), b.needs)
            b.paused = j.getBoolean("paused")
            b.priority = j.getBoolean("priority")
            b.deposit = j.getInt("deposit")
            b.stars = j.getInt("stars")
            b.stage = j.getInt("stage")
            c.buildings += b
        }
        val ls = o.getJSONArray("links")
        for (i in 0 until ls.length()) {
            val j = ls.getJSONObject(i)
            val l = Link(j.getInt("id"), LinkKind.valueOf(j.getString("kind")), j.getInt("a"), j.getInt("b"), j.getDouble("km"))
            l.level = j.getInt("level")
            l.built = j.getBoolean("built")
            l.progress = j.getDouble("progress")
            mats(j.getJSONObject("needs"), l.needs)
            l.upgrading = j.getBoolean("upgrading")
            c.links += l
        }
        val ss = o.getJSONArray("shipments")
        for (i in 0 until ss.length()) {
            val j = ss.getJSONObject(i)
            val pa = j.getJSONArray("path")
            val s = Shipment(j.getInt("from"), j.getInt("to"), Mat.valueOf(j.getString("mat")), j.getDouble("amount"),
                (0 until pa.length()).map { pa.getInt(it) }, j.getDouble("seconds"))
            s.elapsed = j.getDouble("elapsed")
            c.shipments += s
        }
        c.survey.restore(o.getJSONObject("survey"))
        return c
    }
}
