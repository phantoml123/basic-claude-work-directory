package com.scrollrevise.app.ai

/**
 * The native AI engine (PrismML's llama.cpp fork, built from app/src/main/cpp): it loads a GGUF model and turns a fully
 * formatted prompt into text. Only [Llm] calls this.
 */
object LlamaNative {
    @Volatile private var loaded = false

    /** Load the native libraries (once). */
    fun ensureLoaded(nativeLibDir: String) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            System.loadLibrary("scrollrevise_llm")
            init(nativeLibDir)
            loaded = true
        }
    }

    /** Told how far it's got: the prompt read so far, then all the text generated so far (UTF-8) each time it grows. */
    interface TextListener {
        fun onText(bytes: ByteArray)

        /** [done] of the prompt's [total] tokens read. */
        fun onProgress(done: Int, total: Int)
    }

    /** Find the CPU backends in [libDir] and start the engine (once). */
    external fun init(libDir: String)

    /** Load the model at [path], with room for [nCtx] tokens. Returns a handle, or 0 if it couldn't be loaded. */
    external fun load(path: String, nCtx: Int, nThreads: Int): Long

    /**
     * The reply to [prompt] (UTF-8), as UTF-8. Throws IllegalStateException if the model can't read the prompt.
     * [thinkBudget] > 0: the prompt ends in an open <think>, and the model may reason for up to that many tokens before
     * its reasoning is closed for it; the reply is then the reasoning, "</think>", and the answer.
     */
    external fun generate(
        handle: Long, prompt: ByteArray, maxTokens: Int, temp: Float, topK: Int, topP: Float, minP: Float,
        presence: Float, seed: Int, thinkBudget: Int, listener: TextListener?,
    ): ByteArray

    /** Read the start of a prompt to come now, and keep it: a later prompt beginning with it only reads the rest. */
    external fun prefill(handle: Long, prompt: ByteArray): Boolean

    /** Stop the generation in progress (from any thread): it returns what it has so far. */
    external fun cancel(handle: Long)

    /** End the model's reasoning now (from any thread), so it gets on with the answer (see [generate]'s thinkBudget). */
    external fun finishThinking(handle: Long)

    /** Run the model on [n] threads from now on. */
    external fun setThreads(handle: Long, n: Int)

    external fun free(handle: Long)
}
