package com.scrollrevise.app.ai

import android.app.ActivityManager
import android.content.Context

/**
 * The on-device model (the one chosen in [ModelStore]) loaded in the native engine ([LlamaNative]): one at a time, and
 * not thread safe (callers hold a lock). It answers in the model's chat format (Qwen's) with its reasoning switched off: the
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

    /**
     * Read the start of a prompt to come (the instructions [system] and the start of the user's message, [userStart])
     * now, so that [reply] to a [user] message beginning with it only has to read the rest. False if it couldn't.
     */
    fun prefill(system: String, userStart: String): Boolean =
        LlamaNative.prefill(handle, promptStart(system, userStart).toByteArray(Charsets.UTF_8))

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

        /** The prompt in the model's chat format, with an empty reasoning block so it answers straight away. */
        fun prompt(system: String, user: String): String =
            promptStart(system, user) + "<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n\n"

        /** The prompt as far as [userStart], the start of the user's message: what [prompt] begins with. */
        fun promptStart(system: String, userStart: String): String =
            "<|im_start|>system\n${clean(system)}<|im_end|>\n<|im_start|>user\n${clean(userStart)}"

        /** Nothing the student types can pose as one of the model's control tokens. */
        private fun clean(text: String) = text.replace("<|", "< |").replace("|>", "| >")

        /** Why this phone can't run [model], or null if it can. */
        fun unsupported(context: Context, model: ModelStore.Model): String? {
            val mem = ActivityManager.MemoryInfo()
            context.getSystemService(ActivityManager::class.java).getMemoryInfo(mem)
            return if (mem.totalMem < model.minRamBytes) {
                "${model.name} needs a phone with about %.0f GB of RAM; this one has %.0f GB. Choose a smaller model."
                    .format(java.util.Locale.UK, model.minRamBytes / 1e9 + 1, mem.totalMem / 1e9)
            } else null
        }

        /** Load [model] (the file is mapped into memory as it's used). Null if it couldn't be. */
        fun load(context: Context, model: ModelStore.Model): Llm? {
            LlamaNative.ensureLoaded(context.applicationInfo.nativeLibraryDir)
            // The big cores, leaving a couple for the phone (more threads than that only fight over memory bandwidth).
            val threads = (Runtime.getRuntime().availableProcessors() - 2).coerceIn(2, 6)
            val handle = LlamaNative.load(ModelStore.file(context, model).absolutePath, CONTEXT, threads)
            return if (handle == 0L) null else Llm(handle)
        }
    }
}
