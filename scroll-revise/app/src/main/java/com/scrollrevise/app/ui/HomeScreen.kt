package com.scrollrevise.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material3.RadioButton
import androidx.compose.ui.draw.clip
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scrollrevise.app.AppGraph
import com.scrollrevise.app.CrashLog
import com.scrollrevise.app.detect.WatcherStatus
import com.scrollrevise.app.detect.isWatcherRunning
import com.scrollrevise.app.data.stats
import com.scrollrevise.app.data.Tier
import com.scrollrevise.app.detect.DetectionLog
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalContext
import com.scrollrevise.app.ai.ModelStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(
    graph: AppGraph,
    watcherEnabled: Boolean,
    onOpenAccessibility: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onImport: () -> Unit,
    onShowCard: () -> Unit,
    onDeletePack: (String) -> Unit,
    onCopyLog: () -> Unit,
) {
    graph.observe()
    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.Background)
            .verticalScroll(rememberScrollState())
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
            Text("ScrollRevise", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Palette.Text)
            Text("Little bits of revision between your Shorts.", color = Palette.TextMuted, fontSize = 15.sp)
        }

        val watcher = rememberWatcher()
        CrashCard()
        if (!watcherEnabled) SetupCard(onOpenAccessibility, onOpenAppInfo)
        else if (!watcher.running) StoppedCard(onOpenAccessibility)

        ToggleCard(graph, watcherEnabled, watcher)
        FrequencyCard(graph)
        RevisionTimeCard(graph)
        MoonBaseCard(graph)
        SubjectsCard(graph, onImport, onShowCard, onDeletePack)
        AiMarkingCard(graph)
        StatsCard(graph)
        WrittenAnswersCard(graph)
        DetectionCard(graph, watcherEnabled, watcher, onCopyLog)

        Text(
            "Built in: OCR A Level Computer Science (H446), Physics A (H556) and Maths B MEI (H640), " +
                "following each specification's topic list. You can add your own packs too " +
                "(the format is in the project's README).",
            color = Palette.TextMuted,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )
        Spacer(Modifier.height(8.dp))
    }
}

/** The Shorts counter, as seen from the app: is Android running it, and what it has reported (from its own process). */
private class WatcherView(val running: Boolean, val status: WatcherStatus.Snapshot)

/** Read the Shorts counter's state once a second while the home screen is showing. */
@Composable
private fun rememberWatcher(): WatcherView {
    val context = LocalContext.current
    var view by remember { mutableStateOf(WatcherView(isWatcherRunning(context), WatcherStatus.read(context))) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            view = WatcherView(isWatcherRunning(context), WatcherStatus.read(context))
        }
    }
    return view
}

/** Android has stopped the Shorts counter (it does that when the app crashes) though it's still switched on. */
@Composable
private fun StoppedCard(onOpenAccessibility: () -> Unit) {
    Section("The Shorts counter has stopped", highlight = Palette.Wrong) {
        Text(
            "Android stopped it, probably after the app crashed. It stays stopped until you switch it off and on again: " +
                "Accessibility → Installed apps → ScrollRevise → off, then on.",
            color = Palette.Text, fontSize = 14.sp, lineHeight = 20.sp,
        )
        Spacer(Modifier.height(10.dp))
        Button(onClick = onOpenAccessibility, modifier = Modifier.fillMaxWidth()) { Text("Open Accessibility settings") }
    }
}

/** If the app crashed last time: what happened, to copy and send on. */
@Composable
private fun CrashCard() {
    val context = LocalContext.current
    var text by remember { mutableStateOf(CrashLog.last(context)) }
    val crash = text ?: return
    Section("The app crashed last time", highlight = Palette.Partial) {
        Text(crash.lines().take(4).joinToString("\n"), color = Palette.TextMuted, fontSize = 12.sp, lineHeight = 16.sp)
        Row {
            TextButton(onClick = {
                context.getSystemService(android.content.ClipboardManager::class.java)
                    .setPrimaryClip(android.content.ClipData.newPlainText("ScrollRevise crash", crash))
            }) { Text("Copy the details") }
            TextButton(onClick = { CrashLog.clear(context); text = null }) { Text("Dismiss", color = Palette.TextMuted) }
        }
    }
}

/**
 * Redraw the calling composable whenever a setting, stat or pack changes. (Composables that return
 * a value aren't restartable themselves, so the state read is recorded in the caller.)
 */
@Composable
private fun AppGraph.observe(): AppGraph {
    settings.version.collectAsState().value
    return this
}

@Composable
internal fun Section(
    title: String? = null,
    highlight: Color? = null,
    content: @Composable () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Palette.Surface),
        border = highlight?.let { BorderStroke(1.5.dp, it) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            if (title != null) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Palette.Text)
                Spacer(Modifier.height(10.dp))
            }
            content()
        }
    }
}

@Composable
private fun SetupCard(onOpenAccessibility: () -> Unit, onOpenAppInfo: () -> Unit) {
    Section("One-time setup", highlight = Palette.Accent) {
        Text(
            "ScrollRevise needs to see when you swipe in YouTube. Open Accessibility settings, " +
                "find ScrollRevise (sometimes under \"Downloaded apps\" or \"Installed apps\") and switch it on.",
            color = Palette.Text, fontSize = 15.sp, lineHeight = 21.sp,
        )
        Spacer(Modifier.height(12.dp))
        Button(onClick = onOpenAccessibility, modifier = Modifier.fillMaxWidth()) { Text("Open Accessibility settings") }
        Spacer(Modifier.height(14.dp))
        Text(
            "Switch greyed out, or a \"Restricted setting\" message? Android does that for apps installed " +
                "from an APK file. Try the switch once first and tap OK on that message. Then open App info " +
                "below: a ⋮ menu appears top right with \"Allow restricted settings\". Tap it, then try the switch again.",
            color = Palette.TextMuted, fontSize = 13.sp, lineHeight = 19.sp,
        )
        TextButton(onClick = onOpenAppInfo) { Text("Open App info") }
    }
}

@Composable
private fun ToggleCard(graph: AppGraph, watcherEnabled: Boolean, watcher: WatcherView) {
    graph.observe()
    val s = graph.settings
    val shorts = watcher.status.shorts
    Section(highlight = if (s.enabled && watcherEnabled) Palette.Accent.copy(alpha = 0.5f) else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Revision mode", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Palette.Text)
                Text(
                    if (s.enabled) "On — cards pop up while you watch Shorts" else "Off — Shorts as normal",
                    color = if (s.enabled) Palette.Accent else Palette.TextMuted,
                    fontSize = 14.sp,
                )
            }
            Switch(checked = s.enabled, onCheckedChange = { s.enabled = it })
        }
        if (s.enabled && !watcherEnabled) {
            Spacer(Modifier.height(10.dp))
            Text("Finish the one-time setup above for this to work.", color = Palette.Wrong, fontSize = 14.sp)
        } else if (s.enabled) {
            Spacer(Modifier.height(12.dp))
            val left = graph.counters.cardIn(s.every, s.spread)
            Text(
                "Shorts counted this session: $shorts  ·  next card in $left",
                color = Palette.TextMuted, fontSize = 14.sp,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Tip: add the \"Revision mode\" tile to your Quick Settings to flip this without opening the app.",
            color = Palette.TextMuted.copy(alpha = 0.8f), fontSize = 12.sp,
        )
    }
}

@Composable
private fun FrequencyCard(graph: AppGraph) {
    graph.observe()
    val s = graph.settings
    Section("How often") {
        Text("A card about every ${s.every} videos", color = Palette.Text, fontSize = 15.sp)
        Slider(
            value = s.every.toFloat(),
            onValueChange = { s.every = it.roundToInt() },
            valueRange = 2f..20f,
            steps = 17,
        )
        Text("Randomness: ± ${s.spread}", color = Palette.Text, fontSize = 15.sp)
        Slider(
            value = s.spread.toFloat(),
            onValueChange = { s.spread = it.roundToInt() },
            valueRange = 0f..5f,
            steps = 4,
        )
        val lo = max(1, s.every - s.spread)
        val hi = s.every + s.spread
        Text(
            if (lo == hi) "A card after every $lo videos." else "A card after somewhere between $lo and $hi videos.",
            color = Palette.TextMuted, fontSize = 13.sp,
        )
    }
}

@Composable
private fun SubjectsCard(
    graph: AppGraph,
    onImport: () -> Unit,
    onShowCard: () -> Unit,
    onDeletePack: (String) -> Unit,
) {
    graph.observe()
    val s = graph.settings
    val packs = graph.content.allPacks()
    val progress = graph.progress.all()
    var confirmDelete by remember { mutableStateOf<String?>(null) }

    var expanded by remember { mutableStateOf(setOf<String>()) }
    val groups = packs.groupBy { it.subject.ifEmpty { "My packs" } }

    Section("Subjects") {
        if (packs.isEmpty()) {
            Text("No subjects yet — import a pack.", color = Palette.TextMuted)
        }
        Text(
            "Tick the topics you want cards from. Tap a subject to see its topics.",
            color = Palette.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp),
        )
        for ((subject, topics) in groups) {
            val disabled = s.disabledPacks
            val onCount = topics.count { it.id !in disabled }
            val stats = topics.map { it.stats(progress) }
            val total = stats.sumOf { it.total }
            val seen = stats.sumOf { it.seen }
            // How well you know it: a grade from every question, the core up to a C, exam questions to an A, stretch to an A*
            // (see Knowledge).
            val (standing, byTier) = graph.standingOf(topics)
            val open = subject in expanded
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = if (open) expanded - subject else expanded + subject }
                    .padding(vertical = 6.dp),
            ) {
                TriStateCheckbox(
                    state = when (onCount) {
                        0 -> ToggleableState.Off
                        topics.size -> ToggleableState.On
                        else -> ToggleableState.Indeterminate
                    },
                    onClick = {
                        val ids = topics.map { it.id }.toSet()
                        s.disabledPacks = if (onCount == topics.size) disabled + ids else disabled - ids
                    },
                )
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(subject, color = Palette.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(standing.grade.label, color = Palette.Accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "$onCount of ${topics.size} topic" + (if (topics.size == 1) "" else "s") + " on · " +
                            "$seen/$total\u00A0seen · ${pct(standing.knowledge)}",
                        color = Palette.TextMuted, fontSize = 12.sp,
                    )
                    Text(
                        listOf(Tier.CORE to "Core", Tier.EXAM to "Exam", Tier.STRETCH to "Stretch")
                            .mapNotNull { (t, name) -> byTier[t]?.takeIf { it.weight > 0 }?.let { "$name\u00A0${pct(it.knowledge)}" } }
                            .joinToString(" · "),
                        color = Palette.TextMuted, fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(5.dp))
                    LinearProgressIndicator(
                        progress = { standing.knowledge.toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(5.dp),
                        color = Palette.Accent,
                        trackColor = Palette.SurfaceHigh,
                        drawStopIndicator = {},
                    )
                }
                Icon(
                    if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (open) "Hide topics" else "Show topics",
                    tint = Palette.TextMuted,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            if (open) {
                for ((pack, st) in topics.zip(stats)) {
                    val topicStanding = graph.standingOf(listOf(pack)).first
                    val on = pack.id !in disabled
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 20.dp, top = 2.dp, bottom = 2.dp)) {
                        Checkbox(
                            checked = on,
                            onCheckedChange = { checked ->
                                s.disabledPacks = if (checked) s.disabledPacks - pack.id else s.disabledPacks + pack.id
                            },
                        )
                        Column(Modifier.weight(1f)) {
                            Text(pack.name, color = if (on) Palette.Text else Palette.TextMuted, fontSize = 15.sp)
                            Text(
                                "${st.seen}/${st.total}\u00A0seen · ${topicStanding.grade.label}\u00A0(${pct(topicStanding.knowledge)})",
                                color = Palette.TextMuted, fontSize = 12.sp,
                            )
                        }
                        if (!pack.builtIn) {
                            IconButton(onClick = { confirmDelete = pack.id }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete ${pack.name}", tint = Palette.TextMuted)
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = Palette.SurfaceHigh, modifier = Modifier.padding(vertical = 4.dp))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onImport, modifier = Modifier.weight(1f)) { Text("Import pack") }
            Button(onClick = onShowCard, modifier = Modifier.weight(1f)) { Text("Try a card") }
        }
    }

    confirmDelete?.let { id ->
        val name = packs.firstOrNull { it.id == id }?.name ?: id
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete \"$name\"?") },
            text = { Text("You can import it again later. Progress on its cards is kept.") },
            confirmButton = { TextButton(onClick = { onDeletePack(id); confirmDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun StatsCard(graph: AppGraph) {
    graph.observe()
    val s = graph.settings
    var confirmReset by remember { mutableStateOf(false) }
    Section("Your progress") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("Answered", s.answered.toString(), Modifier.weight(1f))
            Stat(
                "Accuracy",
                if (s.answered == 0) "–" else "${(100f * s.correct / s.answered).roundToInt()}%",
                Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("Streak (best)", "${s.streak} (${s.bestStreak})", Modifier.weight(1f))
            Stat("Shorts counted", graph.counters.totalShorts.toString(), Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Reset card progress", color = Palette.Wrong)
        }
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset card progress?") },
            text = { Text("Every card goes back to unseen and your stats are cleared. Your bases in the game are kept. " +
                "This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { graph.resetProgress(); confirmReset = false }) { Text("Reset", color = Palette.Wrong) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}

/**
 * Your written (explain/describe) answers, kept with their marks, ready to export per subject as a
 * Word document: plain question / answer / mark entries.
 */
@Composable
private fun WrittenAnswersCard(graph: AppGraph) {
    graph.observe()
    val context = LocalContext.current
    val logged: List<String> = graph.written.subjects()
    Section("Written answers") {
        Text(
            "Every explain or describe answer you write is kept with the marks it got. Export a subject as a Word " +
                "document listing each question, your answer and its mark.",
            color = Palette.TextMuted, fontSize = 13.sp, lineHeight = 18.sp,
        )
        if (logged.isEmpty()) {
            Text("Nothing yet: answer a written question first.", color = Palette.TextMuted, fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp))
        }
        logged.forEach { subject ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(subject, color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    val n = graph.written.count(subject)
                    Text("$n answer${if (n == 1) "" else "s"}", color = Palette.TextMuted, fontSize = 12.sp)
                }
                OutlinedButton(onClick = { shareWritten(context, graph, subject) }) { Text("Export") }
            }
        }
    }
}

private const val DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

/** Export one subject's written answers as a Word document and offer to share it (Drive, email, ...). */
private fun shareWritten(context: android.content.Context, graph: AppGraph, subject: String) {
    val name = subject.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-') + "-written-answers.docx"
    val file = java.io.File(context.cacheDir, "exports/$name")
    graph.written.exportDocx(subject, file)
    val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val send = android.content.Intent(android.content.Intent.ACTION_SEND)
        .setType(DOCX)
        .putExtra(android.content.Intent.EXTRA_STREAM, uri)
        .putExtra(android.content.Intent.EXTRA_SUBJECT, "$subject: written answers")
        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(android.content.Intent.createChooser(send, "Export $subject"))
}

@Composable
internal fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .background(Palette.SurfaceHigh, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(value, color = Palette.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Palette.TextMuted, fontSize = 12.sp)
    }
}

@Composable
private fun DetectionCard(graph: AppGraph, watcherEnabled: Boolean, watcher: WatcherView, onCopyLog: () -> Unit) {
    graph.observe()
    val s = graph.settings
    val connected = watcher.running
    val last = watcher.status.lastSwipe
    val events = watcher.status.events
    val scrolls = watcher.status.scrolls
    var showLog by remember { mutableStateOf(false) }

    Section("Detection") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(9.dp).background(
                    if (watcherEnabled && connected) Palette.Accent else Palette.Wrong, CircleShape
                )
            )
            Spacer(Modifier.width(8.dp))
            Text(
                when {
                    watcherEnabled && connected -> "Shorts counter is running"
                    watcherEnabled -> "Shorts counter is switched on, but Android has stopped it (see above)"
                    else -> "Shorts counter is off — see setup above"
                },
                color = Palette.Text, fontSize = 14.sp,
            )
        }
        if (watcherEnabled && s.enabled) {
            Text(
                "Heard from YouTube this session: $events events, $scrolls of them scrolls",
                color = Palette.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(start = 17.dp, top = 2.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        SettingSwitch(
            title = "Count any swipe in YouTube",
            description = "Lenient mode: counts any big up/down swipe in YouTube, not only ones it can confirm " +
                "are Shorts. Comments and other panels are still ignored. Only use this if Shorts aren't being counted.",
            checked = s.lenientDetection,
            onChange = { s.lenientDetection = it },
        )
        Spacer(Modifier.height(10.dp))
        SettingSwitch(
            title = "Pop-up when a Short is counted",
            description = "Shows a small message in YouTube each time, so you can check counting works.",
            checked = s.toastOnCount,
            onChange = { s.toastOnCount = it },
        )
        if (last != null) {
            Spacer(Modifier.height(10.dp))
            Text("Last swipe: $last", color = Palette.TextMuted, fontSize = 12.sp, lineHeight = 16.sp)
        }
        TextButton(onClick = { showLog = true }, modifier = Modifier.padding(top = 4.dp)) { Text("Detection log") }
    }

    if (showLog) DetectionLogDialog(onCopy = onCopyLog, onDismiss = { showLog = false })
}

/** Choose, download, switch on/off and delete the on-device AI model that marks written answers. */
@Composable
private fun AiMarkingCard(graph: AppGraph) {
    graph.observe()
    val context = LocalContext.current
    val s = graph.settings
    var chosenId by remember { mutableStateOf(ModelStore.chosen(s).id) }
    val chosen = ModelStore.MODELS.first { it.id == chosenId }
    var state by remember(chosenId) { mutableStateOf(ModelStore.quickState(context, s, chosen)) }
    var onPhone by remember { mutableStateOf(ModelStore.downloaded(context).map { it.id }.toSet()) }
    var confirmDelete by remember { mutableStateOf<ModelStore.Model?>(null) }
    var problem by remember { mutableStateOf(graph.ai.problem) }
    // Keep the progress (and any AI problem) fresh while this screen is open.
    LaunchedEffect(s.modelDownloadId, chosenId) {
        while (true) {
            // Off the main thread: when a download has just finished, this checks all of it,
            // which takes a few seconds, so show that it's checking meanwhile.
            val next = async(Dispatchers.IO) { ModelStore.state(context, s, chosen) }
            while (!next.isCompleted) {
                if (ModelStore.isChecking) state = ModelStore.State.Checking
                delay(250)
            }
            state = next.await()
            onPhone = ModelStore.downloaded(context).map { it.id }.toSet()
            problem = graph.ai.problem
            delay(if (state is ModelStore.State.Downloading) 1000 else 3000)
        }
    }
    fun gb(bytes: Long) = String.format(java.util.Locale.UK, "%.1f", bytes / 1e9)

    Section("On-device AI") {
        Text(
            "An AI model that runs on your phone. It marks written answers, so a point made in your own words still gets " +
                "the mark (it can only add marks to the keyword marking, never take them away), and it answers your " +
                "questions about a card with Ask AI. Nothing you write ever leaves your phone.",
            color = Palette.TextMuted, fontSize = 13.sp, lineHeight = 18.sp,
        )
        Spacer(Modifier.height(10.dp))
        for (m in ModelStore.MODELS) {
            val picked = m.id == chosenId
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        if (!picked) {
                            s.aiModel = m.id
                            chosenId = m.id
                            graph.ai.forgetProblem()
                            graph.background.launch { graph.ai.release() }
                        }
                    }
                    .padding(vertical = 6.dp),
            ) {
                RadioButton(selected = picked, onClick = null, modifier = Modifier.padding(top = 2.dp, end = 8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "${m.name} · ${m.kind}" + if (m.id in onPhone) " · on your phone" else "",
                        color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                    )
                    Text("${m.sizeLabel}. ${m.about}", color = Palette.TextMuted, fontSize = 12.sp, lineHeight = 16.sp)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        when (val st = state) {
            ModelStore.State.NotDownloaded -> {
                Button(onClick = { ModelStore.start(context, s, chosen); state = ModelStore.quickState(context, s, chosen) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Download ${chosen.name} (${chosen.sizeLabel})")
                }
                Text(
                    "Best on Wi-Fi. This download is the only thing ScrollRevise uses the internet for.",
                    color = Palette.TextMuted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 6.dp),
                )
            }
            is ModelStore.State.Downloading -> {
                LinearProgressIndicator(
                    progress = { if (st.total > 0) (st.done.toFloat() / st.total).coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Downloading ${chosen.name}: ${gb(st.done)} of ${gb(st.total)} GB" + (st.waiting?.let { " · $it" } ?: ""),
                    color = Palette.Text, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp),
                )
                TextButton(onClick = { ModelStore.cancel(context, s); state = ModelStore.quickState(context, s, chosen) }) {
                    Text("Cancel", color = Palette.TextMuted)
                }
            }
            ModelStore.State.Checking -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    "Downloaded. Checking the file is complete…",
                    color = Palette.Text, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp),
                )
            }
            ModelStore.State.Ready -> {
                SettingSwitch(
                    "Use AI marking",
                    "Checks written answers that the keywords don't give full marks.",
                    s.aiMarking,
                ) { s.aiMarking = it }
                problem?.let {
                    Text(it, color = Palette.Wrong, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 6.dp))
                }
                val vision = chosen.vision
                if (vision != null) VisionPart(graph, vision) else Text(
                    "Marking your scratch-pad working on maths questions needs the quick model (Bonsai 2 4B): it can read " +
                        "pictures, this one can't.",
                    color = Palette.TextMuted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 6.dp),
                )
                SpeedTest(graph, chosen)
            }
            is ModelStore.State.Failed -> {
                Text(st.reason, color = Palette.Wrong, fontSize = 14.sp)
                Button(onClick = { ModelStore.start(context, s, chosen); state = ModelStore.quickState(context, s, chosen) }, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Try again")
                }
            }
        }
        // Free the space of any model on the phone (the one in use, or one you've moved on from).
        for (m in ModelStore.MODELS.filter { it.id in onPhone }) {
            TextButton(onClick = { confirmDelete = m }) { Text("Delete ${m.name} (frees ${m.sizeLabel})", color = Palette.TextMuted) }
        }
    }
    confirmDelete?.let { m ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete ${m.name}?") },
            text = {
                Text(
                    if (m.id == chosenId) "Written answers go back to keyword marking. You can download it again later."
                    else "You can download it again later."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    graph.background.launch { graph.ai.release() }
                    ModelStore.delete(context, s, m); graph.ai.forgetProblem()
                    state = ModelStore.quickState(context, s, chosen)
                    onPhone = ModelStore.downloaded(context).map { it.id }.toSet()
                    confirmDelete = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SettingSwitch(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(description, color = Palette.TextMuted, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun DetectionLogDialog(onCopy: () -> Unit, onDismiss: () -> Unit) {
    // The counter writes the log from its own process: read it again every second while it's open.
    var lines by remember { mutableStateOf(DetectionLog.snapshot()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            lines = DetectionLog.snapshot()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Detection log") },
        text = {
            Column {
                Text(
                    "What the Shorts counter saw, newest at the bottom. It holds only layout names and " +
                        "numbers, never text from YouTube. Copy it to send to whoever is helping you.",
                    fontSize = 12.sp, color = Palette.TextMuted, lineHeight = 16.sp,
                )
                Spacer(Modifier.height(8.dp))
                val scroll = rememberScrollState()
                LaunchedEffect(lines.size) { scroll.scrollTo(scroll.maxValue) }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .background(Palette.Background, RoundedCornerShape(10.dp))
                        .verticalScroll(scroll)
                        .padding(10.dp)
                ) {
                    if (lines.isEmpty()) {
                        Text(
                            "Nothing yet. Make sure Revision mode is on, scroll some Shorts in YouTube, then come back.",
                            fontSize = 12.sp, color = Palette.TextMuted,
                        )
                    }
                    for (line in lines) {
                        Text(line, fontSize = 11.sp, lineHeight = 15.sp, fontFamily = FontFamily.Monospace, color = Palette.Text)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onCopy) { Text("Copy") } },
        dismissButton = {
            Row {
                TextButton(onClick = { DetectionLog.clear() }) { Text("Clear") }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
    )
}

/** The way into the base-building game. */
@Composable
private fun MoonBaseCard(@Suppress("UNUSED_PARAMETER") graph: AppGraph) {
    val context = LocalContext.current
    Section("Bases across the Solar System", highlight = Color(0xFF5CE1F0)) {
        Text(
            "Revise inside the game to build bases on the Moon, then Mercury, Venus and Mars, and link them with a Relay " +
                "Network (more worlds are coming). Computer " +
                "Science earns Bits, Physics earns Sparks, Maths earns Proofs. (Shorts are separate: they don't count here.)",
            color = Palette.TextMuted, fontSize = 13.sp, lineHeight = 18.sp,
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { context.startActivity(android.content.Intent(context, com.scrollrevise.app.game.GameActivity::class.java)) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp),
        ) { Text("Play", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { context.startActivity(android.content.Intent(context, com.scrollrevise.app.planet.PlanetLabActivity::class.java)) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        ) { Text("Planet version test: the whole Moon", fontSize = 14.sp) }
    }
}

/** A share as a whole percentage ("72%"). */
private fun pct(x: Double) = "${Math.round(x * 100)}%"

/**
 * The AI speed test: tries the chosen model on a few thread counts on this phone, keeps the fastest, and says how fast
 * it reads and writes (and so roughly how long a mark takes).
 */
/**
 * A model's vision part ([vision]), which lets it read the working on a maths question's scratch pad: downloaded
 * straight after the model, or from here for a model downloaded before it was offered.
 */
@Composable
private fun VisionPart(graph: AppGraph, vision: ModelStore.Model) {
    val context = LocalContext.current
    val s = graph.settings
    var state by remember { mutableStateOf(ModelStore.quickState(context, s, vision)) }
    LaunchedEffect(s.modelDownloadId) {
        while (true) {
            state = withContext(Dispatchers.IO) { ModelStore.state(context, s, vision) }
            if (state == ModelStore.State.Ready) break
            delay(if (state is ModelStore.State.Downloading) 1000 else 3000)
        }
    }
    val note = Modifier.padding(top = 6.dp)
    when (val st = state) {
        ModelStore.State.Ready -> Text(
            "It can read your scratch-pad working on maths questions: get one wrong and it gives the method marks your " +
                "working earns.",
            color = Palette.TextMuted, fontSize = 12.sp, lineHeight = 16.sp, modifier = note,
        )
        ModelStore.State.NotDownloaded, is ModelStore.State.Failed -> Column(note) {
            Text(
                (if (st is ModelStore.State.Failed) st.reason + " " else "") +
                    "To read your scratch-pad working on maths questions (for method marks) it needs its vision part.",
                color = if (st is ModelStore.State.Failed) Palette.Wrong else Palette.TextMuted, fontSize = 12.sp, lineHeight = 16.sp,
            )
            OutlinedButton(onClick = { ModelStore.start(context, s, vision); state = ModelStore.quickState(context, s, vision) },
                modifier = Modifier.padding(top = 4.dp)) {
                Text("Download the vision part (${vision.sizeLabel})")
            }
        }
        is ModelStore.State.Downloading -> Column(note) {
            LinearProgressIndicator(
                progress = { if (st.total > 0) (st.done.toFloat() / st.total).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Downloading the vision part: ${st.done / 1_000_000} of ${st.total / 1_000_000} MB" + (st.waiting?.let { " · $it" } ?: ""),
                color = Palette.Text, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp),
            )
        }
        ModelStore.State.Checking -> Text("Checking the vision part…", color = Palette.Text, fontSize = 13.sp, modifier = note)
    }
}

@Composable
private fun SpeedTest(graph: AppGraph, model: ModelStore.Model) {
    var running by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
        OutlinedButton(
            onClick = {
                running = true
                status = "Loading the model…"
                scope.launch {
                    val r = graph.ai.speedTest { n -> status = "Trying $n cores…" }
                    status = if (r == null) "The model couldn't be loaded." else {
                        // About 3 words for every 4 tokens.
                        fun words(t: Double) = String.format(java.util.Locale.UK, if (t < 10) "%.1f" else "%.0f", t * 0.75)
                        val secs = r.best.markingSeconds(model.briefMarking).toInt()
                        "Fastest on ${r.threads} cores: reads about ${words(r.best.read)} words a second and writes about " +
                            "${words(r.best.write)}, so marking a typical answer takes about $secs seconds after you tap Mark. " +
                            "It'll use ${r.threads} cores from now on."
                    }
                    running = false
                }
            },
            enabled = !running,
            shape = RoundedCornerShape(12.dp),
        ) { Text(if (running) "Testing…" else "Test speed", color = Palette.Accent) }
    }
    status?.let { Text(it, color = Palette.TextMuted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp)) }
}

