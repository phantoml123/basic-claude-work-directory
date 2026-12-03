package com.scrollrevise.app.planet

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.AppGraph
import com.scrollrevise.app.game.Research
import com.scrollrevise.app.game.ui.GameBar
import com.scrollrevise.app.game.ui.GamePanel
import com.scrollrevise.app.game.ui.GameText
import com.scrollrevise.app.game.ui.HudPill
import com.scrollrevise.app.game.ui.Icon3D
import com.scrollrevise.app.game.ui.RoundButton
import com.scrollrevise.app.game.ui.StripDivider
import com.scrollrevise.app.game.ui.StudyPanel
import com.scrollrevise.app.game.ui.TechButton
import com.scrollrevise.app.game.ui.Toasts
import com.scrollrevise.app.game.ui.Ui
import com.scrollrevise.app.game.ui.WishButton
import com.scrollrevise.app.game.ui.clock
import com.scrollrevise.app.game.ui.consoleFrame
import com.scrollrevise.app.game.ui.cut
import com.scrollrevise.app.game.ui.fmt
import com.scrollrevise.app.game.ui.researchColor
import com.scrollrevise.app.game.ui.researchIcon
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The game's screen over the 3D view (docs/planet/13-ui.md): a few readings at the top, notifications as chips, the
 * Study, Build and Research buttons at the bottom, and a small card for whatever you tap. On the whole Moon the survey
 * layer and the outposts are drawn over the globe; in a base, the buildings and what's going up.
 */
@Composable
fun MoonScreen(session: MoonSession, renderer: MoonView3D, graph: AppGraph?, onExit: () -> Unit, live: Boolean = true) {
    var frame by remember { mutableLongStateOf(0L) }
    val text = rememberTextMeasurer()
    val nav = session.nav!!
    if (live) LaunchedEffect(session) {
        var before = -1L
        while (true) withFrameNanos { now ->
            if (before >= 0) session.tick((now - before) / 1e9)
            before = now
            frame = now
            // tools aim at the middle of the screen
            val v = renderer.view()
            if (v != null && session.tool != null && !renderer.flying) session.aim(renderer.pickGround(v.width / 2, v.height / 2))
            val t = session.tool
            renderer.placing = if (t is MoonSession.Tool.Place && t.at != null) PlanetRenderer.Ghost(t.spec, t.at!!, t.heading, t.check?.ok == true) else null
            // a mine to place: slide over to its deposit once the view has arrived
            if (!renderer.flying && renderer.mode == PlanetRenderer.Mode.BASE) session.pendingPan?.let { renderer.panTo(it); session.pendingPan = null }
        }
    }
    BackHandler {
        when {
            session.sheet != null -> session.sheet = null
            session.tool != null -> session.cancelTool()
            session.lab.editing != null -> session.lab.cancelEdit()
            session.picked != null || session.lab.selected != null -> { session.pick(null); session.lab.select(null) }
            nav.inBase -> nav.enterGlobe()
            else -> onExit()
        }
    }
    val inBase = renderer.mode == PlanetRenderer.Mode.BASE && !renderer.flying
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            frame
            val v = renderer.view() ?: return@Canvas
            session.lab.lastView = v
            if (renderer.mode == PlanetRenderer.Mode.GLOBE) {
                if (session.lab.layer == SurveyLab.Layer.SURVEY) drawSurvey(v, session.lab)
                drawLinks(v, session, 1500.0)
                drawOutposts(v, session, text)
                drawFounding(v, session)
            } else if (!renderer.flying) {
                drawBase(v, session, renderer::groundHeight, text, renderer::hasModel)
            }
        }
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 10.dp, vertical = 8.dp)) {
            TopBar(session, renderer, frame, onBack = { if (nav.inBase) nav.enterGlobe() else onExit() })
            Spacer(Modifier.height(6.dp))
            OutpostBars(session, frame)
            Spacer(Modifier.height(6.dp))
            MoonChips(session, renderer)
            Spacer(Modifier.weight(1f))
            BottomArea(session, renderer, inBase)
            Spacer(Modifier.height(8.dp))
            BottomNav(session, renderer)
        }
        SideButtons(session, renderer, frame, Modifier.align(Alignment.CenterEnd))
        if (renderer.mode == PlanetRenderer.Mode.GLOBE && !renderer.flying && session.tool == null) {
            Column(Modifier.align(Alignment.CenterStart).safeDrawingPadding().padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LayerTile("Terrain", session.lab.layer == SurveyLab.Layer.TERRAIN, { terrainGlyph(it) }) { session.lab.layer = SurveyLab.Layer.TERRAIN; session.lab.select(null) }
                LayerTile("Survey", session.lab.layer == SurveyLab.Layer.SURVEY, { surveyGlyph(it) }) { session.lab.layer = SurveyLab.Layer.SURVEY }
            }
        }
        when (session.sheet) {
            MoonSession.Sheet.BUILD -> BuildTray(session)
            MoonSession.Sheet.RESEARCH -> ResearchSheet(session)
            MoonSession.Sheet.STUDY -> if (graph != null) StudyPanel(session, graph, onClose = { session.sheet = null }, backLabel = "Moon")
            null -> {}
        }
        if (session.sheet != MoonSession.Sheet.STUDY) Toasts(session, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 110.dp))
        if (!renderer.ready || renderer.status.isNotEmpty()) Loading(renderer.status)
        if (session.colony.complete) Complete(session)
    }
}

// ---------------------------------------------------------------------------------------------------- top

@Composable
private fun TopBar(session: MoonSession, renderer: MoonView3D, frame: Long, onBack: () -> Unit) {
    var full by remember { mutableStateOf<String?>(null) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundButton("‹", size = 38.dp, onClick = onBack)
        Spacer(Modifier.width(8.dp))
        frame
        val where = if (renderer.mode == PlanetRenderer.Mode.BASE) session.colony.outpost(renderer.baseOutpost)?.name ?: "" else "The Moon"
        HudPill(Modifier.height(38.dp).weight(1f, fill = false), onClick = { full = renderer.status.ifEmpty { where } }) {
            Spacer(Modifier.width(6.dp))
            GameText(where, size = 13.sp, weight = FontWeight.Bold, color = Ui.Line, caps = true, maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        for (r in Research.entries) {
            Spacer(Modifier.width(4.dp))
            HudPill(Modifier.height(38.dp)) {
                Icon3D(researchIcon(r), 22.dp)
                GameText(fmt(session.colony.research.getValue(r)), size = 13.sp, weight = FontWeight.Bold)
            }
        }
    }
    full?.let { FullText(it) { full = null } }
}

/** The outpost in focus: its power, batteries, day or night, and its materials (tap for its card). */
@Composable
private fun OutpostBars(session: MoonSession, frame: Long) {
    frame
    val o = session.focusOutpost() ?: return
    val c = session.colony
    Column(
        Modifier.fillMaxWidth().consoleFrame(8.dp).clickable { session.pick(MoonSession.Pick.Out(o.id)) }.padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GameText(o.name, size = 12.sp, weight = FontWeight.Bold, color = Ui.Line, caps = true, maxLines = 1, modifier = Modifier.weight(1f))
            val spare = o.made - o.used
            Icon3D(com.scrollrevise.app.R.drawable.icon_power, 18.dp)
            GameText((if (spare >= 0) "+" else "") + fmt(abs(spare)).let { if (spare < 0) "−$it" else it }, size = 12.sp, weight = FontWeight.Bold,
                color = if (o.short) Ui.Bad else if (spare >= 0) Ui.Good else Ui.Warn)
            StripDivider()
            Icon3D(com.scrollrevise.app.R.drawable.icon_battery, 18.dp)
            GameBar(if (o.batteryCap > 0) o.charge / o.batteryCap else 0.0, Ui.Good, Modifier.width(36.dp), segments = 6)
            StripDivider()
            val (lit, change) = remember(frame / 1_000_000_000L, o.id) { c.dayClock(o) }
            Icon3D(if (lit) com.scrollrevise.app.R.drawable.icon_day else com.scrollrevise.app.R.drawable.icon_night, 18.dp)
            GameText(change?.let { (if (lit) "dusk " else "dawn ") + clock(it) } ?: if (lit) "always lit" else "always dark",
                size = 11.sp, color = Ui.InkSoft, maxLines = 1)
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            val shown = Mat.entries.filter { m -> o.has(m) >= 0.5 || c.buildingsAt(o).any { b -> b.spec.recipes.any { m in it.inputs || m in it.outputs } } }
            for (m in shown) {
                val full = o.has(m) >= o.capacity - 0.5 && o.capacity > 0
                val tr = o.trend.getValue(m)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MatIcon(m, 20.dp)
                    Spacer(Modifier.width(2.dp))
                    GameText(fmt(o.has(m)), size = 12.sp, weight = FontWeight.SemiBold, color = if (full) Ui.Warn else Ui.Ink)
                    if (abs(tr) > 0.005) GameText(if (tr > 0) "▲" else "▼", size = 9.sp, color = if (tr > 0) Ui.Good else Ui.InkSoft)
                }
            }
            GameText("/ ${fmt(o.capacity)}", size = 11.sp, color = Ui.InkFaint)
        }
    }
}

@Composable
private fun MoonChips(session: MoonSession, renderer: MoonView3D) {
    session.version
    val nav = session.nav!!
    Column(Modifier.fillMaxWidth().padding(start = 40.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (c in session.chips.toList()) key("g${c.id}") {
            ChipRow(c.text, c.colour, session.clock - c.time) {
                session.dismiss(c)
                val n = c.news
                val o = session.colony.outpost(n.outpost) ?: n.at?.let { at -> session.colony.outposts.minByOrNull { Sky.metres(it.at, at) } }
                if (n.building != 0 || n.outpost != 0) {
                    if (o != null) {
                        if (!nav.inBase || nav.baseOutpost != o.id) nav.enterBase(o)
                        if (n.building != 0) { session.pick(MoonSession.Pick.Bld(n.building)); n.at?.let { session.pendingPan = it } }
                        else session.pick(MoonSession.Pick.Out(o.id))
                    }
                } else n.at?.let { at -> if (nav.inBase) nav.enterGlobe(); nav.lookAt(at) }
            }
        }
        for (c in session.lab.chips.toList()) key("s${c.id}") {
            ChipRow(c.text, c.colour, session.lab.clock - c.time) {
                session.lab.dismiss(c)
                c.sel?.let { session.lab.select(it); session.pick(null) }
                c.at?.let { at -> if (nav.inBase) nav.enterGlobe(); nav.lookAt(at) }
                session.lab.layer = SurveyLab.Layer.SURVEY
            }
        }
    }
}

@Composable
private fun ChipRow(text: String, colour: Color, age: Double, onClick: () -> Unit) {
    val a = minOf(age / 0.35, (MoonSession.CHIP_SECONDS - age) / 1.0, 1.0).toFloat().coerceIn(0f, 1f)
    val shape = cut(8.dp)
    Row(
        Modifier.alpha(a).background(Brush.horizontalGradient(listOf(colour.copy(alpha = 0.22f), Color(0xEB0A111B))), shape)
            .border(1.dp, colour.copy(alpha = 0.7f), shape).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(8.dp)) { drawCircle(colour) }
        Spacer(Modifier.width(8.dp))
        GameText(text, size = 13.sp, weight = FontWeight.SemiBold, maxLines = 2)
        GameText("  ›", size = 14.sp, color = colour)
    }
}

@Composable
private fun SideButtons(session: MoonSession, renderer: MoonView3D, frame: Long, modifier: Modifier) {
    frame
    val nav = session.nav!!
    Column(modifier.safeDrawingPadding().padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.End) {
        if (renderer.mode == PlanetRenderer.Mode.BASE && !renderer.flying) {
            GlyphButton({ orbitGlyph(it) }) { session.pick(null); nav.enterGlobe() }
            GlyphButton({ compassGlyph(it, (-renderer.base.yaw).toFloat()) }) { renderer.base.yaw = 0.0 }
        } else if (!renderer.flying) {
            GlyphButton({ homeGlyph(it) }) { session.focusOutpost()?.let { nav.enterBase(it) } }
        }
    }
}

// ---------------------------------------------------------------------------------------------------- bottom

@Composable
private fun BottomNav(session: MoonSession, renderer: MoonView3D) {
    if (session.tool != null || session.lab.editing != null) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TechButton("Study", Modifier.weight(1f), colour = Ui.Green, height = 50.dp) { session.sheet = MoonSession.Sheet.STUDY }
        TechButton("Build", Modifier.weight(1f), colour = Ui.Blue, height = 50.dp) { session.sheet = MoonSession.Sheet.BUILD }
        TechButton("Research", Modifier.weight(1f), colour = Ui.Violet, height = 50.dp) { session.sheet = MoonSession.Sheet.RESEARCH }
    }
}

@Composable
private fun BottomArea(session: MoonSession, renderer: MoonView3D, inBase: Boolean) {
    session.version
    val lab = session.lab
    val nav = session.nav!!
    val globeNav = remember(session) {
        object : GlobeNav {
            override fun flyTo(at: V3, altitude: Double) { if (nav.inBase) nav.enterGlobe(); nav.lookAt(at) }
            override fun faceNorth() {}
            override fun orbit() { nav.enterGlobe() }
            override fun home() { session.focusOutpost()?.let { nav.enterBase(it) } }
        }
    }
    when (val t = session.tool) {
        is MoonSession.Tool.Place -> { PlacePanel(session, t); return }
        is MoonSession.Tool.Found -> { FoundPanel(session, t); return }
        is MoonSession.Tool.Join -> { JoinPanel(session, t); return }
        null -> {}
    }
    lab.editing?.let { EditPanel(lab, it); return }
    val pick = session.picked
    AnimatedContent(
        pick to lab.selected,
        transitionSpec = { (slideInVertically(tween(200)) { it / 3 } + fadeIn(tween(200))) togetherWith fadeOut(tween(100)) },
        label = "card",
    ) { (p, sel) ->
        when {
            p is MoonSession.Pick.Bld -> session.colony.building(p.id)?.let { BuildingCard(session, it) }
            p is MoonSession.Pick.Out -> session.colony.outpost(p.id)?.let { OutpostCard(session, it) }
            p is MoonSession.Pick.Lnk -> session.colony.link(p.id)?.let { LinkCard(session, it) }
            sel is SurveyLab.Sel.Sat -> lab.satellite(sel.id)?.let { SatCard(lab, globeNav, it) }
            sel is SurveyLab.Sel.Sig -> lab.signal(sel.id)?.let { SignalCard(lab, globeNav, it) }
            sel is SurveyLab.Sel.Dep -> lab.deposit(sel.id)?.let { DepositCard(lab, globeNav, it) }
            sel is SurveyLab.Sel.Disc -> lab.discovery(sel.id)?.let { DiscoveryCard(lab, globeNav, it) }
            sel is SurveyLab.Sel.Hang -> lab.hangar(sel.id)?.let { HangarCard(lab, globeNav, it) }
            else -> Spacer(Modifier.height(0.dp))
        }
    }
    if (!inBase && renderer.mode == PlanetRenderer.Mode.GLOBE && lab.layer == SurveyLab.Layer.SURVEY && pick == null && lab.selected == null) {
        Spacer(Modifier.height(8.dp))
        SatelliteBar(lab, globeNav)
    }
}

/** A card's figures: a small label over a value. */
@Composable
private fun Fig(label: String, value: String, modifier: Modifier = Modifier, colour: Color = Ui.Ink) {
    Column(modifier) {
        GameText(label, size = 10.sp, color = Ui.InkFaint, caps = true, lineHeight = 11.sp)
        GameText(value, size = 14.sp, weight = FontWeight.SemiBold, lineHeight = 16.sp, maxLines = 1, color = colour)
    }
}

@Composable
private fun MoonCard(title: String, sub: String?, model: String?, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    GamePanel(Modifier.fillMaxWidth(), corner = 12.dp, accent = Ui.Line.copy(alpha = 0.7f), padding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (model != null) {
                Thumb(model, Modifier.size(56.dp, 42.dp).border(1.dp, Ui.Edge, cut(6.dp)))
                Spacer(Modifier.width(8.dp))
            }
            Column(Modifier.weight(1f)) {
                GameText(title, size = 16.sp, weight = FontWeight.Bold, caps = true, maxLines = 1)
                if (sub != null) GameText(sub, size = 12.sp, color = Ui.InkSoft, maxLines = 1)
            }
            RoundButton("×", size = 30.dp, colour = Ui.Grey, onClick = onClose)
        }
        Spacer(Modifier.height(6.dp))
        content()
    }
}

@Composable
private fun StatusLine(text: String) {
    val col = when {
        text.startsWith("Running") || text.startsWith("In sunlight") || text.startsWith("Ready") -> Ui.Good
        text.startsWith("Building") || text.startsWith("Upgrading") -> Ui.Line
        text.startsWith("Paused") -> Ui.InkSoft
        else -> Ui.Warn
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(8.dp)) { drawCircle(col) }
        Spacer(Modifier.width(6.dp))
        GameText(text, size = 14.sp, weight = FontWeight.SemiBold, color = col, maxLines = 1)
    }
}

@Composable
private fun CostRow(session: MoonSession, cost: Map<Mat, Double>, at: Outpost?) {
    Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((m, n) in cost) MatAmount(m, n, enough = (at?.has(m) ?: 0.0) >= n - 1e-9)
    }
}

@Composable
private fun BuildingCard(session: MoonSession, b: Building) {
    val c = session.colony
    val o = c.outpost(b.outpost)
    val lvl = if (b.spec.maxLevel > 1) " · level ${b.level}" else ""
    MoonCard(b.spec.name, (o?.name ?: "") + lvl, b.spec.model, { session.pick(null) }) {
        when (b.state) {
            BuildState.CONSTRUCTING, BuildState.UPGRADING -> {
                val stage = if (b.spec == Specs.MASS_DRIVER) " · stage ${b.stage + 1} of 3: ${Specs.MASS_DRIVER_STAGES[b.stage.coerceAtMost(2)].name}" else ""
                StatusLine(b.status.ifEmpty { "Building" } + stage)
                Spacer(Modifier.height(6.dp))
                GameBar(b.jobFraction, Ui.Line, Modifier.fillMaxWidth(), segments = 20)
                if (b.needs.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    GameText("Still to deliver", size = 10.sp, color = Ui.InkFaint, caps = true)
                    CostRow(session, b.needs, o)
                } else GameText("${clock(b.jobSeconds() - b.progress)} of drone work left", size = 12.sp, color = Ui.InkSoft)
            }
            BuildState.RUNNING -> {
                StatusLine(b.status)
                Spacer(Modifier.height(6.dp))
                val lf = c.levelFactor(b.level)
                val r = b.spec.recipes.firstOrNull()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (r != null && (r.inputs.isNotEmpty() || r.outputs.isNotEmpty())) {
                        val stars = if (b.spec.deposit != null) b.stars.toDouble() else 1.0
                        for ((m, n) in r.inputs) { MatIcon(m, 20.dp); GameText(" ${fmt(n * lf * 60)}/min  ", size = 12.sp, color = Ui.InkSoft) }
                        if (r.inputs.isNotEmpty() && r.outputs.isNotEmpty()) GameText("→  ", size = 14.sp, color = Ui.Line)
                        for ((m, n) in r.outputs) { MatIcon(m, 20.dp); GameText(" ${fmt(n * lf * stars * 60)}/min", size = 12.sp, weight = FontWeight.SemiBold) }
                    }
                    Spacer(Modifier.weight(1f))
                    if (b.spec.power != 0.0) {
                        Icon3D(com.scrollrevise.app.R.drawable.icon_power, 18.dp)
                        GameText((if (b.spec.power > 0) "+" else "") + fmt(abs(b.spec.power * lf)).let { if (b.spec.power < 0) "−$it" else it },
                            size = 12.sp, weight = FontWeight.SemiBold, color = if (b.spec.power > 0) Ui.Good else Ui.InkSoft)
                    }
                    if (b.spec.battery > 0) GameText("  store ${fmt(b.spec.battery * lf)}", size = 12.sp, color = Ui.InkSoft)
                    if (b.spec.storage > 0) GameText("  +${fmt(b.spec.storage * lf)} room", size = 12.sp, color = Ui.InkSoft)
                }
                if (b.spec.deposit != null) {
                    val d = c.survey.geology.deposits.firstOrNull { it.id == b.deposit }
                    if (d != null) {
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Stars(b.stars, false, SurveyLook.of(d.resource))
                            Spacer(Modifier.width(8.dp))
                            GameText("Left", size = 11.sp, color = Ui.InkFaint, caps = true)
                            Spacer(Modifier.width(4.dp))
                            GameBar(c.reserveLeft(d).coerceIn(0.0, 1.0), SurveyLook.of(d.resource), Modifier.weight(1f), segments = 12)
                        }
                    }
                }
                if (b.spec.solar) GameText("Lit ${(c.sky.litShare(b.at, b.horizon ?: c.sky.horizon(b.at)) * 100).roundToInt()}% of the lunar day",
                    size = 12.sp, color = Ui.InkSoft)
                val up = c.upgradeCost(b)
                if (up != null) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GameText("Level ${b.level + 1}: ", size = 12.sp, color = Ui.InkSoft)
                        CostRow(session, up, o)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (up != null) TechButton("Upgrade", Modifier.weight(1f), colour = Ui.Green, height = 42.dp) { session.act(c.upgrade(b)) }
                    if (b.spec != Specs.HUB) {
                        TechButton(if (b.paused) "Resume" else "Pause", Modifier.weight(0.8f), colour = Ui.Blue, height = 42.dp) { b.paused = !b.paused; session.act(null) }
                        TechButton(if (b.priority) "Priority ✓" else "Priority", Modifier.weight(0.9f), colour = Ui.Violet, height = 42.dp) { b.priority = !b.priority; session.act(null) }
                    }
                }
            }
        }
        if (b.spec != Specs.HUB) {
            Spacer(Modifier.height(6.dp))
            var sure by remember(b.id) { mutableStateOf(false) }
            TechButton(if (sure) "Tap again to knock it down" else "Remove", Modifier.fillMaxWidth(), colour = Ui.Grey, height = 36.dp, textSize = 12.sp) {
                if (sure) session.act(c.remove(b)) else sure = true
            }
        }
    }
}

@Composable
private fun OutpostCard(session: MoonSession, o: Outpost) {
    val c = session.colony
    val nav = session.nav!!
    MoonCard(o.name, "${c.buildingsAt(o).size} buildings · links ${c.links.count { it.a == o.id || it.b == o.id }}", "hub", { session.pick(null) }) {
        Row {
            Fig("Power made", fmt(o.made), Modifier.weight(1f), Ui.Good)
            Fig("Used", fmt(o.used), Modifier.weight(1f))
            Fig("Batteries", "${fmt(o.charge)}/${fmt(o.batteryCap)}", Modifier.weight(1.2f))
            Fig("Store", "${fmt(o.capacity)} each", Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        GameText("Tap a material: share it, keep it, or gather it here", size = 11.sp, color = Ui.InkFaint)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (m in Mat.entries) {
                val s = o.supply.getValue(m)
                val col = when (s) { Supply.SHARE -> Ui.Edge; Supply.KEEP -> Ui.Warn; Supply.GATHER -> Ui.Good }
                Column(
                    Modifier.border(1.dp, col, cut(6.dp)).clickable {
                        o.supply[m] = Supply.entries[(s.ordinal + 1) % Supply.entries.size]
                        session.act(null)
                    }.padding(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    MatIcon(m, 24.dp)
                    GameText(fmt(o.has(m)), size = 11.sp, weight = FontWeight.SemiBold)
                    GameText(when (s) { Supply.SHARE -> "share"; Supply.KEEP -> "keep"; Supply.GATHER -> "gather" }, size = 9.sp,
                        color = if (s == Supply.SHARE) Ui.InkFaint else col)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!nav.inBase || nav.baseOutpost != o.id) TechButton("Go to base", Modifier.weight(1f), colour = Ui.Green, height = 42.dp) {
                session.pick(null); nav.enterBase(o)
            }
            TechButton(if (o.priority) "Priority ✓" else "Priority", Modifier.weight(1f), colour = Ui.Violet, height = 42.dp) { o.priority = !o.priority; session.act(null) }
        }
    }
}

@Composable
private fun LinkCard(session: MoonSession, l: Link) {
    val c = session.colony
    val a = c.outpost(l.a)?.name ?: ""
    val b = c.outpost(l.b)?.name ?: ""
    MoonCard(l.kind.label, "$a ↔ $b", null, { session.pick(null) }) {
        if (!l.built || l.upgrading) {
            StatusLine(if (l.needs.isNotEmpty()) "Waiting for " + l.needs.keys.joinToString { it.label.lowercase() } else if (l.upgrading) "Upgrading" else "Building")
            Spacer(Modifier.height(6.dp))
            val total = if (l.upgrading) l.kind.buildSeconds(l.km) * 0.5 else l.kind.buildSeconds(l.km)
            GameBar(l.progress / total, Ui.Line, Modifier.fillMaxWidth(), segments = 20)
            if (l.needs.isNotEmpty()) CostRow(session, l.needs, c.outpost(l.a))
        } else {
            StatusLine(if (l.load > 0.95) "Full: things are waiting" else "Running")
            Spacer(Modifier.height(6.dp))
            Row {
                Fig("Level", "${l.level}", Modifier.weight(0.6f))
                Fig("Length", "${fmt(l.km)} km", Modifier.weight(1f))
                Fig(if (l.kind == LinkKind.POWER) "Carries" else "Carries", "${fmt(l.kind.capacity(l.level) * 60)}/min".let { if (l.kind == LinkKind.POWER) fmt(l.kind.capacity(l.level)) + " power" else it },
                    Modifier.weight(1.2f))
                Fig("Busy", "${(l.load * 100).roundToInt()}%", Modifier.weight(0.7f))
            }
            if (l.kind == LinkKind.HOPPER) GameText("Burns ${"%.2f".format(l.kind.fuelPerUnit(l.km))} fuel for every unit it carries", size = 12.sp, color = Ui.InkSoft)
            if (l.kind == LinkKind.POWER) GameText("${(l.kind.delivered(l.km) * 100).roundToInt()}% of what's sent arrives", size = 12.sp, color = Ui.InkSoft)
            if (l.level < 4) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GameText("Level ${l.level + 1}: ", size = 12.sp, color = Ui.InkSoft)
                    CostRow(session, l.kind.upgradeCost(l.km, l.level + 1), c.outpost(l.a))
                }
                Spacer(Modifier.height(6.dp))
                TechButton("Upgrade", Modifier.fillMaxWidth(), colour = Ui.Green, height = 42.dp) { session.act(c.upgradeLink(l)) }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------- tools

@Composable
private fun PlacePanel(session: MoonSession, t: MoonSession.Tool.Place) {
    session.version
    val p = t.check
    val ok = p?.ok == true
    GamePanel(Modifier.fillMaxWidth(), corner = 12.dp, accent = if (ok) Ui.Good else Ui.Bad, padding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(t.spec.model, Modifier.size(56.dp, 42.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                GameText(t.spec.name, size = 16.sp, weight = FontWeight.Bold, caps = true)
                GameText(
                    when {
                        p == null -> "Move the view to choose a spot"
                        !ok -> p.why ?: ""
                        p.stars > 0 -> "Stars here: " + "★".repeat(p.stars) + if (p.deposit?.drilled == true && p.stars > p.deposit.stars) " (sweet spot)" else ""
                        p.lit != null -> "Lit ${(p.lit * 100).roundToInt()}% of the lunar day here"
                        else -> "Good spot · ${p.outpost?.name}"
                    },
                    size = 13.sp, color = if (ok) Ui.Good else Ui.Bad, maxLines = 2,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        GameText("Drag to look round, two fingers to slide the view: the building goes in the middle.", size = 11.sp, color = Ui.InkFaint)
        Spacer(Modifier.height(4.dp))
        CostRow(session, t.spec.cost.ifEmpty { Specs.MASS_DRIVER_STAGES[0].needs }, p?.outpost ?: session.focusOutpost())
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TechButton("Cancel", Modifier.weight(0.8f), colour = Ui.Grey, height = 46.dp) { session.cancelTool() }
            TechButton("Turn", Modifier.weight(0.7f), colour = Ui.Blue, height = 46.dp) { t.heading = (t.heading + 45.0) % 360.0 }
            TechButton("Place", Modifier.weight(1.2f), colour = Ui.Green, height = 46.dp, enabled = ok) { session.confirmPlace() }
        }
    }
}

@Composable
private fun FoundPanel(session: MoonSession, t: MoonSession.Tool.Found) {
    session.version
    val f = t.check
    val ok = f?.ok == true
    GamePanel(Modifier.fillMaxWidth(), corner = 12.dp, accent = if (ok) Ui.Good else Ui.Bad, padding = PaddingValues(12.dp)) {
        GameText("New outpost", size = 16.sp, weight = FontWeight.Bold, caps = true)
        GameText("Turn the globe to put the ring where the outpost should go.", size = 12.sp, color = Ui.InkSoft)
        Spacer(Modifier.height(6.dp))
        if (f != null) {
            if (ok) Row {
                Fig("From", f.from?.name ?: "", Modifier.weight(1.4f))
                Fig("Distance", "${fmt(f.km)} km", Modifier.weight(0.9f))
                Fig("Kit", "${Colony.KIT_METAL.toInt()} metal", Modifier.weight(0.9f))
                Fig("Fuel", "${f.fuel.toInt()}", Modifier.weight(0.6f))
            } else GameText(f.why ?: "", size = 13.sp, color = Ui.Bad)
            t.at?.let { at ->
                val (lat, lon) = CubeSphere.latLon(at)
                val found = session.colony.survey.revealedDeposits.filter { Sky.metres(it.centre, at) < session.colony.siteRadius + it.radiusKm * 1000 }
                GameText("%.1f°%s %.1f°%s".format(abs(lat), if (lat < 0) "S" else "N", abs(lon), if (lon < 0) "W" else "E") +
                    if (found.isNotEmpty()) " · in reach: " + found.joinToString { "${it.resource.label} " + "★".repeat(it.stars) } else "",
                    size = 12.sp, color = Ui.InkSoft, maxLines = 2)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TechButton("Cancel", Modifier.weight(0.8f), colour = Ui.Grey, height = 46.dp) { session.cancelTool() }
            TechButton("Found it here", Modifier.weight(1.3f), colour = Ui.Green, height = 46.dp, enabled = ok) { session.confirmFound() }
        }
    }
}

@Composable
private fun JoinPanel(session: MoonSession, t: MoonSession.Tool.Join) {
    session.version
    val c = session.colony
    val a = t.from?.let(c::outpost)
    val b = t.to?.let(c::outpost)
    val plan = if (a != null && b != null) c.linkCheck(t.kind, a, b) else null
    GamePanel(Modifier.fillMaxWidth(), corner = 12.dp, accent = linkColour(t.kind), padding = PaddingValues(12.dp)) {
        GameText("New ${t.kind.label.lowercase()}", size = 16.sp, weight = FontWeight.Bold, caps = true)
        GameText(when {
            a == null -> "Tap the outpost it starts from."
            b == null -> "From ${a.name}: now tap the outpost it goes to."
            else -> "${a.name} ↔ ${b.name}"
        }, size = 13.sp, color = Ui.InkSoft)
        if (plan != null) {
            Spacer(Modifier.height(6.dp))
            if (plan.ok) {
                Row {
                    Fig("Length", "${fmt(plan.km)} km", Modifier.weight(1f))
                    Fig("Builds in", clock(plan.seconds), Modifier.weight(1f))
                }
                CostRow(session, plan.cost, a)
            } else GameText(plan.why ?: "", size = 13.sp, color = Ui.Bad)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TechButton("Cancel", Modifier.weight(0.8f), colour = Ui.Grey, height = 46.dp) { session.cancelTool() }
            TechButton("Build it", Modifier.weight(1.3f), colour = Ui.Green, height = 46.dp, enabled = plan?.ok == true) { session.confirmLink() }
        }
    }
}

// ---------------------------------------------------------------------------------------------------- build tray

private sealed class TrayItem(val name: String) {
    class Bld(val spec: Spec) : TrayItem(spec.name)
    class Lnk(val kind: LinkKind) : TrayItem(kind.label)
    object NewOutpost : TrayItem("New outpost")
}

@Composable
private fun SheetFrame(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xB0000000)).clickable(enabled = true, onClick = onClose)) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = 620.dp).navigationBarsPadding()
                .background(Brush.verticalGradient(listOf(Color(0xF2101826), Color(0xF7070B12))), cut(16.dp))
                .border(1.dp, Ui.Edge, cut(16.dp)).clickable(enabled = false) {}.padding(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameText(title, Modifier.weight(1f), size = 20.sp, weight = FontWeight.Bold, caps = true)
                RoundButton("✕", onClick = onClose)
            }
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun BuildTray(session: MoonSession) {
    val c = session.colony
    var cat by remember { mutableStateOf(Category.POWER) }
    val o = session.focusOutpost()
    SheetFrame("Build" + (o?.let { " · ${it.name}" } ?: ""), { session.sheet = null }) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (k in Category.entries) {
                val on = k == cat
                GameText(k.label, Modifier.border(1.dp, if (on) Ui.Line else Ui.Edge, cut(6.dp)).clickable { cat = k }
                    .background(if (on) Ui.Line.copy(alpha = 0.15f) else Color.Transparent, cut(6.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
                    size = 12.sp, weight = FontWeight.Bold, caps = true, color = if (on) Ui.Line else Ui.InkSoft)
            }
        }
        Spacer(Modifier.height(8.dp))
        val items = buildList<TrayItem> {
            for (s in Specs.ALL) if (s.buildable && s.category == cat) add(TrayItem.Bld(s))
            if (cat == Category.LOGISTICS) for (k in LinkKind.entries) add(TrayItem.Lnk(k))
            if (cat == Category.SPECIAL) add(0, TrayItem.NewOutpost)
        }
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (it in items) TrayRow(session, it, o)
        }
    }
}

@Composable
private fun TrayRow(session: MoonSession, item: TrayItem, o: Outpost?) {
    val c = session.colony
    val (open, why) = when (item) {
        is TrayItem.Bld -> c.unlocked(item.spec) to item.spec.tech?.let { "Research ${Techs.get(it).name}" }
        is TrayItem.Lnk -> c.has(item.kind.tech) to "Research ${Techs.get(item.kind.tech).name}"
        TrayItem.NewOutpost -> (c.outposts.size < c.maxOutposts) to "Research more outposts (${c.outposts.size} of ${c.maxOutposts})"
    }
    Row(
        Modifier.fillMaxWidth().consoleFrame(10.dp).clickable(enabled = open) {
            when (item) {
                is TrayItem.Bld -> session.startPlacing(item.spec)
                is TrayItem.Lnk -> session.startLinking(item.kind)
                TrayItem.NewOutpost -> session.startFounding()
            }
        }.padding(8.dp).alpha(if (open) 1f else 0.55f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val model = (item as? TrayItem.Bld)?.spec?.model ?: if (item is TrayItem.NewOutpost) "hub" else null
        if (model != null) Thumb(model, Modifier.size(84.dp, 63.dp).border(1.dp, Ui.Edge, cut(6.dp)))
        else Box(Modifier.size(84.dp, 63.dp).border(1.dp, Ui.Edge, cut(6.dp)), contentAlignment = Alignment.Center) {
            val k = (item as TrayItem.Lnk).kind
            Canvas(Modifier.size(60.dp, 30.dp)) {
                drawLine(linkColour(k), center.copy(x = 4f), center.copy(x = size.width - 4f), 4.dp.toPx())
                drawCircle(Ui.Line, 5.dp.toPx(), center.copy(x = 6f))
                drawCircle(Ui.Line, 5.dp.toPx(), center.copy(x = size.width - 6f))
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameText(item.name, Modifier.weight(1f), size = 15.sp, weight = FontWeight.Bold, maxLines = 1)
                if (item is TrayItem.Bld) WishButton(session.wished("build:" + item.spec.id)) { session.toggleWish("build:" + item.spec.id) }
            }
            val blurb = when (item) {
                is TrayItem.Bld -> item.spec.blurb
                is TrayItem.Lnk -> when (item.kind) {
                    LinkKind.ROAD -> "Cheap and slow: carries a little. Metal per km."
                    LinkKind.HOPPER -> "Fast, anywhere: needs a Hopper Port at each end and burns fuel for every load."
                    LinkKind.POWER -> "Shares spare power between two outposts (a little is lost over distance)."
                }
                TrayItem.NewOutpost -> "Fly a kit to a new site: ${Colony.KIT_METAL.toInt()} metal, and fuel by distance."
            }
            GameText(blurb, size = 11.sp, color = Ui.InkSoft, maxLines = 3, lineHeight = 14.sp)
            Spacer(Modifier.height(3.dp))
            if (!open) GameText(why ?: "", size = 12.sp, color = Ui.Warn)
            else if (item is TrayItem.Bld) {
                val cost = item.spec.cost.ifEmpty { Specs.MASS_DRIVER_STAGES[0].needs }
                CostRow(session, cost, o)
                if (item.spec.deposit != null) GameText("Goes on a ${item.spec.deposit.label.lowercase()} deposit you've found", size = 11.sp, color = Ui.InkFaint)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------- research

@Composable
private fun ResearchSheet(session: MoonSession) {
    session.version
    val c = session.colony
    SheetFrame("Research", { session.sheet = null }) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (r in Research.entries) HudPill(Modifier.height(34.dp)) {
                Icon3D(researchIcon(r), 22.dp)
                GameText(fmt(c.research.getValue(r)), size = 13.sp, weight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(8.dp))
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (branch in Branch.entries) {
                GameText(branch.label, size = 13.sp, weight = FontWeight.Bold, caps = true, color = Ui.Line, modifier = Modifier.padding(top = 6.dp))
                for (t in Techs.ALL.filter { it.branch == branch }) TechRow(session, t)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun TechRow(session: MoonSession, t: Tech) {
    val c = session.colony
    val done = t.id in c.techs
    val open = t.needs.all { it in c.techs }
    val afford = t.cost.all { (r, n) -> c.research.getValue(r) >= n - 1e-9 }
    Row(
        Modifier.fillMaxWidth().consoleFrame(8.dp, if (done) Ui.Good.copy(alpha = 0.5f) else null).padding(8.dp).alpha(if (open || done) 1f else 0.5f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameText(t.name, size = 14.sp, weight = FontWeight.Bold, maxLines = 1, color = if (done) Ui.Good else Ui.Ink)
                if (done) GameText("  ✓", size = 13.sp, color = Ui.Good)
            }
            GameText(t.blurb, size = 11.sp, color = Ui.InkSoft, lineHeight = 14.sp)
            if (!open && !done) GameText("Needs " + t.needs.filter { it !in c.techs }.joinToString { Techs.get(it).name }, size = 11.sp, color = Ui.Warn)
        }
        if (!done) {
            Spacer(Modifier.width(6.dp))
            Column(horizontalAlignment = Alignment.End) {
                for ((r, n) in t.cost) Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon3D(researchIcon(r), 18.dp)
                    GameText(fmt(n), size = 12.sp, weight = FontWeight.SemiBold, color = if (c.research.getValue(r) >= n) researchColor(r) else Ui.InkSoft)
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WishButton(session.wished("tech:" + t.id)) { session.toggleWish("tech:" + t.id) }
                    Spacer(Modifier.width(4.dp))
                    TechButton("Research", colour = Ui.Violet, height = 34.dp, textSize = 11.sp, enabled = open && afford) { session.act(c.buy(t)) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------- loading and the end

@Composable
private fun Loading(status: String) {
    Box(Modifier.fillMaxSize().background(Color(0xE0000000)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            GameText("The Moon", size = 22.sp, weight = FontWeight.Bold, caps = true, color = Ui.Line)
            Spacer(Modifier.height(8.dp))
            GameText(status.ifEmpty { "Loading…" }, size = 14.sp, color = Ui.InkSoft, align = TextAlign.Center)
        }
    }
}

@Composable
private fun Complete(session: MoonSession) {
    var shown by remember { mutableStateOf(true) }
    if (!shown) return
    Box(Modifier.fillMaxSize().background(Color(0xC0000000)).clickable { shown = false }, contentAlignment = Alignment.Center) {
        GamePanel(Modifier.padding(24.dp), corner = 16.dp, accent = Ui.Good) {
            GameText("The Mass Driver is finished", size = 20.sp, weight = FontWeight.Bold, caps = true, color = Ui.Good)
            Spacer(Modifier.height(8.dp))
            GameText("The Moon's great project is done: the Relay Network launches, and Mercury is next. Mercury is coming in a " +
                "later version; keep building here as you like.", size = 14.sp, color = Ui.Ink)
            Spacer(Modifier.height(8.dp))
            GameText("Tap to carry on", size = 12.sp, color = Ui.InkSoft)
        }
    }
}
