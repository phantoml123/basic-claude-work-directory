package com.scrollrevise.app.ai

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import com.scrollrevise.app.data.Settings
import java.io.File

/**
 * The AI marking model (Gemma 4 E2B, 2.6 GB) lives in the app's own storage, outside the APK. It's
 * fetched once by Android's download manager, which keeps going if the app is closed and shows a
 * notification. This download is the only thing the app ever uses the internet for.
 */
object ModelStore {
    const val NAME = "Gemma 4 E2B"
    const val URL =
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"
    private const val FOLDER = "models"
    private const val FILE = "gemma-4-E2B-it.litertlm"
    const val SIZE = 2_588_147_712L

    sealed class State {
        data object NotDownloaded : State()
        data class Downloading(val done: Long, val total: Long, val waiting: String? = null) : State()
        data object Ready : State()
        data class Failed(val reason: String) : State()
    }

    fun file(context: Context): File = File(context.getExternalFilesDir(FOLDER), FILE)

    fun isReady(context: Context): Boolean = file(context).length() == SIZE

    fun state(context: Context, settings: Settings): State {
        if (isReady(context)) return State.Ready
        val id = settings.modelDownloadId
        if (id == -1L) return State.NotDownloaded
        val dm = context.getSystemService(DownloadManager::class.java)
        dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
            if (!c.moveToFirst()) return State.NotDownloaded
            val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)).takeIf { it > 0 } ?: SIZE
            val reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
            return when (status) {
                DownloadManager.STATUS_SUCCESSFUL ->
                    if (isReady(context)) State.Ready
                    else State.Failed("The download finished but the file is the wrong size. Try again.")
                DownloadManager.STATUS_FAILED -> State.Failed(failure(reason))
                DownloadManager.STATUS_PAUSED -> State.Downloading(done, total, paused(reason))
                else -> State.Downloading(done, total)
            }
        }
        return State.NotDownloaded
    }

    fun start(context: Context, settings: Settings) {
        cancel(context, settings)
        val request = DownloadManager.Request(Uri.parse(URL))
            .setTitle("ScrollRevise AI marking model")
            .setDescription("$NAME, 2.6 GB")
            .setDestinationInExternalFilesDir(context, FOLDER, FILE)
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
        if (!isReady(context)) file(context).delete()
    }

    /** Deletes the model to free its 2.6 GB. */
    fun delete(context: Context, settings: Settings) {
        cancel(context, settings)
        file(context).delete()
    }

    private fun paused(reason: Int) = when (reason) {
        DownloadManager.PAUSED_WAITING_FOR_NETWORK -> "Waiting for an internet connection"
        DownloadManager.PAUSED_QUEUED_FOR_WIFI -> "Waiting for Wi-Fi"
        DownloadManager.PAUSED_WAITING_TO_RETRY -> "Connection dropped, retrying"
        else -> "Paused"
    }

    private fun failure(reason: Int) = when (reason) {
        DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Not enough free storage: it needs 2.6 GB."
        DownloadManager.ERROR_DEVICE_NOT_FOUND -> "Storage isn't available."
        DownloadManager.ERROR_CANNOT_RESUME, DownloadManager.ERROR_HTTP_DATA_ERROR ->
            "The connection was lost and the download couldn't resume. Try again."
        else -> "The download failed (code $reason). Try again."
    }
}
