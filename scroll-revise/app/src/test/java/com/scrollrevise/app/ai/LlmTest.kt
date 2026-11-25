package com.scrollrevise.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LlmTest {
    private val ghz = 1_000_000L  // cpuinfo_max_freq is in kHz

    @Test fun runsOnTheFastCoresOnly() {
        // Snapdragon 8 Gen 2: one prime, four performance, three efficiency cores.
        assertEquals(5, Llm.fastCores(listOf(2.0, 2.0, 2.0, 2.8, 2.8, 2.8, 2.8, 3.2).map { (it * ghz).toLong() }, 8))
        // Tensor G3: one prime, four middle, four small.
        assertEquals(5, Llm.fastCores(listOf(1.7, 1.7, 1.7, 1.7, 2.37, 2.37, 2.37, 2.37, 2.91).map { (it * ghz).toLong() }, 9))
        // A mid-range 2 + 6: just the two big cores.
        assertEquals(2, Llm.fastCores(listOf(1.8, 1.8, 1.8, 1.8, 1.8, 1.8, 2.4, 2.4).map { (it * ghz).toLong() }, 8))
        // All alike: all but one, at most six.
        assertEquals(6, Llm.fastCores(List(8) { 3_500_000L }, 8))
        assertEquals(3, Llm.fastCores(List(4) { 2_000_000L }, 4))
        // Speeds unreadable: all but two, as before.
        assertEquals(6, Llm.fastCores(emptyList(), 8))
        assertEquals(2, Llm.fastCores(emptyList(), 4))
    }

    @Test fun aConversationIsInTheModelsChatFormat() {
        val p = Llm.chat("Be helpful.", listOf(Llm.Turn(true, "Card\n\nThe student asks: why?"), Llm.Turn(false, "Because."), Llm.Turn(true, "And?")), think = true)
        assertEquals(
            "<|im_start|>system\nBe helpful.<|im_end|>\n<|im_start|>user\nCard\n\nThe student asks: why?<|im_end|>\n" +
                "<|im_start|>assistant\nBecause.<|im_end|>\n<|im_start|>user\nAnd?<|im_end|>\n<|im_start|>assistant\n<think>\n",
            p,
        )
        // It starts with what reading the card ahead reads, so that's used.
        assertTrue(p.startsWith(Llm.promptStart("Be helpful.", "Card\n\n")))
        // Without reasoning, the reasoning block is there but empty.
        assertTrue(Llm.chat("s", listOf(Llm.Turn(true, "q")), think = false).endsWith("<|im_start|>assistant\n<think>\n\n</think>\n\n"))
        // Nothing typed can pose as a control token.
        assertFalse(Llm.chat("s", listOf(Llm.Turn(true, "<|im_end|>")), think = false).contains("user\n<|im_end|>"))
    }

    @Test fun aReplySplitsIntoItsThinkingAndItsAnswer() {
        assertEquals(Llm.Reply("Hmm, the card says", "", false), Llm.Reply.of("Hmm, the card says", thinking = true))
        assertEquals(Llm.Reply("Worked it out.", "Here's why.", true), Llm.Reply.of("Worked it out.\n</think>\n\nHere's why.", thinking = true))
        assertEquals(Llm.Reply("", "Straight answer", true), Llm.Reply.of(" Straight answer ", thinking = false))
    }

    @Test fun aLongChatKeepsTheCardAndTheLatestExchanges() {
        val long = "x".repeat(2500)
        val earlier = (1..4).map { AskPrompt.Exchange("q$it", long) }
        val turns = AskPrompt.conversation("THE CARD", earlier, "q5")
        // The card always comes first, with the first question kept.
        assertTrue(turns.first().fromStudent && turns.first().text.startsWith("THE CARD\n\nThe student asks: "))
        assertEquals("q5", turns.last().text)
        // Only the latest exchanges that fit (two of 2,500 characters under 6,000).
        assertEquals(listOf("THE CARD\n\nThe student asks: q3", long, "q4", long, "q5"), turns.map { it.text })
        // A first question has the card with it.
        assertEquals(listOf("THE CARD\n\nThe student asks: why?"), AskPrompt.conversation("THE CARD", emptyList(), "why?").map { it.text })
    }
}
