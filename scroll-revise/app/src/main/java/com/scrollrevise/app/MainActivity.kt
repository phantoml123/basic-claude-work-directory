package com.scrollrevise.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.scrollrevise.app.data.PackFormatException
import com.scrollrevise.app.detect.DetectionLog
import com.scrollrevise.app.ui.HomeScreen
import com.scrollrevise.app.ui.ScrollReviseTheme

class MainActivity : ComponentActivity() {

    private val graph by lazy { AppGraph.get(this) }
    private var watcherEnabled by mutableStateOf(false)
    private var importError by mutableStateOf<String?>(null)

    private val pickPack = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importFrom(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            ScrollReviseTheme {
                HomeScreen(
                    graph = graph,
                    watcherEnabled = watcherEnabled,
                    onOpenAccessibility = { open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                    onOpenAppInfo = {
                        open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
                    },
                    onImport = {
                        pickPack.launch(
                            arrayOf("application/json", "text/*", "application/zip", "application/x-zip-compressed", "application/octet-stream")
                        )
                    },
                    onShowCard = {
                        startActivity(Intent(this, RevisionCardActivity::class.java).putExtra(RevisionCardActivity.EXTRA_PREVIEW, true))
                    },
                    onDeletePack = { id ->
                        graph.content.deletePack(id)
                        graph.settings.touch()
                    },
                    onCopyLog = ::copyDetectionLog,
                )
                importError?.let { msg ->
                    AlertDialog(
                        onDismissRequest = { importError = null },
                        title = { Text("Couldn't import that pack") },
                        text = { Text(msg) },
                        confirmButton = { TextButton(onClick = { importError = null }) { Text("OK") } },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        watcherEnabled = isWatcherEnabled()
        graph.settings.touch() // stats may have changed while a card was showing
    }

    private fun isWatcherEnabled(): Boolean {
        val me = ComponentName(this, ShortsWatcherService::class.java)
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    private fun importFrom(uri: Uri) {
        try {
            val text = contentResolver.openInputStream(uri)?.use { input ->
                val bytes = input.readBytes()
                if (bytes.size > MAX_PACK_BYTES) throw PackFormatException("That file is too big for a pack (max 25 MB).")
                bytes
            } ?: throw PackFormatException("Couldn't open that file.")

            val pack = graph.content.importPack(text)
            val s = graph.settings
            var note = ""
            if (!s.hasImportedBefore) {
                // First real content: switch the placeholder samples off so only your stuff shows up.
                s.disabledPacks = graph.content.allPacks().filter { it.builtIn }.map { it.id }.toSet()
                s.hasImportedBefore = true
                note = " Sample subjects switched off (tick them to bring them back)."
            } else {
                s.disabledPacks = s.disabledPacks - pack.id
            }
            s.touch()
            Toast.makeText(this, "Imported \"${pack.name}\" (${pack.cards.size} cards).$note", Toast.LENGTH_LONG).show()
        } catch (e: PackFormatException) {
            importError = e.message
        } catch (e: Exception) {
            importError = "Something went wrong reading the file: ${e.message}"
        }
    }

    private fun copyDetectionLog() {
        val youtube = runCatching {
            packageManager.getPackageInfo("com.google.android.youtube", 0).versionName
        }.getOrNull() ?: "not found"
        val s = graph.settings
        val header = listOf(
            "ScrollRevise ${BuildConfigInfo.versionName(this)} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}",
            "YouTube $youtube · counter ${if (isWatcherEnabled()) "on" else "off"} · revision mode ${if (s.enabled) "on" else "off"} · lenient ${if (s.lenientDetection) "on" else "off"}",
            "Heard: ${LiveState.youtubeEvents.value} events, ${LiveState.scrollEvents.value} scrolls · Shorts counted: ${LiveState.shortsThisSession.value}",
            "",
        )
        val text = (header + DetectionLog.snapshot()).joinToString("\n")
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("ScrollRevise detection log", text))
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, "Log copied", Toast.LENGTH_SHORT).show()
    }

    private fun open(intent: Intent) {
        runCatching { startActivity(intent) }.onFailure {
            Toast.makeText(this, "Couldn't open that settings page on this phone.", Toast.LENGTH_SHORT).show()
        }
    }

    private companion object {
        const val MAX_PACK_BYTES = 25 * 1024 * 1024
    }
}

private object BuildConfigInfo {
    fun versionName(activity: ComponentActivity): String =
        runCatching { activity.packageManager.getPackageInfo(activity.packageName, 0).versionName }.getOrNull() ?: "?"
}
