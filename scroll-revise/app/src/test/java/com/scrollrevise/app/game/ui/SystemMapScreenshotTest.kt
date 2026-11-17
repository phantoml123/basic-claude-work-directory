package com.scrollrevise.app.game.ui

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.scrollrevise.app.game.Beam
import com.scrollrevise.app.game.Asteroid
import com.scrollrevise.app.game.AsteroidKind
import com.scrollrevise.app.game.AsteroidRun
import com.scrollrevise.app.game.RunState
import com.scrollrevise.app.game.Flight
import com.scrollrevise.app.game.GameEngine
import com.scrollrevise.app.game.GameState
import com.scrollrevise.app.game.Res
import com.scrollrevise.app.game.Route
import com.scrollrevise.app.game.SystemUpgrade
import com.scrollrevise.app.game.WorldState
import com.scrollrevise.app.game.Worlds
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Draws the Solar System map for real (Robolectric's native graphics) partway through the game, and
 * saves it to app/build/system-map.png to look at.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class SystemMapScreenshotTest {
    private fun midGame(): GameEngine {
        val g = GameEngine(GameState.newGame())
        val game = g.game
        for (id in listOf("mercury", "venus")) game.worlds[id] = WorldState.founded(id, game::newId)
        g.world("moon").state.capstoneDone = true
        g.world("mercury").state.capstoneDone = true
        g.world("venus").state.capstoneDone = true
        // Some of the Moon's and Mercury's techs and network research, so their rings are part full.
        g.world("moon").state.techs += g.world("moon").def.techs.take(18).map { it.id }
        g.world("mercury").state.techs += g.world("mercury").def.techs.take(14).map { it.id }
        game.upgrades[SystemUpgrade.get("sys_cargo").id] = 3
        game.upgrades[SystemUpgrade.get("sys_power").id] = 2
        game.active = "venus"
        game.stagesBuilt += listOf("asteroid_tracker", "transfer_relay")
        game.activeStage = "weather_relay"
        game.asteroids += Asteroid(game.newId(), "2041 A1", 2800.0, 4500.0, ring = 1.6, angle = 2.2, kind = AsteroidKind.PHYSICOID, size = 1.2)
        val waiting = Asteroid(game.newId(), "2041 B1", 2600.0, 4800.0, ring = 2.6, angle = 4.0, kind = AsteroidKind.MATHSTEROID, size = 1.0,
            claimed = true)
        game.asteroids += waiting
        game.asteroidRuns += AsteroidRun(game.newId(), waiting.id, waiting.name, waiting.kind, waiting.size, "moon", 300.0,
            state = RunState.WAITING)
        game.time = 3000.0
        game.beams += Beam(game.newId(), "mercury", 1, "venus", 2)
        game.routes += Route(game.newId(), "moon", "venus", Res.METAL, t = Worlds.travelSeconds("moon", "venus") * 0.4)
        game.flights += Flight(game.newId(), "venus", "mars", Worlds.travelSeconds("venus", "mars") * 0.6, emptyMap())
        return g
    }

    @Test fun drawTheMap() {
        val g = midGame()
        val density = 3f
        val w = (411 * density).toInt()
        val h = (891 * density).toInt()
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        canvas.drawColor(0xFF05060C.toInt())
        val context = RuntimeEnvironment.getApplication()
        val measurer = TextMeasurer(createFontFamilyResolver(context), Density(density), LayoutDirection.Ltr)
        CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(canvas), Size(w.toFloat(), h.toFloat())) {
            drawSystemMap(g, MapItem.World("venus"), 0f, Offset.Zero, measurer, ArrayList(),
                loadMapPictures { File("src/main/assets/$it").inputStream() })
        }
        File("build").mkdirs()
        File("build/system-map.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
