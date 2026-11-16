package com.scrollrevise.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.scrollrevise.app.AppGraph
import com.scrollrevise.app.CrashLog
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class HomeShotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun counterStoppedAndACrash() {
        val ctx = rule.activity
        File(ctx.filesDir, "last_crash.txt").writeText("ScrollRevise 0.9.0 crashed at 2026-11-16 12:40:00\nAndroid 15 (API 35)\n\njava.lang.IllegalStateException: example")
        val graph = AppGraph.get(ctx)
        graph.settings.enabled = true
        rule.setContent {
            ScrollReviseTheme {
                HomeScreen(graph, watcherEnabled = true, onOpenAccessibility = {}, onOpenAppInfo = {}, onImport = {}, onShowCard = {},
                    onDeletePack = {}, onCopyLog = {})
            }
        }
        rule.shot("home-stopped")
        CrashLog.clear(ctx)
    }
}
