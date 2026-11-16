package com.scrollrevise.app.game.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.AppGraph
import com.scrollrevise.app.ai.ModelStore
import com.scrollrevise.app.data.Card
import com.scrollrevise.app.data.CardProgress
import com.scrollrevise.app.data.InfoCard
import com.scrollrevise.app.data.QuestionCard
import com.scrollrevise.app.game.GameEngine
import com.scrollrevise.app.game.GameSession
import com.scrollrevise.app.game.Research
import com.scrollrevise.app.game.Rewards
import com.scrollrevise.app.ui.CardLook
import com.scrollrevise.app.ui.CardScreen
import com.scrollrevise.app.ui.LocalCardLook
import com.scrollrevise.app.ui.Palette
import com.scrollrevise.app.ui.subjectShortName
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The research terminal: questions and facts without end, on a glass panel over your base (which
 * keeps running behind it). Answers earn research straight into the counters at the top. Uses the
 * same cards, spaced repetition and marking as everywhere else, and the time counts towards your
 * daily revision time.
 */
@Composable
internal fun StudyPanel(session: GameSession, graph: AppGraph, onClose: () -> Unit) {
    @Suppress("UNUSED_VARIABLE") val version = session.version
    val context = LocalContext.current
    val subjects = remember { graph.activePacks().map { it.subject }.distinct() }
    // On a one-subject world you start on that subject's next card (Mercury: Physics, Venus: Maths,
    // Mars: Computer Science); the card system picks which card and how hard. Switch any time (some
    // research there comes from the other worlds, in the other subjects).
    var subject by remember {
        val only = session.world.def.subjects.singleOrNull()
        mutableStateOf(only?.let { r -> subjects.firstOrNull { Research.forSubject(it) == r } })
    }
    var card by remember { mutableStateOf<Card?>(null) }
    var before by remember { mutableStateOf(CardProgress()) }
    var paid by remember { mutableIntStateOf(0) }
    var serial by remember { mutableIntStateOf(0) }
    var shownAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    fun secondsOnCard() = (System.currentTimeMillis() - shownAt) / 1000.0

    fun next() {
        // A fact pays as you move on from it, by how long you read it.
        (card as? InfoCard)?.let { session.rewardFact(it, secondsOnCard()) }
        val c = graph.pickCard(subject = subject)
        before = c?.let { graph.progress[it.id] } ?: CardProgress()
        paid = 0
        card = c
        shownAt = System.currentTimeMillis()
        serial++
    }
    LaunchedEffect(subject) { next() }
    LaunchedEffect(serial) { card?.let { graph.clock.start(graph.subjectOf(it)) } }
    DisposableEffect(Unit) {
        onDispose {
            graph.clock.stop()
            graph.background.launch { graph.ai.release() }
        }
    }

    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(0f to Color(0x55000000), 0.35f to Color(0xAA05060A), 1f to Color(0xE605060A)))
            .clickable(enabled = false) {},
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 10.dp)) {
            // The game's own counters, so it's clear what you're earning.
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (r in Research.entries) ResearchCounter(r, session.game.research.getValue(r))
                Spacer(Modifier.weight(1f))
                Chip(Modifier.clickable(onClick = onClose), border = Palette.Accent.copy(alpha = 0.6f)) {
                    Text("Back to base", color = Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            BoostRow(session, graph)
            Row(
                Modifier.padding(vertical = 8.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SubjectPill("Mixed", null, subject == null) { subject = null }
                for (s in subjects) SubjectPill(subjectShortName(s), Research.forSubject(s), subject == s) { subject = s }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = 8.dp)) {
                val c = card
                if (c == null) {
                    Text("No cards to study: tick some topics on the home screen.", color = Palette.TextMuted,
                        modifier = Modifier.align(Alignment.Center).padding(24.dp))
                } else {
                    key(serial) { TerminalCard(session, graph, c, before, context, paidNow = { paid }, setPaid = { paid = it }, seconds = ::secondsOnCard, onNext = ::next) }
                }
            }
        }
        Toasts(session, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 96.dp))
    }
}

/** One card, in the game's style and its subject's colour. */
@Composable
private fun TerminalCard(
    session: GameSession, graph: AppGraph, c: Card, before: CardProgress, context: android.content.Context,
    paidNow: () -> Int, setPaid: (Int) -> Unit, seconds: () -> Double, onNext: () -> Unit,
) {
    val pack = graph.packFor(c)
    val r = Research.forSubject(graph.subjectOf(c))
    val colour = r?.let(::researchColor) ?: Palette.Accent
    val ai = graph.ai.takeIf { graph.settings.aiMarking && ModelStore.isReady(context) }
    val now = System.currentTimeMillis()
    val worth = when (c) {
        is QuestionCard -> {
            val base = Rewards.base(c.tier) * (if (Rewards.isPractice(before, now)) Rewards.PRACTICE_FACTOR else 1.0)
            if (c.isWritten) "up to ${(base * 0.7 * c.marks).roundToInt()}" else "${base.roundToInt()}"
        }
        is InfoCard -> null
    }
    val look = CardLook(
        background = Color.Transparent,
        surface = Color(0x1FFFFFFF),
        accent = colour,
        sidePadding = 18,
        header = { subjectName, section ->
            Column(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    r?.let { ResearchIcon(it, 16.dp); Spacer(Modifier.width(7.dp)) }
                    Text(subjectName.uppercase(), color = colour, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (r != null && worth != null) {
                        Text("+$worth", color = colour, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(3.dp))
                        ResearchIcon(r, 13.dp)
                    }
                }
                if (section.isNotBlank()) {
                    Text(section, color = Palette.TextMuted, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        },
    )
    Box(
        Modifier.fillMaxSize()
            .background(Glass, RoundedCornerShape(22.dp))
            .border(1.dp, colour.copy(alpha = 0.45f), RoundedCornerShape(22.dp)),
    ) {
        CompositionLocalProvider(LocalCardLook provides look) {
            MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(primary = colour, onPrimary = Color(0xFF0B0D12))) {
                CardScreen(
                    card = c,
                    subject = pack?.subject.orEmpty(),
                    section = pack?.name.orEmpty(),
                    relatedInfo = (c as? QuestionCard)?.infoId?.let(graph::findCard) as? InfoCard,
                    backPresses = 0,
                    doneLabel = "Next",
                    onAnswered = { q, correct ->
                        if (!q.isWritten) session.rewardAnswer(q, before, correct, seconds())
                        graph.recordAnswer(q, correct)
                    },
                    onRegrade = { q, correct -> graph.regrade(q, correct) },
                    onMarks = { q, marks -> setPaid(session.rewardMarks(q, before, marks, paidNow(), seconds())) },
                    onWritten = { q, answer, marks -> graph.recordWritten(q, answer, marks) },
                    aiMark = ai?.let { it::mark },
                    aiWarmUp = ai?.let { it::warmUp },
                    onDone = onNext,
                    systemInsets = false,
                )
            }
        }
    }
}

/** A research counter that pops when it goes up. */
@Composable
private fun ResearchCounter(r: Research, value: Double) {
    val pop = remember { Animatable(1f) }
    var last by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (value > last + 0.5) {
            pop.snapTo(1.3f)
            pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
        }
        last = value
    }
    Chip(Modifier.scale(pop.value), border = if (pop.value > 1.02f) researchColor(r) else GlassLine) {
        ResearchIcon(r, 15.dp)
        Spacer(Modifier.width(4.dp))
        Text(fmt(value), color = if (pop.value > 1.02f) researchColor(r) else Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/** What right answers are doing for your bases: the overclock, and the next supply crate. */
@Composable
private fun BoostRow(session: GameSession, graph: AppGraph) {
    val game = session.game
    val now = System.currentTimeMillis()
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Chip(border = if (session.engine.overclocked(now)) Palette.Accent.copy(alpha = 0.6f) else GlassLine) {
            if (session.engine.overclocked(now)) {
                Text("Overclock ×1.5", color = Palette.Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("  ${clock((game.overclockUntil - now) / 1000.0)}", color = Palette.TextMuted, fontSize = 12.sp)
            } else {
                Text("Right answers overclock every base", color = Palette.TextMuted, fontSize = 12.sp)
            }
        }
        // Today's revision against your daily goal.
        val today = graph.revision.today().millis
        val goal = graph.settings.dailyGoalMinutes * 60_000L
        Chip(border = if (today >= goal) Palette.Accent.copy(alpha = 0.6f) else GlassLine) {
            Text("Today", color = Palette.TextMuted, fontSize = 12.sp)
            Spacer(Modifier.width(6.dp))
            Meter((today.toDouble() / goal).coerceIn(0.0, 1.0), Palette.Accent, 40.dp)
            Text("  ${com.scrollrevise.app.ui.formatDuration(today)} / ${com.scrollrevise.app.ui.formatDuration(goal)}" +
                if (today >= goal) " ✓" else "", color = if (today >= goal) Palette.Accent else Palette.TextMuted, fontSize = 12.sp)
        }
        Chip {
            Text("Supply crate", color = Palette.TextMuted, fontSize = 12.sp)
            Spacer(Modifier.width(6.dp))
            Meter(game.correctSinceCrate.toDouble() / GameEngine.CRATE_EVERY, Color(0xFFFFC15C), 40.dp)
            Text("  ${game.correctSinceCrate}/${GameEngine.CRATE_EVERY}", color = Palette.TextMuted, fontSize = 12.sp)
        }
        Chip {
            WorldGlobe(session.world.def.id, 14.dp)
            Spacer(Modifier.width(5.dp))
            Text(session.world.def.name.substringBefore(","), color = Palette.TextMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun SubjectPill(label: String, r: Research?, on: Boolean, onClick: () -> Unit) {
    val accent = r?.let(::researchColor) ?: Palette.Accent
    Row(
        Modifier
            .background(if (on) accent.copy(alpha = 0.22f) else Glass, RoundedCornerShape(20.dp))
            .border(1.dp, if (on) accent else GlassLine, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        r?.let { ResearchIcon(it, 13.dp); Spacer(Modifier.width(5.dp)) }
        Text(label, color = if (on) Palette.Text else Palette.TextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
