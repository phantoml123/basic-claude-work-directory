package com.scrollrevise.app.data

/** One thing that can pop up between Shorts. [id] is unique across all packs ("packId/cardId"). */
sealed class Card {
    abstract val id: String
    abstract val packId: String
}

/** A small piece of information: you read it, then tap it away. */
data class InfoCard(
    override val id: String,
    override val packId: String,
    val title: String?,
    val text: String,
    /** Optional picture/animated GIF, as "asset:path" or "file:/absolute/path". */
    val image: String? = null,
    /** A stretch fact (the extra knowledge for stretch questions) only comes up once its topic's stretch questions do. */
    val tier: Tier = Tier.CORE,
    /** A maths skill's worked example (made by the pack build): its steps can run longer than a fact, and it has no picture. */
    val example: Boolean = false,
    /** The worked example itself, laid out step by step on the card (the [text] is the same thing as plain text). */
    val worked: SkillVersion? = null,
) : Card()

/**
 * One creditworthy point in a written answer, like a line of a mark scheme. It's awarded if the
 * answer matches any of [keywords]; each keyword is a phrase whose words must all appear somewhere
 * in the answer ("fetch*" matches fetch, fetched, fetching...).
 */
data class MarkPoint(val text: String, val keywords: List<String>)

/**
 * A question you have to answer before you get back to your Shorts. Three kinds:
 *  - multiple choice: [choices] is not empty;
 *  - written (a sentence or two, marked against a mark scheme): [points] is not empty;
 *  - typed short answer: otherwise, marked against [accepted].
 */
data class QuestionCard(
    override val id: String,
    override val packId: String,
    val prompt: String,
    val choices: List<String>,
    val correctChoice: Int,
    val accepted: List<String>,
    val explanation: String?,
    /** Turn off typo tolerance (e.g. when "neuron" must not pass for "neutron"). */
    val strict: Boolean,
    /** The info card this question tests (the nearest one before it, unless the pack says otherwise). */
    val infoId: String? = null,
    val image: String? = null,
    /** Written questions: the mark scheme. */
    val points: List<MarkPoint> = emptyList(),
    /** Written questions: marks available (can be fewer than the number of points: "any 2 from..."). */
    val marks: Int = points.size,
    /** Written questions: an example full-mark answer. */
    val modelAnswer: String? = null,
    /** Typed numeric answers: allowed relative error, e.g. 0.02 for ±2%. */
    val tolerance: Double = 0.0,
    /** Calculation question: show the calculator. */
    val calculator: Boolean = false,
    /** How hard it is; harder tiers only come up once the easier ones in the topic are known. */
    val tier: Tier = Tier.CORE,
    /**
     * Other versions of the same question (different wording or numbers, same knowledge). The card
     * shows a different one each time it comes back, so its answer is never just remembered.
     */
    val variants: List<QuestionVariant> = emptyList(),
    /** Formulas from the exam's formula sheet that this question needs (Physics and Maths), shown under it. */
    val formulas: List<String> = emptyList(),
    /** Which version this is (0 = the main one), once one has been chosen to show. */
    val variant: Int = 0,
    /**
     * A maths skill: its versions (fresh numbers each, built from the skill's definition; see tools/skills.py), of
     * which one is shown each time ([skillVersion]). Empty for other questions.
     */
    val skillVersions: List<SkillVersion> = emptyList(),
    /** The skill version being shown. */
    val skillVersion: SkillVersion? = null,
) : Card() {
    val isMultipleChoice: Boolean get() = choices.isNotEmpty()
    val isWritten: Boolean get() = points.isNotEmpty()
    val isSkill: Boolean get() = skillVersions.isNotEmpty()

    /** How many versions there are, counting the main one. */
    val versions: Int get() = if (isSkill) skillVersions.size else 1 + variants.size

    /** This question as its version [i] (wrapping round), keeping the same id and progress. */
    fun withVariant(i: Int): QuestionCard {
        val k = Math.floorMod(i, versions)
        if (isSkill) {
            val v = skillVersions[k]
            return copy(prompt = v.question, explanation = v.explanation, skillVersion = v, variant = k)
        }
        if (k == 0) return copy(variant = 0)
        val v = variants[k - 1]
        return copy(
            prompt = v.prompt, choices = v.choices, correctChoice = v.correctChoice, accepted = v.accepted,
            explanation = v.explanation, points = v.points, marks = v.marks, modelAnswer = v.modelAnswer,
            tolerance = v.tolerance, formulas = v.formulas, variant = k,
        )
    }

    /** The answer shown to the user when they get it wrong. */
    val displayAnswer: String
        get() = when {
            skillVersion != null -> skillVersion.answer.filled()
            isMultipleChoice -> choices[correctChoice]
            isWritten -> modelAnswer ?: points.joinToString("; ") { it.text }
            else -> accepted.first()
        }
}

/** One answer box in a maths question: what goes in it, and how it's checked (see maths/BoxMarker). */
data class AnswerBox(
    /** The answer, as maths the app can read (MathExpr). */
    val answer: String,
    /** True if it's an expression in a letter (checked by working both out at several values), false for a number. */
    val expression: Boolean,
    /** No decimals allowed: the exact form (fractions, surds, π) is wanted. */
    val exact: Boolean = false,
    /** Rounded answers accepted to this many significant figures or decimal places (0 if not said). */
    val sf: Int = 0,
    val dp: Int = 0,
    /** Allowed relative error for a number, e.g. 0.01 for ±1%. */
    val tolerance: Double = 0.0,
    /** A box you tap one of a few words or signs into (maximum / minimum, > / <): the options. Empty for typed boxes. */
    val choices: List<String> = emptyList(),
)

/** A line of a maths question with answer boxes in it: [text] has ⟦0⟧, ⟦1⟧... where they go. */
data class BoxedLine(
    val text: String,
    val boxes: List<AnswerBox>,
    /** Its mark in the mark scheme: "M1" (method), "A1" (accuracy), "B1" (independent), or "-" (working, no mark). */
    val mark: String = "M1",
    /** Other ways to earn the same mark, as a mark scheme lists them ("or y = mx + c through the point"). */
    val alternatives: List<String> = emptyList(),
) {
    /** The line with its answers written in (a negative one in brackets after a minus or times sign: "x − (−2)"). */
    fun filled(): String = boxes.foldIndexed(text) { k, t, b ->
        val at = t.indexOf("⟦$k⟧")
        if (at < 0) return@foldIndexed t
        val value = b.answer.trim().replace("-", "−")
        val before = t.substring(0, at).trimEnd()
        val bracket = value.startsWith("−") && (before.endsWith("−") || before.endsWith("-") || before.endsWith("×"))
        t.replaceRange(at, at + "⟦$k⟧".length, if (bracket) "($value)" else value)
    }
}

/** A common wrong answer to a skill question, and what to tell a student who gives it. */
data class Slip(val answer: String, val message: String)

/** One version of a maths skill question: the question, how it's worked step by step, the answer, and slips. */
data class SkillVersion(
    val question: String,
    /** A diagram spec (see maths/Diagram), or null. */
    val diagram: String?,
    val steps: List<BoxedLine>,
    val answer: BoxedLine,
    val explanation: String?,
    val slips: List<Slip>,
)

/** One alternative version of a question card: its own wording, answers or mark scheme. */
data class QuestionVariant(
    val prompt: String,
    val choices: List<String>,
    val correctChoice: Int,
    val accepted: List<String>,
    val explanation: String?,
    val points: List<MarkPoint> = emptyList(),
    val marks: Int = points.size,
    val modelAnswer: String? = null,
    val tolerance: Double = 0.0,
    /** The formula sheet lines this version shows (the shared ones and its own). */
    val formulas: List<String> = emptyList(),
)

/**
 * A topic: an ordered list of cards (earlier cards are introduced first). Packs with the same
 * [subject] are shown together and worked through in order of [id].
 */
data class Pack(
    val id: String,
    val name: String,
    val description: String,
    val cards: List<Card>,
    val builtIn: Boolean,
    val subject: String = "",
)

/**
 * Question difficulty. CORE: the facts and definitions. EXAM: exam-standard questions, which come up
 * once you've got every core question in the topic right at least once. STRETCH: A* questions
 * (multi-step, unfamiliar contexts, linking topics), once the core and exam questions are solid.
 * Every question is worth at most 4 marks.
 */
enum class Tier {
    CORE, EXAM, STRETCH;

    companion object {
        fun parse(s: String?): Tier? = when (s?.trim()?.lowercase()) {
            null, "", "core" -> CORE
            "exam" -> EXAM
            "stretch", "a*" -> STRETCH
            else -> null
        }
    }
}
