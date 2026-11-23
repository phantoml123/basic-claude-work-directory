package com.scrollrevise.app.ai

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import com.scrollrevise.app.data.Settings
import java.io.File
import java.security.MessageDigest

/**
 * The on-device AI model (Bonsai 2 27B, PrismML's 27-billion-parameter build of Qwen3.8 27B with ternary weights, 5.9 GB)
 * lives in the app's own storage, outside the APK. It's run by [Llm]. It's
 * fetched once by Android's download manager, which keeps going if the app is closed and shows a
 * notification. This download is the only thing the app ever uses the internet for.
 *
 * The download manager reserves the file's full size as soon as it starts, so a file of the right size
 * proves nothing. The model only counts as ready once the download manager says it has finished and
 * the file's SHA-256 matches the published one; then a small "checked" marker file is written.
 */
object ModelStore {
    const val NAME = "Bonsai 2 27B"

    /** Pinned to one version of the file, so it always matches [SHA256]. */
    const val URL = "https://huggingface.co/prism-ml/Ternary-Bonsai-2-27B-gguf/resolve/" +
        "839bd57023c1558945afea70a74fa83c054f35f9/Ternary-Bonsai-2-27B-PTQ1_0.gguf"
    const val SIZE = 5_946_648_928L
    const val SHA256 = "53107f530aa52eb00912263ab1ee29bd199261c87cd7b4ad4ca1318c1fe33ee3"
    /** [SIZE] for people. */
    const val SIZE_LABEL = "5.9 GB"

    private const val FOLDER = "models"
    private const val FILE = "Ternary-Bonsai-2-27B-PTQ1_0.gguf"
    /** Models earlier versions used (Gemma 4 E2B, 2.6 GB): deleted to free the space. */
    private val OLD_FILES = listOf("gemma-4-E2B-it.litertlm", "gemma-4-E2B-it.litertlm.part", "gemma-4-E2B-it.litertlm.checked")
    private const val PART = "$FILE.part"
    private const val CHECKED = "$FILE.checked"

    sealed class State {
        data object NotDownloaded : State()
        data class Downloading(val done: Long, val total: Long, val waiting: String? = null) : State()
        /** The download has finished and the file is being checked. */
        data object Checking : State()
        data object Ready : State()
        data class Failed(val reason: String) : State()
    }

    private fun dir(context: Context): File =
        context.getExternalFilesDir(FOLDER) ?: File(context.filesDir, FOLDER).apply { mkdirs() }

    fun file(context: Context): File = File(dir(context), FILE)

    /** Delete the models earlier versions downloaded (once they're gone this does nothing). */
    fun forgetOldModels(context: Context) {
        for (name in OLD_FILES) File(dir(context), name).takeIf { it.exists() }?.delete()
    }

    /** Ready to use: downloaded completely and checked. Quick, so fine on the main thread. */
    fun isReady(context: Context): Boolean =
        File(dir(context), CHECKED).exists() && file(context).length() == SIZE

    /** A guess at [state] without asking the download manager or checking the file, for a first frame. */
    fun quickState(context: Context, settings: Settings): State = when {
        isReady(context) -> State.Ready
        settings.modelDownloadId == -1L -> State.NotDownloaded
        else -> State.Downloading(0, SIZE)
    }

    @Volatile private var checking = false
    /** True while a finished download is being checked. */
    val isChecking: Boolean get() = checking
    /** Why the last finished download couldn't be used (kept until the next try). */
    @Volatile private var lastFailure: String? = null
    private val finishLock = Any()

    /**
     * Where the download stands. When the download manager reports it finished, this checks the file
     * and makes it ready, which reads all $SIZE_LABEL: call it off the main thread.
     */
    fun state(context: Context, settings: Settings): State {
        if (isReady(context)) return State.Ready
        if (checking) return State.Checking
        val id = settings.modelDownloadId
        if (id == -1L) return lastFailure?.let { State.Failed(it) } ?: State.NotDownloaded
        val dm = context.getSystemService(DownloadManager::class.java)
        dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
            if (!c.moveToFirst()) {
                // The download was removed (e.g. cleared from the system's Downloads list).
                settings.modelDownloadId = -1L
                File(dir(context), PART).delete()
                return State.NotDownloaded
            }
            val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)).takeIf { it > 0 } ?: SIZE
            val reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
            val local = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))
            return when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> finish(context, settings, id, local)
                DownloadManager.STATUS_FAILED -> State.Failed(failure(reason))
                DownloadManager.STATUS_PAUSED -> State.Downloading(done, total, paused(reason))
                else -> State.Downloading(done, total)
            }
        }
        return State.NotDownloaded
    }

    /** Checks a finished download and moves it into place. */
    private fun finish(context: Context, settings: Settings, id: Long, localUri: String?): State = synchronized(finishLock) {
        if (isReady(context)) return State.Ready
        if (settings.modelDownloadId != id) return state(context, settings)
        checking = true
        try {
            val target = file(context)
            // New downloads go to the .part file; ones started by version 0.6.0 went straight to the final name.
            val downloaded = localUri?.let { Uri.parse(it).path }?.let(::File)?.takeIf { it.exists() }
                ?: File(dir(context), PART).takeIf { it.exists() }
                ?: target
            val ok = downloaded.length() == SIZE && sha256(downloaded) == SHA256
            // Forget the download either way. (Don't ask the download manager to remove it: that would
            // delete the file too.)
            settings.modelDownloadId = -1L
            if (!ok) {
                downloaded.delete()
                lastFailure = "The download was incomplete or damaged. Try again."
                return State.Failed(lastFailure!!)
            }
            if (downloaded != target && !downloaded.renameTo(target)) {
                downloaded.delete()
                lastFailure = "The model couldn't be moved into place. Try again."
                return State.Failed(lastFailure!!)
            }
            File(dir(context), CHECKED).writeText(SHA256)
            State.Ready
        } finally {
            checking = false
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(1 shl 20)
        file.inputStream().use { input ->
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun start(context: Context, settings: Settings) {
        cancel(context, settings)
        lastFailure = null
        val request = DownloadManager.Request(Uri.parse(URL))
            .setTitle("ScrollRevise AI model")
            .setDescription("$NAME, $SIZE_LABEL")
            .setDestinationInExternalFilesDir(context, FOLDER, PART)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
        settings.modelDownloadId = context.getSystemService(DownloadManager::class.java).enqueue(request)
    }

    /** Stops a download in progress (and removes the part-downloaded file). */
    fun cancel(context: Context, settings: Settings) {
        val id = settings.modelDownloadId
        if (id != -1L) runCatching { context.getSystemService(DownloadManager::class.java).remove(id) }
        settings.modelDownloadId = -1L
        File(dir(context), PART).delete()
        if (!isReady(context)) file(context).delete()
    }

    /** Deletes the model to free its $SIZE_LABEL. */
    fun delete(context: Context, settings: Settings) {
        cancel(context, settings)
        lastFailure = null
        File(dir(context), CHECKED).delete()
        file(context).delete()
    }

    private fun paused(reason: Int) = when (reason) {
        DownloadManager.PAUSED_WAITING_FOR_NETWORK -> "Waiting for an internet connection"
        DownloadManager.PAUSED_QUEUED_FOR_WIFI -> "Waiting for Wi-Fi"
        DownloadManager.PAUSED_WAITING_TO_RETRY -> "Connection dropped, retrying"
        else -> "Paused"
    }

    private fun failure(reason: Int) = when (reason) {
        DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Not enough free storage: it needs $SIZE_LABEL."
        DownloadManager.ERROR_DEVICE_NOT_FOUND -> "Storage isn't available."
        DownloadManager.ERROR_CANNOT_RESUME, DownloadManager.ERROR_HTTP_DATA_ERROR ->
            "The connection was lost and the download couldn't resume. Try again."
        else -> "The download failed (code $reason). Try again."
    }
}
