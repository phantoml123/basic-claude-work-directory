package com.scrollrevise.app.game

/**
 * What the rocket pads on a world are doing right now, worked out from the game itself (so it's right however long the
 * game was closed): a cargo rocket rising out of a Launch Pad and firing off, or coming down onto a Landing Pad and
 * sinking inside it to unload, then taking off again for home.
 *
 * A Launch Pad has one bay for each rocket its level lets out at once; a Landing Pad has one bay. Each bay is a shaft
 * under two doors: they slide open, the rocket rises out of the shaft (or sinks into it), and they close again.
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

    /** A bay's rocket height (below 0: inside the shaft), how far open its doors are (0..1), and whether it's firing. */
    data class Frame(val rocketZ: Double, val doors: Double, val thrust: Boolean)

    /** One bay that's busy: which pad and bay, what it's doing, and a key for the rocket on screen. */
    data class Bay(val padId: Int, val bay: Int, val frame: Frame, val key: String)

    private fun smooth(x: Double): Double {
        val u = x.coerceIn(0.0, 1.0)
        return u * u * (3 - 2 * u)
    }

    /** [u] seconds into a take-off. */
    fun departure(u: Double): Frame = when {
        u < 1.5 -> Frame(STOWED, smooth(u / 1.5), false)
        u < 3.5 -> Frame(STOWED * (1 - smooth((u - 1.5) / 2.0)), 1.0, false)
        u < 4.5 -> Frame(0.0, 1.0, true)
        else -> {
            val a = u - 4.5
            Frame(0.65 * a * a, if (u < 6.5) 1.0 else 1 - smooth((u - 6.5) / 1.5), true)
        }
    }

    /** [u] seconds into a landing. */
    fun arrival(u: Double): Frame = when {
        u < 5.0 -> {
            val v = 1 - u / 5.0
            Frame(SKY * v * v, smooth((u - 3.0) / 1.5), true)
        }
        u < 6.0 -> Frame(0.0, 1.0, false)
        u < 8.0 -> Frame(STOWED * smooth((u - 6.0) / 2.0), 1.0, false)
        else -> Frame(STOWED, 1 - smooth((u - 8.0) / 1.0), false)
    }

    /** Bays a pad shows: a Launch Pad one per level (one rocket at level 1, up to four), a Landing Pad one. */
    fun baysOf(p: Placed): Int {
        val t = MoonData.building(p.type)
        return when {
            t.padShips > 0 -> p.level.coerceIn(1, 4)
            t.landing -> 1
            else -> 0
        }
    }

    /** Every busy bay on [w] now. */
    fun busy(engine: GameEngine, w: WorldEngine): List<Bay> {
        val id = w.def.id
        val launch = w.state.buildings.filter { MoonData.building(it.type).padShips > 0 }.sortedBy { it.id }
            .flatMap { p -> (0 until baysOf(p)).map { p.id to it } }
        val landing = w.state.buildings.filter { MoonData.building(it.type).landing }.sortedBy { it.id }.map { it.id to 0 } + launch
        val out = ArrayList<Bay>()
        val used = HashSet<Pair<Int, Int>>()
        fun add(slot: Pair<Int, Int>, frame: Frame, key: String) {
            if (used.add(slot)) out += Bay(slot.first, slot.second, frame, key)
        }
        // Rockets that belong here: each has a bay of its own (in order of when they were set going).
        if (launch.isNotEmpty()) {
            data class Mine(val id: Int, val frames: () -> Frame?)
            val mine = ArrayList<Mine>()
            for (r in engine.game.routes.filter { it.from == id }) mine += Mine(r.id) {
                val travel = engine.routeTravel(r)
                when {
                    2 * travel < DEPART + ARRIVE + UNLOAD -> null
                    r.t > 0 && r.t < DEPART -> departure(r.t)
                    r.t > 2 * travel - ARRIVE && r.t < 2 * travel -> arrival(r.t - (2 * travel - ARRIVE))
                    else -> null
                }
            }
            for (f in engine.game.flights.filter { it.from == id }) mine += Mine(f.id) {
                val gone = Worlds.travelSeconds(f.from, f.to) - f.secondsLeft
                if (gone in 0.0..DEPART) departure(gone) else null
            }
            for (a in engine.game.asteroidRuns.filter { it.from == id }) mine += Mine(a.id) {
                when {
                    a.state == RunState.OUT && a.t < DEPART -> departure(a.t)
                    a.state == RunState.HOME && a.t > a.travel - ARRIVE -> arrival(a.t - (a.travel - ARRIVE))
                    else -> null
                }
            }
            for ((i, m) in mine.sortedBy { it.id }.withIndex()) m.frames()?.let { add(launch[i % launch.size], it, "own${m.id}") }
        }
        // Rockets from other worlds, landing to unload and taking off again for home.
        if (landing.isNotEmpty()) {
            for ((i, r) in engine.game.routes.filter { it.to == id }.sortedBy { it.id }.withIndex()) {
                val travel = engine.routeTravel(r)
                val frame = when {
                    2 * travel < DEPART + ARRIVE + UNLOAD -> null
                    r.t > travel - ARRIVE && r.t <= travel -> arrival(r.t - (travel - ARRIVE))
                    r.t > travel + UNLOAD && r.t < travel + UNLOAD + DEPART -> departure(r.t - travel - UNLOAD)
                    else -> null
                } ?: continue
                add(landing[i % landing.size], frame, "visit${r.id}")
            }
        }
        return out
    }
}
