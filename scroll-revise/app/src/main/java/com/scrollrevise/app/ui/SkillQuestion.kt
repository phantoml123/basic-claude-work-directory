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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.data.BoxedLine
import com.scrollrevise.app.data.InfoCard
import com.scrollrevise.app.data.QuestionCard
import com.scrollrevise.app.data.SkillVersion
import com.scrollrevise.app.maths.BoxMarker

/** Where a box is: which line ([ANSWER] for the answer line, or a step's index) and which box on it. */
private data class BoxAt(val line: Int, val box: Int)

private const val ANSWER = Int.MAX_VALUE

/**
 * A maths skill question: the question (and its diagram), the steps of the working so far as the student is ready for
 * them (worked ones shown, the rest to fill in: see [QuestionCard.fade]), then the answer, in boxes laid out as it's
 * written ("dy/dx = □", "( □ , □ )"), typed on a maths keyboard. A scratch pad underneath is for working with a stylus
 * or finger. Checked, each box is marked (equivalent forms count), a known slip gets its own message, and the whole
 * working is shown.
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
) {
    val version = card.skillVersion ?: return
    val key = card.id + "#" + card.variant
    val firstToDo = (version.steps.size - card.fade).coerceIn(0, version.steps.size)
    // The lines with boxes the student fills in: the steps left to do, then the answer.
    val todo: List<Pair<Int, BoxedLine>> = remember(key) {
        (firstToDo until version.steps.size).map { it to version.steps[it] } + (ANSWER to version.answer)
    }
    val allBoxes = remember(key) { todo.flatMap { (line, l) -> l.boxes.indices.map { BoxAt(line, it) } } }
    val typed = remember(key) { mutableStateMapOf<BoxAt, String>() }
    var focus by remember(key) { mutableStateOf(allBoxes.firstOrNull()) }
    var results by remember(key) { mutableStateOf<Map<BoxAt, BoxMarker.Result>?>(null) }
    var nudge by remember(key) { mutableStateOf<String?>(null) }
    var gaveUp by remember(key) { mutableStateOf(false) }

    fun boxOf(at: BoxAt) = (if (at.line == ANSWER) version.answer else version.steps[at.line]).boxes[at.box]

    fun check() {
        val marked = allBoxes.associateWith { BoxMarker.mark(typed[it].orEmpty(), boxOf(it)) }
        // Something that can't be read, or a decimal where the exact form is wanted: say so and let them fix it.
        marked.entries.firstOrNull { it.value == BoxMarker.Result.UNREADABLE }?.let {
            nudge = "That can't be read as maths: check the brackets and signs."
            focus = it.key
            return
        }
        marked.entries.firstOrNull { it.value == BoxMarker.Result.NOT_EXACT }?.let {
            nudge = "Give it exactly (as a fraction, surd or in terms of π), not as a decimal."
            focus = it.key
            return
        }
        nudge = null
        results = marked
        focus = null
        // Right if the answer is right (the steps are there to help).
        val correct = allBoxes.filter { it.line == ANSWER }.all { marked[it] == BoxMarker.Result.RIGHT }
        onAnswered(card, correct)
    }

    if (card.image != null) AnimatedImage(card.image, Modifier.fillMaxWidth().padding(bottom = 20.dp))
    Prompt(card.prompt)
    version.diagram?.let { DiagramView(it, Modifier.padding(top = 12.dp)) }
    FormulaSheet(card.formulas)
    Spacer(Modifier.height(18.dp))

    // The working so far: steps done for them, then steps to do.
    if (card.fade > 0 && version.steps.isNotEmpty() && results == null) {
        Text("Work through it", color = Palette.TextMuted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        for ((k, step) in version.steps.withIndex()) {
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                StepNumber(k + 1, toDo = k >= firstToDo)
                Spacer(Modifier.width(10.dp))
                if (k < firstToDo) FilledLineView(step, size = 17f, highlight = false)
                else BoxedLineView(step, k, typed, focus, results, armed) { focus = it }
            }
        }
        Spacer(Modifier.height(14.dp))
    }
    if (results == null) {
        BoxedLineView(version.answer, ANSWER, typed, focus, null, armed) { focus = it }
        nudge?.let { Text(it, color = Palette.Partial, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp)) }
        val at = focus
        val choices = at?.let { boxOf(it).choices }.orEmpty()
        if (at != null && choices.isNotEmpty()) {
            // A box to tap a word or sign into: its options instead of the keyboard.
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (option in choices) {
                    OutlinedButton(
                        onClick = {
                            nudge = null
                            typed[at] = option
                            val i = allBoxes.indexOf(at)
                            focus = allBoxes.getOrNull(i + 1) ?: at
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(if (typed[at] == option) 2.dp else 1.dp, if (typed[at] == option) Palette.Info else Palette.Outline),
                    ) { Text(option, color = Palette.Text, fontSize = 17.sp) }
                }
            }
        } else if (at != null) {
            MathsKeyboard(
                onKey = { k ->
                    nudge = null
                    typed[at] = typed[at].orEmpty() + k
                },
                onBack = { typed[at] = typed[at].orEmpty().dropLast(1) },
                onNext = {
                    val i = allBoxes.indexOf(at)
                    focus = allBoxes.getOrNull(i + 1) ?: allBoxes.first()
                },
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = { check() },
                enabled = armed && allBoxes.all { typed[it].orEmpty().isNotBlank() },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.heightIn(min = 50.dp),
            ) { Text("Check", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = {
                gaveUp = true
                results = allBoxes.associateWith { BoxMarker.Result.WRONG }
                focus = null
                onAnswered(card, false)
            }, enabled = armed) { Text("I don't know — show me", color = Palette.TextMuted) }
        }
        Spacer(Modifier.height(16.dp))
        ScratchPad(key)
        return
    }

    // Marked: their answer (right or wrong), what went wrong, and the whole working.
    val marked = results ?: return
    val correct = allBoxes.filter { it.line == ANSWER }.all { marked[it] == BoxMarker.Result.RIGHT }
    BoxedLineView(version.answer, ANSWER, typed, null, marked, false) {}
    Column(Modifier.padding(top = 20.dp)) {
        Text(
            when {
                correct -> "Correct!"
                gaveUp -> "Here's how"
                else -> "Not quite"
            },
            color = if (correct) Palette.Accent else Palette.Wrong, fontSize = 24.sp, fontWeight = FontWeight.Bold,
        )
        GradeLine(card)
        if (!correct && !gaveUp) {
            val answers = allBoxes.filter { it.line == ANSWER }.map { typed[it].orEmpty() }
            BoxMarker.slip(answers, version)?.let {
                Text(it, color = Palette.Partial, fontSize = 17.sp, lineHeight = 24.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
        if (!correct || version.steps.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(if (correct) "The working" else "How it's done", color = Palette.TextMuted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            for ((k, step) in version.steps.withIndex()) {
                MathText("${k + 1}. " + step.filled(), color = Palette.Text, fontSize = 17.sp, lineHeight = 26.sp,
                    modifier = Modifier.padding(top = 6.dp))
            }
            MathText("So " + version.answer.filled(), color = Palette.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 8.dp))
        }
        // The method in a sentence, when they didn't get there (right, the working above says it already).
        if (!correct) card.explanation?.let {
            MathText(it, color = Palette.Text.copy(alpha = 0.85f), fontSize = 16.sp, lineHeight = 24.sp, modifier = Modifier.padding(top = 10.dp))
        }
        WrongFooter(!correct, relatedInfo)
        DoneButton(doneLabel, onDone)
    }
}

/**
 * A skill's worked example, as the card before its questions: the question (and its diagram), each step with the
 * numbers worked out picked out in the colour of a right answer (they're what the boxes will ask for), the answer, and
 * the method in a sentence.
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
            StepNumber(k + 1, toDo = false)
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

/** A step's number in a ring: blue for one to fill in, grey for one done for you. */
@Composable
private fun StepNumber(n: Int, toDo: Boolean) {
    Box(
        Modifier.size(28.dp).border(BorderStroke(1.5.dp, if (toDo) Palette.Info else Palette.Outline), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text("$n", color = if (toDo) Palette.Info else Palette.TextMuted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
}

/** A line of working with its answers written in, each picked out in a little box ([highlight]: in green). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilledLineView(line: com.scrollrevise.app.data.BoxedLine, size: Float, highlight: Boolean) {
    val parts = Regex("⟦(\\d+)⟧").split(line.text)
    val boxes = Regex("⟦(\\d+)⟧").findAll(line.text).map { it.groupValues[1].toInt() }.toList()
    val colour = if (highlight) Palette.Accent else Palette.Text
    FlowRow(verticalArrangement = Arrangement.Center, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for ((k, text) in parts.withIndex()) {
            if (text.isNotBlank()) {
                MathText(text.trim(), color = Palette.Text.copy(alpha = if (highlight) 0.95f else 0.8f), fontSize = size.sp,
                    lineHeight = (size * 1.45f).sp, modifier = Modifier.align(Alignment.CenterVertically))
            }
            val b = boxes.getOrNull(k) ?: continue
            val value = line.boxes.getOrNull(b)?.answer?.replace("-", "−") ?: continue
            Box(
                Modifier
                    .align(Alignment.CenterVertically)
                    .background(colour.copy(alpha = if (highlight) 0.12f else 0.06f), RoundedCornerShape(8.dp))
                    .border(BorderStroke(1.dp, colour.copy(alpha = if (highlight) 0.55f else 0.25f)), RoundedCornerShape(8.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) { SafeMathText(value, if (highlight) Palette.Accent else Palette.Text.copy(alpha = 0.85f), size) }
        }
    }
}

/**
 * A line with answer boxes in it: its text, with each ⟦k⟧ drawn as a box holding what's been typed (as maths). Tap a
 * box to type in it. Once marked ([results]), a box is green if right; if wrong, red, with the right answer after it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BoxedLineView(
    line: BoxedLine,
    lineIndex: Int,
    typed: Map<BoxAt, String>,
    focus: BoxAt?,
    results: Map<BoxAt, BoxMarker.Result>?,
    enabled: Boolean,
    onFocus: (BoxAt) -> Unit,
) {
    val parts = Regex("⟦(\\d+)⟧").split(line.text)
    val boxes = Regex("⟦(\\d+)⟧").findAll(line.text).map { it.groupValues[1].toInt() }.toList()
    FlowRow(verticalArrangement = Arrangement.Center, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((k, text) in parts.withIndex()) {
            if (text.isNotBlank()) {
                MathText(text.trim(), color = Palette.Text, fontSize = 20.sp, modifier = Modifier.align(Alignment.CenterVertically))
            }
            val b = boxes.getOrNull(k) ?: continue
            val at = BoxAt(lineIndex, b)
            val value = typed[at].orEmpty()
            val result = results?.get(at)
            val colour = when {
                result == BoxMarker.Result.RIGHT -> Palette.Accent
                result != null -> Palette.Wrong
                focus == at -> Palette.Info
                else -> Palette.Outline
            }
            Box(
                Modifier
                    .align(Alignment.CenterVertically)
                    .widthIn(min = 64.dp)
                    .heightIn(min = 46.dp)
                    .border(BorderStroke(if (focus == at) 2.dp else 1.dp, colour), RoundedCornerShape(10.dp))
                    .background(Palette.Surface, RoundedCornerShape(10.dp))
                    .clickable(enabled = enabled && results == null) { onFocus(at) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (value.isEmpty()) Text(" ", fontSize = 20.sp) else SafeMathText(value, Palette.Text, 20f)
            }
            if (result != null && result != BoxMarker.Result.RIGHT) {
                val right = line.boxes[b].answer.replace("-", "−")
                Row(Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically) {
                    Text("→ ", color = Palette.TextMuted, fontSize = 18.sp)
                    SafeMathText(right, Palette.Accent, 20f)
                }
            }
        }
    }
}

/** Typed maths drawn as maths, or as plain text if it's half-written and can't be laid out yet. */
@Composable
private fun SafeMathText(text: String, color: Color, size: Float) {
    val ok = remember(text) { runCatching { MathParse.split(text) }.isSuccess }
    if (ok) MathText(text, color = color, fontSize = size.sp) else Text(text, color = color, fontSize = size.sp)
}

/**
 * The keys a maths answer needs: digits, x and y, operations, brackets, powers, roots, π, e and the common functions.
 * Each key adds its text to the box being typed in; ⌫ takes the last character off, and Next moves to the next box.
 */
@Composable
private fun MathsKeyboard(onKey: (String) -> Unit, onBack: () -> Unit, onNext: () -> Unit, modifier: Modifier = Modifier) {
    val rows = listOf(
        listOf("7", "8", "9", "(", ")", "⌫"),
        listOf("4", "5", "6", "×", "÷", "x"),
        listOf("1", "2", "3", "+", "−", "^"),
        listOf("0", ".", "π", "e", "√", "/"),
        listOf("sin", "cos", "tan", "ln", "y", "Next"),
    )
    Column(
        modifier.fillMaxWidth().background(Palette.SurfaceHigh, RoundedCornerShape(14.dp)).padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (row in rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (k in row) {
                    val special = k == "⌫" || k == "Next"
                    OutlinedButton(
                        onClick = {
                            when (k) {
                                "⌫" -> onBack()
                                "Next" -> onNext()
                                "√" -> onKey("√(")
                                "sin", "cos", "tan", "ln" -> onKey("$k ")
                                else -> onKey(k)
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                        border = BorderStroke(1.dp, if (special) Palette.Info.copy(alpha = 0.6f) else Palette.Outline),
                        modifier = Modifier.weight(1f).heightIn(min = 46.dp),
                    ) {
                        Text(k, color = if (special) Palette.Info else Palette.Text, fontSize = if (k.length > 2) 15.sp else 19.sp)
                    }
                }
            }
        }
    }
}
