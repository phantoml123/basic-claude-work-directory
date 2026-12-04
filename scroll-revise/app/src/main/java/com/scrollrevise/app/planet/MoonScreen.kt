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
    // the 3D overlay redraws every frame; everything else four times a second, or at once when you tap something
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
    session.version
    val inBase = renderer.mode == PlanetRenderer.Mode.BASE && !renderer.flying
    val launch: () -> Unit = {
        session.sheet = null
        session.pick(null)
        if (nav.inBase) nav.enterGlobe()
        session.lab.layer = SurveyLab.Layer.SURVEY
        session.lab.startLaunch(session.lab.viewCentre())
    }
    val show: (V3) -> Unit = { at ->
        session.sheet = null
        session.lab.layer = SurveyLab.Layer.SURVEY
        if (nav.inBase) nav.enterGlobe()
        nav.lookAt(at)
    }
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
            TopBar(session, renderer, onBack = { if (nav.inBase) nav.enterGlobe() else onExit() })
            Spacer(Modifier.height(6.dp))
            if (inBase && session.tool == null) session.colony.outpost(renderer.baseOutpost)?.let {
                OutpostConsole(session, it)
                Spacer(Modifier.height(6.dp))
            }
            if (!inBase && !renderer.flying && session.tool == null && session.lab.editing == null) {
                // the Moon view: every outpost and its stores, one tap away
                val c = session.colony
                HudPill(Modifier.height(36.dp), border = Ui.Line.copy(alpha = 0.5f), onClick = { session.sheet = MoonSession.Sheet.STORES; session.act(null) }) {
                    Spacer(Modifier.width(6.dp))
                    GameText("Outposts and stores", size = 12.sp, weight = FontWeight.Bold, color = Ui.Line, caps = true, maxLines = 1)
                    GameText("  ${c.outposts.size} of ${c.maxOutposts} ›", size = 12.sp, color = Ui.InkSoft)
                }
                Spacer(Modifier.height(6.dp))
            }
            MoonChips(session)
            Spacer(Modifier.weight(1f))
            BottomArea(session, renderer, inBase)
            Spacer(Modifier.height(8.dp))
            BottomNav(session)
        }
        SideButtons(session, renderer, Modifier.align(Alignment.CenterEnd)) { frame }
        if (renderer.mode == PlanetRenderer.Mode.GLOBE && !renderer.flying && session.tool == null) {
            Column(Modifier.align(Alignment.CenterStart).safeDrawingPadding().padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LayerTile("Terrain", session.lab.layer == SurveyLab.Layer.TERRAIN, { terrainGlyph(it) }) { session.lab.layer = SurveyLab.Layer.TERRAIN; session.lab.select(null); session.act(null) }
                LayerTile("Survey", session.lab.layer == SurveyLab.Layer.SURVEY, { surveyGlyph(it) }) { session.lab.layer = SurveyLab.Layer.SURVEY; session.act(null) }
            }
        }
        when (session.sheet) {
            MoonSession.Sheet.BUILD -> BuildTray(session)
            MoonSession.Sheet.RESEARCH -> ResearchTree(session) { session.sheet = null }
            MoonSession.Sheet.STUDY -> if (graph != null) StudyPanel(session, graph, onClose = { session.sheet = null }, backLabel = "Moon")
            MoonSession.Sheet.OUTPOST -> session.sheetOutpost?.let(session.colony::outpost)?.let { OutpostSheet(session, it) } ?: run { session.sheet = null }
            MoonSession.Sheet.STORES -> StoresSheet(session)
            MoonSession.Sheet.SURVEY -> SurveySheet(session, launch, show)
            null -> {}
        }
        if (session.sheet != MoonSession.Sheet.STUDY) Toasts(session, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 110.dp))
        if (!renderer.ready || renderer.status.isNotEmpty()) Loading(renderer.status)
        if (session.colony.complete) Complete(session)
    }
}

// ---------------------------------------------------------------------------------------------------- top

@Composable
private fun TopBar(session: MoonSession, renderer: MoonView3D, onBack: () -> Unit) {
    session.version
    var full by remember { mutableStateOf<String?>(null) }
    val c = session.colony
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundButton("‹", size = 38.dp, onClick = onBack)
        Spacer(Modifier.width(8.dp))
        Spacer(Modifier.weight(1f))
        for (r in Research.entries) {
            Spacer(Modifier.width(4.dp))
            HudPill(Modifier.height(38.dp), onClick = { full = "${fmt(c.research.getValue(r))} ${r.label}: earned by answering ${r.subjectName} in Study. " +
                "They pay for research and for buildings (${when (r) { Research.SPARKS -> "power"; Research.PROOFS -> "mines and stores"; Research.BITS -> "plants, survey, links and outposts" }})." }) {
                Icon3D(researchIcon(r), 22.dp)
                GameText(fmt(c.research.getValue(r)), size = 13.sp, weight = FontWeight.Bold)
            }
        }
    }
    full?.let { FullText(it) { full = null } }
}

@Composable
private fun MoonChips(session: MoonSession) {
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
                        if (n.building != 0) session.pick(MoonSession.Pick.Bld(n.building)) else session.pick(MoonSession.Pick.Out(o.id))
                    }
                } else n.at?.let { at -> if (nav.inBase) nav.enterGlobe(); nav.lookAt(at) }
                session.act(null)
            }
        }
        for (c in session.lab.chips.toList()) key("s${c.id}") {
            ChipRow(c.text, c.colour, session.lab.clock - c.time) {
                session.lab.dismiss(c)
                c.sel?.let { session.lab.select(it); session.pick(null) }
                c.at?.let { at -> if (nav.inBase) nav.enterGlobe(); nav.lookAt(at) }
                session.lab.layer = SurveyLab.Layer.SURVEY
                session.act(null)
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
private fun SideButtons(session: MoonSession, renderer: MoonView3D, modifier: Modifier, frame: () -> Long) {
    session.version
    val nav = session.nav!!
    Column(modifier.safeDrawingPadding().padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.End) {
        if (renderer.mode == PlanetRenderer.Mode.BASE && !renderer.flying) {
            GlyphButton({ orbitGlyph(it) }) { session.pick(null); nav.enterGlobe(); session.act(null) }
            // the compass turns as you go round, so it alone reads the frame
            Compass(renderer, frame)
        } else if (!renderer.flying) {
            GlyphButton({ homeGlyph(it) }) { session.focusOutpost()?.let { nav.enterBase(it) }; session.act(null) }
        }
    }
}

@Composable
private fun Compass(renderer: MoonView3D, frame: () -> Long) {
    frame()
    GlyphButton({ compassGlyph(it, (-renderer.base.yaw).toFloat()) }) { renderer.base.yaw = 0.0 }
}

// ---------------------------------------------------------------------------------------------------- bottom

@Composable
private fun BottomNav(session: MoonSession) {
    session.version
    if (session.tool != null || session.lab.editing != null) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TechButton("Study", Modifier.weight(1f), colour = Ui.Green, height = 50.dp) { session.sheet = MoonSession.Sheet.STUDY; session.act(null) }
        TechButton("Build", Modifier.weight(1f), colour = Ui.Blue, height = 50.dp) { session.sheet = MoonSession.Sheet.BUILD; session.act(null) }
        TechButton("Research", Modifier.weight(1.15f), colour = Ui.Violet, height = 50.dp) { session.sheet = MoonSession.Sheet.RESEARCH; session.act(null) }
        TechButton("Survey", Modifier.weight(1f), colour = SurveyLook.Ice, height = 50.dp) { session.sheet = MoonSession.Sheet.SURVEY; session.act(null) }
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
            p is MoonSession.Pick.Out -> session.colony.outpost(p.id)?.let { o ->
                // an outpost tapped on the globe: its sheet says it all
                LaunchedEffect(o.id) { session.pick(null); session.openOutpost(o) }
            }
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
