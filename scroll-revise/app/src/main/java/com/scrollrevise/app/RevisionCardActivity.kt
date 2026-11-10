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
import com.scrollrevise.app.data.Card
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
                        CardScreen(
                            card = current,
                            subject = graph.packFor(current)?.name.orEmpty(),
                            footer = footerText(),
                            backPresses = backPresses,
                            doneLabel = if (intent.getBooleanExtra(EXTRA_PREVIEW, false)) "Done" else "Back to Shorts",
                            onAnswered = { q, correct ->
                                graph.recordAnswer(q, correct)
                                answered = true
                            },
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
        card = c
        answered = c !is QuestionCard
        backPresses = 0
    }

    private fun footerText(): String {
        val s = graph.settings
        return when {
            s.streak >= 2 -> "${s.streak} in a row · ${s.correct}/${s.answered} correct overall"
            s.answered > 0 -> "${s.correct}/${s.answered} correct overall"
            else -> "Little and often adds up"
        }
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
}
