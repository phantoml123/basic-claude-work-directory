package com.scrollrevise.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.scrollrevise.app.data.InfoCard
import com.scrollrevise.app.data.PackParser
import com.scrollrevise.app.data.QuestionCard
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Pictures of the Maths skill cards as the app draws them, into app/build/shots/ (opt-in: set SHOTS=1). Not a check,
 * just to look at.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class MathsShotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val pack by lazy {
        val dir = listOf(File("src/main/assets/packs"), File("app/src/main/assets/packs")).first { it.isDirectory }
        val f = dir.listFiles { f -> f.name.contains("differentiation") }!!.single()
        PackParser.parse(f.readText(), builtIn = true, imageRoot = "file:" + dir.absolutePath + "/")
    }

    private fun skill(name: String) = pack.cards.filterIsInstance<QuestionCard>().first { it.isSkill && it.skillVersions.first().question.contains(name) }
    private fun info(title: String) = pack.cards.filterIsInstance<InfoCard>().first { it.title == title }

    private fun show(card: com.scrollrevise.app.data.Card, related: InfoCard? = null) {
        rule.setContent {
            ScrollReviseTheme {
                CardScreen(card, related, backPresses = 0, onAnswered = { _, _ -> }, onDone = {}, subject = "MATHS B MEI (H640)",
                    section = "Pure: Differentiation")
            }
        }
        rule.mainClock.advanceTimeBy(1000)
    }

    private fun tap(text: String) = rule.onAllNodesWithText(text, useUnmergedTree = true)[0].performClick()

    private val on = System.getenv("SHOTS") == "1"

    @Test @Config(qualifiers = "w411dp-h1450dp-xxhdpi") fun workedExample() {
        if (!on) return
        show(info("Worked example: Equation of a tangent"))
        rule.shot("maths-1-worked-example")
    }

    @Test @Config(qualifiers = "w411dp-h1450dp-xxhdpi") fun firstTimeAsked() {
        if (!on) return
        val q = skill("tangent").withVariant(4).copy(fade = 1)
        show(q)
        rule.shot("maths-2-first-time")
    }

    @Test fun examStyleTyped() {
        if (!on) return
        val q = skill("Differentiate y =").withVariant(2).copy(fade = 0)
        show(q)
        val ans = q.skillVersion!!.answer.boxes.first().answer
        for (ch in ans.replace("-", "−")) tap(ch.toString())
        rule.shot("maths-3-typing")
        rule.onNodeWithText("Check").performClick()
        rule.shot("maths-4-right")
    }

    @Test @Config(qualifiers = "w411dp-h1250dp-xxhdpi") fun aKnownSlip() {
        if (!on) return
        val q = skill("Differentiate y =").withVariant(2).copy(fade = 0)
        show(q, related = info("The power rule"))
        val slip = q.skillVersion!!.slips.first().answer
        for (ch in slip.replace("-", "−")) tap(ch.toString())
        rule.onNodeWithText("Check").performClick()
        rule.shot("maths-5-slip")
    }
}
