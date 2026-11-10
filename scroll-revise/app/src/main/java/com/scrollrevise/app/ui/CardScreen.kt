package com.scrollrevise.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.data.AnswerMarker
import com.scrollrevise.app.data.Card
import com.scrollrevise.app.data.InfoCard
import com.scrollrevise.app.data.QuestionCard
import kotlinx.coroutines.delay

/** What happened when a question was answered. */
data class Outcome(
    val correct: Boolean,
    val typo: Boolean = false,
    val chosen: Int? = null,
    val typed: String? = null,
    val gaveUp: Boolean = false,
)

/** Full-screen black card. [backPresses] goes up each time back is pressed on an unanswered question. */
@Composable
fun CardScreen(
    card: Card,
    /** For a question: the fact it's about, shown as a reminder if you get it wrong. */
    relatedInfo: InfoCard?,
    backPresses: Int,
    onAnswered: (QuestionCard, Boolean) -> Unit,
    onDone: () -> Unit,
    doneLabel: String = "Back to Shorts",
) {
    // Ignore taps for a moment so the tail end of a swipe can't dismiss the card by accident.
    var armed by remember(card.id) { mutableStateOf(false) }
    LaunchedEffect(card.id) {
        delay(700)
        armed = true
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .safeDrawingPadding()
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
                when (card) {
                    is InfoCard -> InfoBody(card)
                    is QuestionCard -> QuestionBody(card, relatedInfo, armed, backPresses, doneLabel, onAnswered, onDone)
                }
            }
        }
        if (card is InfoCard) {
            Button(
                onClick = onDone,
                enabled = armed,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(
                    if (doneLabel == "Done") "Got it" else "Got it — back to Shorts",
                    fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun InfoBody(card: InfoCard) {
    if (card.image != null) {
        AnimatedImage(card.image, Modifier.fillMaxWidth().padding(bottom = 20.dp))
    }
    if (card.title != null) {
        Text(card.title, color = Palette.Text, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
    }
    Text(card.text, color = Palette.Text.copy(alpha = 0.92f), fontSize = 20.sp, lineHeight = 30.sp)
}

@Composable
private fun QuestionBody(
    card: QuestionCard,
    relatedInfo: InfoCard?,
    armed: Boolean,
    backPresses: Int,
    doneLabel: String,
    onAnswered: (QuestionCard, Boolean) -> Unit,
    onDone: () -> Unit,
) {
    var outcome by remember(card.id) { mutableStateOf<Outcome?>(null) }
    fun answer(o: Outcome) {
        if (outcome != null) return
        outcome = o
        onAnswered(card, o.correct)
    }

    if (card.image != null) {
        AnimatedImage(card.image, Modifier.fillMaxWidth().padding(bottom = 20.dp))
    }
    Text(card.prompt, color = Palette.Text, fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(24.dp))

    if (card.isMultipleChoice) {
        MultipleChoice(card, outcome, armed) { i -> answer(Outcome(correct = i == card.correctChoice, chosen = i)) }
    } else {
        TypedAnswer(card, outcome, armed) { text ->
            val result = AnswerMarker.mark(text, card)
            answer(
                Outcome(
                    correct = result.isCorrect,
                    typo = result.verdict == AnswerMarker.Verdict.CORRECT_WITH_TYPO,
                    typed = text,
                )
            )
        }
    }

    val o = outcome
    if (o == null) {
        if (!card.isMultipleChoice) {
            TextButton(
                onClick = { answer(Outcome(correct = false, gaveUp = true)) },
                enabled = armed,
                modifier = Modifier.padding(top = 4.dp),
            ) { Text("I don't know — show me", color = Palette.TextMuted) }
        }
        NudgeHint(backPresses)
    }

    AnimatedVisibility(visible = o != null, enter = fadeIn() + slideInVertically { it / 4 }) {
        if (o != null) Feedback(card, o, relatedInfo, doneLabel, onDone)
    }
}

@Composable
private fun MultipleChoice(card: QuestionCard, outcome: Outcome?, armed: Boolean, onPick: (Int) -> Unit) {
    // Shuffle the options (except True/False style pairs) so you learn the answer, not its position.
    val order = rememberSaveable(card.id) {
        card.choices.indices.toList().let { if (it.size > 2) it.shuffled() else it }.toIntArray()
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (i in order) {
            val isRight = i == card.correctChoice
            val isChosen = outcome?.chosen == i
            val (border, fill, text) = when {
                outcome == null -> Triple(Palette.Outline, Color.Transparent, Palette.Text)
                isRight -> Triple(Palette.Accent, Palette.Accent.copy(alpha = 0.18f), Palette.Accent)
                isChosen -> Triple(Palette.Wrong, Palette.Wrong.copy(alpha = 0.16f), Palette.Wrong)
                else -> Triple(Palette.Outline.copy(alpha = 0.5f), Color.Transparent, Palette.TextMuted.copy(alpha = 0.6f))
            }
            OutlinedButton(
                onClick = { onPick(i) },
                enabled = armed && outcome == null,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, border),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = fill,
                    contentColor = text,
                    disabledContainerColor = fill,
                    disabledContentColor = if (outcome == null) Palette.Text.copy(alpha = 0.7f) else text,
                ),
            ) {
                Text(
                    card.choices[i],
                    fontSize = 18.sp,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun TypedAnswer(card: QuestionCard, outcome: Outcome?, armed: Boolean, onSubmit: (String) -> Unit) {
    var text by rememberSaveable(card.id) { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(card.id) {
        delay(750)
        runCatching { focus.requestFocus() }
    }
    val submit = { if (armed && text.isNotBlank()) onSubmit(text.trim()) }

    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        enabled = outcome == null,
        singleLine = true,
        placeholder = { Text("Type your answer") },
        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 20.sp, color = Palette.Text),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { submit() }),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Palette.Accent,
            unfocusedBorderColor = Palette.Outline,
            disabledBorderColor = when {
                outcome == null -> Palette.Outline
                outcome.correct -> Palette.Accent
                else -> Palette.Wrong
            },
            disabledTextColor = Palette.Text,
            cursorColor = Palette.Accent,
        ),
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
    )
    if (outcome == null) {
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = submit,
            enabled = armed && text.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp),
        ) { Text("Check answer", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun NudgeHint(backPresses: Int) {
    val shake = remember { Animatable(0f) }
    LaunchedEffect(backPresses) {
        if (backPresses == 0) return@LaunchedEffect
        for (x in listOf(14f, -12f, 9f, -6f, 3f, 0f)) shake.animateTo(x)
    }
    Text(
        "Answer to carry on",
        color = if (backPresses > 0) Palette.Wrong else Palette.TextMuted.copy(alpha = 0.7f),
        fontSize = 14.sp,
        modifier = Modifier.padding(top = 16.dp).offset(x = shake.value.dp),
    )
}

@Composable
private fun Feedback(card: QuestionCard, o: Outcome, relatedInfo: InfoCard?, doneLabel: String, onDone: () -> Unit) {
    Column(Modifier.padding(top = 24.dp)) {
        val headline = when {
            o.correct && o.typo -> "Correct! (check the spelling)"
            o.correct -> "Correct!"
            o.gaveUp -> "Here's the answer"
            else -> "Not quite"
        }
        Text(
            headline,
            color = if (o.correct) Palette.Accent else Palette.Wrong,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
        )
        if (!card.isMultipleChoice && (!o.correct || o.typo)) {
            Spacer(Modifier.height(6.dp))
            Text("Answer: ${card.displayAnswer}", color = Palette.Text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        }
        if (card.explanation != null) {
            Spacer(Modifier.height(10.dp))
            Text(card.explanation, color = Palette.Text.copy(alpha = 0.85f), fontSize = 17.sp, lineHeight = 25.sp)
        }
        if (!o.correct && relatedInfo != null) {
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Palette.Surface, RoundedCornerShape(14.dp))
                    .padding(14.dp)
            ) {
                Text("Remember", color = Palette.Info, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (relatedInfo.title != null) {
                    Text(relatedInfo.title, color = Palette.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(relatedInfo.text, color = Palette.Text.copy(alpha = 0.85f), fontSize = 15.sp, lineHeight = 22.sp)
            }
        }
        if (!o.correct) {
            Spacer(Modifier.height(8.dp))
            Text(
                if (relatedInfo != null) "You'll see this fact again next, then this question comes back."
                else "This one will come back again soon.",
                color = Palette.TextMuted, fontSize = 14.sp,
            )
        }
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            shape = RoundedCornerShape(16.dp),
        ) { Text(doneLabel, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
    }
}

/** Shown if revision mode fires but no subjects are switched on. */
@Composable
fun EmptyCardScreen(onOpenApp: () -> Unit, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().padding(28.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("No subjects switched on", color = Palette.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text("Open ScrollRevise and tick at least one subject.", color = Palette.TextMuted, fontSize = 18.sp)
        Spacer(Modifier.height(28.dp))
        Button(onClick = onOpenApp, modifier = Modifier.fillMaxWidth()) { Text("Open ScrollRevise") }
        TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Close") }
    }
}
