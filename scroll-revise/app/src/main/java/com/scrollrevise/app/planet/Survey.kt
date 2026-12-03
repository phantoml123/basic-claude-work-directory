package com.scrollrevise.app.planet

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/*
 * Surveying (docs/planet/02-surveying.md) and the hidden geology it uncovers (docs/planet/03-geology-deposits.md):
 *
 *   a satellite finds where to look  →  a drone finds what's there  →  a test drill finds the best spot.
 *
 * Plain Kotlin with no Android in it, so the whole loop is unit-tested and can be run (and balanced) off the phone.
 * Positions are unit vectors on the Moon (y north, longitude 0 facing +z), as in the terrain code.
 */

enum class Resource(val label: String) { ICE("Ice"), ORE("Ore"), HELIUM3("Helium-3"), TITANIUM("Titanium"), PLATINUM("Platinum") }

/** What a satellite is looking for. */
enum class Focus(val label: String, val finds: Set<Resource>) {
    ICE("Ice", setOf(Resource.ICE)),
    METALS("Metals", setOf(Resource.ORE, Resource.TITANIUM)),
    HELIUM3("Helium-3", setOf(Resource.HELIUM3)),
    RARE("Rare materials", setOf(Resource.TITANIUM, Resource.PLATINUM)),
}

/** A deposit's size: roughly how many hours one level-1 mine on it lasts. */
enum class DepositSize(val label: String, val hours: Double) { SMALL("Small", 4.0), MEDIUM("Medium", 9.0), LARGE("Large", 16.0) }

enum class Strength { FAINT, CLEAR, STRONG }

enum class Oddity(val label: String) {
    ASTEROID_REMAINS("An old asteroid's remains, rich in platinum"),
    LAVA_TUBE("A lava tube: sheltered ground for buildings"),
    ICE_POCKET("An ice pocket far from the poles"),
}

/** The truth under the ground. [stars] is exactly what a scan shows; [deep] ones need the deep scan upgrade. */
class Deposit(
    val id: Int, val resource: Resource, val centre: V3, val radiusKm: Double, val stars: Int, val size: DepositSize,
    val sweetSpot: V3, val deep: Boolean,
) {
    var revealed = false; internal set
    var drilled = false; internal set
}

class Discovery(val id: Int, val kind: Oddity, val centre: V3) {
    /** A scan has found "something unusual here". */
    var noticed = false; internal set
    /** A test drill has shown what it is. */
    var identified = false; internal set
}

/** A glowing patch on a mapped strip: where to look, not what you'll find (it may turn out to be nothing). */
class Signal(val id: Int, val at: V3, val focus: Focus?, val strength: Strength, val unusual: Boolean) {
    var scanned = false; internal set
    /** What its scan turned up (once [scanned]). */
    var found: List<Deposit> = emptyList(); internal set
    var oddity: Discovery? = null; internal set
}

/** A survey satellite: its strip is the band either side of its orbit, which it maps round in [Survey.stripSeconds]. */
class Satellite(val id: Int, normal: V3, focus: Focus) {
    var normal: V3 = normal; internal set
    var focus: Focus = focus; internal set
    /** 0 → 1 round the current strip. */
    var progress = 0.0; internal set
    val done get() = progress >= 1.0
}

/** A Survey Hangar at an outpost: where scan drones fly from. */
class Hangar(val id: Int, val at: V3)

/** What upgrades have changed (docs/planet/02, "Getting better at it"). */
data class SurveyUpgrades(
    val stripWidthKm: Double = 300.0,
    val mapSpeed: Double = 1.0,
    val dronesPerHangar: Int = 1,
    val droneRangeKm: Double = 260.0,
    val scanSpeed: Double = 1.0,
    val deepScan: Boolean = false,
)

sealed class SurveyEvent {
    data class SignalFound(val satellite: Int, val signal: Signal) : SurveyEvent()
    data class StripMapped(val satellite: Int, val signals: Int) : SurveyEvent()
    data class ScanDone(val signal: Signal, val deposits: List<Deposit>, val unusual: Discovery?) : SurveyEvent()
    data class DrillDone(val deposit: Deposit?, val discovery: Discovery?, val platinum: Deposit?) : SurveyEvent()
}

/** The geology of one save: the deposits, discoveries and false leads, placed from the Moon's real layout. */
class Geology(val deposits: MutableList<Deposit>, val discoveries: List<Discovery>, val decoys: List<Pair<V3, Focus>>) {
    /** How many deposits the seed placed (any after these were added in play, and are saved). */
    val placed = deposits.size

    companion object {
        const val R_KM = MoonTerrain.RADIUS / 1000.0

        /** The maria (dark lava plains): centre latitude, longitude and radius in km. Ore, helium-3 and titanium. */
        val MARIA = listOf(
            Triple(33.0, -16.0, 560.0), Triple(28.0, 17.5, 350.0), Triple(8.5, 31.4, 430.0), Triple(17.0, 59.1, 280.0),
            Triple(-7.8, 51.3, 420.0), Triple(-21.3, -16.6, 350.0), Triple(18.0, -57.0, 900.0), Triple(-2.0, -40.0, 600.0),
            Triple(56.0, 1.4, 420.0), Triple(-24.4, -38.6, 190.0), Triple(-15.2, 35.5, 170.0), Triple(-10.0, -21.0, 300.0),
        )
        /** The richest maria in titanium: Tranquillitatis and south-east Procellarum. */
        val HIGH_TI = listOf(Triple(8.5, 31.4, 380.0), Triple(-2.0, -40.0, 420.0), Triple(10.0, -48.0, 350.0))
        /** Permanently dark polar craters (cold traps): latitude, longitude, radius km. */
        val COLD_TRAPS = listOf(
            Triple(-89.67, 129.78, 10.5), Triple(-85.3, -42.1, 49.0), Triple(-87.3, 77.0, 19.5), Triple(-87.45, -5.0, 25.0),
            Triple(-88.1, 44.9, 25.5), Triple(-88.5, -87.1, 16.0), Triple(-88.3, -152.0, 16.0), Triple(-84.3, -11.0, 30.0),
            Triple(86.0, -89.9, 52.0), Triple(88.6, 33.0, 37.0), Triple(85.2, -155.4, 89.0),
        )
        /** Real pits that open into lava tubes: Marius Hills, Mare Tranquillitatis, Mare Ingenii. */
        val LAVA_TUBES = listOf(Pair(14.1, -56.8), Pair(8.3, 33.2), Pair(-35.9, 166.1))

        fun dir(lat: Double, lon: Double): V3 {
            val a = Math.toRadians(lat)
            val b = Math.toRadians(lon)
            return V3(cos(a) * sin(b), sin(a), cos(a) * cos(b))
        }

        /** Great-circle distance in km between two unit vectors. */
        fun km(a: V3, b: V3) = acos(a.dot(b).coerceIn(-1.0, 1.0)) * R_KM

        /** A point [dKm] from [c] in a random direction (uniform over the disc). */
        fun near(c: V3, dKm: Double, rnd: Random): V3 {
            val east = V3(0.0, 1.0, 0.0).cross(c).let { if (it.length() < 1e-6) V3(1.0, 0.0, 0.0) else it.norm() }
            val north = c.cross(east)
            val r = dKm * kotlin.math.sqrt(rnd.nextDouble()) / R_KM
            val t = rnd.nextDouble() * 2 * PI
            return (c + east * (r * cos(t)) + north * (r * sin(t))).norm()
        }

        private fun inAny(p: V3, areas: List<Triple<Double, Double, Double>>) = areas.any { (la, lo, r) -> km(p, dir(la, lo)) < r }

        private fun randomIn(areas: List<Triple<Double, Double, Double>>, rnd: Random): V3 {
            val (la, lo, r) = areas[rnd.nextInt(areas.size)]
            return near(dir(la, lo), r, rnd)
        }

        private fun stars(rnd: Random, bias: Double = 0.0): Int {
            val x = rnd.nextDouble() + bias
            return when {
                x < 0.25 -> 1
                x < 0.60 -> 2
                x < 0.85 -> 3
                x < 0.97 -> 4
                else -> 5
            }
        }

        private fun size(rnd: Random): DepositSize {
            val x = rnd.nextDouble()
            return if (x < 0.45) DepositSize.SMALL else if (x < 0.85) DepositSize.MEDIUM else DepositSize.LARGE
        }

        /** Place a save's deposits. The broad picture is the real Moon's; the deposits themselves depend on [seed]. */
        fun moon(seed: Long): Geology {
            val rnd = Random(seed)
            val out = ArrayList<Deposit>()
            fun add(res: Resource, c: V3, rKm: Double, st: Int, sz: DepositSize, deep: Boolean) {
                out += Deposit(out.size + 1, res, c, rKm, st, sz, near(c, rKm * 0.6, rnd), deep)
            }
            // ice on the floors of the cold traps: one to three each, the big cold ones better
            for ((i, t) in COLD_TRAPS.withIndex()) {
                val (la, lo, r) = t
                val n = 1 + rnd.nextInt(3)
                for (k in 0 until n) {
                    val c = near(dir(la, lo), r * 0.7, rnd)
                    // Shackleton (the start) always has one decent deposit
                    val st = if (i == 0 && k == 0) 3 else stars(rnd, if (r > 30) 0.15 else 0.05)
                    add(Resource.ICE, c, max(3.0, r * 0.3), st, size(rnd), deep = false)
                }
            }
            repeat(70) { add(Resource.ORE, randomIn(MARIA, rnd), 8.0 + rnd.nextDouble() * 14, stars(rnd), size(rnd), rnd.nextDouble() < 0.25) }
            repeat(45) { add(Resource.HELIUM3, randomIn(MARIA, rnd), 15.0 + rnd.nextDouble() * 25, stars(rnd), size(rnd), rnd.nextDouble() < 0.25) }
            repeat(14) { add(Resource.TITANIUM, randomIn(HIGH_TI, rnd), 6.0 + rnd.nextDouble() * 8, stars(rnd, 0.1), size(rnd), rnd.nextDouble() < 0.3) }
            // discoveries: asteroid remains anywhere, lava tubes at the real pits, ice pockets far from the poles
            val disc = ArrayList<Discovery>()
            // two in the maria (where you'll be working anyway), three anywhere
            repeat(2) { disc += Discovery(disc.size + 1, Oddity.ASTEROID_REMAINS, randomIn(MARIA, rnd)) }
            repeat(3) {
                val lat = Math.toDegrees(asin(rnd.nextDouble() * 1.6 - 0.8))
                disc += Discovery(disc.size + 1, Oddity.ASTEROID_REMAINS, dir(lat, rnd.nextDouble() * 360 - 180))
            }
            for ((la, lo) in LAVA_TUBES) disc += Discovery(disc.size + 1, Oddity.LAVA_TUBE, dir(la, lo))
            repeat(2) {
                val lat = (60 + rnd.nextDouble() * 18) * (if (rnd.nextBoolean()) 1 else -1)
                disc += Discovery(disc.size + 1, Oddity.ICE_POCKET, dir(lat, rnd.nextDouble() * 360 - 180))
            }
            // false leads: about one for every three real deposits, mostly faint
            val decoys = ArrayList<Pair<V3, Focus>>()
            repeat(25) { decoys += randomIn(MARIA, rnd) to (if (rnd.nextBoolean()) Focus.METALS else Focus.HELIUM3) }
            repeat(6) { decoys += randomIn(COLD_TRAPS.map { Triple(it.first, it.second, it.third * 3) }, rnd) to Focus.ICE }
            repeat(5) { decoys += randomIn(HIGH_TI, rnd) to Focus.RARE }
            return Geology(out, disc, decoys)
        }

        fun inMaria(p: V3) = inAny(p, MARIA)
        fun nearColdTrap(p: V3, slackKm: Double = 0.0) = COLD_TRAPS.any { (la, lo, r) -> km(p, dir(la, lo)) < r + slackKm }
    }
}

/**
 * One world's surveying, run in real time while the game is open ([advance] with the seconds that passed).
 * Every action is one call; everything else (mapping, flying, scanning, drilling) happens by itself.
 */
class Survey(val geology: Geology, var upgrades: SurveyUpgrades = SurveyUpgrades(), seed: Long = 1L) {
    private val rnd = Random(seed xor 0x5eed)
    val satellites = ArrayList<Satellite>()
    val hangars = ArrayList<Hangar>()
    val signals = ArrayList<Signal>()
    private val scans = ArrayList<Job>()
    private val drills = ArrayList<Job>()
    /** Which things each focus has already signalled (so a second pass doesn't repeat them). */
    private val signalled = HashSet<String>()
    var fuelSpent = 0.0; private set

    private class Job(val signal: Signal?, val deposit: Deposit?, val discovery: Discovery?, val hangar: Hangar?, var left: Double) {
        val total = left
    }

    /** A job under way, for drawing it: where from, and how far through (0 → 1). */
    class Progress(val hangar: Hangar?, val done: Double, val left: Double)

    val stripSeconds get() = STRIP_SECONDS / upgrades.mapSpeed
    private val halfWidth get() = upgrades.stripWidthKm / 2 / Geology.R_KM

    // ------------------------------------------------------------------------------------------------ actions

    /** Launch a satellite whose orbit is tilted [inclinationDeg] from the equator and crosses it northbound at [nodeLonDeg]. */
    fun launch(inclinationDeg: Double, nodeLonDeg: Double, focus: Focus): Satellite = launch(orbitNormal(inclinationDeg, nodeLonDeg), focus)

    /** Launch a satellite whose orbit has the given normal (the strip is the band round the great circle it defines). */
    fun launch(normal: V3, focus: Focus): Satellite {
        val s = Satellite(satellites.size + 1, normal.norm(), focus)
        satellites += s
        return s
    }

    /** Look for something else on the same strip (it maps it again). */
    fun refocus(sat: Satellite, focus: Focus) {
        sat.focus = focus
        sat.progress = 0.0
    }

    fun addHangar(at: V3): Hangar = Hangar((hangars.maxOfOrNull { it.id } ?: 0) + 1, at.norm()).also { hangars += it }

    fun removeHangar(h: Hangar) {
        scans.removeAll { it.hangar == h }
        hangars.remove(h)
    }

    /** A signal already known when the game starts (the first ice signal by the landing site). */
    fun mark(at: V3, focus: Focus, strength: Strength): Signal {
        val g = Signal(signals.size + 1, at.norm(), focus, strength, unusual = false)
        signals += g
        return g
    }

    sealed class Refusal(val why: String) {
        object AlreadyScanned : Refusal("Already scanned")
        object NoHangar : Refusal("No Survey Hangar in range: build an outpost nearer")
        object NoDrone : Refusal("All drones are out")
        object NotRevealed : Refusal("Scan the area first")
        object AlreadyDrilled : Refusal("Already test-drilled")
    }

    /** Send a drone from the nearest hangar in range with one free. Null if it went; otherwise why not. */
    fun scan(signal: Signal): Refusal? {
        if (signal.scanned || scans.any { it.signal == signal }) return Refusal.AlreadyScanned
        val inRange = hangars.filter { Geology.km(it.at, signal.at) <= upgrades.droneRangeKm }.sortedBy { Geology.km(it.at, signal.at) }
        if (inRange.isEmpty()) return Refusal.NoHangar
        val h = inRange.firstOrNull { hg -> scans.count { it.hangar == hg } < upgrades.dronesPerHangar } ?: return Refusal.NoDrone
        val d = Geology.km(h.at, signal.at)
        // 5 minutes for one next door, 10 at the edge of range
        val secs = (SCAN_MIN + (SCAN_MAX - SCAN_MIN) * (d / upgrades.droneRangeKm)) / upgrades.scanSpeed
        scans += Job(signal, null, null, h, secs)
        fuelSpent += SCAN_FUEL * (0.5 + d / upgrades.droneRangeKm)
        return null
    }

    /** Test-drill a revealed deposit (finds its sweet spot) or a noticed discovery (shows what it is). */
    fun drill(deposit: Deposit): Refusal? {
        if (!deposit.revealed) return Refusal.NotRevealed
        if (deposit.drilled || drills.any { it.deposit == deposit }) return Refusal.AlreadyDrilled
        drills += Job(null, deposit, null, null, DRILL_SECONDS[deposit.size.ordinal])
        return null
    }

    fun drill(d: Discovery): Refusal? {
        if (!d.noticed) return Refusal.NotRevealed
        if (d.identified || drills.any { it.discovery == d }) return Refusal.AlreadyDrilled
        drills += Job(null, null, d, null, DRILL_SECONDS[1])
        return null
    }

    /** The stars a mine at [at] on [deposit] gets: one more on a drilled sweet spot. */
    fun mineStars(deposit: Deposit, at: V3): Int =
        if (deposit.drilled && Geology.km(at.norm(), deposit.sweetSpot) <= SWEET_KM) min(5, deposit.stars + 1) else deposit.stars

    /** Which hangar would send a drone to [signal] and how long the scan would take; null if none is in range. */
    fun scanPlan(signal: Signal): Pair<Hangar, Double>? {
        val h = hangars.filter { Geology.km(it.at, signal.at) <= upgrades.droneRangeKm }.minByOrNull { Geology.km(it.at, signal.at) }
            ?: return null
        val d = Geology.km(h.at, signal.at)
        return h to (SCAN_MIN + (SCAN_MAX - SCAN_MIN) * (d / upgrades.droneRangeKm)) / upgrades.scanSpeed
    }

    /** The nearest hangar to a point, and how far it is (km), whether or not it's in range. */
    fun nearestHangar(p: V3): Pair<Hangar, Double>? = hangars.map { it to Geology.km(it.at, p) }.minByOrNull { it.second }

    fun dronesFree(h: Hangar) = upgrades.dronesPerHangar - scans.count { it.hangar == h }

    fun scanProgress(signal: Signal): Progress? = scans.firstOrNull { it.signal == signal }?.let { Progress(it.hangar, 1 - it.left / it.total, it.left) }
    fun drillProgress(deposit: Deposit): Progress? = drills.firstOrNull { it.deposit == deposit }?.let { Progress(null, 1 - it.left / it.total, it.left) }
    fun drillProgress(d: Discovery): Progress? = drills.firstOrNull { it.discovery == d }?.let { Progress(null, 1 - it.left / it.total, it.left) }
    val scansUnderWay: List<Signal> get() = scans.mapNotNull { it.signal }

    fun scanning(signal: Signal) = scans.any { it.signal == signal }
    fun scanLeft(signal: Signal) = scans.firstOrNull { it.signal == signal }?.left
    val revealedDeposits get() = geology.deposits.filter { it.revealed }

    // ------------------------------------------------------------------------------------------------ time

    /** Run [seconds] of real time (only while the game is open). */
    fun advance(seconds: Double): List<SurveyEvent> {
        val ev = ArrayList<SurveyEvent>()
        for (s in satellites) {
            if (s.done) continue
            val before = s.progress
            s.progress = min(1.0, s.progress + seconds / stripSeconds)
            val found = map(s, before, s.progress)
            found.forEach { ev += SurveyEvent.SignalFound(s.id, it) }
            if (s.done) ev += SurveyEvent.StripMapped(s.id, signals.count { inStrip(s, it.at) && (it.focus == s.focus || it.unusual) })
        }
        for (j in scans.toList()) {
            j.left -= seconds
            if (j.left > 0) continue
            scans -= j
            val sig = j.signal!!
            sig.scanned = true
            val found = geology.deposits.filter {
                Geology.km(it.centre, sig.at) <= SCAN_RADIUS_KM + it.radiusKm && (!it.deep || upgrades.deepScan)
            }
            found.forEach { it.revealed = true }
            val odd = geology.discoveries.firstOrNull { Geology.km(it.centre, sig.at) <= SCAN_RADIUS_KM }
            odd?.noticed = true
            sig.found = found
            sig.oddity = odd
            ev += SurveyEvent.ScanDone(sig, found, odd)
        }
        for (j in drills.toList()) {
            j.left -= seconds
            if (j.left > 0) continue
            drills -= j
            j.deposit?.drilled = true
            var platinum: Deposit? = null
            j.discovery?.let { d ->
                d.identified = true
                if (d.kind == Oddity.ASTEROID_REMAINS) {
                    platinum = Deposit(geology.deposits.size + 1, Resource.PLATINUM, d.centre, 5.0, 4 + rnd.nextInt(2),
                        DepositSize.MEDIUM, d.centre, false).also { it.revealed = true; geology.deposits += it }
                }
            }
            ev += SurveyEvent.DrillDone(j.deposit, j.discovery, platinum)
        }
        return ev
    }

    // ------------------------------------------------------------------------------------------------ strips

    /** Is [p] inside the satellite's strip (the band either side of its orbit)? */
    fun inStrip(s: Satellite, p: V3) = abs(p.dot(s.normal)) <= sin(halfWidth)

    /** How far round the orbit [p] is (0 → 1), from where the orbit crosses the equator northbound. */
    fun along(s: Satellite, p: V3): Double {
        val node = V3(0.0, 1.0, 0.0).cross(s.normal).let { if (it.length() < 1e-9) V3(0.0, 0.0, 1.0) else it.norm() }
        val b = s.normal.cross(node)
        val q = p - s.normal * p.dot(s.normal)
        var a = atan2(q.dot(b), q.dot(node))
        if (a < 0) a += 2 * PI
        return a / (2 * PI)
    }

    /** A point on the satellite's orbit (ground track), [frac] of the way round from the northbound node. */
    fun track(s: Satellite, frac: Double): V3 = trackOf(s.normal, frac)

    /** Has this point been mapped by [s] so far? */
    fun mapped(s: Satellite, p: V3) = inStrip(s, p) && along(s, p) <= s.progress

    private fun map(s: Satellite, from: Double, to: Double): List<Signal> {
        val out = ArrayList<Signal>()
        fun passed(p: V3) = inStrip(s, p) && along(s, p).let { it > from && it <= to }
        for (d in geology.deposits) {
            if (d.resource !in s.focus.finds || (d.deep && !upgrades.deepScan)) continue
            if (!passed(d.centre)) continue
            val key = "d${d.id}${s.focus}"
            if (!signalled.add(key)) continue
            val score = d.stars + d.size.ordinal
            val st = if (score >= 5) Strength.STRONG else if (score >= 3) Strength.CLEAR else Strength.FAINT
            out += Signal(signals.size + out.size + 1, Geology.near(d.centre, SIGNAL_SPREAD_KM, rnd), s.focus, st, unusual = false)
        }
        for ((i, dc) in geology.decoys.withIndex()) {
            if (dc.second != s.focus || !passed(dc.first) || !signalled.add("x$i")) continue
            out += Signal(signals.size + out.size + 1, dc.first, s.focus, if (rnd.nextDouble() < 0.7) Strength.FAINT else Strength.CLEAR, unusual = false)
        }
        for (dc in geology.discoveries) {
            if (!passed(dc.centre) || !signalled.add("o${dc.id}")) continue
            // a rare-materials satellite picks out an old asteroid's platinum from orbit: it's noticed at once, ready to
            // test-drill, with no scan from a nearby outpost needed
            val seen = s.focus == Focus.RARE && dc.kind == Oddity.ASTEROID_REMAINS
            if (seen) dc.noticed = true
            out += Signal(signals.size + out.size + 1, Geology.near(dc.centre, SIGNAL_SPREAD_KM * 0.5, rnd), null,
                if (seen) Strength.STRONG else Strength.CLEAR, unusual = true).also { if (seen) it.oddity = dc }
        }
        signals += out
        return out
    }

    // ------------------------------------------------------------------------------------------------ saving

    /** Everything that changes as you play (the geology itself comes back from the seed). */
    fun save(): org.json.JSONObject {
        val o = org.json.JSONObject()
        fun v(p: V3) = org.json.JSONArray().put(p.x).put(p.y).put(p.z)
        o.put("sats", org.json.JSONArray().also { a ->
            for (s in satellites) a.put(org.json.JSONObject().put("id", s.id).put("n", v(s.normal)).put("f", s.focus.name).put("p", s.progress))
        })
        o.put("hangars", org.json.JSONArray().also { a -> for (h in hangars) a.put(org.json.JSONObject().put("id", h.id).put("at", v(h.at))) })
        o.put("signals", org.json.JSONArray().also { a ->
            for (g in signals) a.put(org.json.JSONObject().put("id", g.id).put("at", v(g.at)).put("f", g.focus?.name ?: "")
                .put("st", g.strength.name).put("u", g.unusual).put("sc", g.scanned)
                .put("found", org.json.JSONArray(g.found.map { it.id })).put("odd", g.oddity?.id ?: 0))
        })
        o.put("deposits", org.json.JSONArray().also { a ->
            for (d in geology.deposits) if (d.revealed || d.drilled || d.resource == Resource.PLATINUM || d.id > geology.placed) a.put(org.json.JSONObject()
                .put("id", d.id).put("r", d.revealed).put("d", d.drilled).put("res", d.resource.name).put("c", v(d.centre))
                .put("rad", d.radiusKm).put("st", d.stars).put("sz", d.size.name))
        })
        o.put("odd", org.json.JSONArray().also { a ->
            for (d in geology.discoveries) a.put(org.json.JSONObject().put("id", d.id).put("n", d.noticed).put("i", d.identified))
        })
        fun jobs(js: List<Job>) = org.json.JSONArray().also { a ->
            for (j in js) a.put(org.json.JSONObject().put("sig", j.signal?.id ?: 0).put("dep", j.deposit?.id ?: 0)
                .put("disc", j.discovery?.id ?: 0).put("h", j.hangar?.id ?: 0).put("left", j.left).put("total", j.total))
        }
        o.put("scans", jobs(scans))
        o.put("drills", jobs(drills))
        o.put("signalled", org.json.JSONArray(signalled.toList()))
        return o
    }

    fun restore(o: org.json.JSONObject) {
        fun v(a: org.json.JSONArray) = V3(a.getDouble(0), a.getDouble(1), a.getDouble(2))
        satellites.clear(); hangars.clear(); signals.clear(); scans.clear(); drills.clear(); signalled.clear()
        val ds = o.getJSONArray("deposits")
        for (i in 0 until ds.length()) {
            val d = ds.getJSONObject(i)
            var dep = geology.deposits.firstOrNull { it.id == d.getInt("id") }
            if (dep == null) {
                dep = Deposit(d.getInt("id"), Resource.valueOf(d.getString("res")), v(d.getJSONArray("c")), d.getDouble("rad"),
                    d.getInt("st"), DepositSize.valueOf(d.getString("sz")), v(d.getJSONArray("c")), false)
                geology.deposits += dep
            }
            dep.revealed = d.getBoolean("r")
            dep.drilled = d.getBoolean("d")
        }
        val od = o.getJSONArray("odd")
        for (i in 0 until od.length()) {
            val d = od.getJSONObject(i)
            geology.discoveries.firstOrNull { it.id == d.getInt("id") }?.let { it.noticed = d.getBoolean("n"); it.identified = d.getBoolean("i") }
        }
        val ss = o.getJSONArray("sats")
        for (i in 0 until ss.length()) {
            val s = ss.getJSONObject(i)
            satellites += Satellite(s.getInt("id"), v(s.getJSONArray("n")), Focus.valueOf(s.getString("f"))).also { it.progress = s.getDouble("p") }
        }
        val hs = o.getJSONArray("hangars")
        for (i in 0 until hs.length()) { val h = hs.getJSONObject(i); hangars += Hangar(h.getInt("id"), v(h.getJSONArray("at"))) }
        val gs = o.getJSONArray("signals")
        for (i in 0 until gs.length()) {
            val g = gs.getJSONObject(i)
            val f = g.getString("f")
            val sig = Signal(g.getInt("id"), v(g.getJSONArray("at")), if (f.isEmpty()) null else Focus.valueOf(f), Strength.valueOf(g.getString("st")), g.getBoolean("u"))
            sig.scanned = g.getBoolean("sc")
            val fa = g.getJSONArray("found")
            sig.found = (0 until fa.length()).mapNotNull { k -> geology.deposits.firstOrNull { it.id == fa.getInt(k) } }
            val odd = g.getInt("odd")
            sig.oddity = geology.discoveries.firstOrNull { it.id == odd }
            signals += sig
        }
        fun loadJobs(a: org.json.JSONArray, into: MutableList<Job>) {
            for (i in 0 until a.length()) {
                val j = a.getJSONObject(i)
                val job = Job(signals.firstOrNull { it.id == j.getInt("sig") }, geology.deposits.firstOrNull { it.id == j.getInt("dep") },
                    geology.discoveries.firstOrNull { it.id == j.getInt("disc") }, hangars.firstOrNull { it.id == j.getInt("h") }, j.getDouble("total"))
                job.left = j.getDouble("left")
                into += job
            }
        }
        loadJobs(o.getJSONArray("scans"), scans)
        loadJobs(o.getJSONArray("drills"), drills)
        val sd = o.getJSONArray("signalled")
        for (i in 0 until sd.length()) signalled += sd.getString(i)
    }

    companion object {
        /** A whole strip: about 17 minutes of play. */
        const val STRIP_SECONDS = 17 * 60.0
        const val SCAN_MIN = 5 * 60.0
        const val SCAN_MAX = 10 * 60.0
        /** Small, medium and large deposits: 10, 15 and 20 minutes. */
        val DRILL_SECONDS = doubleArrayOf(10 * 60.0, 15 * 60.0, 20 * 60.0)
        /** A scan covers this far round the signal. */
        const val SCAN_RADIUS_KM = 30.0
        /** A signal sits within this of what it's from. */
        const val SIGNAL_SPREAD_KM = 18.0
        /** A mine this close to a drilled sweet spot gets the extra star. */
        const val SWEET_KM = 2.0
        const val SCAN_FUEL = 10.0

        /** The half-width of a strip, as an angle at the Moon's centre. */
        fun halfAngle(widthKm: Double) = widthKm / 2 / Geology.R_KM

        /** A point on the great circle with this normal, [frac] of the way round from where it crosses the equator northbound. */
        fun trackOf(normal: V3, frac: Double): V3 {
            val node = V3(0.0, 1.0, 0.0).cross(normal).let { if (it.length() < 1e-9) V3(0.0, 0.0, 1.0) else it.norm() }
            val b = normal.cross(node)
            val a = frac * 2 * PI
            return (node * cos(a) + b * sin(a)).norm()
        }

        fun orbitNormal(inclinationDeg: Double, nodeLonDeg: Double): V3 {
            val node = Geology.dir(0.0, nodeLonDeg)
            return Quat.axisAngle(node, Math.toRadians(inclinationDeg)).rotate(V3(0.0, 1.0, 0.0)).norm()
        }
    }
}
