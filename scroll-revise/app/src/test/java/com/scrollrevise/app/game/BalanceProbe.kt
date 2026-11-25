package com.scrollrevise.app.game

import org.junit.Test
import java.util.concurrent.Executors

class BalanceProbe {
    @Test fun probe() {
        val pool = Executors.newFixedThreadPool(5)
        val runs = (1..6).map { seed -> seed to pool.submit<BalanceSim> { BalanceSim(BalanceSim.PROFILES[0], seed).run(400.0) } }
        pool.shutdown()
        for ((seed, f) in runs) {
            val s = f.get()
            val line = "venus whole ${"%.3f".format(s.offShare("venus"))}, mars whole ${"%.3f".format(s.offShare("mars"))}, venus sinking ${"%.3f".format(s.sinkShare())}\n    " + listOf("venus", "mars").joinToString("\n    ") { id ->
                val open = (s.openOffSeconds[id] ?: 0.0) / maxOf(1.0, s.openSeconds[id] ?: 0.0)
                val ob = s.openSeconds[id] ?: 0.0
                val on = s.openNightSeconds[id] ?: 0.0
                val offN = s.openOffNightSeconds[id] ?: 0.0
                val offD = (s.openOffSeconds[id] ?: 0.0) - offN
                val dusk = s.duskCharge[id].orEmpty()
                "$id building ${"%.3f".format(open)} [day ${"%.2f".format(offD / maxOf(1.0, ob - on))}, night ${"%.2f".format(offN / maxOf(1.0, on))}, " +
                    "full at dusk ${"%.2f".format(dusk.average())}, under 90% at dusk ${dusk.count { it < 0.9 }}/${dusk.size}]"
            }
            println("PROBE seed $seed: $line  hours ${"%.0f".format(s.totalHours())}")
        }
    }
}
