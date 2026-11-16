package com.scrollrevise.app.game.ui

import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.scrollrevise.app.AppGraph
import com.scrollrevise.app.game.GameSession
import com.scrollrevise.app.game.Res
import com.scrollrevise.app.game.Research
import com.scrollrevise.app.ui.shot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The game's screens drawn for real (Robolectric's native graphics) over a picture of a base, saved to app/build/shots/
 * to look at. The backdrop is SHOT_BG if set (a render of the scenery), or a plain night sky.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class GameUiShotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** A Moon base a few hours in: some research done, a handful of buildings, materials coming in. */
    private fun midGame(): GameSession {
        val ctx = rule.activity
        File(ctx.filesDir, "game").deleteRecursively()
        val s = GameSession(ctx, AppGraph.get(ctx))
        val e = s.engine
        val m = s.world
        Research.entries.forEach { e.addResearch(it, 5000.0) }
        Res.entries.forEach { m.state.resources[it] = 400.0 }
        var more = true
        var n = 0
        while (more && n < 14) {
            more = false
            for (t in m.def.techs) if (n < 14 && m.techAvailable(t) && m.research(t) == null) { n++; more = true }
        }
        for ((type, x, y) in listOf(Triple("drill", 1, 0), Triple("solar", 0, 1), Triple("solar", -1, 1), Triple("smelter", -1, 0),
            Triple("battery", 1, 1), Triple("lab", 0, -1))) {
            m.build(type, x, y)
        }
        m.upgrade(m.state.buildings.first { it.type == "drill" })
        m.state.resources.keys.forEach { m.state.resources[it] = 0.0 }
        m.state.resources[Res.REGOLITH] = 186.0
        m.state.resources[Res.METAL] = 42.0
        m.state.resources[Res.ICE] = 12.0
        Research.entries.forEach { e.addResearch(it, -e.game.research.getValue(it)) }
        e.addResearch(Research.BITS, 128.0)
        e.addResearch(Research.SPARKS, 64.0)
        e.addResearch(Research.PROOFS, 211.0)
        repeat(5) { s.tick(1.0) }
        return s
    }

    @Composable
    private fun Backdrop(content: @Composable () -> Unit) {
        val bg = System.getenv("SHOT_BG")?.let { p -> runCatching { BitmapFactory.decodeFile(p)?.asImageBitmap() }.getOrNull() }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0B1030), Color(0xFF39404F))))) {
            if (bg != null) Image(bg, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            content()
        }
    }

    @Test fun hud() {
        val s = midGame()
        rule.setContent {
            Backdrop {
                Column(Modifier.statusBarsPadding()) { TopHud(s, onClose = {}, onWorlds = {}) }
                Box(Modifier.fillMaxSize().navigationBarsPadding().padding(10.dp), contentAlignment = Alignment.BottomCenter) {
                    BottomBar({}, {}, {})
                }
            }
        }
        rule.shot("game-hud")
    }

    @Test fun buildTray() {
        val s = midGame()
        rule.setContent {
            Backdrop {
                Column(Modifier.statusBarsPadding()) { TopHud(s, onClose = {}, onWorlds = {}) }
                Box(Modifier.fillMaxSize().navigationBarsPadding().padding(10.dp), contentAlignment = Alignment.BottomCenter) {
                    BuildTray(s, turned = false, onTurn = {}, onClose = {}, dragging = null, onDragStart = { _, _ -> }, onDrag = {}, onDrop = {},
                        onCancel = {}, onTap = {})
                }
            }
        }
        rule.shot("game-build-tray")
    }

    @Test fun buildingPanel() {
        val s = midGame()
        val drill = s.world.state.buildings.first { it.type == "drill" }
        rule.setContent {
            Backdrop {
                Column(Modifier.statusBarsPadding()) { TopHud(s, onClose = {}, onWorlds = {}) }
                Box(Modifier.fillMaxSize().navigationBarsPadding().padding(10.dp), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth()) { BuildingPanel(s, drill, onMove = {}, onClose = {}, onWorlds = {}) }
                }
            }
        }
        rule.shot("game-building")
    }

    @Test fun techTree() {
        val s = midGame()
        rule.setContent { TechTreeSheet(s, onClose = {}) }
        rule.shot("game-tech-tree")
    }
}
