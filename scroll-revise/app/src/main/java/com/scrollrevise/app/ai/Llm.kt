package com.scrollrevise.app.ai

import android.app.ActivityManager
import android.content.Context

/**
 * The on-device model ([ModelStore.NAME]) loaded in the native engine ([LlamaNative]): one at a time, and not thread
 * safe (callers hold a lock). It answers in the model's chat format (Qwen's) with its reasoning switched off: the
 * model is good enough to answer straight away, and reasoning first would take minutes on a phone.
 */
class Llm private constructor(private val handle: Long) {
    /** Sampling settings. */
    data class Sampling(val temp: Float, val topK: Int, val topP: Float, val minP: Float, val presence: Float)

    /**
     * The reply to [user], as the assistant given [system]. [onRead] is told how much of the prompt it has read (0 to 1)
     * before it starts writing, and [onText] gets the reply so far each time it grows (both on the calling thread).
     * Stops at [maxTokens], or when [cancel] is called.
     */
    fun reply(
        system: String, user: String, sampling: Sampling, maxTokens: Int,
        onRead: ((Float) -> Unit)? = null, onText: ((String) -> Unit)? = null,
    ): String {
        val listener = if (onText == null && onRead == null) null else object : LlamaNative.TextListener {
            override fun onText(bytes: ByteArray) {
                onText?.invoke(String(bytes, Charsets.UTF_8))
            }

            override fun onProgress(done: Int, total: Int) {
                onRead?.invoke(if (total > 0) done.toFloat() / total else 1f)
            }
        }
        val out = LlamaNative.generate(
            handle, prompt(system, user).toByteArray(Charsets.UTF_8), maxTokens,
            sampling.temp, sampling.topK, sampling.topP, sampling.minP, sampling.presence, 0, listener,
        )
        return String(out, Charsets.UTF_8).trim()
    }

    /** Stop a reply in progress (from any thread). */
    fun cancel() = LlamaNative.cancel(handle)

    fun close() = LlamaNative.free(handle)

    companion object {
        /** Room for the question, the card and the reply (the model's memory for them is small: most of its layers don't need one). */
        const val CONTEXT = 4096

        /** The model card's settings for answering without reasoning: for explanations. */
        val EXPLAIN = Sampling(temp = 0.7f, topK = 20, topP = 0.8f, minP = 0f, presence = 1.5f)
        /** Always the likeliest word: for marking, so the same answer always gets the same marks. */
        val STEADY = Sampling(temp = 0f, topK = 1, topP = 1f, minP = 0f, presence = 0f)

        /** RAM the phone needs for the model to load and run alongside the app (the S24 Ultra's 12 GB is plenty). */
        const val MIN_RAM_BYTES = 9_000_000_000L

        /** The prompt in the model's chat format, with an empty reasoning block so it answers straight away. */
        fun prompt(system: String, user: String): String =
            "<|im_start|>system\n${clean(system)}<|im_end|>\n" +
                "<|im_start|>user\n${clean(user)}<|im_end|>\n" +
                "<|im_start|>assistant\n<think>\n\n</think>\n\n"

        /** Nothing the student types can pose as one of the model's control tokens. */
        private fun clean(text: String) = text.replace("<|", "< |").replace("|>", "| >")

        /** Why this phone can't run the model, or null if it can. */
        fun unsupported(context: Context): String? {
            val mem = ActivityManager.MemoryInfo()
            context.getSystemService(ActivityManager::class.java).getMemoryInfo(mem)
            return if (mem.totalMem < MIN_RAM_BYTES) {
                "${ModelStore.NAME} needs a phone with about 12 GB of RAM; this one has " +
                    "%.0f GB.".format(java.util.Locale.UK, mem.totalMem / 1e9)
            } else null
        }

        /** Load the model (it takes a while: the 5.9 GB file is mapped into memory as it's used). Null if it couldn't be. */
        fun load(context: Context): Llm? {
            LlamaNative.ensureLoaded(context.applicationInfo.nativeLibraryDir)
            // The big cores, leaving a couple for the phone (more threads than that only fight over memory bandwidth).
            val threads = (Runtime.getRuntime().availableProcessors() - 2).coerceIn(2, 6)
            val handle = LlamaNative.load(ModelStore.file(context).absolutePath, CONTEXT, threads)
            return if (handle == 0L) null else Llm(handle)
        }
    }
}
