package com.scrollrevise.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * The real native engine (app/src/main/cpp/llm_bridge.cpp built for this computer) with a real Bonsai model, through
 * the same prompts the app uses. Skipped unless LLM_TEST_LIB (the built libscrollrevise_llm.so) and LLM_TEST_MODEL (a
 * GGUF file, e.g. the small Ternary-Bonsai-2-2B-PTQ1_0.gguf) are set.
 */
class LlamaBridgeTest {
    private val lib = System.getenv("LLM_TEST_LIB")?.let(::File)
    private val model = System.getenv("LLM_TEST_MODEL")?.let(::File)

    private fun handle(): Long {
        assumeTrue("set LLM_TEST_LIB and LLM_TEST_MODEL to run", lib?.exists() == true && model?.exists() == true)
        synchronized(LlamaBridgeTest::class.java) {
            if (loaded == 0L) {
                System.load(lib!!.absolutePath)
                LlamaNative.init(lib.parent)
                loaded = LlamaNative.load(model!!.absolutePath, Llm.CONTEXT, 4)
            }
        }
        assertNotEquals("the model should load", 0L, loaded)
        return loaded
    }

    private fun reply(h: Long, system: String, user: String, s: Llm.Sampling, max: Int, onText: ((String) -> Unit)? = null): String {
        val listener = onText?.let { f ->
            object : LlamaNative.TextListener {
                override fun onText(bytes: ByteArray) = f(String(bytes, Charsets.UTF_8))
                override fun onProgress(done: Int, total: Int) {}
            }
        }
        val out = LlamaNative.generate(h, Llm.prompt(system, user).toByteArray(), max, s.temp, s.topK, s.topP, s.minP, s.presence, 0, 0, listener)
        return String(out, Charsets.UTF_8).trim()
    }

    @Test fun marksEveryPointInOneReplyThatTheAppCanRead() {
        val h = handle()
        val card = com.scrollrevise.app.data.QuestionCard(
            "p/w1", "p", "Explain why repeat readings are taken in an experiment.", emptyList(), -1, emptyList(), null, false,
            points = listOf(
                com.scrollrevise.app.data.MarkPoint("To identify anomalous results / anomalies", emptyList()),
                com.scrollrevise.app.data.MarkPoint("To calculate a mean, which reduces the effect of random errors", emptyList()),
            ),
        )
        val streamed = ArrayList<Map<Int, Boolean>>()
        val text = reply(h, MarkingPrompt.SYSTEM, MarkingPrompt.build(card, card.points.indices.toList(), "so you can average them and spot any weird results"),
            Llm.STEADY, 120) { streamed += MarkingPrompt.parse(it, final = false) }
        println("MARKING REPLY:\n$text")
        val verdicts = MarkingPrompt.parse(text, final = true)
        assertEquals("a verdict for each point: $text", setOf(1, 2), verdicts.keys)
        // The verdicts arrive line by line while it writes, not only at the end.
        assertTrue(streamed.any { it.isNotEmpty() })
    }

    @Test fun readingAheadGivesTheSameReply() {
        val h = handle()
        val card = com.scrollrevise.app.data.QuestionCard(
            "p/w2", "p", "State the two conditions for a rigid body to be in equilibrium.", emptyList(), -1, emptyList(), null, false,
            points = listOf(
                com.scrollrevise.app.data.MarkPoint("The resultant force is zero", emptyList()),
                com.scrollrevise.app.data.MarkPoint("The sum of the moments about any point is zero", emptyList()),
            ),
        )
        val user = MarkingPrompt.build(card, card.points.indices.toList(), "the forces cancel out and so do the turning effects")
        val plain = reply(h, MarkingPrompt.SYSTEM, user, Llm.STEADY, 80)
        assertTrue(LlamaNative.prefill(h, Llm.promptStart(MarkingPrompt.SYSTEM, MarkingPrompt.start(card)).toByteArray()))
        var readFrom = -1
        val listener = object : LlamaNative.TextListener {
            override fun onText(bytes: ByteArray) {}
            override fun onProgress(done: Int, total: Int) {
                if (readFrom < 0) readFrom = done
            }
        }
        val s = Llm.STEADY
        val ahead = String(LlamaNative.generate(h, Llm.prompt(MarkingPrompt.SYSTEM, user).toByteArray(), 80, s.temp, s.topK, s.topP, s.minP, s.presence, 0, 0, listener), Charsets.UTF_8).trim()
        println("PLAIN: $plain\nAHEAD: $ahead (started reading at token $readFrom)")
        assertTrue("it should start from what it read ahead", readFrom > 50)
        assertEquals("the same reply either way", plain, ahead)
    }

    @Test fun answersAQuestionAndStreamsIt() {
        val h = handle()
        var pieces = 0
        val text = reply(h, "You are a friendly A Level tutor. Answer in simple words, in a short paragraph.",
            "The student is reading this revision fact:\nA strain is a length divided by a length, so its units cancel.\n\n" +
                "The student asks: how can something both not have units and have units at the same time?", Llm.EXPLAIN, 200) { pieces++ }
        println("ASK REPLY:\n$text")
        assertTrue(text.length > 40)
        assertTrue("it streams", pieces > 5)
        assertTrue("no reasoning block in the answer", "<think>" !in text)
    }

    @Test fun cancelStopsItEarly() {
        val h = handle()
        val t = Thread { Thread.sleep(300); LlamaNative.cancel(h) }.apply { start() }
        val text = reply(h, "You are helpful.", "Write a very long story about the Moon.", Llm.EXPLAIN, 2000)
        t.join()
        assertTrue("cancelled well short of 2000 tokens", text.length < 4000)
    }

    private companion object {
        @Volatile var loaded = 0L
    }
}
