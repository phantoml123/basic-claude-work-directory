package com.scrollrevise.app.game

import org.junit.Test
import java.io.File

/**
 * For tuning: plays just one profile (BALANCE_PROFILE, default 0, the main player) and writes its
 * report to app/build/balance-quick.md. No checks; run it on its own:
 *   ./gradlew testDebugUnitTest --tests '*BalanceQuickTest*'
 */
class BalanceQuickTest {
    @Test fun quick() {
        val i = System.getenv("BALANCE_PROFILE")?.toIntOrNull() ?: 0
        val s = BalanceSim(BalanceSim.PROFILES[i]).run(400.0)
        File("build").mkdirs()
        File("build/balance-quick.md").writeText(s.report())
    }
}
