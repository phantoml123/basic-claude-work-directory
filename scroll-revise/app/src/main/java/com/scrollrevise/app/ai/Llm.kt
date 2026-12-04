package com.scrollrevise.app.ai

import android.app.ActivityManager
import android.content.Context

/**
 * The on-device model (the one chosen in [ModelStore]) loaded in the native engine ([LlamaNative]): one at a time, and
 * not thread safe (callers hold a lock). It answers in the model's chat format (Qwen's). Marking has its reasoning
 * switched off (it marks well straight away, and the same answer should always get the same marks); Ask AI ([chat])
 * can reason first, within a budget of tokens, so it works out what to say before it says it.
 */
class Llm private constructor(private val handle: Long) {
    /** How many threads it runs on. */
    var threads = 4
        private set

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
            sampling.temp, sampling.topK, sampling.topP, sampling.minP, sampling.presence, 0, 0, listener,
        )
        return String(out, Charsets.UTF_8).trim()
    }

    /**
     * Read the start of a prompt to come (the instructions [system] and the start of the user's message, [userStart])
     * now, so that [reply] to a [user] message beginning with it only has to read the rest. False if it couldn't.
     */
    fun prefill(system: String, userStart: String): Boolean =
        LlamaNative.prefill(handle, promptStart(system, userStart).toByteArray(Charsets.UTF_8))

    /**
     * The model's next turn in a conversation ([chat]'s prompt), reasoning first for up to [thinkBudget] tokens when
     * it's above 0, then answering, in [maxTokens] in all. [onText] gets the reply so far, split ([Reply.of]), its
     * reasoning starting with [thinkStart] (the start [chat] wrote for it).
     */
    fun converse(
        prompt: String, sampling: Sampling, maxTokens: Int, thinkBudget: Int, thinkStart: String = "",
        onRead: ((Float) -> Unit)? = null, onText: ((Reply) -> Unit)? = null,
    ): Reply {
        val listener = if (onText == null && onRead == null) null else object : LlamaNative.TextListener {
            override fun onText(bytes: ByteArray) {
                onText?.invoke(Reply.of(thinkStart + String(bytes, Charsets.UTF_8), thinkBudget > 0))
            }

            override fun onProgress(done: Int, total: Int) {
                onRead?.invoke(if (total > 0) done.toFloat() / total else 1f)
            }
        }
        val out = LlamaNative.generate(
            handle, prompt.toByteArray(Charsets.UTF_8), maxTokens,
            sampling.temp, sampling.topK, sampling.topP, sampling.minP, sampling.presence, 0, thinkBudget, listener,
        )
        return Reply.of(thinkStart + String(out, Charsets.UTF_8), thinkBudget > 0)
    }

    /** Stop a reply in progress (from any thread). */
    fun cancel() = LlamaNative.cancel(handle)

    /** Stop the reasoning in progress (from any thread): the model goes on to answer with what it has worked out. */
    fun finishThinking() = LlamaNative.finishThinking(handle)

    /** Run on [n] threads from now on. */
    fun setThreads(n: Int) = LlamaNative.setThreads(handle, n)

    /** How fast the model reads and writes, in tokens a second. */
    data class Speed(val read: Double, val write: Double) {
        /** Seconds for a typical mark after the read-ahead: reading an answer (about 50 tokens), writing 3 verdicts. */
        fun markingSeconds(brief: Boolean) = 50 / read + (if (brief) 12 else 45) / write
    }

    /**
     * Times one short reply: reading a fixed prompt of about 80 tokens, then writing 16, always the same (so different
     * thread counts can be compared).
     */
    fun speed(): Speed {
        val prompt = prompt(
            "You are a helpful assistant.",
            "In two short sentences, explain why the sky looks blue during the day and red at sunset. " +
                "Mention scattering of light by the air, and how the path of sunlight through the air changes over the day.",
        )
        var readAt = 0L
        var promptTokens = 80
        var tokens = 0
        val listener = object : LlamaNative.TextListener {
            override fun onText(bytes: ByteArray) {
                tokens++
            }

            override fun onProgress(done: Int, total: Int) {
                promptTokens = total
                if (done == total && readAt == 0L) readAt = System.nanoTime()
            }
        }
        val start = System.nanoTime()
        LlamaNative.generate(handle, prompt.toByteArray(Charsets.UTF_8), 16, 0f, 1, 1f, 0f, 0f, 0, 0, listener)
        val end = System.nanoTime()
        if (readAt == 0L) readAt = end
        val readS = (readAt - start) / 1e9
        val writeS = (end - readAt) / 1e9
        return Speed(read = promptTokens / readS.coerceAtLeast(1e-3), write = tokens.coerceAtLeast(1) / writeS.coerceAtLeast(1e-3))
    }

    /** One message in a conversation: the student's, or the model's answer (without its reasoning). */
    data class Turn(val fromStudent: Boolean, val text: String)

    /** A reply that may have reasoned first: its [thinking] (empty if none), and the [answer] (either still growing). */
    data class Reply(val thinking: String, val answer: String, val thinkingDone: Boolean) {
        companion object {
            /** Split [raw] (the model's turn so far) at the end of its reasoning, if it was [thinking]. */
            fun of(raw: String, thinking: Boolean): Reply {
                if (!thinking) return Reply("", raw.trim(), true)
                val end = raw.indexOf("</think>")
                return if (end < 0) Reply(raw.trim(), "", false)
                else Reply(raw.substring(0, end).trim(), raw.substring(end + "</think>".length).trim(), true)
            }
        }
    }

    private var seeing = false

    /** Load the model's vision part ([path]) if it isn't already. False if it couldn't be. */
    fun loadVision(path: String, threads: Int): Boolean {
        if (!seeing) seeing = LlamaNative.loadVision(handle, path, threads, IMAGE_TOKENS)
        return seeing
    }

    /**
     * The reply to [user] (with [LlamaNative.IMAGE] where the picture goes) as the assistant given [system], about a
     * picture ([rgb]: [width] × [height] pixels, RGB): no reasoning, always the likeliest words. Needs [loadVision].
     */
    fun see(system: String, user: String, rgb: ByteArray, width: Int, height: Int, maxTokens: Int): String {
        val out = LlamaNative.generateWithImage(
            handle, prompt(system, user).toByteArray(Charsets.UTF_8), rgb, width, height, maxTokens,
            STEADY.temp, STEADY.topK, STEADY.topP, STEADY.minP, STEADY.presence, 0, null,
        )
        return String(out, Charsets.UTF_8).trim()
    }

    fun close() = LlamaNative.free(handle)

    companion object {
        /** Room for the question, the card and the reply (the model's memory for them is small: most of its layers don't need one). */
        const val CONTEXT = 4096

        /** The most tokens a picture is read as (see VisionMarkingTest): enough for handwriting, quick on a phone. */
        const val IMAGE_TOKENS = 512

        /** The model card's settings for answering without reasoning: for explanations. */
        val EXPLAIN = Sampling(temp = 0.7f, topK = 20, topP = 0.8f, minP = 0f, presence = 1.5f)
        /** Always the likeliest word: for marking, so the same answer always gets the same marks. */
        val STEADY = Sampling(temp = 0f, topK = 1, topP = 1f, minP = 0f, presence = 0f)
        /** The model card's settings for reasoning first (Bonsai 2's card: min-p 0.05 follows instructions better). */
        val THINK = Sampling(temp = 1.0f, topK = 20, topP = 0.95f, minP = 0.05f, presence = 0f)

        /**
         * A conversation in the model's chat format: [system], then [turns] (the student's first; earlier answers
         * without their reasoning, as the model's template has them), then the model's turn begun: with its reasoning
         * open if it's to [think] first (begun with [thinkStart], to steer it), or empty so it answers straight away.
         * It begins with [promptStart] of the first turn, so a [prefill] of the card is used.
         */
        fun chat(system: String, turns: List<Turn>, think: Boolean, thinkStart: String = ""): String = buildString {
            append("<|im_start|>system\n").append(clean(system)).append("<|im_end|>\n")
            for (t in turns) {
                append("<|im_start|>").append(if (t.fromStudent) "user" else "assistant").append('\n')
                append(clean(t.text)).append("<|im_end|>\n")
            }
            append("<|im_start|>assistant\n").append(if (think) "<think>\n$thinkStart" else "<think>\n\n</think>\n\n")
        }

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

        /**
         * How many threads to run the model on: one for each of the phone's fast cores. The engine splits every step
         * evenly between its threads and waits for the last, so a thread on one of the small, slow cores holds all the
         * others up: fewer threads on fast cores only is quicker. Fast means within 80% of the fastest core's top speed
         * (on most phones, the one or two prime cores and the performance cores). Between 2 and 6; if the speeds can't
         * be read, all but two cores.
         */
        fun threads(): Int {
            val cores = Runtime.getRuntime().availableProcessors()
            val speeds = (0 until cores).mapNotNull { i ->
                runCatching { java.io.File("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq").readText().trim().toLong() }.getOrNull()
            }
            return fastCores(speeds, cores)
        }

        /** [threads], from each core's top speed ([speeds], empty if unknown) and the number of [cores]. */
        internal fun fastCores(speeds: List<Long>, cores: Int): Int {
            val top = speeds.maxOrNull()
            if (top == null || speeds.size < cores) return (cores - 2).coerceIn(2, 6)
            val fast = speeds.count { it >= top * 0.8 }
            // All the cores alike (some laptops-in-a-phone chips): leave one for the phone itself.
            return (if (fast == cores) cores - 1 else fast).coerceIn(2, 6)
        }

        /** Load [model] (the file is mapped into memory as it's used). Null if it couldn't be. */
        fun load(context: Context, model: ModelStore.Model): Llm? {
            LlamaNative.ensureLoaded(context.applicationInfo.nativeLibraryDir)
            // The number of threads the speed test found fastest on this phone, or else the fast cores.
            val tuned = com.scrollrevise.app.AppGraph.get(context).settings.aiThreads
            val n = if (tuned > 0) tuned else threads()
            val handle = LlamaNative.load(ModelStore.file(context, model).absolutePath, CONTEXT, n)
            return if (handle == 0L) null else Llm(handle).also { it.threads = n }
        }
    }
}
