package com.scrollrevise.app.game

import org.junit.Test

class BalanceProbe {
    @Test fun probe() {
        val s = BalanceSim(BalanceSim.PROFILES[0]).run(400.0)
        for (id in listOf("moon", "mercury", "venus", "mars")) {
            val open = (s.openOffSeconds[id] ?: 0.0) / maxOf(1.0, s.openSeconds[id] ?: 0.0)
            val after = ((s.offSeconds[id] ?: 0.0) - (s.openOffSeconds[id] ?: 0.0)) /
                maxOf(1.0, (s.worldSeconds[id] ?: 0.0) - (s.openSeconds[id] ?: 0.0))
            println("PROBE $id: whole ${"%.3f".format(s.offShare(id))}, while being built ${"%.3f".format(open)}, after finished ${"%.3f".format(after)}")
        }
    }
}
