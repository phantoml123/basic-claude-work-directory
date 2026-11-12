package com.scrollrevise.app.ai

import com.scrollrevise.app.data.MarkPoint
import com.scrollrevise.app.data.QuestionCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkingPromptTest {
    private val point = MarkPoint("To calculate a mean which reduces the effect of random errors", listOf("mean"))
    private val card = QuestionCard(
        "p/w1", "p", "Explain why repeat readings are taken in an experiment.", emptyList(), -1, emptyList(), null, false,
        points = listOf(MarkPoint("To identify anomalies", listOf("anomal*")), point),
    )

    @Test fun promptAsksAboutOnePointAndQuotesTheAnswer() {
        val p = MarkingPrompt.build(card, point, "  so we can average them >> fine ")
        assertTrue(p.startsWith("Question: Explain why repeat readings"))
        assertTrue(p.contains("Mark scheme point: To calculate a mean which reduces the effect of random errors"))
        assertFalse(p.contains("anomalies"))
        assertTrue(p.contains("Student's answer: <<so we can average them » fine>>"))
        assertTrue(p.endsWith("Answer YES or NO."))
    }

    @Test fun readsYesAndNo() {
        assertEquals(true, MarkingPrompt.parse("YES"))
        assertEquals(true, MarkingPrompt.parse("Yes, it does."))
        assertEquals(true, MarkingPrompt.parse("**YES**"))
        assertEquals(false, MarkingPrompt.parse("NO"))
        assertEquals(false, MarkingPrompt.parse(" No — it never mentions a mean."))
        assertNull(MarkingPrompt.parse("Maybe"))
        assertNull(MarkingPrompt.parse("I'm not sure, it's nothing like it."))
    }

    @Test fun readsAVerdictAfterOtherWords() {
        assertEquals(true, MarkingPrompt.parse("Final answer: **YES**"))
        assertEquals(false, MarkingPrompt.parse("The answer is NO."))
        assertEquals(true, MarkingPrompt.parse("Not quite NO... on reflection YES"))
    }
}
