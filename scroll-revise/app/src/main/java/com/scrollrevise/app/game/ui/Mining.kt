package com.scrollrevise.app.game.ui

import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.scrollrevise.app.AppGraph
import com.scrollrevise.app.game.AsteroidKind
import com.scrollrevise.app.game.GameSession
import com.scrollrevise.app.game.Rarity
import com.scrollrevise.app.game.Res
import com.scrollrevise.app.game.Research
import com.scrollrevise.app.game.Worlds
import com.scrollrevise.app.game.render.AsteroidRenderer
import kotlinx.coroutines.delay

/** Where the mining is up to. */
private enum class MinePhase { INTRO, ASK, FUSE, LOOT, ESCAPING, ESCAPED }

/** Which of the asteroid models a kind uses. */
private fun AsteroidKind.model() = when (this) {
    AsteroidKind.MATHSTEROID -> "math"
    AsteroidKind.PHYSICOID -> "phys"
    AsteroidKind.COMPUTOID -> "comp"
}

/**
 * Mining an asteroid your rocket is waiting at: the rock in 3D in the middle of the screen (drag to spin it), then three
 * quick questions on its subject. Each right answer lands a charge on it; with all three in they flash and blow it apart,
 * and you see what was inside (it goes to the base the rocket came from). One wrong answer and it gets away, with
 * nothing. The questions are real revision: they count towards your revision time, earn research and move the cards on
 * as usual.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MiningScreen(session: GameSession, graph: AppGraph, runId: Int, onClose: () -> Unit) {
    val context = LocalContext.current
    val run = remember { session.game.asteroidRuns.firstOrNull { it.id == runId } }
    if (run == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val kind = run.kind
    val colour = researchColor(kind.research)
    val subject = remember { graph.subjects().firstOrNull { Research.forSubject(it) == kind.research } }
    val questions = remember { subject?.let { graph.quickQuestions(it, 3) }.orEmpty() }
    val inside = remember { session.engine.asteroidLoot(run) }
    val home = Worlds.get(run.from).name

    var phase by remember { mutableStateOf(MinePhase.INTRO) }
    var index by remember { mutableIntStateOf(0) }
    /** The current question's result (null until it's answered). */
    var result by remember { mutableStateOf<Boolean?>(null) }
    var landed by remember { mutableIntStateOf(0) }
    var loot by remember { mutableStateOf<Map<Res, Double>?>(null) }
    var settled by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var renderer by remember { mutableStateOf<AsteroidRenderer?>(null) }
    /** The renderer as soon as it's made (the screen's [renderer] gets it a moment later), so it's always freed. */
    val made = remember { arrayOfNulls<AsteroidRenderer>(1) }

    /** Done with it, one way or the other (straight away, so leaving now can't undo it). */
    fun settle(allRight: Boolean) {
        if (settled) return
        settled = true
        loot = session.mineAsteroid(runId, allRight)
    }

    fun next() {
        when (result) {
            true -> if (index < questions.lastIndex) {
                index++
                result = null
            } else {
                phase = MinePhase.FUSE
                val r = renderer
                if (r != null) r.detonate { phase = MinePhase.LOOT } else phase = MinePhase.LOOT
            }
            false -> {
                phase = MinePhase.ESCAPING
                val r = renderer
                if (r != null) r.escape { phase = MinePhase.ESCAPED } else phase = MinePhase.ESCAPED
            }
            null -> {}
        }
    }

    fun close() {
        when (phase) {
            MinePhase.INTRO, MinePhase.LOOT, MinePhase.ESCAPED -> onClose()
            MinePhase.ASK -> if (settled) onClose() else leaving = true
            MinePhase.FUSE, MinePhase.ESCAPING -> {}
        }
    }
    BackHandler { close() }

    // Where the rock sits: big in the middle, or up at the top while you answer.
    LaunchedEffect(phase, renderer) {
        val r = renderer ?: return@LaunchedEffect
        when (phase) {
            MinePhase.ASK -> r.place(0.2, 0.62)
            else -> r.place(0.4, 1.0)
        }
    }
    // Just in case the bang (or the getaway) never reports back.
    LaunchedEffect(phase) {
        if (phase == MinePhase.FUSE) {
            delay(5000)
            if (phase == MinePhase.FUSE) phase = MinePhase.LOOT
        }
        if (phase == MinePhase.ESCAPING) {
            delay(5000)
            if (phase == MinePhase.ESCAPING) phase = MinePhase.ESCAPED
        }
    }
    // Revision time counts while a question's up.
    LaunchedEffect(phase) {
        if (phase == MinePhase.ASK && subject != null) graph.clock.start(subject) else graph.clock.stop()
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, renderer) {
        val watcher = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_PAUSE -> renderer?.pause()
                Lifecycle.Event.ON_RESUME -> renderer?.resume()
                else -> {}
            }
        }
        lifecycle.addObserver(watcher)
        onDispose { lifecycle.removeObserver(watcher) }
    }
    DisposableEffect(Unit) {
        onDispose {
            graph.clock.stop()
            made[0]?.destroy()
            made[0] = null
            renderer = null
        }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF020306))) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { tv ->
                    // Without 3D (it couldn't start), the mining still works: just no rock to watch.
                    runCatching { AsteroidRenderer(ctx, tv, kind.model(), run.size, run.asteroidId) }.getOrNull()?.let { r ->
                        tv.setOnTouchListener { _, ev -> r.touch(ev) }
                        r.resume()
                        // Handed to the screen just after this pass (not in the middle of it).
                        made[0] = r
                        tv.post { if (made[0] === r) renderer = r }
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Title, the charges landed so far, and a way out.
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MaterialIcon(kind.epic, 34.dp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    GameText("Asteroid ${run.name}", size = 16.sp, weight = FontWeight.Bold, caps = true, maxLines = 1)
                    GameText("${kind.label} · ${kind.research.subjectName}", size = 12.sp, color = colour.lighten(0.3f), maxLines = 1)
                }
                if (phase == MinePhase.ASK || phase == MinePhase.FUSE) ChargeSlots(questions.size.coerceAtLeast(1), landed, colour)
                if (phase != MinePhase.FUSE && phase != MinePhase.ESCAPING) {
                    Spacer(Modifier.width(8.dp))
                    RoundButton("✕", size = 34.dp, onClick = ::close)
                }
            }
        }
        Toasts(session, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp))

        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp)) {
            when (phase) {
                MinePhase.INTRO -> GamePanel(Modifier.fillMaxWidth(), accent = colour) {
                    GameText("It's a ${kind.label}!", size = 19.sp, weight = FontWeight.Bold, caps = true, color = colour.lighten(0.3f))
                    Spacer(Modifier.height(4.dp))
                    GameText(
                        if (questions.isEmpty()) "There are no ${kind.research.subjectName} questions to ask yet: tick some " +
                            "${kind.research.subjectName} topics on the home screen, then come back. Your rocket will wait."
                        else "Answer ${questions.size} ${kind.research.subjectName} question${if (questions.size > 1) "s" else ""} " +
                            "right and each one lands a mining charge on it; with every charge in, it blows apart. Get one " +
                            "wrong and it gets away, with nothing.",
                        size = 14.sp, color = Ui.InkSoft, lineHeight = 19.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    // What's inside: lots of the basics, maybe a rare, and a little of its kind's epic.
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GameText("Inside", size = 12.sp, color = Ui.InkSoft, caps = true)
                        MaterialAmount(Res.METAL, "Basics", size = 22.dp, textSize = 13.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val rare = rarityColor(Rarity.RARE)
                            Box(Modifier.size(22.dp).background(rare.copy(alpha = 0.3f), cut(5.dp)).border(1.dp, rare.copy(alpha = 0.75f), cut(5.dp)),
                                contentAlignment = Alignment.Center) { GameText("?", size = 13.sp, weight = FontWeight.Bold, color = rare) }
                            Spacer(Modifier.width(3.dp))
                            GameText("Rare?", size = 13.sp, weight = FontWeight.SemiBold, color = rare.lighten(0.2f))
                        }
                        MaterialAmount(kind.epic, kind.epic.label, size = 22.dp, textSize = 13.sp, colour = rarityColor(Rarity.EPIC).lighten(0.3f))
                    }
                    GameText("Drag the asteroid to spin it.", Modifier.padding(top = 4.dp), size = 12.sp, color = Ui.InkFaint)
                    Spacer(Modifier.height(10.dp))
                    TechButton("Start mining", Modifier.fillMaxWidth(), colour = colour, height = 48.dp, enabled = questions.isNotEmpty()) {
                        phase = MinePhase.ASK
                    }
                }
                MinePhase.ASK -> Box(Modifier.fillMaxWidth().fillMaxHeight(0.7f)) {
                    val q = questions[index]
                    val before = remember(index) { graph.progress[q.id] }
                    key(index) {
                        TerminalCard(
                            session, graph, q, before, context, paidNow = { 0 }, setPaid = {}, onNext = ::next,
                            doneLabel = when (result) {
                                true -> if (index < questions.lastIndex) "Next charge" else "Detonate!"
                                false -> "Next"
                                null -> "Next"
                            },
                            onResult = { correct ->
                                result = correct
                                if (correct) {
                                    renderer?.fire()
                                    landed++
                                    if (index == questions.lastIndex) settle(true)
                                } else settle(false)
                            },
                        )
                    }
                }
                MinePhase.FUSE, MinePhase.ESCAPING -> {}
                MinePhase.LOOT -> LootPanel(loot.orEmpty(), inside, home, colour, onClose)
                MinePhase.ESCAPED -> GamePanel(Modifier.fillMaxWidth(), accent = Ui.Warn) {
                    GameText("It got away!", size = 19.sp, weight = FontWeight.Bold, caps = true, color = Ui.Warn)
                    Spacer(Modifier.height(4.dp))
                    GameText("Your rocket's flying home to $home empty. Keep revising: the Asteroid Tracker will spot another one " +
                        "before long.", size = 14.sp, color = Ui.InkSoft, lineHeight = 19.sp)
                    Spacer(Modifier.height(10.dp))
                    TechButton("Back to base", Modifier.fillMaxWidth(), colour = Ui.Line, height = 46.dp, onClick = onClose)
                }
            }
        }

        if (leaving) GameDialog(onDismiss = { leaving = false }) {
            GameText("Leave the asteroid?", size = 18.sp, weight = FontWeight.Bold, caps = true)
            Spacer(Modifier.height(6.dp))
            GameText("It'll get away, and your rocket comes home empty.", size = 14.sp, color = Ui.InkSoft, lineHeight = 19.sp)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TechButton("Stay", Modifier.weight(1f), colour = Ui.Green, height = 44.dp) { leaving = false }
                TechButton("Let it go", Modifier.weight(1f), colour = Ui.Bad, height = 44.dp) {
                    leaving = false
                    settle(false)
                    onClose()
                }
            }
        }
    }
}

/** A light for each charge: lit once it has landed. */
@Composable
private fun ChargeSlots(n: Int, landed: Int, colour: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until n) {
            val on = i < landed
            Box(
                Modifier.size(16.dp)
                    .background(if (on) Brush.radialGradient(listOf(Color(0xFFFFE680), Color(0xFFFFB020))) else
                        Brush.radialGradient(listOf(Color(0xFF1A2230), Color(0xFF0C1118))), cut(4.dp))
                    .border(1.dp, if (on) Color(0xFFFFD23F) else colour.copy(alpha = 0.5f), cut(4.dp)),
            )
        }
    }
}

/**
 * What was inside, shown card by card on its rarity's colour (the commons, then anything rare, then the epic), and
 * where it went. [got] is what fitted in the base's storage; [inside] is everything there was.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LootPanel(got: Map<Res, Double>, inside: Map<Res, Double>, home: String, colour: Color, onClose: () -> Unit) {
    var shown by remember { mutableIntStateOf(0) }
    val items = remember(inside) { inside.keys.sortedBy { it.rarity.ordinal } }
    LaunchedEffect(Unit) {
        delay(500)
        for (i in items.indices) {
            shown = i + 1
            delay(if (items[i].rarity == Rarity.EPIC) 450 else 260)
        }
    }
    run {
        GamePanel(Modifier.fillMaxWidth(), accent = colour) {
            GameText("Broken open!", size = 20.sp, weight = FontWeight.Bold, caps = true, color = colour.lighten(0.3f))
            GameText("Everything inside is on its way to your base on $home.", size = 13.sp, color = Ui.InkSoft, lineHeight = 17.sp)
            Spacer(Modifier.height(10.dp))
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((i, r) in items.withIndex()) LootCard(r, got[r] ?: 0.0, inside.getValue(r), visible = i < shown)
            }
            val lost = items.filter { (got[it] ?: 0.0) < inside.getValue(it) - 0.5 }
            if (lost.isNotEmpty() && shown >= items.size) GameText(
                "Storage full on $home: some ${lost.joinToString { it.label.lowercase() }} was left behind. Build or upgrade " +
                    "storage to keep more.",
                Modifier.padding(top = 8.dp), size = 12.sp, color = Ui.Warn, lineHeight = 16.sp,
            )
            Spacer(Modifier.height(12.dp))
            TechButton("Collect", Modifier.fillMaxWidth(), colour = colour, height = 46.dp, enabled = shown >= items.size, onClick = onClose)
        }
    }
}

/** One find, on its rarity's colour: it springs in when [visible]. */
@Composable
private fun LootCard(r: Res, got: Double, had: Double, visible: Boolean) {
    val c = rarityColor(r.rarity)
    val pop = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        if (visible) pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow))
    }
    val shape = cut(10.dp)
    Column(
        Modifier.width(96.dp).scale(pop.value)
            .background(Brush.verticalGradient(listOf(c.copy(alpha = 0.45f), c.copy(alpha = 0.12f))), shape)
            .border(if (r.rarity == Rarity.EPIC) 2.dp else 1.dp, c.copy(alpha = 0.9f), shape)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon3D(resIcon(r), 50.dp)
        GameText("+${fmt(got)}", size = 17.sp, weight = FontWeight.Bold, color = Ui.Ink)
        GameText(r.label, size = 12.sp, weight = FontWeight.SemiBold, color = c.lighten(0.35f), maxLines = 1, align = TextAlign.Center)
        GameText(r.rarity.name.lowercase(), size = 10.sp, color = c.lighten(0.1f), caps = true)
        if (got < had - 0.5) GameText("of ${fmt(had)}", size = 10.sp, color = Ui.Warn)
    }
}
