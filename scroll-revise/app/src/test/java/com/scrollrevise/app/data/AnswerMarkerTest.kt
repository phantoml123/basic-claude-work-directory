package com.scrollrevise.app.data

import com.scrollrevise.app.data.AnswerMarker.Verdict.CORRECT
import com.scrollrevise.app.data.AnswerMarker.Verdict.CORRECT_WITH_TYPO
import com.scrollrevise.app.data.AnswerMarker.Verdict.WRONG
import org.junit.Assert.assertEquals
import org.junit.Test

class AnswerMarkerTest {
    private fun verdict(given: String, vararg accepted: String, strict: Boolean = false) =
        AnswerMarker.mark(given, accepted.toList(), strict).verdict

    @Test fun ignoresCasePunctuationAndArticles() {
        assertEquals(CORRECT, verdict("  The Mitochondria. ", "mitochondria"))
        assertEquals(CORRECT, verdict("a neutron", "neutron"))
        assertEquals(CORRECT, verdict("x-ray", "x ray"))
        assertEquals(CORRECT, verdict("Protéin", "protein"))
    }

    @Test fun alsoAcceptAlternatives() {
        assertEquals(CORRECT, verdict("mitochondrion", "mitochondria", "mitochondrion"))
    }

    @Test fun forgivesSmallTyposInLongerWords() {
        assertEquals(CORRECT_WITH_TYPO, verdict("mitocondria", "mitochondria"))
        assertEquals(CORRECT_WITH_TYPO, verdict("cellulsoe", "cellulose")) // swapped letters
        assertEquals(CORRECT_WITH_TYPO, verdict("photosythesis", "photosynthesis"))
    }

    @Test fun doesNotForgiveTyposInShortWordsOrStrictQuestions() {
        assertEquals(WRONG, verdict("cel", "cell"))
        assertEquals(WRONG, verdict("neuron", "neutron", strict = true))
        assertEquals(WRONG, verdict("mitosis", "osmosis"))
    }

    @Test fun comparesNumbersByValue() {
        assertEquals(CORRECT, verdict("12", "12"))
        assertEquals(CORRECT, verdict("12.0", "12"))
        assertEquals(CORRECT, verdict("x100", "100"))
        assertEquals(CORRECT, verdict("1,000", "1000"))
        assertEquals(CORRECT, verdict("37 degrees", "37 °C"))
        assertEquals(WRONG, verdict("13", "12"))
        assertEquals(WRONG, verdict("11 or 12", "12"))
        assertEquals(WRONG, verdict("120", "12")) // no typo tolerance for numbers
    }

    @Test fun sequencesOfNumbers() {
        assertEquals(CORRECT, verdict("2,8,1", "2,8,1", "2.8.1"))
        assertEquals(CORRECT, verdict("2, 8, 1", "2,8,1", "2.8.1"))
        assertEquals(CORRECT, verdict("2.8.1", "2,8,1", "2.8.1"))
        assertEquals(WRONG, verdict("2,8,2", "2,8,1", "2.8.1"))
    }

    @Test fun emptyIsWrong() {
        assertEquals(WRONG, verdict("   ", "anything"))
        assertEquals(WRONG, verdict("...", "anything"))
    }
}
