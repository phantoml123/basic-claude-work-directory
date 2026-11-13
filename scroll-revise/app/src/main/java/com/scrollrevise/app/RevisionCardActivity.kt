package com.scrollrevise.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.scrollrevise.app.ai.ModelStore
import com.scrollrevise.app.data.Card
import kotlinx.coroutines.launch
import com.scrollrevise.app.data.InfoCard
import com.scrollrevise.app.data.QuestionCard
import com.scrollrevise.app.ui.CardScreen
import com.scrollrevise.app.ui.EmptyCardScreen
import com.scrollrevise.app.ui.ScrollReviseTheme

/**
 * The black screen that appears between Shorts. Opening it sends YouTube to the background, which
 * pauses the video; finishing it drops you straight back where you were.
 *
 * Info cards can be dismissed straight away. Questions block the back button until answered
 * (pressing Home still works, but the question will be waiting for you next time).
 */
class RevisionCardActivity : ComponentActivity() {

    private val graph by lazy { AppGraph.get(this) }

    private var card by mutableStateOf<Card?>(null)
    private var answered by mutableStateOf(false)
    private var backPresses by mutableIntStateOf(0)
    // Game research for a written answer is banked per mark, as the marks come in.
    private var beforeWritten: com.scrollrevise.app.data.CardProgress? = null
    private var paidWritten = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK),
        )
        super.onCreate(savedInstanceState)

        if (savedInstanceState?.getBoolean(KEY_ANSWERED) == true) {
            finish() // Restored after the system killed us post-answer: nothing left to do.
            return
        }
        val restored = savedInstanceState?.getString(KEY_CARD)?.let(graph::findCard)
        showCard(restored ?: graph.pickCard())

        onBackPressedDispatcher.addCallback(this) {
            if (answered || card == null) finish() else backPresses++
        }

        setContent {
            ScrollReviseTheme {
                val current = card
                if (current == null) {
                    EmptyCardScreen(
                        onOpenApp = {
                            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            finish()
                        },
                        onClose = ::finish,
                    )
                } else {
                    key(current.id) {
                        val pack = graph.packFor(current)
                        val ai = graph.ai.takeIf { graph.settings.aiMarking && ModelStore.isReady(this) }
                        CardScreen(
                            card = current,
                            subject = pack?.subject.orEmpty(),
                            section = pack?.name.orEmpty(),
                            relatedInfo = (current as? QuestionCard)?.infoId?.let(graph::findCard) as? InfoCard,
                            backPresses = backPresses,
                            doneLabel = if (intent.getBooleanExtra(EXTRA_PREVIEW, false)) "Done" else "Back to Shorts",
                            onAnswered = { q, correct ->
                                val before = graph.progress[q.id]
                                if (!q.isWritten) graph.bankAnswer(q, before, correct)
                                else beforeWritten = before
                                graph.recordAnswer(q, correct)
                                answered = true
                            },
                            onMarks = { q, marks -> paidWritten = graph.bankMarks(q, beforeWritten ?: graph.progress[q.id], marks, paidWritten) },
                            onRegrade = { q, correct -> graph.regrade(q, correct) },
                            aiMark = ai?.let { it::mark },
                            aiWarmUp = ai?.let { it::warmUp },
                            onDone = ::finish,
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Another card was requested while this one was still around (e.g. you pressed Home on it).
        // An unanswered question stays; otherwise move on to a fresh card.
        if (answered) showCard(graph.pickCard())
    }

    private fun showCard(c: Card?) {
        beforeWritten = null
        paidWritten = 0
        card = c
        answered = c !is QuestionCard
        backPresses = 0
        if (resumed) timeCard()
    }

    // Revision time: counted while a card is on screen and you're using it (see RevisionClock).
    private var resumed = false

    private fun timeCard() {
        val c = card
        if (c == null) graph.clock.stop() else graph.clock.start(graph.subjectOf(c))
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        timeCard()
    }

    override fun onPause() {
        resumed = false
        graph.clock.stop()
        super.onPause()
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        graph.clock.activity()
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        graph.clock.activity() // typing an answer counts as being active
        return super.dispatchKeyEvent(event)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        card?.let { outState.putString(KEY_CARD, it.id) }
        outState.putBoolean(KEY_ANSWERED, answered && card is QuestionCard)
    }

    companion object {
        /** Opened from the app's own "Try a card" button rather than from YouTube. */
        const val EXTRA_PREVIEW = "preview"
        private const val KEY_CARD = "cardId"
        private const val KEY_ANSWERED = "answered"
    }

    override fun onDestroy() {
        // Free the AI model's memory (after any marking still in progress).
        graph.background.launch { graph.ai.release() }
        super.onDestroy()
    }
}
