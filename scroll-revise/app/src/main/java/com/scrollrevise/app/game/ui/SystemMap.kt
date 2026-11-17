package com.scrollrevise.app.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.game.GameEngine
import com.scrollrevise.app.game.GameSession
import com.scrollrevise.app.game.MoonData
import com.scrollrevise.app.game.RunState
import com.scrollrevise.app.game.Worlds
import com.scrollrevise.app.ui.Palette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** Something on the map you can tap. */
internal sealed interface MapItem {
    /** One of this version's worlds (the Moon, Mercury, Venus, Mars). */
    data class World(val id: String) : MapItem
    /** A world still to come in a later version (its name as in [Worlds.future]). */
    data class Future(val name: String) : MapItem
    data object Earth : MapItem
    /** A system project: the Relay Network, or one still to come. */
    data class Project(val id: String) : MapItem
    /** An asteroid the Asteroid Tracker has spotted. */
    data class AsteroidItem(val id: Int) : MapItem
}

/**
 * The Solar System, squeezed so it all fits: every world on its orbit (the ones you've settled, the
 * next to found, ones still locked, and ones coming in later versions), the system projects (the Relay
 * Network's satellites at their Lagrange points; the Dyson Swarm, Fusion Torch Fleet and Interstellar
 * Starship to come), power beams and rockets. Pinch to zoom, drag to look around, tap anything.
 */
@Composable
internal fun SystemMapSheet(session: GameSession, onClose: () -> Unit, startTab: Int = 0, onMine: (Int) -> Unit = {}) {
    session.watch()
    var selected by remember { mutableStateOf<MapItem?>(MapItem.World(session.game.active)) }
    var tab by remember { mutableStateOf(startTab) }
    Box(Modifier.fillMaxSize().background(Color(0xFF04070C))) {
        if (tab == 0) {
            SystemMap(session.engine, selected, onSelect = { selected = it }, modifier = Modifier.fillMaxSize())
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp).padding(horizontal = 16.dp)) {
                TradeList(session)
            }
        }
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            GameText("Solar System", Modifier.padding(end = 6.dp), size = 18.sp, weight = FontWeight.Bold, caps = true)
            Pill("Map", tab == 0) { tab = 0 }
            Pill("Trade", tab == 1) { tab = 1 }
            Spacer(Modifier.weight(1f))
            RoundButton("✕", onClick = onClose)
        }
        val item = selected
        if (tab == 0 && item != null) {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(10.dp)
                    .heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
            ) {
                MapCard(session, item, onClose = onClose, onDismiss = { selected = null }, onMine = onMine)
            }
        }
    }
}

/** What you've tapped on the map. */
@Composable
private fun MapCard(session: GameSession, item: MapItem, onClose: () -> Unit, onDismiss: () -> Unit, onMine: (Int) -> Unit) {
    session.watch()
    Box {
        when (item) {
            is MapItem.World -> WorldCard(session, Worlds.get(item.id), onClose)
            is MapItem.Project -> GamePanel(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(6.dp)) {
                ProjectsSection(session, only = item.id)
            }
            is MapItem.Future -> {
                val tagline = Worlds.future.firstOrNull { it.first == item.name }?.second.orEmpty()
                InfoCard(item.name, tagline, "Coming soon", sprite = futureSprite(item.name))
            }
            MapItem.Earth -> InfoCard("Earth", "Home. Your first base is on its Moon, by Shackleton crater near the south pole.", null,
                sprite = "earth")
            is MapItem.AsteroidItem -> session.game.asteroids.firstOrNull { it.id == item.id }?.let { AsteroidCard(session, it, onMine) }
                ?: InfoCard("Asteroid", "It's gone back out into the dark.", null)
        }
        Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) { RoundButton("✕", size = 30.dp, onClick = onDismiss) }
    }
}

/** The map picture for a world still to come, by its name in [Worlds.future]. */
private fun futureSprite(name: String) = name.substringBefore(",").lowercase()

@Composable
private fun InfoCard(title: String, text: String, badge: String?, sprite: String? = null) {
    GamePanel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (sprite != null) {
                WorldIcon(sprite, 52.dp)
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                GameText(title, size = 17.sp, weight = FontWeight.Bold, caps = true)
                if (badge != null) GameText(badge, size = 11.sp, color = Ui.Line, caps = true)
            }
        }
        GameText(text, Modifier.padding(top = 6.dp), size = 13.sp, color = Ui.InkSoft, lineHeight = 18.sp)
    }
}

// ---------------------------------------------------------------------------------------------
// The map itself

/** A body on the map: [ring] is its orbit (0 = Mercury), or it circles [parent] at [around] dp. */
private class Body(
    val item: MapItem,
    val label: String,
    val ring: Int,
    val size: Float,
    val colour: Color,
    val period: Double,
    val phase: Double,
    val parent: String? = null,
    val around: Float = 0f,
) {
    /** Its globe picture (assets/game/map/<sprite>.png). */
    val sprite: String get() = label.lowercase().removePrefix("the ")
}

/** Orbit radii in dp: squeezed (the real ones span 100 times), inner worlds a little more spread out. */
private val RINGS = floatArrayOf(46f, 70f, 98f, 128f, 160f, 208f, 258f, 302f, 340f)

private val BODIES = listOf(
    Body(MapItem.World("mercury"), "Mercury", 0, 6f, Color(0xFFC9A27E), 0.0, 0.0),
    Body(MapItem.World("venus"), "Venus", 1, 8f, Color(0xFFF0CF84), 0.0, 0.0),
    Body(MapItem.Earth, "Earth", 2, 8.5f, Color(0xFF4F8EE6), 0.0, 0.0),
    Body(MapItem.World("moon"), "The Moon", 2, 4f, Color(0xFFC9CCD3), 700.0, 0.0, parent = "Earth", around = 17f),
    Body(MapItem.World("mars"), "Mars", 3, 7f, Color(0xFFE0703F), 0.0, 0.0),
    Body(MapItem.Future("Ceres"), "Ceres", 4, 3.6f, Color(0xFF9FB4D9), 15_000.0, 4.1),
    Body(MapItem.Future("Jupiter"), "Jupiter", 5, 17f, Color(0xFFE2B48A), 30_000.0, 2.6),
    Body(MapItem.Future("Io"), "Io", 5, 3f, Color(0xFFF2D36B), 520.0, 0.3, parent = "Jupiter", around = 25f),
    Body(MapItem.Future("Europa"), "Europa", 5, 3f, Color(0xFFE9DCC6), 900.0, 2.2, parent = "Jupiter", around = 32f),
    Body(MapItem.Future("Callisto, by Jupiter"), "Callisto", 5, 3.4f, Color(0xFF9C8C9C), 1500.0, 4.4, parent = "Jupiter", around = 40f),
    Body(MapItem.Future("Saturn"), "Saturn", 6, 13f, Color(0xFFE8D29A), 50_000.0, 5.3),
    Body(MapItem.Future("Titan"), "Titan", 6, 3.6f, Color(0xFFE0A050), 1300.0, 1.0, parent = "Saturn", around = 40f),
    Body(MapItem.Future("Enceladus"), "Enceladus", 6, 2.8f, Color(0xFFF2F6FF), 700.0, 3.5, parent = "Saturn", around = 33f),
    Body(MapItem.Future("Neptune"), "Neptune", 7, 11f, Color(0xFF4F6FE8), 80_000.0, 0.9),
    Body(MapItem.Future("Triton"), "Triton", 7, 3f, Color(0xFFD9C8C8), 1100.0, 5.0, parent = "Neptune", around = 21f),
    Body(MapItem.Future("Pluto"), "Pluto", 8, 3.6f, Color(0xFFD8BFA4), 110_000.0, 3.7),
)

private val RELAY = Color(0xFF59E6FF)

/** The globe pictures and project icons the map draws, by name (assets/game/map/<name>.png). */
internal fun loadMapPictures(open: (String) -> java.io.InputStream): Map<String, ImageBitmap> {
    val names = BODIES.map { it.sprite } + listOf("icon_relay", "icon_dyson", "icon_torch", "icon_starship")
    return names.mapNotNull { n ->
        runCatching { open("game/map/$n.png").use { android.graphics.BitmapFactory.decodeStream(it).asImageBitmap() } }.getOrNull()?.let { n to it }
    }.toMap()
}

/** How far the picture reaches beyond the planet itself (halo, Saturn's rings), as a multiple of its radius. */
private fun pictureReach(sprite: String) = if (sprite == "saturn") 2.5f else 1.25f

/** Where a ring body is (dp from the Sun) at game time [time]. */
private fun ringAngle(b: Body, time: Double): Double = when (b.item) {
    is MapItem.World -> Worlds.orbitAngle(b.item.id, time)
    MapItem.Earth -> Worlds.orbitAngle("moon", time)
    else -> b.phase + 2 * PI * time / b.period
}

@Composable
internal fun SystemMap(
    engine: GameEngine,
    selected: MapItem?,
    onSelect: (MapItem?) -> Unit,
    modifier: Modifier = Modifier,
    /** Redraw every frame, so things move (off for still screenshots). */
    animate: Boolean = true,
) {
    val game = engine.game
    val measurer = rememberTextMeasurer()
    var zoom by remember { mutableFloatStateOf(0f) }   // 0 until the first layout picks one that fits
    var pan by remember { mutableStateOf(Offset.Zero) }
    val frame = remember { mutableLongStateOf(0L) }
    if (animate) LaunchedEffect(Unit) { while (true) withFrameNanos { frame.longValue = it } }
    val targets = remember { ArrayList<Pair<MapItem, Offset>>() }
    val context = androidx.compose.ui.platform.LocalContext.current
    val pictures = remember { loadMapPictures { context.assets.open(it) } }
    Canvas(
        modifier
            .pointerInput(Unit) {
                detectTransformGestures { _, p, z, _ ->
                    // Zoom about the middle of the screen: whatever's there stays there.
                    val now = zoom
                    val next = (now * z).coerceIn(0.45f, 3.5f)
                    if (now > 0f) {
                        val o = Offset(0f, -40.dp.toPx())
                        pan = (pan + o) * (next / now) - o
                    }
                    zoom = next
                    pan += p
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    val hit = targets.minByOrNull { (pos - it.second).getDistance() }
                    onSelect(hit?.takeIf { (pos - it.second).getDistance() < 30.dp.toPx() }?.first)
                }
            },
    ) {
        frame.longValue // redraw every frame
        val used = drawSystemMap(engine, selected, zoom, pan, measurer, targets, pictures)
        if (zoom == 0f) zoom = used
    }
}

/**
 * Draws the map: [zoom] 0 picks one that fits the inner worlds and the asteroid belt (returned). Fills
 * [targets] with what can be tapped and where.
 */
internal fun DrawScope.drawSystemMap(
    engine: GameEngine,
    selected: MapItem?,
    zoomIn: Float,
    pan: Offset,
    measurer: TextMeasurer,
    targets: MutableList<Pair<MapItem, Offset>>,
    pictures: Map<String, ImageBitmap>,
): Float {
    val game = engine.game
    val px = 1.dp.toPx()
    val zoom = if (zoomIn > 0f) zoomIn else (min(size.width, size.height) / 2 - 18 * px) / (RINGS[4] * px)
    val k = zoom * px
    val sun = center + pan + Offset(0f, -40 * px)
    val time = game.time
    val nowMs = System.currentTimeMillis()
    val pulse = (0.5 + 0.5 * sin(nowMs / 400.0)).toFloat()
    targets.clear()

    // The Sun. (System projects appear only once you've started building them: none of the ones still to come do.)
    drawCircle(Brush.radialGradient(listOf(Color(0x66FFC864), Color(0x00FFC864)), sun, 70 * k), 70 * k, sun)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF6D8), Color(0xFFFFC85A), Color(0xFFFF9A3C)), sun, 13 * k), 13 * k, sun)

    // Orbits, and the asteroid belt.
    for ((i, r) in RINGS.withIndex()) {
        val c = if (i <= 3) Color(0x33FFFFFF) else Color(0x1FFFFFFF)
        drawCircle(c, r * k, sun, style = Stroke(1f * px))
    }
    val belt = java.util.Random(11)
    repeat(220) {
        val a = belt.nextDouble() * 2 * PI + time / 40_000.0
        val rr = (RINGS[4] + (belt.nextFloat() - 0.5f) * 16f) * k
        drawCircle(Color(0x33C8C0B8), 0.8f * px, sun + Offset((cos(a) * rr).toFloat(), (sin(a) * rr).toFloat()))
    }

    // Where everything is now.
    val pos = HashMap<String, Offset>()
    for (b in BODIES.filter { it.parent == null }) {
        val a = ringAngle(b, time)
        pos[b.label] = sun + Offset((cos(a) * RINGS[b.ring] * k).toFloat(), (sin(a) * RINGS[b.ring] * k).toFloat())
    }
    for (b in BODIES.filter { it.parent != null }) {
        val a = b.phase + 2 * PI * time / b.period
        pos[b.label] = pos.getValue(b.parent!!) + Offset((cos(a) * b.around * k).toFloat(), (sin(a) * b.around * k).toFloat())
    }
    fun at(id: String) = pos.getValue(BODIES.first { (it.item as? MapItem.World)?.id == id }.label)

    // The Relay Network: each satellite where it works, lit once it's up (and pulsing while it's being launched).
    val relay = MoonData.project("relay")
    val earthAngle = Worlds.orbitAngle("moon", time)
    fun onRing(r: Float, a: Double) = sun + Offset((cos(a) * r * k).toFloat(), (sin(a) * r * k).toFloat())
    val relayAt = sun + Offset(0f, -30 * k)
    val sites = mapOf(
        // The Asteroid Tracker trails the Earth (its L5 point); the Transfer Relay sits high above the Sun; the Weather Relay
        // at Mars's L1 point, between Mars and the Sun.
        "asteroid_tracker" to onRing(RINGS[2], earthAngle - PI / 3),
        "transfer_relay" to relayAt,
        "weather_relay" to onRing(RINGS[3] - 12, Worlds.orbitAngle("mars", time)),
    )
    for (stage in relay.stages) {
        val built = stage.id in game.stagesBuilt
        val launching = game.activeStage == stage.id
        if (!built && !launching) continue
        val p = sites[stage.id] ?: continue
        if (stage.id == "transfer_relay") {
            // A tether down to the Sun shows it's above it, not beside it.
            drawLine(RELAY.copy(alpha = 0.35f), p, sun, 1f * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * px, 3 * px)))
        }
        val alpha = if (built) 1f else 0.4f + 0.6f * pulse
        if (built) drawCircle(RELAY.copy(alpha = 0.16f), 10 * px, p)
        val pic = pictures["icon_relay"]
        if (pic != null) icon(pic, p, 17 * px, alpha) else diamond(p, 4.2f * px, RELAY.copy(alpha = alpha), filled = true)
        targets += MapItem.Project(relay.id) to p
    }

    // Asteroids the Asteroid Tracker has spotted: a lumpy rock (in its subject's colour once you know its kind).
    for (c in game.asteroids) {
        val run = game.asteroidRuns.firstOrNull { it.asteroidId == c.id }
        if (game.time < c.appears || (game.time > c.leaves && run == null)) continue
        val f = ((game.time - c.appears) / (c.leaves - c.appears)).coerceIn(0.0, 1.0)
        // It swings in, past its closest point halfway through its pass, and back out.
        val ringF = c.ring + 1.6 * (2 * f - 1) * (2 * f - 1)
        val i = ringF.toInt().coerceIn(0, RINGS.size - 2)
        val r = RINGS[i] + (RINGS[i + 1] - RINGS[i]) * (ringF - i).toFloat().coerceIn(0f, 1f)
        val a = c.angle + 0.9 * (f - 0.5)
        val p = onRing(r, a)
        val known = engine.kindKnown(c) || (run != null && run.state != RunState.OUT)
        val tint = if (known) researchColor(c.kind.research).lighten(0.25f) else Color(0xFFB8A894)
        drawCircle(tint.copy(alpha = 0.25f), 8 * px, p)
        val rock = Path().apply {
            val n = 7
            for (j in 0 until n) {
                val ang = 2 * PI * j / n + c.id
                val rr = (3.2 + 1.1 * kotlin.math.sin(c.id * 3.7 + j * 2.3)) * px
                val q = p + Offset((cos(ang) * rr).toFloat(), (sin(ang) * rr).toFloat())
                if (j == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y)
            }
            close()
        }
        drawPath(rock, tint)
        targets += MapItem.AsteroidItem(c.id) to p
        // A rocket on its way out to it, waiting there, or coming home.
        run?.let {
            val home = at(it.from)
            val t = when (it.state) {
                RunState.OUT -> it.t / it.travel
                RunState.WAITING -> 1.0
                RunState.HOME -> 1 - it.t / it.travel
            }.toFloat().coerceIn(0f, 1f)
            drawLine(Color(0x447FE3B8), home, p, 1f * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * px, 4 * px)))
            rocket(home + (p - home) * t, p - home, if (it.state == RunState.WAITING) Color(0xFFFFD23F) else Color(0xFF7FE3B8), px)
        }
    }

    // Power beams and rockets between your worlds.
    for (b in game.beams) {
        val a = at(b.fromWorld)
        val c = at(b.toWorld)
        val steps = engine.beamSteps(b)
        when {
            engine.windowOpen(b.fromWorld, b.toWorld) -> {
                drawLine(Color(0x55FFD27A), a, c, 5 * px, cap = StrokeCap.Round)
                drawLine(Color(0xDDFFE8A8), a, c, 1.6f * px, cap = StrokeCap.Round)
            }
            steps != null -> for ((x, y) in listOf(a to relayAt, relayAt to c)) {
                // Bounced off the Transfer Relay.
                drawLine(Color(0x33FFD27A), x, y, 4 * px, cap = StrokeCap.Round)
                drawLine(Color(0xAAFFE8A8), x, y, 1.2f * px, cap = StrokeCap.Round)
            }
            else -> drawLine(Color(0x33FFFFFF), a, c, 1f * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * px, 6 * px)))
        }
    }
    for (r in game.routes) {
        val a = at(r.from)
        val c = at(r.to)
        val travel = engine.routeTravel(r)
        val f = if (r.t > 0 && travel > 0) (if (r.t < travel) r.t / travel else 2 - r.t / travel).toFloat().coerceIn(0f, 1f) else -1f
        if (r.relayTrip && r.t > 0) {
            // By way of the Transfer Relay: out to it, then on.
            for ((x, y) in listOf(a to relayAt, relayAt to c)) {
                drawLine(resColor(r.resource).copy(alpha = 0.35f), x, y, 1f * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * px, 4 * px)))
            }
            if (f >= 0) {
                val la = (relayAt - a).getDistance()
                val lc = (c - relayAt).getDistance()
                val d = f * (la + lc)
                val pos = if (d < la) a + (relayAt - a) * (d / la) else relayAt + (c - relayAt) * ((d - la) / lc.coerceAtLeast(1f))
                rocket(pos, if (d < la) relayAt - a else c - relayAt, resColor(r.resource), px)
            }
        } else {
            drawLine(resColor(r.resource).copy(alpha = 0.35f), a, c, 1f * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * px, 4 * px)))
            if (f >= 0) rocket(a + (c - a) * f, c - a, resColor(r.resource), px)
        }
    }
    for (f in game.flights) {
        val a = at(f.from)
        val c = at(f.to)
        val travel = Worlds.travelSeconds(f.from, f.to)
        val t = (1 - f.secondsLeft / travel).toFloat().coerceIn(0f, 1f)
        drawLine(Color(0x55FFFFFF), a, c, 1f * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * px, 4 * px)))
        rocket(a + (c - a) * t, c - a, Color.White, px)
    }

    // The worlds.
    for (b in BODIES) {
        val p = pos.getValue(b.label)
        val r = b.size * k.coerceAtLeast(0.7f * px)
        val world = (b.item as? MapItem.World)?.let { Worlds.get(it.id) }
        val founded = world != null && world.id in game.worlds
        val open = world != null && !founded && engine.isOpen(world)
        val alpha = when {
            founded || b.item == MapItem.Earth -> 1f
            open -> 0.9f
            world != null -> 0.5f
            else -> 0.42f
        }
        if (open) drawCircle(b.colour.copy(alpha = 0.25f + 0.35f * pulse), r + (6 + 3 * pulse) * px, p, style = Stroke(1.5f * px))
        val pic = pictures[b.sprite]
        if (pic != null) {
            val half = r * pictureReach(b.sprite)
            val toSun = Math.toDegrees(kotlin.math.atan2((sun.y - p.y).toDouble(), (sun.x - p.x).toDouble())).toFloat()
            rotate(toSun, p) {
                drawImage(pic, dstOffset = IntOffset((p.x - half).toInt(), (p.y - half).toInt()),
                    dstSize = IntSize((2 * half).toInt(), (2 * half).toInt()), alpha = alpha, filterQuality = FilterQuality.High)
            }
        } else {
            globe(b, p, r, alpha)
        }
        if (founded) {
            val done = engine.world(world!!.id).completion().toFloat()
            val ring = r + 4.5f * px
            drawCircle(Color(0x33FFFFFF), ring, p, style = Stroke(2f * px))
            drawArc(b.colour, -90f, 360f * done, false, p - Offset(ring, ring), Size(2 * ring, 2 * ring), style = Stroke(2f * px, cap = StrokeCap.Round))
            if (game.active == world.id) drawCircle(Color.White.copy(alpha = 0.85f), ring + 4 * px, p, style = Stroke(1.2f * px))
        }
        if (selected == b.item || (selected is MapItem.Future && b.item == selected)) {
            drawCircle(Ui.Line, r + 11 * px, p, style = Stroke(1.6f * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * px, 3 * px))))
        }
        targets += b.item to p
        // Labels (moons only when zoomed in enough to read them).
        if (b.parent == null || zoom > 1.3f || founded) {
            val label = measurer.measure(b.label, TextStyle(
                color = if (alpha >= 0.9f) Color(0xFFE6E8EE) else Color(0x99E6E8EE),
                fontSize = (if (b.parent == null) 11 else 9).sp, fontWeight = if (founded) FontWeight.SemiBold else FontWeight.Normal,
            ))
            val lw = label.size.width.toFloat()
            val lh = label.size.height.toFloat()
            val gap = r + (if (founded) 10 else 4) * px
            val topLeft = when {
                // A moon's name goes on the side away from its planet; Earth's above it (the Moon is round it).
                b.parent != null -> {
                    val d = p - pos.getValue(b.parent)
                    val n = d / d.getDistance().coerceAtLeast(1f)
                    p + n * (gap + maxOf(lw, lh) / 2) - Offset(lw / 2, lh / 2)
                }
                b.item == MapItem.Earth -> p + Offset(-lw / 2, -r - 4 * px - lh)
                else -> p + Offset(-lw / 2, gap)
            }
            drawText(label, topLeft = topLeft)
        }
    }

    if (selected is MapItem.Project || selected is MapItem.AsteroidItem) {
        val p = targets.firstOrNull { it.first == selected }?.second
        if (p != null) drawCircle(Ui.Line, 14 * px, p, style = Stroke(1.6f * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * px, 3 * px))))
    }
    return zoom
}

/** A project's icon, [size] across, centred on [p]. */
private fun DrawScope.icon(pic: ImageBitmap?, p: Offset, size: Float, alpha: Float) {
    pic ?: return
    drawImage(pic, dstOffset = IntOffset((p.x - size / 2).toInt(), (p.y - size / 2).toInt()), dstSize = IntSize(size.toInt(), size.toInt()),
        alpha = alpha, filterQuality = FilterQuality.High)
}

/** A shaded globe (only if its picture is missing). */
private fun DrawScope.globe(b: Body, p: Offset, r: Float, alpha: Float) {
    val c = b.colour
    if (b.label == "Saturn") {
        rotate(-18f, p) {
            drawOval(c.copy(alpha = 0.55f * alpha), p - Offset(r * 2.2f, r * 0.6f), Size(r * 4.4f, r * 1.2f), style = Stroke(r * 0.28f))
        }
    }
    drawCircle(Brush.radialGradient(listOf(c.lighten(0.45f).copy(alpha = alpha), c.copy(alpha = alpha), c.darken(0.65f).copy(alpha = alpha)),
        p + Offset(-r * 0.35f, -r * 0.35f), r * 1.5f), r, p)
    if (b.label == "Jupiter") {
        for (i in -2..2) drawLine(c.darken(0.35f).copy(alpha = 0.45f * alpha), p + Offset(-r * 0.92f, i * r * 0.32f),
            p + Offset(r * 0.92f, i * r * 0.32f), r * 0.12f)
    }
    if (b.item == MapItem.Earth) {
        drawCircle(Color(0xFF5FB86A).copy(alpha = 0.8f * alpha), r * 0.35f, p + Offset(r * 0.2f, -r * 0.15f))
        drawCircle(Color(0xFF5FB86A).copy(alpha = 0.7f * alpha), r * 0.22f, p + Offset(-r * 0.35f, r * 0.3f))
    }
}

private fun DrawScope.diamond(p: Offset, s: Float, c: Color, filled: Boolean) {
    val path = Path().apply {
        moveTo(p.x, p.y - s); lineTo(p.x + s, p.y); lineTo(p.x, p.y + s); lineTo(p.x - s, p.y); close()
    }
    if (filled) drawPath(path, c) else drawPath(path, c, style = Stroke(1.2f * density))
}

/** A little rocket pointing along [dir]. */
private fun DrawScope.rocket(p: Offset, dir: Offset, c: Color, px: Float) {
    val len = hypot(dir.x, dir.y).takeIf { it > 0 } ?: 1f
    val d = Offset(dir.x / len, dir.y / len)
    val n = Offset(-d.y, d.x)
    val path = Path().apply {
        val tip = p + d * (5 * px)
        moveTo(tip.x, tip.y)
        val l = p - d * (3 * px) + n * (2.6f * px)
        val r = p - d * (3 * px) - n * (2.6f * px)
        lineTo(l.x, l.y); lineTo(r.x, r.y); close()
    }
    drawCircle(c.copy(alpha = 0.25f), 5 * px, p)
    drawPath(path, c)
}
