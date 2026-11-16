package com.scrollrevise.app.game.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.scrollrevise.app.AppGraph
import com.scrollrevise.app.game.GameSession
import com.scrollrevise.app.game.Research
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The numbers at the top of the game must change as soon as you earn research (they used to stay where they were). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class HudUpdatesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun researchShowsUpStraightAway() {
        val ctx = rule.activity
        val session = GameSession(ctx, AppGraph.get(ctx))
        rule.setContent {
            @Suppress("UNUSED_VARIABLE") val v = session.version // as the game screen does
            TopHud(session, onClose = {}, onWorlds = {})
        }
        rule.waitForIdle()
        assertEquals(0, rule.onAllNodesWithText("4321").fetchSemanticsNodes().size)
        session.engine.addResearch(Research.BITS, 4321.0 - session.game.research.getValue(Research.BITS))
        session.changed()
        rule.waitForIdle()
        assertEquals(1, rule.onAllNodesWithText("4321").fetchSemanticsNodes().size)
    }
}
