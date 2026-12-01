package com.scrollrevise.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.data.BoxedLine
import com.scrollrevise.app.data.InfoCard
import com.scrollrevise.app.data.QuestionCard
import com.scrollrevise.app.data.SkillVersion
import com.scrollrevise.app.maths.BoxMarker

/** A skill question's marks, as in the exam: one for each marked step of the method, and one for the answer. */
internal val SkillVersion.marks: Int get() = steps.count { it.mark != "-" } + 1

/**
 * A maths skill question, set out as in the exam: the question (and its diagram) with its marks, then an answer line
 * ("y = ……") to type the answer on with the phone's keyboard. The working is yours to do, on paper or on the scratch
 * pad underneath. Checked, it shows the mark scheme: a mark for each step of the method and one for the answer, ticked
 * or crossed. A right answer gets them all. A wrong one loses the answer mark, and you tick the method marks your
 * working earned ("I got this"), as an examiner would; a known slip gets its own message.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SkillBody(
    card: QuestionCard,
    relatedInfo: InfoCard?,
    armed: Boolean,
    doneLabel: String,
    onAnswered: (QuestionCard, Boolean) -> Unit,
    onDone: () -> Unit,
    /** The on-device AI marking the working on the scratch pad (a picture of it): each method mark's verdict by step. */
    aiWorking: (suspend (String, SkillVersion, ByteArray, Int, Int) -> Map<Int, Boolean>?)? = null,
) {
    val version = card.skillVersion ?: return
    val key = card.id + "#" + card.variant
    val pad = remember(key) { ScratchState() }
    var aiState by remember(key) { mutableStateOf(WorkingCheck.Off) }
    var aiGiven by remember(key) { mutableStateOf(emptySet<Int>()) }
    val scope = rememberCoroutineScope()
    val answer = version.answer
    val typed = remember(key) { mutableStateMapOf<Int, String>() }
    var focused by remember(key) { mutableIntStateOf(0) }
    var results by remember(key) { mutableStateOf<List<BoxMarker.Result>?>(null) }
    var nudge by remember(key) { mutableStateOf<String?>(null) }
    var gaveUp by remember(key) { mutableStateOf(false) }
    var claimed by remember(key) { mutableStateOf(emptySet<Int>()) }
    val marks = version.marks

    fun check() {
        if (answer.boxes.indices.any { typed[it].isNullOrBlank() }) return
        val marked = answer.boxes.mapIndexed { k, box -> BoxMarker.mark(typed[k].orEmpty(), box) }
        // Something that can't be read, or a decimal where the exact form is wanted: say so and let them fix it.
        if (BoxMarker.Result.UNREADABLE in marked) {
            nudge = "That can't be read as maths: check the brackets and signs."
            return
        }
        if (BoxMarker.Result.NOT_EXACT in marked) {
            nudge = "Give it exactly (as a fraction, surd or in terms of π), not as a decimal."
            return
        }
        nudge = null
        results = marked
        val right = marked.all { it == BoxMarker.Result.RIGHT }
        onAnswered(card, right)
        // Wrong, with working on the pad: the on-device AI reads it for the method marks (it can only add marks).
        if (!right && aiWorking != null && !pad.isEmpty && WorkingPromptMarks(version) > 0) {
            val picture = pad.picture() ?: return
            aiState = WorkingCheck.Reading
            scope.launch {
                val verdicts = aiWorking(version.question, version, picture.first, picture.second, picture.third)
                if (verdicts == null) {
                    aiState = WorkingCheck.Failed
                } else {
                    val given = verdicts.filterValues { it }.keys
                    aiGiven = given
                    claimed = claimed + given
                    aiState = WorkingCheck.Done
                }
            }
        }
    }

    if (card.image != null) AnimatedImage(card.image, Modifier.fillMaxWidth().padding(bottom = 20.dp))
    Prompt(card.prompt)
    version.diagram?.let { DiagramView(it, Modifier.padding(top = 12.dp)) }
    FormulaSheet(card.formulas)
    Text(
        "$marks marks", color = LocalCardLook.current.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 6.dp),
    )
    Spacer(Modifier.height(18.dp))

    val marked = results
    if (marked == null) {
        AnswerLine(answer, typed, null, onFocus = { focused = it }, onDone = { check() })
        nudge?.let { Text(it, color = Palette.Partial, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp)) }
        Text(
            "Powers x^3 · roots sqrt(2) · π pi · fractions 3/4",
            color = Palette.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp),
        )
        // Every Maths paper allows a calculator.
        CalculatorSection(key, onUse = { result -> typed[focused] = typed[focused].orEmpty() + result })
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { check() },
            enabled = armed && answer.boxes.indices.all { !typed[it].isNullOrBlank() },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp),
        ) { Text("Check answer", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
        TextButton(
            onClick = {
                gaveUp = true
                results = answer.boxes.map { BoxMarker.Result.WRONG }
                onAnswered(card, false)
            },
            enabled = armed,
            modifier = Modifier.padding(top = 4.dp),
        ) { Text("I don't know — show me", color = Palette.TextMuted) }
        Spacer(Modifier.height(12.dp))
        ScratchPad(pad, version.question)
        return
    }

    // Marked: their answer, the marks, and the mark scheme.
    val right = marked.all { it == BoxMarker.Result.RIGHT }
    if (!gaveUp) AnswerLine(answer, typed, marked, onFocus = {}, onDone = {})
    val got = if (right) marks else claimed.size
    Text(
        when {
            gaveUp -> "Here's the mark scheme"
            right -> "Full marks! $marks/$marks"
            else -> "$got out of $marks marks"
        },
        color = when {
            right -> Palette.Accent
            got > 0 -> Palette.Partial
            else -> Palette.Wrong
        },
        fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp),
    )
    GradeLine(card)
    if (!right && !gaveUp) {
        BoxMarker.slip(answer.boxes.indices.map { typed[it].orEmpty() }, version)?.let {
            Text(it, color = Palette.Partial, fontSize = 17.sp, lineHeight = 24.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
    WorkingCheckLine(aiState, aiGiven.size)
    Spacer(Modifier.height(14.dp))
    Text("Mark scheme", color = Palette.TextMuted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    if (!right && !gaveUp && version.steps.isNotEmpty()) {
        Text(
            "Tap \"I got this\" for each step your working got right.",
            color = Palette.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp),
        )
    }
    for ((k, step) in version.steps.withIndex()) {
        if (step.mark == "-") continue
        MarkLine(step.mark, step, hit = right || k in claimed, claim = if (!right && !gaveUp && k !in claimed) ({ claimed = claimed + k }) else null,
            byAi = !right && k in aiGiven)
    }
    MarkLine(answer.mark, answer, hit = right, claim = null)
    if (!right) card.explanation?.let {
        MathText(it, color = Palette.Text.copy(alpha = 0.85f), fontSize = 16.sp, lineHeight = 24.sp, modifier = Modifier.padding(top = 12.dp))
    }
    WrongFooter(!right, relatedInfo)
    DoneButton(doneLabel, onDone)
}

/**
 * The answer line, as on an exam paper: its words ("y =", "( …, … ) and ( …, … )") with a place to type each answer,
 * on the phone's own keyboard. Once marked, each answer is green if right; if wrong, red, with the right one after it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnswerLine(
    line: BoxedLine,
    typed: MutableMap<Int, String>,
    results: List<BoxMarker.Result>?,
    onFocus: (Int) -> Unit,
    onDone: () -> Unit,
) {
    val focus = LocalFocusManager.current
    val parts = Regex("⟦(\\d+)⟧").split(line.text)
    val boxes = Regex("⟦(\\d+)⟧").findAll(line.text).map { it.groupValues[1].toInt() }.toList()
    val one = boxes.size == 1

    @Composable
    fun field(b: Int, modifier: Modifier) {
        val result = results?.getOrNull(b)
        val last = b == boxes.lastOrNull()
        OutlinedTextField(
            value = typed[b].orEmpty(),
            onValueChange = { typed[b] = it },
            enabled = results == null,
            singleLine = true,
            textStyle = TextStyle(fontSize = 20.sp, color = Palette.Text),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii,
                imeAction = if (last) ImeAction.Done else ImeAction.Next,
            ),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus(); onDone() }),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = LocalCardLook.current.accent,
                unfocusedBorderColor = Palette.Outline,
                disabledBorderColor = when (result) {
                    null -> Palette.Outline
                    BoxMarker.Result.RIGHT -> Palette.Accent
                    else -> Palette.Wrong
                },
                disabledTextColor = Palette.Text,
                cursorColor = LocalCardLook.current.accent,
            ),
            modifier = modifier.onFocusChanged { if (it.isFocused) onFocus(b) },
        )
    }

    @Composable
    fun rightAnswer(b: Int) {
        val result = results?.getOrNull(b) ?: return
        if (result == BoxMarker.Result.RIGHT) return
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("→ ", color = Palette.TextMuted, fontSize = 18.sp)
            SafeMathText(line.boxes[b].answer.replace("-", "−"), Palette.Accent, 20f)
        }
    }

    if (one) {
        // "y = [_____________]": the one answer takes the rest of the line.
        val before = parts.getOrNull(0).orEmpty().trim()
        val after = parts.getOrNull(1).orEmpty().trim()
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (before.isNotEmpty()) {
                MathText(before, color = Palette.Text, fontSize = 20.sp)
                Spacer(Modifier.width(10.dp))
            }
            field(boxes[0], Modifier.weight(1f))
            if (after.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                MathText(after, color = Palette.Text, fontSize = 20.sp)
            }
        }
        if (results != null) Box(Modifier.padding(top = 6.dp)) { rightAnswer(boxes[0]) }
        return
    }
    FlowRow(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((k, text) in parts.withIndex()) {
            if (text.isNotBlank()) {
                MathText(text.trim(), color = Palette.Text, fontSize = 20.sp, modifier = Modifier.align(Alignment.CenterVertically))
            }
            val b = boxes.getOrNull(k) ?: continue
            Column(Modifier.align(Alignment.CenterVertically)) {
                field(b, Modifier.widthIn(min = 84.dp, max = 120.dp))
                rightAnswer(b)
            }
        }
    }
}

/** How far the on-device AI has got with marking the working on the pad. */
private enum class WorkingCheck { Off, Reading, Done, Failed }

/** The number of method marks the AI could give for [version]'s working. */
@Suppress("FunctionName")
private fun WorkingPromptMarks(version: SkillVersion) = com.scrollrevise.app.ai.WorkingPrompt.marks(version).size

/** What the on-device AI is doing with the working on the pad. */
@Composable
private fun WorkingCheckLine(state: WorkingCheck, given: Int) {
    val (message, colour) = when (state) {
        WorkingCheck.Off -> return
        WorkingCheck.Reading -> "The on-device AI is reading your working…" to Palette.Info
        WorkingCheck.Done -> (if (given == 0) "The on-device AI read your working and found no method marks to add."
            else "The on-device AI gave you $given method mark${if (given == 1) "" else "s"} for your working.") to Palette.Info
        WorkingCheck.Failed -> "The on-device AI couldn't read your working this time." to Palette.TextMuted
    }
    Text(message, color = colour, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
}

/** One line of the mark scheme: ✓ or ✗, the mark ("M1", "A1") and what earns it, with "I got this" to claim it. */
@Composable
private fun MarkLine(mark: String, line: BoxedLine, hit: Boolean, claim: (() -> Unit)?, byAi: Boolean = false) {
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(top = 8.dp)) {
        Text(
            if (hit) "✓" else "✗", color = if (hit) Palette.Accent else Palette.Wrong, fontSize = 18.sp,
            fontWeight = FontWeight.Bold, modifier = Modifier.width(26.dp),
        )
        Text(mark, color = Palette.TextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(30.dp).padding(top = 3.dp))
        Column(Modifier.weight(1f)) {
            FilledLineView(line, size = 16f, highlight = hit)
            for (alt in line.alternatives) {
                MathText("or $alt", color = Palette.TextMuted, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 2.dp))
            }
            if (byAi) Text("Given by the on-device AI", color = Palette.Info, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
            if (claim != null) {
                Text(
                    "I got this", color = Palette.Info, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 2.dp).clickable(onClick = claim).padding(vertical = 4.dp),
                )
            }
        }
    }
}

/**
 * A skill's worked example, as the card before its questions: the question (and its diagram), each step with the
 * numbers worked out picked out in green, the answer, and the method in a sentence.
 */
@Composable
internal fun WorkedExample(card: InfoCard, worked: SkillVersion) {
    Text("WORKED EXAMPLE", color = Palette.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
    Text(card.title?.removePrefix("Worked example:")?.trim().orEmpty(), color = Palette.Text, fontSize = 26.sp, lineHeight = 32.sp,
        fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
    Column(
        Modifier.padding(top = 16.dp).fillMaxWidth().background(Palette.Surface, RoundedCornerShape(14.dp)).padding(14.dp)
    ) {
        MathText(worked.question, color = Palette.Text, fontSize = 19.sp, lineHeight = 27.sp)
        worked.diagram?.let { DiagramView(it, Modifier.padding(top = 12.dp)) }
    }
    for ((k, step) in worked.steps.withIndex()) {
        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            StepNumber(k + 1)
            Spacer(Modifier.width(10.dp))
            FilledLineView(step, size = 18f, highlight = true)
        }
    }
    Row(
        Modifier
            .padding(top = 18.dp)
            .fillMaxWidth()
            .background(Palette.Accent.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
            .border(BorderStroke(1.dp, Palette.Accent.copy(alpha = 0.45f)), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("So", color = Palette.Accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(10.dp))
        MathText(worked.answer.filled(), color = Palette.Text, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
    }
    worked.explanation?.let {
        Text("How", color = Palette.Info, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
        MathText(it, color = Palette.Text.copy(alpha = 0.85f), fontSize = 16.sp, lineHeight = 23.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

/** A step's number in a ring. */
@Composable
private fun StepNumber(n: Int) {
    Box(
        Modifier.size(28.dp).border(BorderStroke(1.5.dp, Palette.Outline), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text("$n", color = Palette.TextMuted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
}

/** A line of working with its results written in, picked out in green when [highlight]ed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilledLineView(line: BoxedLine, size: Float, highlight: Boolean) {
    val parts = Regex("⟦(\\d+)⟧").split(line.text)
    val boxes = Regex("⟦(\\d+)⟧").findAll(line.text).map { it.groupValues[1].toInt() }.toList()
    FlowRow(verticalArrangement = Arrangement.Center, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for ((k, text) in parts.withIndex()) {
            if (text.isNotBlank()) {
                MathText(text.trim(), color = Palette.Text.copy(alpha = 0.92f), fontSize = size.sp,
                    lineHeight = (size * 1.45f).sp, modifier = Modifier.align(Alignment.CenterVertically))
            }
            val b = boxes.getOrNull(k) ?: continue
            var value = line.boxes.getOrNull(b)?.answer?.trim()?.replace("-", "−") ?: continue
            // A negative number after a minus or times sign goes in brackets: "x − (−2)".
            if (value.startsWith("−") && text.trimEnd().let { it.endsWith("−") || it.endsWith("-") || it.endsWith("×") }) value = "($value)"
            Box(Modifier.align(Alignment.CenterVertically)) {
                SafeMathText(value, if (highlight) Palette.Accent else Palette.Text, size, bold = true)
            }
        }
    }
}

/** Typed maths drawn as maths, or as plain text if it's half-written and can't be laid out yet. */
@Composable
private fun SafeMathText(text: String, color: Color, size: Float, bold: Boolean = false) {
    val ok = remember(text) { runCatching { MathParse.split(text) }.isSuccess }
    val weight = if (bold) FontWeight.SemiBold else FontWeight.Normal
    if (ok) MathText(text, color = color, fontSize = size.sp, fontWeight = weight) else Text(text, color = color, fontSize = size.sp, fontWeight = weight)
}
