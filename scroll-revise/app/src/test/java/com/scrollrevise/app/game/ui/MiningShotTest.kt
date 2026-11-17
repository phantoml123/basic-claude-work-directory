package com.scrollrevise.app.game.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.scrollrevise.app.AppGraph
import com.scrollrevise.app.game.Asteroid
import com.scrollrevise.app.game.AsteroidKind
import com.scrollrevise.app.game.AsteroidRun
import com.scrollrevise.app.game.GameSession
import com.scrollrevise.app.game.Res
import com.scrollrevise.app.game.RunState
import com.scrollrevise.app.ui.shot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The asteroid mining screen's panels, drawn for real and saved to app/build/shots/ to look at (the 3D rock can't be
 * drawn here, so the screen carries on without it, as it would if 3D failed on a phone).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class MiningShotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** A game with a rocket waiting at a Physicoid. */
    private fun waiting(): Pair<GameSession, Int> {
        val ctx = rule.activity
        File(ctx.filesDir, "game").deleteRecursively()
        val s = GameSession(ctx, AppGraph.get(ctx))
        val g = s.game
        val a = Asteroid(g.newId(), "2041 C3", 0.0, 5000.0, ring = 1.5, angle = 1.0, kind = AsteroidKind.PHYSICOID, size = 1.3,
            claimed = true)
        g.asteroids += a
        val run = AsteroidRun(g.newId(), a.id, a.name, a.kind, a.size, "moon", 300.0, state = RunState.WAITING)
        g.asteroidRuns += run
        return s to run.id
    }

    @Test fun introThenTheFirstQuestion() {
        val (s, id) = waiting()
        var closed = false
        rule.setContent { MiningScreen(s, AppGraph.get(rule.activity), id) { closed = true } }
        rule.waitForIdle()
        rule.shot("mining-intro")
        rule.onNodeWithText("START MINING").performClick()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1000)
        rule.shot("mining-question")
        assertEquals(false, closed)
        assertEquals(RunState.WAITING, s.game.asteroidRuns.single().state) // nothing settled until an answer
    }

    @Test fun theLoot() {
        val inside = linkedMapOf(Res.REGOLITH to 290.0, Res.METAL to 104.0, Res.ICE to 150.0, Res.SILICON to 36.0, Res.QUANTIUM to 2.0)
        val got = inside.toMutableMap().also { it[Res.REGOLITH] = 180.0 }
        rule.setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF020306))) {
                Box(Modifier.align(Alignment.BottomCenter).padding(10.dp)) {
                    LootPanel(got, inside, "The Moon", researchColor(AsteroidKind.PHYSICOID.research)) {}
                }
            }
        }
        rule.mainClock.advanceTimeBy(4000)
        rule.waitForIdle()
        rule.shot("mining-loot")
    }
}
