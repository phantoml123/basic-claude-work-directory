package com.scrollrevise.app.game.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.game.BuildingType
import com.scrollrevise.app.game.Category
import com.scrollrevise.app.game.GameSession
import com.scrollrevise.app.game.MoonData
import kotlin.math.abs

/**
 * The build tray: every building this world can have, as a card with its picture and price. Drag a card up onto the
 * base and it's built where you let go (the footprint shows green where it fits, red where it doesn't); sideways
 * swipes scroll the tray. Locked buildings say which research unlocks them.
 */
@Composable
internal fun BuildTray(
    session: GameSession,
    angle: Double,
    onTurn: () -> Unit,
    onClose: () -> Unit,
    dragging: String?,
    onDragStart: (String, Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDrop: () -> Unit,
    onCancel: () -> Unit,
    onTap: (String) -> Unit,
) {
    session.watch()
    val w = session.world
    val all = w.def.buildings.map(MoonData::building)
    // Sections, like a build menu: power, extraction, refining and storage, logistics, and special buildings.
    val sections = Category.entries.filter { c -> all.any { it.category == c } }
    var section by remember { mutableStateOf(sections.firstOrNull { c -> all.any { it.category == c && w.isUnlocked(it) } } ?: sections.first()) }
    // In each: what you can build now first, then what you can't afford yet, then what's still locked.
    val types = all.filter { it.category == section }.sortedBy { t ->
        when {
            !w.isUnlocked(t) -> 3
            t.unique && w.state.buildings.any { it.type == t.id } -> 4
            !w.canAfford(w.buildCost(t)) -> 1
            else -> 0
        }
    }
    GamePanel(Modifier.fillMaxWidth(), padding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                GameText("Build", size = 18.sp, weight = FontWeight.Bold, caps = true)
                GameText("Drag a building onto your base", size = 13.sp, color = Ui.InkSoft)
            }
            // Turn what you drag out (in 45° steps; round buildings look the same any way round).
            RoundButton("⟳", colour = if (angle % (2 * Math.PI) != 0.0) Ui.Line else Ui.Grey, onClick = onTurn)
            Spacer(Modifier.width(8.dp))
            RoundButton("✕", onClick = onClose)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (c in sections) {
                val on = c == section
                val ready = all.count { it.category == c && w.isUnlocked(it) && w.canAfford(w.buildCost(it)) &&
                    !(it.unique && w.state.buildings.any { b -> b.type == it.id }) }
                Row(
                    Modifier.background(if (on) Ui.Line.copy(alpha = 0.22f) else Ui.CardDeep, cut(6.dp))
                        .border(1.dp, if (on) Ui.Line else Ui.Edge, cut(6.dp)).clickable { section = c }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GameText(c.label, size = 12.sp, weight = FontWeight.SemiBold, caps = true, color = if (on) Ui.Ink else Ui.InkSoft,
                        maxLines = 1)
                    if (ready > 0) {
                        Spacer(Modifier.width(5.dp))
                        Badge("$ready", Ui.Good)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(types, key = { it.id }) { t ->
                BuildCard(session, t, highlighted = dragging == t.id, onDragStart, onDrag, onDrop, onCancel, onTap)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuildCard(
    session: GameSession,
    t: BuildingType,
    highlighted: Boolean,
    onDragStart: (String, Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDrop: () -> Unit,
    onCancel: () -> Unit,
    onTap: (String) -> Unit,
) {
    session.watch()
    val w = session.world
    val unlocked = w.isUnlocked(t)
    val count = w.state.buildings.count { it.type == t.id }
    val built = t.unique && count > 0
    val cost = w.buildCost(t)
    val canDrag = unlocked && !built
    val great = t.id == w.def.capstone
    val tech = w.def.techs.firstOrNull { it.unlocksBuilding == t.id }
    val where = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val shape = cut(10.dp)
    val border = when {
        highlighted -> Ui.Good
        great -> Ui.Warn
        canDrag && w.canAfford(cost) -> Ui.Shine
        else -> Ui.Edge
    }
    Column(
        Modifier.width(118.dp)
            .onGloballyPositioned { where[0] = it }
            .background(Brush.verticalGradient(listOf(Ui.Card, Ui.CardDeep)), shape)
            .border(2.dp, border, shape)
            .pointerInput(t.id, canDrag) {
                // Up and away from the tray: drag it out. Sideways: leave it to the tray's scrolling. No movement: a tap.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val slop = viewConfiguration.touchSlop
                    var total = Offset.Zero
                    var dragging = false
                    var abandoned = false
                    fun root(p: Offset) = where[0]?.takeIf { it.isAttached }?.localToRoot(p) ?: p
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) {
                            when {
                                dragging -> onDrop()
                                !abandoned && total.getDistance() < slop -> onTap(t.id)
                            }
                            break
                        }
                        total += ch.positionChange()
                        if (!dragging && !abandoned) {
                            if (abs(total.x) > slop && abs(total.x) > abs(total.y)) abandoned = true
                            else if (canDrag && -total.y > slop && abs(total.y) > abs(total.x) * 0.7f) {
                                dragging = true
                                onDragStart(t.id, root(ch.position))
                            }
                        }
                        if (dragging) {
                            ch.consume()
                            onDrag(root(ch.position))
                        }
                    }
                    if (dragging && down.pressed) onCancel()
                }
            }
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            buildingThumb(t.id)?.let { Icon3D(it, 74.dp, Modifier.alpha(if (unlocked) 1f else 0.55f), grey = !unlocked) }
            when {
                !unlocked -> Badge("🔒", Ui.Grey)
                count > 0 && !t.unique -> Badge("×$count", Ui.Blue)
            }
        }
        GameText(t.name, Modifier.fillMaxWidth(), size = 13.sp, weight = FontWeight.SemiBold, align = TextAlign.Center, maxLines = 2,
            lineHeight = 15.sp, color = if (unlocked) Ui.Ink else Ui.InkSoft)
        Spacer(Modifier.height(4.dp))
        when {
            !unlocked -> GameText("Research ${tech?.name ?: "it"}", Modifier.fillMaxWidth(), size = 11.sp, color = Ui.Warn, align = TextAlign.Center,
                maxLines = 2, lineHeight = 13.sp)
            built -> GameText("Built", size = 12.sp, color = Ui.Good, weight = FontWeight.SemiBold)
            else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                cost.research?.let { r ->
                    IconAmount(researchIcon(r), fmt(cost.amount), session.game.research.getValue(r) >= cost.amount - 1e-9, size = 18.dp,
                        textSize = 12.sp, colour = researchColor(r))
                }
                for ((r, n) in cost.resources) {
                    MaterialAmount(r, fmt(n), w.state.resources.getValue(r) >= n - 1e-9, size = 18.dp, textSize = 12.sp)
                }
            }
        }
    }
}

@Composable
internal fun Badge(text: String, colour: Color) {
    Box(Modifier.background(colour.copy(alpha = 0.25f), cut(4.dp)).border(1.dp, colour.copy(alpha = 0.8f), cut(4.dp))
        .padding(horizontal = 6.dp, vertical = 1.dp)) {
        GameText(text, size = 11.sp, weight = FontWeight.Bold, color = colour.lighten(0.5f))
    }
}

/** A building tapped in the build tray: what it is, what it costs, and the ★ to save up for it. */
@Composable
internal fun BuildInfoDialog(session: GameSession, type: String, onClose: () -> Unit) {
    session.watch()
    val w = session.world
    val t = MoonData.building(type)
    val unlocked = w.isUnlocked(t)
    val wish = com.scrollrevise.app.game.Wishlist.buildWish(w, t)
    val listed = com.scrollrevise.app.game.Wishlist.has(session.game, wish)
    GameDialog(onDismiss = onClose) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            buildingThumb(t.id)?.let { Icon3D(it, 56.dp, grey = !unlocked) }
            Spacer(Modifier.width(8.dp))
            GameText(t.name, Modifier.weight(1f), size = 18.sp, weight = FontWeight.Bold)
            RoundButton("✕", size = 34.dp, onClick = onClose)
        }
        GameText(t.description, Modifier.padding(top = 6.dp), size = 14.sp, color = Ui.InkSoft, lineHeight = 19.sp)
        Spacer(Modifier.height(8.dp))
        if (!unlocked) w.def.techs.firstOrNull { it.unlocksBuilding == t.id }?.let {
            GameText("Research ${it.name} to build it", size = 13.sp, color = Ui.Warn)
        }
        CostRow(session, w.buildCost(t))
        Spacer(Modifier.height(10.dp))
        TechButton(if (listed) "On your saving list ★" else "Save up for it ☆", Modifier.fillMaxWidth(), colour = if (listed) Ui.Warn else Ui.Line,
            height = 44.dp) { session.toggleWish(wish) }
        GameText("Drag it out of the tray onto your base to build it.", Modifier.padding(top = 6.dp), size = 12.sp, color = Ui.InkFaint)
    }
}
