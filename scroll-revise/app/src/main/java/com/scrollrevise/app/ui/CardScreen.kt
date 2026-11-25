package com.scrollrevise.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.data.AnswerMarker
import com.scrollrevise.app.data.Card
import com.scrollrevise.app.data.InfoCard
import com.scrollrevise.app.data.QuestionCard
import com.scrollrevise.app.data.QuestionGrade
import androidx.compose.runtime.CompositionLocalProvider
import kotlinx.coroutines.delay
import kotlin.math.min
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * How a card looks. Shorts show it full screen on black; the game shows it on a glass panel over
 * your base, in the subject's colour, with its own header.
 */
data class CardLook(
    val background: Color = Color.Black,
    /** Boxes inside the card (the fact to remember, the model answer). */
    val surface: Color = Palette.Surface,
    /** Highlights: the subject line, focused answer boxes, "3 marks". */
    val accent: Color = Palette.Accent,
    val sidePadding: Int = 24,
    /** Replaces the subject and section header. */
    val header: (@Composable (subject: String, section: String) -> Unit)? = null,
)

val LocalCardLook = staticCompositionLocalOf { CardLook() }

/** A question's grade now (and as it was when the card came up), for the line under the result. */
private class Grades(val now: (QuestionCard) -> QuestionGrade, val before: QuestionGrade?)
private val LocalGrades = staticCompositionLocalOf<Grades?> { null }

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
    /** Written questions: the result changed because you gave yourself a mark the auto-marker missed. */
    onRegrade: (QuestionCard, Boolean) -> Unit = { _, _ -> },
    /** Shown at the top of the card: the subject and the section (topic) it's from. */
    subject: String = "",
    section: String = "",
    /** On-device AI marking for written answers: reports each point as it's checked; false if it couldn't mark. */
    aiMark: (suspend (QuestionCard, String, List<Boolean>, (Int, Boolean?) -> Unit) -> Boolean)? = null,
    /** Load the AI model in the background while you type. */
    aiWarmUp: (suspend (QuestionCard) -> Unit)? = null,
    /** Written questions: called whenever the marks awarded change (keywords, the AI, "I said this"). */
    onMarks: ((QuestionCard, Int) -> Unit)? = null,
    /** A written answer and its marks (called again if the marks change), for the written answer log. */
    onWritten: ((QuestionCard, String, Int) -> Unit)? = null,
    /** Pad for the system bars (off when the card sits inside another screen that already does). */
    systemInsets: Boolean = true,
    /** How well you know a question (its grade), shown with the result. */
    gradeOf: ((QuestionCard) -> QuestionGrade)? = null,
) {
    // Ignore taps for a moment so the tail end of a swipe can't dismiss the card by accident.
    var armed by remember(card.id) { mutableStateOf(false) }
    LaunchedEffect(card.id) {
        delay(700)
        armed = true
    }

    val look = LocalCardLook.current
    val gradeBefore = remember(card.id) { (card as? QuestionCard)?.let { q -> gradeOf?.invoke(q) } }
    CompositionLocalProvider(LocalGrades provides gradeOf?.let { Grades(it, gradeBefore) }) {
    Column(
        Modifier
            .fillMaxSize()
            .background(look.background)
            .then(if (systemInsets) Modifier.safeDrawingPadding() else Modifier)
            .imePadding()
            .padding(horizontal = look.sidePadding.dp, vertical = 16.dp)
    ) {
        look.header?.invoke(subject, section) ?: CardHeader(subject, section)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
                when (card) {
                    is InfoCard -> InfoBody(card)
                    is QuestionCard ->
                        if (card.isWritten) WrittenBody(card, relatedInfo, armed, backPresses, doneLabel, onAnswered, onRegrade, onDone, aiMark, aiWarmUp, onMarks, onWritten)
                        else QuestionBody(card, relatedInfo, armed, backPresses, doneLabel, onAnswered, onDone)
                }
                AskAi(card)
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
                    if (doneLabel == "Back to Shorts") "Got it — back to Shorts" else "Got it",
                    fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
    }
}

/**
 * "Oscillations: B (was C) · this question: answered 5 times, 80% right": the grade of the section this question is in,
 * now, and how much you've practised the question itself, under the result.
 */
@Composable
private fun GradeLine(card: QuestionCard) {
    val grades = LocalGrades.current ?: return
    val g = grades.now(card)
    val was = grades.before?.grade?.takeIf { it != g.grade }
    val text = buildString {
        if (g.section.isNotBlank()) append("${g.section}: ")
        append("${g.grade.label} (${Math.round(g.knowledge * 100)}%)")
        if (was != null) append(", was ${was.label}")
        append(" · this question: answered ${g.answers} time" + if (g.answers == 1) "" else "s")
        if (g.answers > 0) append(", ${Math.round(100.0 * g.right / g.answers)}% right")
    }
    Text(
        text, color = if (was != null && was < g.grade) LocalCardLook.current.accent else Palette.TextMuted, fontSize = 14.sp,
        fontWeight = if (was != null) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.padding(top = 8.dp),
    )
}

/** "PHYSICS A (H556)" over "5.3 Oscillations", so you know where a card fits. */
@Composable
private fun CardHeader(subject: String, section: String) {
    if (subject.isBlank() && section.isBlank()) return
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        if (subject.isNotBlank()) {
            Text(
                subject.uppercase(), color = LocalCardLook.current.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (section.isNotBlank()) {
            Text(
                section, color = Palette.TextMuted, fontSize = 15.sp, lineHeight = 20.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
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
    MathText(card.text, color = Palette.Text.copy(alpha = 0.92f), fontSize = 20.sp, lineHeight = 30.sp)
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
    var typed by rememberSaveable(card.id) { mutableStateOf("") }
    val typing = rememberTyping()
    fun answer(o: Outcome) {
        if (outcome != null) return
        outcome = o
        onAnswered(card, o.correct)
    }

    if (card.image != null) {
        AnimatedImage(card.image, Modifier.fillMaxWidth().padding(bottom = 20.dp))
    }
    Prompt(card.prompt)
    FormulaSheet(card.formulas)
    Spacer(Modifier.height(24.dp))

    if (card.isMultipleChoice) {
        MultipleChoice(card, outcome, armed) { i -> answer(Outcome(correct = i == card.correctChoice, chosen = i)) }
    } else {
        TypedAnswer(card, outcome, armed, typed, { typed = it; typing() }) { text ->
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
        if (card.wantsCalculator) {
            CalculatorSection(card.id, onUse = if (card.isMultipleChoice) null else { result -> typed = result })
        }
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
                MathText(
                    card.choices[i],
                    color = androidx.compose.material3.LocalContentColor.current,
                    fontSize = 18.sp,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun TypedAnswer(
    card: QuestionCard,
    outcome: Outcome?,
    armed: Boolean,
    text: String,
    onText: (String) -> Unit,
    onSubmit: (String) -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(card.id) {
        // Pop the keyboard up straight away, except on calculation questions (calculator first).
        if (card.wantsCalculator) return@LaunchedEffect
        delay(750)
        runCatching { focus.requestFocus() }
    }
    val submit = { if (armed && text.isNotBlank()) onSubmit(text.trim()) }

    OutlinedTextField(
        value = text,
        onValueChange = onText,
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
            focusedBorderColor = LocalCardLook.current.accent,
            unfocusedBorderColor = Palette.Outline,
            disabledBorderColor = when {
                outcome == null -> Palette.Outline
                outcome.correct -> Palette.Accent
                else -> Palette.Wrong
            },
            disabledTextColor = Palette.Text,
            cursorColor = LocalCardLook.current.accent,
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
        GradeLine(card)
        if (!card.isMultipleChoice && (!o.correct || o.typo)) {
            Spacer(Modifier.height(6.dp))
            Text("Answer: ${card.displayAnswer}", color = Palette.Text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        }
        if (card.explanation != null) {
            Spacer(Modifier.height(10.dp))
            MathText(card.explanation, color = Palette.Text.copy(alpha = 0.85f), fontSize = 17.sp, lineHeight = 25.sp)
        }
        WrongFooter(!o.correct, relatedInfo)
        DoneButton(doneLabel, onDone)
    }
}

@Composable
private fun Prompt(text: String) {
    val long = text.length > 90
    MathText(
        text,
        color = Palette.Text,
        fontSize = if (long) 21.sp else 26.sp,
        lineHeight = if (long) 29.sp else 34.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

/** After a wrong answer: the fact it was about, and what happens next. */
@Composable
private fun WrongFooter(wrong: Boolean, relatedInfo: InfoCard?) {
    if (!wrong) return
    if (relatedInfo != null) {
        Spacer(Modifier.height(16.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .background(LocalCardLook.current.surface, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Text("Remember", color = Palette.Info, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            if (relatedInfo.title != null) {
                Text(relatedInfo.title, color = Palette.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            MathText(relatedInfo.text, color = Palette.Text.copy(alpha = 0.85f), fontSize = 15.sp, lineHeight = 22.sp)
        }
    }
    Spacer(Modifier.height(8.dp))
    Text(
        if (relatedInfo != null) "You'll see this fact again next, then this question comes back."
        else "This one will come back again soon.",
        color = Palette.TextMuted, fontSize = 14.sp,
    )
}

@Composable
private fun DoneButton(label: String, onDone: () -> Unit) {
    Spacer(Modifier.height(24.dp))
    Button(
        onClick = onDone,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = RoundedCornerShape(16.dp),
    ) { Text(label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
}

/**
 * A written answer (a sentence or two), marked against the mark scheme's points. Missed a point
 * you think you made in different words? Tap "I said this" to give yourself the mark.
 */
@Composable
private fun WrittenBody(
    card: QuestionCard,
    relatedInfo: InfoCard?,
    armed: Boolean,
    backPresses: Int,
    doneLabel: String,
    onAnswered: (QuestionCard, Boolean) -> Unit,
    onRegrade: (QuestionCard, Boolean) -> Unit,
    onDone: () -> Unit,
    aiMark: (suspend (QuestionCard, String, List<Boolean>, (Int, Boolean?) -> Unit) -> Boolean)?,
    aiWarmUp: (suspend (QuestionCard) -> Unit)?,
    onMarks: ((QuestionCard, Int) -> Unit)?,
    onWritten: ((QuestionCard, String, Int) -> Unit)?,
) {
    var text by rememberSaveable(card.id) { mutableStateOf("") }
    val typing = rememberTyping()
    var awarded by remember(card.id) { mutableStateOf<List<Boolean>?>(null) }
    var gaveUp by remember(card.id) { mutableStateOf(false) }
    var aiState by remember(card.id) { mutableStateOf(AiCheck.Off) }
    var aiAdded by remember(card.id) { mutableStateOf(emptySet<Int>()) }
    var aiChecked by remember(card.id) { mutableStateOf(0) }
    var aiToCheck by remember(card.id) { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    fun score(hits: List<Boolean>) = min(card.marks, hits.count { it })
    LaunchedEffect(card.id, awarded) {
        awarded?.let {
            onMarks?.invoke(card, if (gaveUp) 0 else score(it))
            onWritten?.invoke(card, text, if (gaveUp) 0 else score(it))
        }
    }

    // Load the model and read the question ahead while you're reading and typing, so marking is quick.
    LaunchedEffect(card.id) { aiWarmUp?.invoke(card) }

    if (card.image != null) {
        AnimatedImage(card.image, Modifier.fillMaxWidth().padding(bottom = 20.dp))
    }
    Prompt(card.prompt)
    FormulaSheet(card.formulas)
    Text(
        "${card.marks} mark" + if (card.marks == 1) "" else "s",
        color = LocalCardLook.current.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 6.dp),
    )
    Spacer(Modifier.height(18.dp))

    val hits = awarded
    if (hits == null) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(card.id) {
            if (card.wantsCalculator) return@LaunchedEffect
            delay(750)
            runCatching { focus.requestFocus() }
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it; typing() },
            minLines = 4,
            maxLines = 10,
            placeholder = { Text("Write your answer (a sentence or two)") },
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 18.sp, lineHeight = 26.sp, color = Palette.Text),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = LocalCardLook.current.accent,
                unfocusedBorderColor = Palette.Outline,
                cursorColor = LocalCardLook.current.accent,
            ),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        if (card.wantsCalculator) {
            CalculatorSection(card.id, onUse = { result -> text = (text.trimEnd() + " " + result).trim() })
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                val marked = AnswerMarker.markWritten(text, card)
                awarded = marked
                val fullByKeywords = score(marked) >= card.marks
                onAnswered(card, fullByKeywords)
                // Keywords miss answers in your own words: let the on-device AI look for more marks.
                // It can only add marks, never take them away.
                if (aiMark != null && !fullByKeywords) {
                    aiState = AiCheck.Checking
                    aiToCheck = marked.count { !it }
                    val answer = text
                    scope.launch {
                        // It thinks about each point, so allow plenty of time (plus loading the model).
                        val finished = withTimeoutOrNull(30_000L + 120_000L * aiToCheck) {
                            aiMark(card, answer, marked) onPoint@{ i, given ->
                                if (given == null) return@onPoint
                                aiChecked++
                                val current = awarded ?: return@onPoint
                                if (given && !current[i]) {
                                    // Tick it straight away.
                                    val before = score(current) >= card.marks
                                    val updated = current.toMutableList().also { it[i] = true }
                                    awarded = updated
                                    aiAdded = aiAdded + i
                                    val after = score(updated) >= card.marks
                                    if (after != before) onRegrade(card, after)
                                }
                            }
                        }
                        aiState = when (finished) {
                            true -> AiCheck.Done
                            false -> AiCheck.Failed
                            null -> AiCheck.TimedOut
                        }
                    }
                }
            },
            enabled = armed && text.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp),
        ) { Text("Mark my answer", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
        TextButton(
            onClick = {
                gaveUp = true
                awarded = List(card.points.size) { false }
                onAnswered(card, false)
            },
            enabled = armed,
            modifier = Modifier.padding(top = 4.dp),
        ) { Text("I don't know — show me", color = Palette.TextMuted) }
        NudgeHint(backPresses)
        return
    }

    val got = score(hits)
    val full = got >= card.marks
    if (text.isNotBlank()) {
        Text(
            text,
            color = Palette.Text.copy(alpha = 0.75f), fontSize = 16.sp, lineHeight = 23.sp,
            modifier = Modifier
                .fillMaxWidth()
                .background(LocalCardLook.current.surface, RoundedCornerShape(12.dp))
                .padding(12.dp),
        )
        Spacer(Modifier.height(16.dp))
    }
    Text(
        when {
            gaveUp -> "Here's the mark scheme"
            full -> "Full marks! $got/${card.marks}"
            else -> "$got out of ${card.marks} marks"
        },
        color = when {
            full -> Palette.Accent
            got > 0 -> Palette.Partial
            else -> Palette.Wrong
        },
        fontSize = 24.sp, fontWeight = FontWeight.Bold,
    )
    AiCheckLine(aiState, aiAdded.size, aiChecked, aiToCheck)
    Spacer(Modifier.height(10.dp))
    if (card.marks < card.points.size) {
        Text("Any ${card.marks} of these:", color = Palette.TextMuted, fontSize = 14.sp)
        Spacer(Modifier.height(4.dp))
    }
    for ((i, point) in card.points.withIndex()) {
        val hit = hits[i]
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(vertical = 4.dp)) {
            Text(
                if (hit) "✓" else "✗",
                color = if (hit) Palette.Accent else Palette.Wrong,
                fontSize = 18.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.width(26.dp),
            )
            Column(Modifier.weight(1f)) {
                MathText(point.text, color = if (hit) Palette.Text else Palette.Text.copy(alpha = 0.8f), fontSize = 16.sp, lineHeight = 22.sp)
                if (i in aiAdded) {
                    Text("Given by the on-device AI", color = Palette.Info, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                }
                if (!hit && !gaveUp) {
                    Text(
                        "I said this",
                        color = Palette.Info, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .clickable {
                                val before = score(hits) >= card.marks
                                val updated = hits.toMutableList().also { it[i] = true }
                                awarded = updated
                                val after = score(updated) >= card.marks
                                if (after != before) onRegrade(card, after)
                            }
                            .padding(vertical = 4.dp),
                    )
                }
            }
        }
    }
    if (card.modelAnswer != null) {
        Spacer(Modifier.height(14.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .background(LocalCardLook.current.surface, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Text("Model answer", color = LocalCardLook.current.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            MathText(card.modelAnswer, color = Palette.Text.copy(alpha = 0.9f), fontSize = 15.sp, lineHeight = 22.sp)
        }
    }
    if (card.explanation != null) {
        Spacer(Modifier.height(10.dp))
        MathText(card.explanation, color = Palette.Text.copy(alpha = 0.85f), fontSize = 16.sp, lineHeight = 23.sp)
    }
    GradeLine(card)
    WrongFooter(!full, relatedInfo)
    DoneButton(doneLabel, onDone)
}

private enum class AiCheck { Off, Checking, Done, Failed, TimedOut }

/** What the on-device AI is doing with a written answer. */
@Composable
private fun AiCheckLine(state: AiCheck, added: Int, checked: Int, toCheck: Int) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val ai = remember { com.scrollrevise.app.AppGraph.get(context).ai }
    val reading = ai.reading
    val (message, color) = when (state) {
        AiCheck.Off -> return
        AiCheck.Checking -> when {
            ai.loading -> "Loading the on-device AI…"
            // Before it writes anything it reads the question, the mark scheme and your answer, which takes a while.
            reading != null -> "The on-device AI is reading your answer… ${(reading * 100).toInt()}%"
            toCheck > 1 -> "The on-device AI is thinking about point ${min(checked + 1, toCheck)} of $toCheck…"
            else -> "The on-device AI is thinking about your answer…"
        } to Palette.TextMuted
        AiCheck.Done ->
            if (added > 0) "The on-device AI found $added more mark" + (if (added == 1) "" else "s") + " in your wording." to Palette.Info
            else "The on-device AI checked your wording too." to Palette.TextMuted
        AiCheck.Failed -> "The AI couldn't check this one, so it's marked by keywords." to Palette.TextMuted
        AiCheck.TimedOut -> "The AI took too long, so this one's marked by keywords." to Palette.TextMuted
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
        if (state == AiCheck.Checking) {
            CircularProgressIndicator(Modifier.size(16.dp), color = Palette.Info, strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(message, color = color, fontSize = 14.sp, lineHeight = 19.sp)
    }
}

/**
 * Typing counts as being active for the revision timer (the on-screen keyboard's taps don't reach the app as touches,
 * so without this a long written answer would count as sitting idle).
 */
@Composable
private fun rememberTyping(): () -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember { { com.scrollrevise.app.AppGraph.get(context).clock.activity() } }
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

/** "Ask AI": ask the on-device model about this card (it won't give a question's answer away). */
@Composable
private fun AskAi(card: Card) {
    val context = androidx.compose.ui.platform.LocalContext.current
    if (!com.scrollrevise.app.ai.ModelStore.isReady(context)) return
    val ai = remember { com.scrollrevise.app.AppGraph.get(context).ai }
    var open by remember(card.id) { mutableStateOf(false) }
    var question by remember(card.id) { mutableStateOf("") }
    var reply by remember(card.id) { mutableStateOf<String?>(null) }
    var busy by remember(card.id) { mutableStateOf(false) }
    val typing = rememberTyping()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.material3.OutlinedButton(
        onClick = { open = !open },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.padding(top = 10.dp),
    ) { Text(if (open) "Hide Ask AI" else "Ask AI", color = Palette.Accent) }
    if (!open) return
    // Read the card ahead while you type your question, so only the question is left to read when you ask.
    LaunchedEffect(card.id) { ai.prepareAsk(card) }
    androidx.compose.material3.OutlinedTextField(
        value = question,
        onValueChange = { question = it; typing() },
        placeholder = { Text("Ask about this card") },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
    var seconds by remember(card.id) { mutableStateOf(0) }
    LaunchedEffect(busy) {
        seconds = 0
        while (busy) {
            delay(1000)
            seconds++
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        Button(
            onClick = {
                val q = question.trim()
                if (q.isEmpty() || busy) return@Button
                busy = true
                reply = null
                scope.launch {
                    // The answer appears as it's written (the model is big, so it takes a while: first it reads the
                    // card and your question, then it writes).
                    val got = ai.ask(card, q) { soFar -> reply = soFar }
                    reply = when {
                        got == null -> "The AI model isn't ready."
                        got.isBlank() -> "Stopped."
                        else -> got
                    }
                    busy = false
                }
            },
            enabled = !busy && question.isNotBlank(),
            shape = RoundedCornerShape(12.dp),
        ) { Text("Ask") }
        if (busy) {
            Spacer(Modifier.width(8.dp))
            androidx.compose.material3.OutlinedButton(onClick = { ai.stop() }, shape = RoundedCornerShape(12.dp)) { Text("Stop") }
        }
    }
    if (busy) {
        // What it's doing, and for how long: a 27-billion-parameter model on a phone is slow, but it isn't stuck.
        val reading = ai.reading
        val doing = when {
            ai.loading -> "Loading the AI…"
            reading != null -> "Reading the card and your question… ${(reading * 100).toInt()}%"
            reply.isNullOrEmpty() -> "Thinking…"
            else -> "Writing…"
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            CircularProgressIndicator(Modifier.size(16.dp), color = Palette.Info, strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text("$doing  ${seconds / 60}:${"%02d".format(seconds % 60)}", color = Palette.TextMuted, fontSize = 14.sp)
        }
    }
    reply?.let { Text(it.replace("$", ""), fontSize = 16.sp, color = Palette.Text, modifier = Modifier.padding(top = 10.dp)) }
}

/** A calculator for any question with numbers in it (not Computer Science), as well as ones marked as calculations. */
private val QuestionCard.wantsCalculator: Boolean
    get() = calculator || (!packId.contains("h446") && prompt.any { it.isDigit() })

/** The formulas from the exam's formula sheet that a question needs, so there's no looking them up. */
@Composable
private fun FormulaSheet(formulas: List<String>) {
    if (formulas.isEmpty()) return
    Column(
        Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .background(Palette.SurfaceHigh, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text("From the formula sheet", color = Palette.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        for (f in formulas) MathText(f, color = Palette.Text, fontSize = 17.sp, lineHeight = 24.sp, modifier = Modifier.padding(top = 6.dp))
    }
}
