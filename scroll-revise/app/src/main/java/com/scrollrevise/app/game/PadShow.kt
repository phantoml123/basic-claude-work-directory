package com.scrollrevise.app.game

import kotlin.math.max

/**
 * What the rocket pads on a world are doing right now, worked out from the game itself (so it's right however long the
 * game was closed): a cargo rocket rising out of a Launch Pad and firing off, or coming down onto a Landing Pad and
 * sinking inside it to unload, then taking off again for home.
 *
 * Every pad has one bay, whatever its level: a Launch Pad's level sets how many rockets it has, and they take turns in
 * the bay, one at a time (a take-off waits until the one before has gone). The bay is a shaft under two flush doors:
 * they slide open under the deck, a lift carries the rocket up out of the shaft (or down into it), and they close again.
 */
object PadShow {
    /** Seconds a take-off takes on screen: doors open, the rocket rises, fires and climbs away, doors close. */
    const val DEPART = 9.0
    /** Seconds a landing takes: it comes down, settles, sinks into its shaft, and the doors close over it. */
    const val ARRIVE = 9.0
    /** Seconds between a rocket sinking in to unload and rising again to fly home. */
    const val UNLOAD = 4.0
    /** How far below the deck a rocket waits inside its shaft. */
    const val STOWED = -0.9
    /** How high a rocket is when it's out of sight (taking off) or first comes into view (landing). */
    const val SKY = 14.0
    /** Where a bay's lift waits when nothing's using it: just under the closed doors (as it is in the model). */
    const val LIFT_REST = -0.025

    /**
     * A bay's rocket height (below 0: inside the shaft), how far open its doors are (0..1), whether it's firing, and
     * the height of the top of the lift it stands on in the shaft.
     */
    data class Frame(val rocketZ: Double, val doors: Double, val thrust: Boolean, val lift: Double)

    /** One bay that's busy: which pad and bay, what it's doing, and a key for the rocket on screen. */
    data class Bay(val padId: Int, val bay: Int, val frame: Frame, val key: String)

    private fun smooth(x: Double): Double {
        val u = x.coerceIn(0.0, 1.0)
        return u * u * (3 - 2 * u)
    }

    /** [u] seconds into a take-off: the doors open, the lift brings the rocket up, it fires and climbs away, the lift
     *  sinks back down and the doors close. */
    fun departure(u: Double): Frame = when {
        u < 1.5 -> Frame(STOWED, smooth(u / 1.5), false, STOWED)
        u < 3.5 -> (STOWED * (1 - smooth((u - 1.5) / 2.0))).let { Frame(it, 1.0, false, it) }
        u < 4.5 -> Frame(0.0, 1.0, true, 0.0)
        else -> {
            val a = u - 4.5
            Frame(0.65 * a * a, if (u < 6.5) 1.0 else 1 - smooth((u - 6.5) / 1.5), true, STOWED * smooth((u - 4.9) / 1.5))
        }
    }

    /** [u] seconds into a landing: it comes down as the doors open and the lift rises to meet it, settles, and sinks
     *  into the shaft on the lift; then the doors close over it. */
    fun arrival(u: Double): Frame = when {
        u < 5.0 -> {
            val v = 1 - u / 5.0
            Frame(SKY * v * v, smooth((u - 2.0) / 1.2), true, STOWED * (1 - smooth((u - 3.2) / 1.5)))
        }
        u < 6.0 -> Frame(0.0, 1.0, false, 0.0)
        u < 8.0 -> (STOWED * smooth((u - 6.0) / 2.0)).let { Frame(it, 1.0, false, it) }
        else -> Frame(STOWED, 1 - smooth((u - 8.0) / 1.0), false, STOWED)
    }

    /** Bays a pad has: one, on a Launch Pad or a Landing Pad, whatever its level. */
    fun baysOf(p: Placed): Int {
        val t = MoonData.building(p.type)
        return if (t.padShips > 0 || t.landing) 1 else 0
    }

    /** How long a take-off can wait its turn for the bay and still be shown. */
    const val QUEUE = 8 * DEPART

    /** Something a bay has to show: a landing [ago] seconds in, or a take-off that was due [ago] seconds ago. */
    private class Due(val key: String, val ago: Double, val landing: Boolean)

    /** Every busy bay on [w] now. */
    fun busy(engine: GameEngine, w: WorldEngine): List<Bay> {
        val id = w.def.id
        val launch = w.state.buildings.filter { MoonData.building(it.type).padShips > 0 }.sortedBy { it.id }.map { it.id to 0 }
        val landing = w.state.buildings.filter { MoonData.building(it.type).landing }.sortedBy { it.id }.map { it.id to 0 } + launch
        val dues = HashMap<Pair<Int, Int>, MutableList<Due>>()
        // Rockets that belong here: each pad's share of them, in order of when they were set going.
        if (launch.isNotEmpty()) {
            val mine = ArrayList<Pair<Int, Due?>>()
            for (r in engine.game.routes.filter { it.from == id }) {
                val travel = engine.routeTravel(r)
                mine += r.id to when {
                    2 * travel < DEPART + ARRIVE + UNLOAD -> null
                    r.t > 2 * travel - ARRIVE && r.t < 2 * travel -> Due("own${r.id}", r.t - (2 * travel - ARRIVE), true)
                    r.t > 0 && r.t < QUEUE -> Due("own${r.id}", r.t, false)
                    else -> null
                }
            }
            for (f in engine.game.flights.filter { it.from == id }) {
                val gone = Worlds.travelSeconds(f.from, f.to) - f.secondsLeft
                mine += f.id to (if (gone in 0.0..QUEUE) Due("own${f.id}", gone, false) else null)
            }
            for (a in engine.game.asteroidRuns.filter { it.from == id }) mine += a.id to when {
                a.state == RunState.OUT && a.t < QUEUE -> Due("own${a.id}", a.t, false)
                a.state == RunState.HOME && a.t > a.travel - ARRIVE -> Due("own${a.id}", a.t - (a.travel - ARRIVE), true)
                else -> null
            }
            for ((i, m) in mine.sortedBy { it.first }.withIndex()) {
                m.second?.let { dues.getOrPut(launch[i % launch.size]) { ArrayList() } += it }
            }
        }
        // Rockets from other worlds, landing to unload and taking off again for home.
        if (landing.isNotEmpty()) {
            for ((i, r) in engine.game.routes.filter { it.to == id }.sortedBy { it.id }.withIndex()) {
                val travel = engine.routeTravel(r)
                val d = when {
                    2 * travel < DEPART + ARRIVE + UNLOAD -> null
                    r.t > travel - ARRIVE && r.t <= travel -> Due("visit${r.id}", r.t - (travel - ARRIVE), true)
                    r.t > travel + UNLOAD && r.t < 2 * travel - ARRIVE -> Due("visit${r.id}", r.t - travel - UNLOAD, false)
                    else -> null
                } ?: continue
                dues.getOrPut(landing[i % landing.size]) { ArrayList() } += d
            }
        }
        val out = ArrayList<Bay>()
        for ((slot, list) in dues) {
            // A landing has the bay to itself; otherwise take-offs go one at a time, the longest waiting first.
            val land = list.filter { it.landing }.maxByOrNull { it.ago }
            if (land != null) {
                out += Bay(slot.first, slot.second, arrival(land.ago), land.key)
                continue
            }
            var free = Double.NEGATIVE_INFINITY // when the bay's next free, in seconds from now
            for (d in list.sortedByDescending { it.ago }) {
                val begin = max(-d.ago, free)
                if (begin > 0) break // its turn hasn't come yet
                if (-begin < DEPART) {
                    out += Bay(slot.first, slot.second, departure(-begin), d.key)
                    break
                }
                free = begin + DEPART
            }
        }
        return out
    }
}
