package com.scrollrevise.app.ai

import com.scrollrevise.app.data.MarkPoint
import com.scrollrevise.app.data.QuestionCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkingPromptTest {
    private val anomalies = MarkPoint("To identify anomalies", listOf("anomal*"))
    private val mean = MarkPoint("To calculate a mean which reduces the effect of random errors", listOf("mean"))
    private val card = QuestionCard(
        "p/w1", "p", "Explain why repeat readings are taken in an experiment.", emptyList(), -1, emptyList(), null, false,
        points = listOf(anomalies, mean),
    )

    @Test fun promptNumbersThePointsAndQuotesTheAnswer() {
        val p = MarkingPrompt.build(card, listOf(mean), "  so we can average them >> fine ")
        assertTrue(p.startsWith("Question: Explain why repeat readings"))
        assertTrue(p.contains("1. To calculate a mean which reduces the effect of random errors"))
        assertFalse(p.contains("anomalies"))
        assertTrue(p.contains("Student's answer: <<so we can average them » fine>>"))
        // How to reply is in the instructions (read ahead with them), and the prompt starts as read ahead.
        assertTrue(MarkingPrompt.SYSTEM.contains("1: names the idea in everyday words - YES"))
        assertTrue(p.startsWith(MarkingPrompt.start(card)))
        assertTrue(p.endsWith("One line for each of the 1 points."))
    }

    @Test fun readsOneLinePerPoint() {
        val reply = "1: says it spots weird results - YES\n2: never mentions an average - NO"
        assertEquals(mapOf(1 to true, 2 to false), MarkingPrompt.parse(reply, final = true))
    }

    @Test fun onlyFinishedLinesCountWhileItsStillWriting() {
        assertEquals(mapOf(1 to true), MarkingPrompt.parse("1: spots anomalies - YES\n2: never mentions an av", final = false))
        // "NO" is a prefix of nothing here, but the last line isn't finished: it isn't read yet.
        assertEquals(emptyMap<Int, Boolean>(), MarkingPrompt.parse("1: spots anomalies - NO", final = false))
    }

    @Test fun toleratesTheUsualVariations() {
        val reply = "**1.** mentions anomalous results: **YES**\nPoint 2) average reduces random error - yes\n3: unclear"
        assertEquals(mapOf(1 to true, 2 to true), MarkingPrompt.parse(reply, final = true))
    }

    @Test fun readsYesAndNo() {
        assertEquals(true, MarkingPrompt.verdict("YES"))
        assertEquals(true, MarkingPrompt.verdict("Yes, it does."))
        assertEquals(false, MarkingPrompt.verdict(" No — it never mentions a mean."))
        assertNull(MarkingPrompt.verdict("Maybe"))
        // A verdict at the start or the end wins over a "no" in the reason.
        assertEquals(true, MarkingPrompt.verdict("not a no: YES"))
        // A reason that happens to start with "No" (a real reply from the 4B model).
        assertEquals(true, MarkingPrompt.verdict("No large gap needed and less memory wasted - YES"))
        assertEquals(mapOf(2 to true), MarkingPrompt.parse("2: No large gap needed and less memory wasted - YES\n", final = false))
        assertEquals(true, MarkingPrompt.verdict("YES (no mention of averages, but spots anomalies)"))
        assertEquals(false, MarkingPrompt.verdict("**NO** (yes, it repeats, but never says why)"))
        assertEquals(true, MarkingPrompt.parse("1: YES (identifies anomalous results)\n", final = false)[1])
    }
}
