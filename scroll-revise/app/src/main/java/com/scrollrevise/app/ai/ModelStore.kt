package com.scrollrevise.app.ai

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import com.scrollrevise.app.data.Settings
import java.io.File
import java.security.MessageDigest

/**
 * The on-device AI models: PrismML's Bonsai family (Qwen with ternary weights) in two sizes, of which you choose one on
 * the home screen: Bonsai 2 4B, and Bonsai 2.5 27B. On a phone a model reads and writes at roughly the speed its size
 * allows: the 27B about a word a second, the 4B about seven. (MarkingQualityTest compares them: the 4B and the 2.5 27B
 * got all 44 of its decisions right, the 9B 42 at half the speed, and the 2B gave marks to wrong answers, so only the 4B
 * and the 27B are offered.) Each lives in the app's own storage,
 * outside the APK, and is run by [Llm]. It's fetched once by Android's download manager, which keeps going if the app is
 * closed and shows a notification. These downloads are the only thing the app ever uses the internet for.
 *
 * The download manager reserves the file's full size as soon as it starts, so a file of the right size
 * proves nothing. A model only counts as ready once the download manager says it has finished and
 * the file's SHA-256 matches the published one; then a small "checked" marker file is written.
 */
object ModelStore {
    /**
     * One model: its name, where it's downloaded from (pinned to one version of the file, so it always matches
     * [sha256]), how big it is, and how much RAM a phone needs to run it.
     */
    class Model(
        val id: String, val name: String, val kind: String, val file: String, val url: String, val size: Long,
        val sha256: String, val minRamBytes: Long, val about: String,
        /**
         * How long Ask AI may reason before it answers, in tokens (the slower the model, the less: a phone waits). The 4B
         * thinks for about 200 tokens when steered (see AskQualityTest), about a minute on a phone.
         */
        val thinkTokens: Int = 256,
        /** Marks with a bare YES or NO per point, no reasons (see MarkingPrompt.SYSTEM_BRIEF): for a slow model. */
        val briefMarking: Boolean = false,
        /**
         * The model's vision part (its mmproj file), downloaded after it, so it can read a picture: the working on a
         * maths question's scratch pad. Null for a model without one.
         */
        val vision: Model? = null,
    ) {
        /** [size] for people. */
        val sizeLabel: String get() = if (size >= 1_000_000_000L) "%.1f GB".format(java.util.Locale.UK, size / 1e9) else "${size / 1_000_000} MB"
    }

    private fun hf(repo: String, revision: String, file: String) = "https://huggingface.co/prism-ml/$repo/resolve/$revision/$file"

    /** Bonsai 2 4B's vision part (Qwen3.5's image encoder): it reads the scratch pad, to give method marks. */
    val QUICK_VISION = Model(
        "bonsai2-4b-vision", "Bonsai 2 4B vision", "Vision", "Ternary-Bonsai-2-4B-mmproj-Q8_0.gguf",
        hf("Ternary-Bonsai-2-4B-gguf", "50ebba61be85e5be07e8083db468ace0fc1bac43", "Ternary-Bonsai-2-4B-mmproj-Q8_0.gguf"),
        366_894_624L, "db939d5f9b7014137810205e91d05e5f54afd72b0b3af9d33bd7d82f7906a55d", 0L,
        "Lets the quick model read the working on a maths question's scratch pad, to give method marks.",
    )

    val QUICK = Model(
        "bonsai2-4b", "Bonsai 2 4B", "Quick", "Ternary-Bonsai-2-4B-PTQ1_0.gguf",
        hf("Ternary-Bonsai-2-4B-gguf", "50ebba61be85e5be07e8083db468ace0fc1bac43", "Ternary-Bonsai-2-4B-PTQ1_0.gguf"),
        949_549_920L, "56711263ec9a9ffeaa74a3a0e58dece8127cf9268404746c721113ca76994d60", 4_000_000_000L,
        "About 7 times as fast as the 27B: marking takes seconds, not minutes. In our marking test (20 answers to real " +
            "questions, 44 decisions) it got every one right. It can also read your scratch-pad working on maths " +
            "questions, to give method marks.",
        vision = QUICK_VISION,
    )
    val BEST = Model(
        "bonsai25-27b", "Bonsai 2.5 27B", "Best, slow", "Ternary-Bonsai-2.5-27B-PTQ1_0.gguf",
        hf("Ternary-Bonsai-2.5-27B-GGUF", "28a7093cc25bc151cc2b284c5570f12ce343fdcf", "Ternary-Bonsai-2.5-27B-PTQ1_0.gguf"),
        5_993_834_848L, "929560ec9d37cf3cadd4b00cc87b51c570082a628dd830b4692dc0b2ed18dbbe", 9_000_000_000L,
        "The cleverest, for explanations: it knows more and slips less. But on a phone it reads and writes at about a " +
            "word a second, so a reply can take a few minutes. In our marking test it also got all 44 decisions right.",
        thinkTokens = 128,
        briefMarking = true,
    )
    val MODELS = listOf(QUICK, BEST)

    /** The model chosen on the home screen (the quick one unless another was chosen). */
    fun chosen(settings: Settings): Model = MODELS.firstOrNull { it.id == settings.aiModel }
        ?: if (settings.aiModel == OLD_BEST) BEST else QUICK
    fun chosen(context: Context): Model = chosen(com.scrollrevise.app.AppGraph.get(context).settings)

    private const val FOLDER = "models"
    /** The 27B earlier versions offered (Bonsai 2): Bonsai 2.5 27B, the same size, replaces it. */
    private const val OLD_BEST = "bonsai2-27b"
    /**
     * Models earlier versions used, deleted to free the space: Gemma 4 E2B (2.6 GB), and Bonsai 2 27B (5.9 GB), which
     * Bonsai 2.5 27B replaces (it has to be downloaded again, and there may not be room for both).
     */
    private val OLD_FILES = listOf("gemma-4-E2B-it.litertlm", "Ternary-Bonsai-2-27B-PTQ1_0.gguf").flatMap { listOf(it, "$it.part", "$it.checked") }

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

    fun file(context: Context, model: Model): File = File(dir(context), model.file)
    /** The chosen model's file. */
    fun file(context: Context): File = file(context, chosen(context))
    private fun part(context: Context, model: Model) = File(dir(context), model.file + ".part")
    private fun checked(context: Context, model: Model) = File(dir(context), model.file + ".checked")

    /** Delete the models earlier versions downloaded (once they're gone this does nothing). */
    fun forgetOldModels(context: Context, settings: Settings) {
        // A download of the old 27B still going: stop it (it would be checked against the new one and fail).
        if (settings.modelDownloadId != -1L && settings.modelDownloadFor == OLD_BEST) {
            runCatching { context.getSystemService(DownloadManager::class.java).remove(settings.modelDownloadId) }
            settings.modelDownloadId = -1L
        }
        for (name in OLD_FILES) File(dir(context), name).takeIf { it.exists() }?.delete()
    }

    /** [model] is ready to use: downloaded completely and checked. Quick, so fine on the main thread. */
    fun isReady(context: Context, model: Model): Boolean =
        checked(context, model).exists() && file(context, model).length() == model.size

    /** The chosen model is ready to use. */
    fun isReady(context: Context): Boolean = isReady(context, chosen(context))

    /** The models on the phone. */
    fun downloaded(context: Context): List<Model> = MODELS.filter { isReady(context, it) }

    /** Every file there is to download: the models, and their vision parts. */
    private val FILES: List<Model> get() = MODELS + MODELS.mapNotNull { it.vision }

    /** The model (or vision part) being downloaded, if any. */
    private fun downloading(settings: Settings): Model? =
        if (settings.modelDownloadId == -1L || settings.modelDownloadFor == OLD_BEST) null
        else FILES.firstOrNull { it.id == settings.modelDownloadFor } ?: BEST

    /** The model or vision part with this [id], if there is one. */
    fun find(id: String?): Model? = FILES.firstOrNull { it.id == id }

    /** [model] can read pictures (its vision part is downloaded). */
    fun canSee(context: Context, model: Model): Boolean = model.vision?.let { isReady(context, it) } == true

    /** A guess at [state] without asking the download manager or checking the file, for a first frame. */
    fun quickState(context: Context, settings: Settings, model: Model = chosen(settings)): State = when {
        isReady(context, model) -> State.Ready
        downloading(settings) != model -> State.NotDownloaded
        else -> State.Downloading(0, model.size)
    }

    @Volatile private var checking = false
    /** True while a finished download is being checked. */
    val isChecking: Boolean get() = checking
    /** Why the last finished download couldn't be used (kept until the next try), and which model it was. */
    @Volatile private var lastFailure: String? = null
    @Volatile private var failedFor: String? = null
    private val finishLock = Any()

    /**
     * Where [model]'s download stands. When the download manager reports it finished, this checks the file and makes
     * it ready, which reads all of it: call it off the main thread.
     */
    fun state(context: Context, settings: Settings, model: Model = chosen(settings)): State {
        if (isReady(context, model)) return State.Ready
        if (downloading(settings) != model) return (if (failedFor == model.id) lastFailure else null)?.let { State.Failed(it) } ?: State.NotDownloaded
        if (checking) return State.Checking
        val id = settings.modelDownloadId
        val dm = context.getSystemService(DownloadManager::class.java)
        dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
            if (!c.moveToFirst()) {
                // The download was removed (e.g. cleared from the system's Downloads list).
                settings.modelDownloadId = -1L
                part(context, model).delete()
                return State.NotDownloaded
            }
            val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)).takeIf { it > 0 } ?: model.size
            val reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
            val local = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))
            return when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> finish(context, settings, model, id, local)
                DownloadManager.STATUS_FAILED -> State.Failed(failure(reason, model))
                DownloadManager.STATUS_PAUSED -> State.Downloading(done, total, paused(reason))
                else -> State.Downloading(done, total)
            }
        }
        return State.NotDownloaded
    }

    /** Checks a finished download and moves it into place. */
    private fun finish(context: Context, settings: Settings, model: Model, id: Long, localUri: String?): State = synchronized(finishLock) {
        if (isReady(context, model)) return State.Ready
        if (settings.modelDownloadId != id) return state(context, settings, model)
        checking = true
        try {
            val target = file(context, model)
            // New downloads go to the .part file; ones started by version 0.6.0 went straight to the final name.
            val downloaded = localUri?.let { Uri.parse(it).path }?.let(::File)?.takeIf { it.exists() }
                ?: part(context, model).takeIf { it.exists() }
                ?: target
            val ok = downloaded.length() == model.size && sha256(downloaded) == model.sha256
            // Forget the download either way. (Don't ask the download manager to remove it: that would
            // delete the file too.)
            settings.modelDownloadId = -1L
            if (!ok) {
                downloaded.delete()
                failedFor = model.id
                lastFailure = "The download was incomplete or damaged. Try again."
                return State.Failed(lastFailure!!)
            }
            if (downloaded != target && !downloaded.renameTo(target)) {
                downloaded.delete()
                failedFor = model.id
                lastFailure = "The model couldn't be moved into place. Try again."
                return State.Failed(lastFailure!!)
            }
            checked(context, model).writeText(model.sha256)
            // A model with a vision part: download that next (it's small), so one tap gets both.
            model.vision?.takeIf { !isReady(context, it) }?.let { start(context, settings, it) }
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

    /** Download [model] (stopping any other download). */
    fun start(context: Context, settings: Settings, model: Model) {
        cancel(context, settings)
        lastFailure = null
        val request = DownloadManager.Request(Uri.parse(model.url))
            .setTitle("ScrollRevise AI model")
            .setDescription("${model.name}, ${model.sizeLabel}")
            .setDestinationInExternalFilesDir(context, FOLDER, model.file + ".part")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
        settings.modelDownloadFor = model.id
        settings.modelDownloadId = context.getSystemService(DownloadManager::class.java).enqueue(request)
    }

    /** Stops the download in progress (and removes the part-downloaded file). */
    fun cancel(context: Context, settings: Settings) {
        val model = downloading(settings)
        val id = settings.modelDownloadId
        if (id != -1L) runCatching { context.getSystemService(DownloadManager::class.java).remove(id) }
        settings.modelDownloadId = -1L
        if (model != null) {
            part(context, model).delete()
            if (!isReady(context, model)) file(context, model).delete()
        }
    }

    /** Deletes [model] (and its vision part) to free its space. */
    fun delete(context: Context, settings: Settings, model: Model) {
        if (downloading(settings) == model || (model.vision != null && downloading(settings) == model.vision)) cancel(context, settings)
        if (failedFor == model.id) lastFailure = null
        checked(context, model).delete()
        file(context, model).delete()
        model.vision?.let { checked(context, it).delete(); file(context, it).delete() }
    }

    private fun paused(reason: Int) = when (reason) {
        DownloadManager.PAUSED_WAITING_FOR_NETWORK -> "Waiting for an internet connection"
        DownloadManager.PAUSED_QUEUED_FOR_WIFI -> "Waiting for Wi-Fi"
        DownloadManager.PAUSED_WAITING_TO_RETRY -> "Connection dropped, retrying"
        else -> "Paused"
    }

    private fun failure(reason: Int, model: Model) = when (reason) {
        DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Not enough free storage: it needs ${model.sizeLabel}."
        DownloadManager.ERROR_DEVICE_NOT_FOUND -> "Storage isn't available."
        DownloadManager.ERROR_CANNOT_RESUME, DownloadManager.ERROR_HTTP_DATA_ERROR ->
            "The connection was lost and the download couldn't resume. Try again."
        else -> "The download failed (code $reason). Try again."
    }
}
