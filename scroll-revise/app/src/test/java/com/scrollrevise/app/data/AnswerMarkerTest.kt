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
        assertEquals(CORRECT, verdict("37 degrees", "37"))
        assertEquals(CORRECT, verdict("37 °C", "37"))
        assertEquals("hex isn't a number with units", WRONG, verdict("2", "2F"))
        assertEquals(CORRECT, verdict("2f", "2F"))
        assertEquals("π isn't dropped", WRONG, verdict("3/4", "3π/4"))
        assertEquals(CORRECT, verdict("3pi/4", "3π/4"))
        assertEquals(CORRECT, verdict("2√3", "2 sqrt 3"))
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

    @Test fun readsNumbersWithUnitsScientificNotationAndFractions() {
        fun q(s: String) = AnswerMarker.quantity(s)
        assertEquals(9.81, q("9.81 m s^-2")!!, 1e-12)
        assertEquals(9.81, q("9.81 m s⁻²")!!, 1e-12)
        assertEquals(3e8, q("3 x 10^8")!!, 1.0)
        assertEquals(3e8, q("3.0×10⁸ m/s")!!, 1.0)
        assertEquals(1.6e-19, q("1.6 × 10⁻¹⁹ C")!!, 1e-30)
        assertEquals(6.02e23, q("6.02e23 mol^-1")!!, 1e10)
        assertEquals(0.75, q("3/4")!!, 1e-12)
        assertEquals(100.0, q("x100")!!, 1e-12)
        assertEquals(-5.0, q("−5")!!, 1e-12)
        assertEquals(1000.0, q("1,000")!!, 1e-12)
        assertEquals(null, q("11 or 12"))
        assertEquals(null, q("2,8,1"))
        assertEquals(null, q("mitochondria"))
    }

    @Test fun numericToleranceAndNotation() {
        assertEquals(CORRECT, AnswerMarker.mark("9.8", listOf("9.81"), tolerance = 0.02).verdict)
        assertEquals(WRONG, AnswerMarker.mark("9.8", listOf("9.81")).verdict)
        assertEquals(WRONG, AnswerMarker.mark("9.0", listOf("9.81"), tolerance = 0.02).verdict)
        assertEquals(CORRECT, AnswerMarker.mark("3x10^8 m/s", listOf("3.0e8")).verdict)
        assertEquals(CORRECT, AnswerMarker.mark("0.000000000000000000160", listOf("1.6 × 10⁻¹⁹")).verdict)
        assertEquals(CORRECT, AnswerMarker.mark("1/2", listOf("0.5")).verdict)
        // Run-length codes aren't numbers with units.
        assertEquals(WRONG, AnswerMarker.mark("4A3B2C2D", listOf("4A3B2C1D")).verdict)
        assertEquals(CORRECT, AnswerMarker.mark("4a3b2c1d", listOf("4A3B2C1D")).verdict)
        assertEquals(CORRECT, AnswerMarker.mark("9.81 N/kg", listOf("9.81")).verdict)
    }

    private fun written(vararg points: Pair<String, List<String>>, marks: Int = points.size) = QuestionCard(
        "p/w", "p", "Explain…", emptyList(), -1, emptyList(), null, false,
        points = points.map { MarkPoint(it.first, it.second) }, marks = marks,
    )

    @Test fun writtenAnswersAreMarkedAgainstTheMarkScheme() {
        val card = written(
            "PC holds the address of the next instruction" to listOf("address next instruction", "next instruction*"),
            "It is incremented after each fetch" to listOf("increment*", "add* one", "add* 1", "goes up"),
        )
        assertEquals(listOf(true, true), AnswerMarker.markWritten("The PC stores the address of the next instruction and is incremented each cycle.", card))
        assertEquals(listOf(true, false), AnswerMarker.markWritten("It holds the next instruction's address", card))
        assertEquals("plurals, typos, word order", listOf(true, true),
            AnswerMarker.markWritten("Instructions: holds adress of next ones; it incremants", card))
        assertEquals(listOf(false, false), AnswerMarker.markWritten("No idea", card))
        assertEquals("prefix", listOf(false, true), AnswerMarker.markWritten("one is added", written("x" to listOf("zzz"), "y" to listOf("add* one"))))
    }

    @Test fun hyphenatedKeywordsMatch() {
        val card = written("x" to listOf("fetch-decode-execute"))
        assertEquals(listOf(true), AnswerMarker.markWritten("during the fetch decode execute cycle", card))
    }
}
