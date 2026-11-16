package com.scrollrevise.app.game

import org.junit.Test
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * For tuning: plays just some profiles (BALANCE_PROFILE, a comma-separated list of indexes; default 0,
 * the main player), in parallel, and writes their reports to app/build/balance-quick.md. No checks;
 * run it on its own:
 *   BALANCE_PROFILE=0,10 ./gradlew testDebugUnitTest --tests '*BalanceQuickTest*'
 */
class BalanceQuickTest {
    @Test fun quick() {
        val ids = (System.getenv("BALANCE_PROFILE") ?: "0").split(",").mapNotNull { it.trim().toIntOrNull() }
        // For trying settings without rebuilding: MATERIAL_RATES=moon=0.1,mercury=0.3 POWER_USE=1.3 BALANCE_HOURS=35 ...
        System.getenv("MATERIAL_RATES")?.split(",")?.forEach { kv ->
            val (k, v) = kv.split("=").map { it.trim() }
            GameEngine.MATERIAL_RATES[k] = v.toDouble()
        }
        System.getenv("POWER_USE")?.toDoubleOrNull()?.let { GameEngine.POWER_USE = it }
        System.getenv("RESOURCE_RATES")?.split(",")?.forEach { kv ->
            val (k, v) = kv.split("=").map { it.trim() }
            GameEngine.RESOURCE_RATES[Res.valueOf(k)] = v.toDouble()
        }
        val hours = System.getenv("BALANCE_HOURS")?.toDoubleOrNull() ?: 400.0
        val pool = Executors.newFixedThreadPool(ids.size.coerceIn(1, 5))
        val runs = ids.map { i -> pool.submit<String> { BalanceSim(BalanceSim.PROFILES[i]).run(hours).report() } }
        pool.shutdown()
        pool.awaitTermination(2, TimeUnit.HOURS)
        File("build").mkdirs()
        File("build/balance-quick.md").writeText(runs.joinToString("\n") { it.get() })
    }
}
