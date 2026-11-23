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
        // Prices first, before anything is priced: LENGTH=1.5 WORLD_COST=mercury=0.85,mars=0.9
        System.getenv("LENGTH")?.toDoubleOrNull()?.let { Pace.LENGTH = it }
        System.getenv("WORLD_COST")?.split(",")?.filter { it.isNotBlank() }?.forEach { kv ->
            val (k, v) = kv.split("=").map { it.trim() }
            Pace.WORLD_COST[k] = v.toDouble()
        }
        val ids = (System.getenv("BALANCE_PROFILE") ?: "0").split(",").mapNotNull { it.trim().toIntOrNull() }
        // For trying settings without rebuilding: FLOW_RATES=METAL=0.15,moon.REGOLITH=0.05 POWER_USE=1.3 BALANCE_HOURS=35 ...
        System.getenv("FLOW_RATES")?.split(",")?.filter { it.isNotBlank() }?.forEach { kv ->
            val (k, v) = kv.split("=").map { it.trim() }
            GameEngine.FLOW_RATES[k] = v.toDouble()
        }
        // POWER_USES=all=1.5,venus=1
        System.getenv("POWER_USES")?.split(",")?.filter { it.isNotBlank() }?.forEach { kv ->
            val (k, v) = kv.split("=").map { it.trim() }
            GameEngine.POWER_USES[k] = v.toDouble()
        }
        System.getenv("STORAGE_SCALE")?.toDoubleOrNull()?.let { GameEngine.STORAGE_SCALE = it }
        System.getenv("FLOW_SCALE")?.toDoubleOrNull()?.let { GameEngine.FLOW_SCALE = it }
        System.getenv("SUN_HEAT")?.toDoubleOrNull()?.let { GameEngine.SUN_HEAT = it }
        System.getenv("WEIGHT")?.toDoubleOrNull()?.let { GameEngine.WEIGHT = it }
        System.getenv("MATERIAL_STEP")?.toDoubleOrNull()?.let { BuildingType.MATERIAL_STEP = it }
        System.getenv("MATERIAL_COPY")?.toDoubleOrNull()?.let { BuildingType.MATERIAL_COPY = it }
        val hours = System.getenv("BALANCE_HOURS")?.toDoubleOrNull() ?: 400.0
        // SEEDS=1,2,3: each profile with each seed (the simulated player's dice).
        val seeds = (System.getenv("SEEDS") ?: "1").split(",").mapNotNull { it.trim().toIntOrNull() }
        val jobs = ids.flatMap { i -> seeds.map { i to it } }
        val pool = Executors.newFixedThreadPool(jobs.size.coerceIn(1, 4))
        val runs = jobs.map { (i, seed) -> pool.submit<String> { BalanceSim(BalanceSim.PROFILES[i], seed).run(hours).report() } }
        pool.shutdown()
        pool.awaitTermination(2, TimeUnit.HOURS)
        File("build").mkdirs()
        File("build/balance-quick.md").writeText(runs.joinToString("\n") { it.get() })
    }
}
