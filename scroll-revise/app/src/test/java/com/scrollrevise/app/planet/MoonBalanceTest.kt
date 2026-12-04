package com.scrollrevise.app.planet

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The full Moon, played through by the balance simulator ([MoonBalance]) with a few kinds of player and saves. Writes
 * app/build/moon-balance.md. Checks the targets in docs/planet/15: the Mass Driver in 35 to 45 hours of revision for the
 * main player, the first mine inside 30 minutes, and no stalls.
 *
 *     MOON_BALANCE=1 ./gradlew testDebugUnitTest --tests '*MoonBalanceTest*'              # every player
 *     MOON_BALANCE=1 MOON_PLAYERS=0 MOON_SEEDS=7,8 MOON_LOG=1 ./gradlew ...                   # some, with their logs
 *
 * (Skipped unless MOON_BALANCE is set: a full run takes a few minutes.)
 */
class MoonBalanceTest {
    private val on = System.getenv("MOON_BALANCE") != null

    private val players = listOf(
        MoonBalance.Profile("Main player"),
        MoonBalance.Profile("Slow reviser (1 card a minute)", cardsPerMinute = 1.0),
        MoonBalance.Profile("Quick reviser (1.8 cards a minute)", cardsPerMinute = 1.8),
        MoonBalance.Profile("Revises the subjects in turn", needsDriven = false),
        MoonBalance.Profile("Upgrader", upgrader = true),
        MoonBalance.Profile("Looks in once a minute", decideEvery = 60),
    )

    @Test
    fun theWholeMoon() {
        if (!on) return
        val which = (System.getenv("MOON_PLAYERS") ?: "").split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
        val seeds = (System.getenv("MOON_SEEDS") ?: "7").split(",").map { it.trim().toLong() }
        val out = StringBuilder("# The Moon, played through\n\nFrom `MoonBalanceTest` (see docs/planet/15). Hours are hours of revision.\n\n")
        val results = ArrayList<MoonBalance>()
        for ((i, p) in players.withIndex()) {
            if (which.isNotEmpty() && i !in which) continue
            for (seed in seeds) {
                val t0 = System.nanoTime()
                val sim = MoonBalance(p, seed).run()
                results += sim
                out.append(sim.report())
                println(sim.report())
                println("(${(System.nanoTime() - t0) / 1_000_000_000} s)")
                if (System.getenv("MOON_LOG") != null) println(sim.fullLog())
            }
        }
        File("build").mkdirs()
        File("build/moon-balance.md").writeText(out.toString())
        val main = results.filter { it.profile.name == "Main player" }
        for (m in main) {
            assertTrue("main player finishes the Moon: ${m.stalled}", m.c.complete)
            val h = m.hours()
            assertTrue("the Moon in 35 to 45 hours: $h", h in 35.0..45.0)
            assertTrue("first mine inside 30 minutes", (m.milestones["First mine (ice) running"] ?: 99.0) <= 0.5)
        }
    }
}
