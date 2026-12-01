package com.scrollrevise.app.game.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
    session.watch()
    @Suppress("UNUSED_VARIABLE") val version = session.version
    val context = LocalContext.current
    // Pick the research you want to earn, and you get that subject's next card (the card system picks which card and how
    // hard). Nothing comes up until you've picked. Only subjects with topics ticked on the home screen are offered.
    val subjects = remember { graph.activePacks().map { it.subject }.distinct() }
    val materials = remember(subjects) {
        Research.entries.mapNotNull { r -> subjects.firstOrNull { Research.forSubject(it) == r }?.let { r to it } }
    }
    var material by remember { mutableStateOf<Research?>(null) }
    val subject = materials.firstOrNull { it.first == material }?.second
    var card by remember { mutableStateOf<Card?>(null) }
    var before by remember { mutableStateOf(CardProgress()) }
    var paid by remember { mutableIntStateOf(0) }
    var serial by remember { mutableIntStateOf(0) }

    fun load() {
        val c = if (subject == null) null else graph.pickCard(subject = subject)
        before = c?.let { graph.progress[it.id] } ?: CardProgress()
        paid = 0
        card = c
        serial++
    }

    /** Next: a fact counts as read, and pays, only now, as you move on from it. */
    fun next() {
        (card as? InfoCard)?.let {
            graph.factRead(it)
            session.rewardFact(it)
        }
        load()
    }

    // Switching to another research (or leaving) passes the card up: a fact isn't counted as read, and the card isn't
    // left waiting to pop up in Shorts.
    LaunchedEffect(subject) {
        card?.let(graph::letGo)
        load()
    }
    LaunchedEffect(serial) { card?.let { graph.clock.start(graph.subjectOf(it)) } ?: graph.clock.stop() }
    val current = rememberUpdatedState(card)
    DisposableEffect(Unit) {
        onDispose {
            current.value?.let(graph::letGo)
            graph.clock.stop()
            graph.background.launch { graph.ai.release() }
        }
    }

    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0B111B), Color(0xFF05080D))))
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
                TechButton("Base", colour = Ui.Line, height = 36.dp, textSize = 12.sp, onClick = onClose)
            }
            BoostRow(session, graph)
            GameText("Earn", Modifier.padding(top = 8.dp), size = 11.sp, color = Ui.InkSoft, caps = true)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((r, s) in materials) MaterialTile(r, subjectShortName(s), r == material, Modifier.weight(1f)) { material = r }
            }
            SavingList(session)
            Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = 8.dp)) {
                val c = card
                if (material == null && materials.isNotEmpty()) {
                    GameText("Pick what you want to earn, and you'll get that subject's next card.",
                        Modifier.align(Alignment.Center).padding(24.dp), size = 15.sp, color = Ui.InkSoft, align = TextAlign.Center)
                } else if (c == null) {
                    GameText("No cards to study: tick some topics on the home screen.", Modifier.align(Alignment.Center).padding(24.dp),
                        size = 15.sp, color = Ui.InkSoft, align = TextAlign.Center)
                } else {
                    key(serial) { TerminalCard(session, graph, c, before, context, paidNow = { paid }, setPaid = { paid = it }, onNext = ::next) }
                }
            }
        }
        Toasts(session, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 96.dp))
    }
}

/**
 * One card, in the game's style and its subject's colour. [onResult] hears whether a question was answered right;
 * [doneLabel] is the button that moves on.
 */
@Composable
internal fun TerminalCard(
    session: GameSession, graph: AppGraph, c: Card, before: CardProgress, context: android.content.Context,
    paidNow: () -> Int, setPaid: (Int) -> Unit, onNext: () -> Unit,
    doneLabel: String = "Next", onResult: (Boolean) -> Unit = {},
) {
    val pack = graph.packFor(c)
    val r = Research.forSubject(graph.subjectOf(c))
    val colour = r?.let(::researchColor) ?: Palette.Accent
    val ai = graph.ai.takeIf { graph.settings.aiMarking && ModelStore.isReady(context) }
    val now = graph.cardClock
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
    Box(Modifier.fillMaxSize().consoleFrame(14.dp, colour.copy(alpha = 0.6f), Brush.verticalGradient(listOf(Color(0xE60D1520), Color(0xF0070B12))))) {
        CompositionLocalProvider(LocalCardLook provides look) {
            MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(primary = colour, onPrimary = Color(0xFF0B0D12))) {
                CardScreen(
                    card = c,
                    subject = pack?.subject.orEmpty(),
                    section = pack?.name.orEmpty(),
                    relatedInfo = (c as? QuestionCard)?.infoId?.let(graph::findCard) as? InfoCard,
                    backPresses = 0,
                    doneLabel = doneLabel,
                    onAnswered = { q, correct ->
                        if (!q.isWritten) session.rewardAnswer(q, before, correct)
                        graph.recordAnswer(q, correct)
                        onResult(correct)
                    },
                    onRegrade = { q, correct -> graph.regrade(q, correct) },
                    onMarks = { q, marks -> setPaid(session.rewardMarks(q, before, marks, paidNow())) },
                    onWritten = { q, answer, marks -> graph.recordWritten(q, answer, marks) },
                    gradeOf = graph::gradeOf,
                    aiMark = ai?.let { it::mark },
                    aiWarmUp = ai?.let { it::warmUp },
                    aiWorking = ai?.takeIf { com.scrollrevise.app.ai.ModelStore.canSee(context, com.scrollrevise.app.ai.ModelStore.chosen(context)) }?.let { it::markWorking },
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
    HudPill(Modifier.scale(pop.value), border = if (pop.value > 1.02f) researchColor(r) else null) {
        Icon3D(researchIcon(r), 24.dp)
        GameText(fmt(value), size = 14.sp, weight = FontWeight.Bold, color = if (pop.value > 1.02f) researchColor(r) else Ui.Ink)
    }
}

/** What right answers are doing for your bases: the overclock, today's revision, and the next supply crate. */
@Composable
private fun BoostRow(session: GameSession, graph: AppGraph) {
    session.watch()
    val game = session.game
    val now = System.currentTimeMillis()
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val over = session.engine.overclocked(now)
        HudPill(border = if (over) Ui.Good else null) {
            Spacer(Modifier.width(5.dp))
            if (over) {
                GameText("Overclock ×1.5", size = 12.sp, weight = FontWeight.Bold, color = Ui.Good, caps = true)
                GameText("  ${clock((game.overclockUntil - now) / 1000.0)}", size = 12.sp, color = Ui.InkSoft)
            } else {
                GameText("Right answers overclock every base", size = 12.sp, color = Ui.InkSoft)
            }
        }
        // Today's revision against your daily goal (with the card that's up now, so it counts up as you go).
        val today = graph.revision.today().millis + graph.clock.pending()
        val goal = graph.settings.dailyGoalMinutes * 60_000L
        HudPill(border = if (today >= goal) Ui.Good else null) {
            Spacer(Modifier.width(5.dp))
            GameText("Today ", size = 12.sp, color = Ui.InkSoft, caps = true)
            GameBar((today.toDouble() / goal).coerceIn(0.0, 1.0), Ui.Good, Modifier.width(40.dp))
            GameText("  ${com.scrollrevise.app.ui.formatDuration(today)} / ${com.scrollrevise.app.ui.formatDuration(goal)}" +
                if (today >= goal) " ✓" else "", size = 12.sp, color = if (today >= goal) Ui.Good else Ui.InkSoft)
        }
        HudPill {
            Spacer(Modifier.width(5.dp))
            GameText("Crate ", size = 12.sp, color = Ui.InkSoft, caps = true)
            GameBar(game.correctSinceCrate.toDouble() / GameEngine.CRATE_EVERY, Ui.Warn, Modifier.width(40.dp))
            GameText("  ${game.correctSinceCrate}/${GameEngine.CRATE_EVERY}", size = 12.sp, color = Ui.InkSoft)
        }
    }
}

/** One of the research you can earn: its icon, name and subject. */
@Composable
private fun MaterialTile(r: Research, subject: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = researchColor(r)
    val shape = cut(8.dp)
    Row(
        modifier.background(if (on) c.copy(alpha = 0.2f) else Color(0xCC0A111B), shape).border(1.dp, if (on) c else Ui.Edge, shape)
            .clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon3D(researchIcon(r), 32.dp)
        Spacer(Modifier.width(3.dp))
        Column {
            GameText(r.label, size = 13.sp, weight = FontWeight.Bold, caps = true, color = if (on) c.lighten(0.4f) else Ui.InkSoft, maxLines = 1)
            GameText(subject, size = 10.sp, color = if (on) Ui.Ink else Ui.InkFaint, maxLines = 1)
        }
    }
}

/**
 * What you're saving up for (★ in the tech tree, the build tray or a building's card): each with its picture, and every
 * price as what you have against what it costs, so you can see when it's ready. Folds away to one line.
 */
@Composable
private fun SavingList(session: GameSession) {
    session.watch()
    val views = session.game.wishes.mapNotNull { com.scrollrevise.app.game.Wishlist.view(session.engine, it) }
    if (views.isEmpty()) return
    var open by remember { mutableStateOf(true) }
    val ready = views.count { it.ready }
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).consoleFrame(8.dp).padding(horizontal = 8.dp, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            GameText("★ Saving for", size = 12.sp, weight = FontWeight.Bold, color = Ui.Warn, caps = true)
            GameText("  ${views.size}" + if (ready > 0) " · $ready ready" else "", Modifier.weight(1f), size = 12.sp,
                color = if (ready > 0) Ui.Good else Ui.InkSoft)
            GameText(if (open) "▴" else "▾", size = 14.sp, color = Ui.InkSoft)
        }
        if (open) Column(Modifier.heightIn(max = 168.dp).verticalScroll(rememberScrollState()).padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (v in views) WishRow(session, v)
        }
    }
}

@Composable
private fun WishRow(session: GameSession, v: com.scrollrevise.app.game.WishView) {
    val engine = session.engine
    val w = engine.world(v.wish.world)
    Row(verticalAlignment = Alignment.CenterVertically) {
        val pic = v.thumbType?.let(::buildingThumb) ?: v.cost?.research?.let(::researchIcon)
        if (pic != null) Icon3D(pic, 32.dp)
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameText(v.name, size = 13.sp, weight = FontWeight.SemiBold, maxLines = 1)
                if (v.wish.world != session.game.active) GameText("  · ${w.def.name.removePrefix("The ")}", size = 11.sp, color = Ui.InkFaint, maxLines = 1)
                if (v.ready) GameText("  READY", size = 11.sp, weight = FontWeight.Bold, color = Ui.Good)
            }
            // Every price as what you have / what it costs, green once there's enough.
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                v.cost?.research?.let { r ->
                    val have = session.game.research.getValue(r)
                    Have(researchIcon(r), have, v.cost.amount)
                }
                v.cost?.resources?.forEach { (r, n) -> Have(r, w.state.resources.getValue(r), n) }
                if (v.cost == null) GameText("Can't be done any more", size = 11.sp, color = Ui.InkFaint)
            }
        }
        Text("✕", color = Ui.InkFaint, fontSize = 14.sp, modifier = Modifier.clickable {
            session.game.wishes.remove(v.wish)
            session.changed()
        }.padding(6.dp))
    }
}

/** What you have against what's needed, by its icon: "34/50", green once there's enough. */
@Composable
private fun Have(r: com.scrollrevise.app.game.Res, have: Double, need: Double) {
    val enough = have >= need - 1e-9
    Row(verticalAlignment = Alignment.CenterVertically) {
        MaterialIcon(r, 16.dp)
        GameText("${fmt(have)}/${fmt(need)}", size = 11.sp, weight = FontWeight.SemiBold,
            color = if (enough) Ui.Good else Ui.InkSoft, maxLines = 1)
    }
}

@Composable
private fun Have(icon: Int, have: Double, need: Double) {
    val enough = have >= need - 1e-9
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon3D(icon, 16.dp)
        GameText("${fmt(have)}/${fmt(need)}", size = 11.sp, weight = FontWeight.SemiBold,
            color = if (enough) Ui.Good else Ui.InkSoft, maxLines = 1)
    }
}
