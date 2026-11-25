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
            val line = listOf("moon", "mercury", "venus", "mars").joinToString("  ") { id ->
                val open = (s.openOffSeconds[id] ?: 0.0) / maxOf(1.0, s.openSeconds[id] ?: 0.0)
                "$id ${"%.3f".format(s.offShare(id))} (building ${"%.3f".format(open)})"
            }
            println("PROBE seed $seed: $line  hours ${"%.0f".format(s.totalHours())}")
        }
    }
}
