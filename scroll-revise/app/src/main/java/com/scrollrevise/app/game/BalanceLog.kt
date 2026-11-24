package com.scrollrevise.app.game

import android.content.Context
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * A log for balancing the game. It records all the time, from the first time the game opens (mid-game is fine). It notes:
 *  - at the start, the whole game: every base's buildings (level, specialisations, condition, paused/forced),
 *    materials, research, techs, network research, routes, beams, relays and asteroids;
 *  - everything that changes as you play: buildings put up, upgraded, taken down or collapsed, hand repairs, techs,
 *    worlds founded, great project stages, routes, rockets and asteroid runs (each line stamped with the play time,
 *    and your research at that moment);
 *  - every five minutes of play, a snapshot of each base: materials and how fast each is changing, power, batteries,
 *    storage, condition, heat, lift, plus the research earned and cards answered since the last one;
 *  - each time the game is opened, a line with the app's version, and each time it's closed a snapshot of what's
 *    happened since the last one (so no play time or answers are lost), so sessions can be told apart.
 * When the file passes [MAX_BYTES] it becomes the previous log (only one is kept) and a new one starts with the whole
 * game again. Export it from the game (the LOG button) and hand the file over: it's plain text.
 */
class BalanceLog(context: Context, private val versionName: String) {
    private val dir = File(context.filesDir, "game")
    val file = File(dir, "balance-log.txt")
    /** The log before the current one, once the current one grew past [MAX_BYTES]. */
    val previous = File(dir, "balance-log-previous.txt")
    private val prefs = context.getSharedPreferences("balance_log", Context.MODE_PRIVATE)

    /** Whether this log has its starting state yet (it starts by itself on the first update). */
    private var started = file.exists() && file.length() > 0L
    /** Whether this time the game was opened has been noted. */
    private var opened = false
    /** Seconds of play since the log started (the game only runs while it's open). */
    private var played = prefs.getFloat("played", 0f).toDouble()
    private var sinceSnapshot = 0.0
    /** Play time and all-time revision at the last snapshot, to split the time between them into revising and not. */
    private var playedAtSnapshot = played
    private var revisionAtSnapshot = -1L
    /** Revision done in the game since the log started (time on cards while it's open), in milliseconds. */
    private var revisedInGame = prefs.getLong("revised", 0L)

    // Since the last snapshot.
    private val earned = HashMap<Research, Double>()
    private val answers = HashMap<Research, IntArray>() // answered, right
    private var facts = 0

    /** What the game looked like last time, to spot what's changed. */
    private var last: Map<String, Any>? = null

    /** Begin a new log with the whole game in it (a continuation when the last one grew too big). */
    private fun start(s: GameSession, continued: Boolean) {
        dir.mkdirs()
        if (!continued) { played = 0.0; revisedInGame = 0L }
        sinceSnapshot = 0.0
        playedAtSnapshot = played
        revisionAtSnapshot = s.revisionMillis()
        earned.clear(); answers.clear(); facts = 0
        prefs.edit().putFloat("played", played.toFloat()).putLong("revised", revisedInGame).apply()
        write(buildString {
            append("# ScrollRevise balance log\n")
            append("Started ${now()} (app $versionName)" +
                (if (continued) ", continuing the previous log, which grew too big" else "") + ". Each event line starts with the time " +
                "in the game since the log started and your all-time revision; each snapshot also splits the time in the game " +
                "into revising (time on cards) and not.\n")
            append("Revision so far (all time): ${hours(s)}\n\n")
            append(fullState(s))
        })
        started = true
        opened = true
        last = signature(s)
    }

    /** Throw away both logs; a new one starts straight away. */
    fun clear(s: GameSession) {
        file.delete()
        previous.delete()
        played = 0.0
        start(s, continued = false)
    }

    /** Everything recorded, the previous log first, as one file to hand over. */
    fun exportTo(out: File) {
        out.parentFile?.mkdirs()
        out.writeText("")
        if (previous.exists()) out.appendText(previous.readText() + "\n\n")
        if (file.exists()) out.appendText(file.readText())
    }

    /** How much is recorded, in KB. */
    fun sizeKb(): Long = ((if (file.exists()) file.length() else 0L) + (if (previous.exists()) previous.length() else 0L) + 1023) / 1024

    fun earned(r: Research, n: Double) {
        earned[r] = (earned[r] ?: 0.0) + n
    }

    fun answered(r: Research, right: Boolean) {
        val a = answers.getOrPut(r) { IntArray(2) }
        a[0]++
        if (right) a[1]++
    }

    fun factRead() {
        facts++
    }

    /** Note anything said to the player (meteors, storms, collapses, crates). */
    fun news(s: GameSession, text: String) {
        if (started) write(stamp(s) + " News: " + text + "\n")
    }

    /** After every tick and every action: note what changed, and a snapshot every five minutes of play. */
    fun update(s: GameSession, dt: Double) {
        if (!started) start(s, continued = false)
        if (!opened) {
            opened = true
            last = signature(s)
            playedAtSnapshot = played
            revisionAtSnapshot = s.revisionMillis()
            write("\n" + stamp(s) + " Game opened (app $versionName).\n")
        }
        played += dt
        sinceSnapshot += dt
        val now = signature(s)
        last?.let { before -> changes(s, before, now).forEach { write(stamp(s) + " " + it + "\n") } }
        last = now
        if (sinceSnapshot >= SNAPSHOT_SECONDS) {
            sinceSnapshot = 0.0
            write("\n" + snapshot(s))
            prefs.edit().putFloat("played", played.toFloat()).putLong("revised", revisedInGame).apply()
            if (file.length() > MAX_BYTES) {
                previous.delete()
                file.renameTo(previous)
                start(s, continued = true)
            }
        }
    }

    /**
     * The game is closing (or going behind another app): note what's happened since the last snapshot and save the play
     * time, so nothing between the last snapshot and now is lost, and the next session carries on from here.
     */
    fun closing(s: GameSession) {
        if (!started || !opened) return
        last?.let { before -> val now = signature(s); changes(s, before, now).forEach { write(stamp(s) + " " + it + "\n") }; last = now }
        if (sinceSnapshot >= 1.0) {
            sinceSnapshot = 0.0
            write("\n" + snapshot(s, closing = true))
        }
        prefs.edit().putFloat("played", played.toFloat()).putLong("revised", revisedInGame).apply()
        write(stamp(s) + " Game closed.\n")
        opened = false
    }

    // ---- what changed ----

    private data class B(val type: String, val level: Int, val cond: Double, val specs: List<String>, val paused: Boolean,
                         val forced: Boolean, val priority: Boolean)

    private fun signature(s: GameSession): Map<String, Any> {
        val g = s.game
        val out = HashMap<String, Any>()
        for ((id, w) in g.worlds) {
            out["b:$id"] = w.buildings.associate { it.id to B(it.type, it.level, it.condition, it.specs.toList(), it.paused, it.forced, it.priority) }
            out["t:$id"] = w.techs.toSet()
            out["r:$id"] = w.radius
            out["lost:$id"] = w.lost
            out["cap:$id"] = w.capstoneDone
            out["drones:$id"] = w.drones.size
        }
        out["worlds"] = g.worlds.keys.toSet()
        out["routes"] = g.routes.associate { it.id to "${it.resource.label} ${it.from}→${it.to}" + if (it.viaRelay) " (via relay)" else "" }
        out["beams"] = g.beams.associate { it.id to "${it.fromWorld}→${it.toWorld}" }
        out["flights"] = g.flights.associate { it.id to "${it.from}→${it.to}" }
        out["stages"] = g.stagesBuilt.toSet()
        out["relayUp"] = g.relayUpgrades.toSet()
        out["net"] = g.upgrades.toMap()
        out["runs"] = g.asteroidRuns.associate { it.id to "${it.name} from ${it.from}: ${it.state}" }
        return out
    }

    @Suppress("UNCHECKED_CAST")
    private fun changes(s: GameSession, a: Map<String, Any>, b: Map<String, Any>): List<String> {
        val out = mutableListOf<String>()
        fun name(t: String) = MoonData.building(t).name
        for (id in (b["worlds"] as Set<String>)) {
            val wn = Worlds.get(id).name
            val was = a["b:$id"] as? Map<Int, B> ?: emptyMap()
            val now = b["b:$id"] as Map<Int, B>
            val lostNow = (b["lost:$id"] as Int) - ((a["lost:$id"] as? Int) ?: (b["lost:$id"] as Int))
            for ((bid, x) in now) {
                val y = was[bid]
                when {
                    y == null -> out += "$wn: built ${name(x.type)} #$bid"
                    x.level > y.level -> out += "$wn: upgraded ${name(x.type)} #$bid to level ${x.level}" +
                        (x.specs - y.specs.toSet()).let { if (it.isEmpty()) "" else " (${it.joinToString()})" }
                    x.cond - y.cond > 0.15 -> out += "$wn: repaired ${name(x.type)} #$bid (${pct(y.cond)} → ${pct(x.cond)})"
                }
                if (y != null && x.paused != y.paused) out += "$wn: ${if (x.paused) "paused" else "unpaused"} ${name(x.type)} #$bid"
                if (y != null && x.forced != y.forced) out += "$wn: force on ${if (x.forced) "set" else "cleared"} for ${name(x.type)} #$bid"
                if (y != null && x.priority != y.priority) out += "$wn: power first ${if (x.priority) "set" else "cleared"} for ${name(x.type)} #$bid"
            }
            val gone = was.filterKeys { it !in now }
            for ((bid, y) in gone) out += "$wn: ${if (lostNow > 0) "lost" else "took down"} ${name(y.type)} #$bid (level ${y.level}, ${pct(y.cond)})"
            if (lostNow > 0) out += "$wn: $lostNow building(s) collapsed from wear"
            val techs = (b["t:$id"] as Set<String>) - ((a["t:$id"] as? Set<String>) ?: emptySet())
            for (t in techs) out += "$wn: researched ${Worlds.get(id).techs.firstOrNull { it.id == t }?.name ?: t}"
            if (a["r:$id"] != null && b["r:$id"] != a["r:$id"]) out += "$wn: base circle now radius ${b["r:$id"]}"
            if (b["cap:$id"] == true && a["cap:$id"] == false) out += "$wn: GREAT PROJECT FINISHED"
            val dn = (b["drones:$id"] as Int) - ((a["drones:$id"] as? Int) ?: (b["drones:$id"] as Int))
            if (dn != 0) out += "$wn: drones ${if (dn > 0) "+$dn" else "$dn"}"
        }
        for (id in (b["worlds"] as Set<String>) - (a["worlds"] as Set<String>)) out += "FOUNDED ${Worlds.get(id).name}"
        fun <K> keyed(key: String, what: String, endWhat: String) {
            val x = a[key] as Map<K, String>
            val y = b[key] as Map<K, String>
            for ((k, v) in y) if (k !in x) out += "$what: $v"
            for ((k, v) in x) if (k !in y) out += "$endWhat: $v"
        }
        keyed<Int>("routes", "cargo route added", "cargo route removed")
        keyed<Int>("beams", "power beam added", "power beam removed")
        keyed<Int>("flights", "colony rocket launched", "colony rocket landed")
        for (st in (b["stages"] as Set<String>) - (a["stages"] as Set<String>)) out += "relay stage up: $st"
        for (r in (b["relayUp"] as Set<String>) - (a["relayUp"] as Set<String>)) out += "relay upgraded: $r"
        val na = a["net"] as Map<String, Int>
        for ((k, v) in b["net"] as Map<String, Int>) if (v != (na[k] ?: 0)) out += "network research $k → level $v"
        val ra = a["runs"] as Map<Int, String>
        for ((k, v) in b["runs"] as Map<Int, String>) if (ra[k] != v) out += "asteroid run $v"
        return out
    }

    // ---- snapshots ----

    private fun snapshot(s: GameSession, closing: Boolean = false): String = buildString {
        val g = s.game
        // Split the time in the game since the last snapshot into revising (time on cards) and not.
        val rev = s.revisionMillis()
        val revised = if (revisionAtSnapshot < 0) 0L else (rev - revisionAtSnapshot).coerceIn(0L, ((played - playedAtSnapshot) * 1000).toLong())
        revisedInGame += revised
        val span = played - playedAtSnapshot
        playedAtSnapshot = played
        revisionAtSnapshot = rev
        append("## Snapshot at ${clock(played)}${if (closing) " (game closed)" else ""} in the game since the log started: ${clock(revisedInGame / 1000.0)} revising, " +
            "${clock(max(0.0, played - revisedInGame / 1000.0))} not revising (AFK); revision all time ${hours(s)}\n")
        append("since last snapshot: ${clock(span)} in the game: ${clock(revised / 1000.0)} revising, " +
            "${clock(max(0.0, span - revised / 1000.0))} not revising (AFK)\n")
        append("research: ${research(s)}")
        append(" | since last: earned ")
        append(Research.entries.joinToString(" ") { "${it.label} +${(earned[it] ?: 0.0).roundToInt()}" })
        append(", answers ")
        append(Research.entries.joinToString(" ") { val a = answers[it] ?: IntArray(2); "${it.label} ${a[1]}/${a[0]}" })
        append(", new facts $facts\n")
        earned.clear(); answers.clear(); facts = 0
        for (w in s.engine.worlds) append(worldLine(w, full = false))
        if (g.routes.isNotEmpty()) append("routes: " + g.routes.joinToString { "${it.resource.label} ${it.from}→${it.to}" } + "\n")
        if (g.beams.isNotEmpty()) append("beams: " + g.beams.joinToString { "${it.fromWorld}→${it.toWorld}" } + "\n")
        append("\n")
    }

    private fun fullState(s: GameSession): String = buildString {
        val g = s.game
        append("## Starting state\n")
        append("research: ${research(s)} (earned all game: ${Research.entries.joinToString(" ") { "${it.label} ${g.earned.getValue(it).roundToInt()}" }})\n")
        append("worlds: ${g.worlds.keys.joinToString()} | relay stages: ${g.stagesBuilt.joinToString().ifEmpty { "none" }} | " +
            "relay upgrades: ${g.relayUpgrades.joinToString().ifEmpty { "none" }}\n")
        append("network research: ${g.upgrades.entries.joinToString { "${it.key} ${it.value}" }.ifEmpty { "none" }}\n")
        for (w in s.engine.worlds) {
            append(worldLine(w, full = true))
            append("  techs (${w.state.techs.size}/${w.def.techs.size}): ${w.def.techs.filter { it.id in w.state.techs }.joinToString { it.name }}\n")
            append("  not yet: ${w.def.techs.filter { it.id !in w.state.techs }.joinToString { it.name }}\n")
            for (p in w.state.buildings.sortedBy { it.type }) {
                append("  #${p.id} ${MoonData.building(p.type).name} L${p.level} ${pct(p.condition)}")
                if (p.specs.isNotEmpty()) append(" [${p.specs.joinToString()}]")
                if (p.paused) append(" PAUSED")
                if (p.forced) append(" FORCED")
                if (p.priority) append(" POWER-FIRST")
                append("\n")
            }
        }
        append("routes: ${g.routes.joinToString { "${it.resource.label} ${it.from}→${it.to}" }.ifEmpty { "none" }}\n")
        append("beams: ${g.beams.joinToString { "${it.fromWorld}→${it.toWorld}" }.ifEmpty { "none" }}\n")
        append("asteroid runs: ${g.asteroidRuns.joinToString { "${it.name} ${it.state}" }.ifEmpty { "none" }}\n\n")
        append(snapshot(s))
    }

    private fun worldLine(w: WorldEngine, full: Boolean): String = buildString {
        val st = w.state
        val r = w.rates
        val conds = st.buildings.map { it.condition }
        append("${w.def.name}: radius ${st.radius}, ${st.buildings.size} buildings")
        if (conds.isNotEmpty()) append(" (condition avg ${pct(conds.average())}, min ${pct(conds.min())})")
        append(", drones ${st.drones.size}, lost so far ${st.lost}\n")
        append("  power made ${f(r.powerMade)}/s used ${f(r.powerUsed)}/s, ${r.switchedOff} switched off; battery ${f(st.battery)}/${f(w.batteryCap())}; " +
            "storage ${f(w.storageCap())} each")
        if (w.def.heat != null) append("; heat ${f(st.heat)}/${f(w.heatBuffer())}, in ${f(r.heatIn)}/s out ${f(r.heatOut)}/s, speed ${"%.2f".format(r.speed)}")
        if (w.def.lift != null) append("; lift ${f(w.liftTotal())} vs weight ${f(w.weight())}, sinking ${"%.2f".format(st.sink)}")
        if (w.hasStorms()) append("; in storm ${w.def.inStorm(st.age)}")
        append("\n  stock: ")
        append(Res.entries.filter { st.resources.getValue(it) >= 0.5 || (r.perSecond[it] ?: 0.0) != 0.0 }.joinToString { res ->
            val rate = r.perSecond[res] ?: 0.0
            "${res.label} ${st.resources.getValue(res).roundToInt()}" + if (rate != 0.0) " (${if (rate > 0) "+" else ""}${"%.3f".format(rate)}/s)" else ""
        })
        append("\n")
        if (!full) {
            append("  buildings: ")
            append(st.buildings.groupBy { it.type }.entries.joinToString { (t, l) ->
                "${MoonData.building(t).name} " + l.groupBy { it.level }.toSortedMap().entries.joinToString(" ") { (lv, n) -> "L$lv×${n.size}" } +
                    (if (l.any { it.paused }) " (${l.count { it.paused }} paused)" else "")
            })
            append("\n")
        }
    }

    // ---- helpers ----

    private fun research(s: GameSession) = Research.entries.joinToString(" ") { "${it.label} ${s.game.research.getValue(it).roundToInt()}" }
    private fun stamp(s: GameSession) = "[${clock(played)} | revision ${hours(s)} | ${research(s)}]"
    private fun hours(s: GameSession) = "%.2f h".format(s.revisionMillis() / 3_600_000.0)
    private fun clock(sec: Double): String {
        val t = sec.toLong()
        return "%d:%02d:%02d".format(t / 3600, (t / 60) % 60, t % 60)
    }
    private fun pct(x: Double) = "${(x * 100).roundToInt()}%"
    private fun f(x: Double) = if (x >= 100) x.roundToInt().toString() else "%.1f".format(x)
    private fun now() = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))

    private fun write(text: String) {
        runCatching {
            dir.mkdirs()
            file.appendText(text)
        }
    }

    companion object {
        const val SNAPSHOT_SECONDS = 300.0
        /** About 25 hours of play: past this the log becomes the previous one and a new one starts. */
        const val MAX_BYTES = 1_500_000L
    }
}
