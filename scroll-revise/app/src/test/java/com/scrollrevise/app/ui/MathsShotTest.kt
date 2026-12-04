package com.scrollrevise.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextInput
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

    private val file by lazy {
        val dir = listOf(File("src/main/assets/packs"), File("app/src/main/assets/packs")).first { it.isDirectory }
        dir.listFiles { f -> f.name.contains("differentiation") }!!.single()
    }
    private val pack by lazy { PackParser.parse(file.readText(), builtIn = true, imageRoot = "file:" + file.parentFile!!.absolutePath + "/") }

    /** The skill with this title (a card's prompt is its first version's question). */
    private fun skill(title: String): QuestionCard {
        val cards = org.json.JSONObject(file.readText()).getJSONArray("cards")
        val first = (0 until cards.length()).map { cards.getJSONObject(it) }
            .first { it.optString("type") == "skill" && it.optString("title") == title }
            .getJSONArray("instances").getJSONObject(0).getString("question")
        return pack.cards.filterIsInstance<QuestionCard>().first { it.isSkill && it.prompt == first }
    }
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

    private val on = System.getenv("SHOTS") == "1"

    @Test @Config(qualifiers = "w411dp-h1250dp-xxhdpi") fun question() {
        if (!on) return
        show(skill("Equation of a tangent").withVariant(4))
        rule.shot("maths-2-question")
    }

    private fun typeAndCheck(q: QuestionCard, vararg answers: String) {
        for ((k, a) in answers.withIndex()) rule.onAllNodes(hasSetTextAction())[k].performTextInput(a)
        rule.onNodeWithText("Check answer").performClick()
    }

    @Test @Config(qualifiers = "w411dp-h1250dp-xxhdpi") fun fullMarks() {
        if (!on) return
        val q = skill("Equation of a tangent").withVariant(4)
        show(q)
        typeAndCheck(q, q.skillVersion!!.answer.boxes.first().answer)
        rule.shot("maths-3-full-marks")
    }

    @Test @Config(qualifiers = "w411dp-h1450dp-xxhdpi") fun wrongThenTickTheWorking() {
        if (!on) return
        val q = skill("Equation of a tangent").withVariant(4)
        show(q, related = info("Tangent to a curve"))
        // The tangent through (a, f(a)) with the right gradient but y = mx + f(a): a known slip.
        typeAndCheck(q, q.skillVersion!!.slips.first().answer)
        rule.onAllNodesWithText("I got this")[0].performClick()
        rule.onAllNodesWithText("I got this")[0].performClick()
        rule.onAllNodesWithText("I got this")[0].performClick()
        rule.shot("maths-4-wrong-ticked")
    }

    @Test @Config(qualifiers = "w411dp-h1100dp-xxhdpi") fun inequality() {
        if (!on) return
        val q = skill("Where a cubic is increasing").withVariant(2)
        show(q)
        typeAndCheck(q, "x>0 or x<-2")
        rule.shot("maths-6-inequality")
    }

    @Test fun typing() {
        if (!on) return
        val q = skill("Power rule").withVariant(2)
        show(q)
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("-20x^3")
        rule.shot("maths-5-typing")
    }
}
