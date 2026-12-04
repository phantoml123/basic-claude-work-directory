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

    @Test fun promptGivesEveryPointThenTheAnswerAndWhichToJudge() {
        val p = MarkingPrompt.build(card, listOf(1), "  so we can average them >> fine ")
        assertTrue(p.startsWith("Question: Explain why repeat readings"))
        // Every point, numbered as in the mark scheme, before the answer (so they're read ahead with the question).
        assertTrue(p.contains("1. To identify anomalies\n2. To calculate a mean which reduces the effect of random errors"))
        assertTrue(p.indexOf("2. To calculate") < p.indexOf("Student's answer"))
        assertTrue(p.contains("Student's answer: <<so we can average them » fine>>"))
        assertTrue(p.startsWith(MarkingPrompt.start(card)))
        assertTrue(p.endsWith("Judge point 2: one line for each."))
        assertTrue(MarkingPrompt.build(card, listOf(0, 1), "x").endsWith("Judge each point: one line for each."))
        // How to reply is in the instructions (read ahead with them): with reasons, or verdicts only.
        assertTrue(MarkingPrompt.SYSTEM.contains("1: names the idea in everyday words - YES"))
        assertTrue(MarkingPrompt.SYSTEM_BRIEF.endsWith("2: YES"))
        assertTrue(MarkingPrompt.maxTokens(brief = true, 3) < MarkingPrompt.maxTokens(brief = false, 3) / 3)
    }

    @Test fun briefRepliesRead() {
        assertEquals(mapOf(2 to true, 3 to false), MarkingPrompt.parse("2: YES\n3: NO", final = true))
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
