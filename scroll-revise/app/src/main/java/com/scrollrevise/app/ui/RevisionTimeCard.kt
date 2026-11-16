package com.scrollrevise.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.AppGraph
import com.scrollrevise.app.data.RevisionLog
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Each subject's colour: the same as its research in the game (CS cyan, Physics gold, Maths violet). */
internal fun subjectColor(subject: String): Color = when {
    subject.startsWith("Computer Science") -> Color(0xFF5CE1F0)
    subject.startsWith("Physics") -> Color(0xFFFFC15C)
    subject.startsWith("Maths") -> Color(0xFFB79CFF)
    else -> Color(0xFF9AA3B2)
}

internal fun subjectShortName(subject: String): String = when {
    subject.startsWith("Computer Science") -> "CS"
    subject.startsWith("Physics") -> "Physics"
    subject.startsWith("Maths") -> "Maths"
    else -> subject.substringBefore(" (")
}

/** "0 min", "45 min", "1 h 20 min". */
internal fun formatDuration(millis: Long): String {
    val minutes = (millis / 60_000L).toInt()
    return when {
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0 -> "${minutes / 60} h"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }
}

private fun answersLine(day: RevisionLog.Day): String? {
    if (day.answered == 0) return null
    val q = if (day.answered == 1) "1 question" else "${day.answered} questions"
    return "$q · ${(100f * day.correct / day.answered).roundToInt()}% right"
}

/** Today's revision time and this week at a glance. Tap History for every day. */
@Composable
internal fun RevisionTimeCard(graph: AppGraph) {
    val log = graph.revision
    // Re-read now and then: time is added while cards are open, and days roll over at midnight.
    val version by produceState(log.version, log) {
        while (true) {
            value = log.version
            delay(5_000)
        }
    }
    val today = remember(version) { LocalDate.now() }
    val day = remember(version, today) { log.day(today) }
    val week = remember(version, today) { log.week(today) }
    val streak = remember(version, today) { log.streak(today) }
    var showHistory by remember { mutableStateOf(false) }

    Section("Revision time") {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(formatDuration(day.millis), color = Palette.Text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(" today", color = Palette.TextMuted, fontSize = 16.sp, modifier = Modifier.padding(bottom = 4.dp))
        }
        Text(
            listOfNotNull(
                answersLine(day),
                if (streak > 1) "$streak days in a row" else null,
            ).joinToString(" · ").ifEmpty { "Counted while you're on a fact or question card." },
            color = Palette.TextMuted, fontSize = 13.sp,
        )
        GoalSection(graph, day.millis)
        Spacer(Modifier.height(14.dp))
        WeekBars(week, today, graph.settings.dailyGoalMinutes * 60_000L)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "This week: ${formatDuration(week.sumOf { it.millis })}",
                color = Palette.TextMuted, fontSize = 13.sp, modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { showHistory = true }) { Text("History") }
        }
        SubjectSplit(day.bySubject)
    }
    if (showHistory) HistoryDialog(log, onDismiss = { showHistory = false })
}

/**
 * Your daily goal: change it in quarter hours, see how today is going, and choose whether to get a
 * reminder the day after a day you didn't reach it (asks for permission to notify, once).
 */
@Composable
private fun GoalSection(graph: AppGraph, todayMillis: Long) {
    // Redraw when the goal or the reminder changes (otherwise the buttons seem to do nothing).
    graph.settings.version.collectAsState().value
    val settings = graph.settings
    val context = androidx.compose.ui.platform.LocalContext.current
    val goal = settings.dailyGoalMinutes
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { }
    fun askToNotify() {
        if (android.os.Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (settings.goalReminder && !settings.askedNotifications) {
            settings.askedNotifications = true
            askToNotify()
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Daily goal", color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        TextButton(onClick = { settings.dailyGoalMinutes = goal - com.scrollrevise.app.data.Settings.GOAL_STEP }, enabled = goal > com.scrollrevise.app.data.Settings.GOAL_STEP) {
            Text("−", fontSize = 20.sp)
        }
        Text(formatDuration(goal * 60_000L), color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(76.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        TextButton(onClick = { settings.dailyGoalMinutes = goal + com.scrollrevise.app.data.Settings.GOAL_STEP }, enabled = goal < com.scrollrevise.app.data.Settings.GOAL_MAX) {
            Text("+", fontSize = 20.sp)
        }
    }
    val frac = (todayMillis.toFloat() / (goal * 60_000L)).coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().height(8.dp).background(Palette.SurfaceHigh, RoundedCornerShape(4.dp))) {
        Box(Modifier.fillMaxWidth(frac).height(8.dp).background(Palette.Accent, RoundedCornerShape(4.dp)))
    }
    Text(
        if (frac >= 1f) "Goal reached today ✓" else "${formatDuration(goal * 60_000L - todayMillis)} to go today",
        color = if (frac >= 1f) Palette.Accent else Palette.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp),
    )
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Remind me", color = Palette.Text, fontSize = 14.sp)
            Text("A small notification at 6 pm the day after a day you didn't reach your goal.",
                color = Palette.TextMuted, fontSize = 12.sp)
        }
        androidx.compose.material3.Switch(checked = settings.goalReminder, onCheckedChange = { on ->
            settings.goalReminder = on
            if (on) askToNotify()
        })
    }
}

/** Monday to Sunday, each bar split into subject colours. */
@Composable
private fun WeekBars(week: List<RevisionLog.Day>, today: LocalDate, goal: Long) {
    val most = maxOf(week.maxOf { it.millis }, goal + goal / 8, 15 * 60_000L)
    Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (d in week) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (d.millis >= 60_000L) "${d.millis / 60_000L}" else "",
                    color = Palette.TextMuted, fontSize = 11.sp,
                )
                Canvas(Modifier.fillMaxWidth().weight(1f)) {
                    val r = CornerRadius(6.dp.toPx())
                    drawRoundRect(Palette.SurfaceHigh, size = size, cornerRadius = r)
                    // The daily goal, as a dashed line across every day.
                    val gy = size.height * (1 - goal.toFloat() / most)
                    drawLine(Palette.Accent.copy(alpha = 0.55f), Offset(0f, gy), Offset(size.width, gy), 1.5.dp.toPx(),
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
                    var top = size.height
                    // Stack the subjects from the bottom, biggest first.
                    for ((subject, ms) in d.bySubject.entries.sortedByDescending { it.value }) {
                        val h = size.height * ms / most
                        top -= h
                        drawRoundRect(subjectColor(subject), Offset(0f, top), Size(size.width, h), r)
                    }
                }
                Text(
                    d.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.UK),
                    color = if (d.date == today) Palette.Accent else Palette.TextMuted,
                    fontSize = 12.sp, fontWeight = if (d.date == today) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun SubjectSplit(bySubject: Map<String, Long>) {
    if (bySubject.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 2.dp)) {
        for ((subject, ms) in bySubject.entries.sortedByDescending { it.value }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).background(subjectColor(subject), CircleShape))
                Spacer(Modifier.width(5.dp))
                Text("${subjectShortName(subject)} ${formatDuration(ms)}", color = Palette.TextMuted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun HistoryDialog(log: RevisionLog, onDismiss: () -> Unit) {
    val days = remember { log.history() }
    val format = remember { DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.UK) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Revision history") },
        text = {
            if (days.isEmpty()) {
                Text("Nothing yet. Time is counted while you're on a fact or question card.")
            } else {
                LazyColumn(Modifier.heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(days, key = { it.date.toString() }) { d ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .background(Palette.SurfaceHigh, RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(d.date.format(format), color = Palette.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                Text(formatDuration(d.millis), color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                            answersLine(d)?.let { Text(it, color = Palette.TextMuted, fontSize = 12.sp) }
                            SubjectSplit(d.bySubject)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
