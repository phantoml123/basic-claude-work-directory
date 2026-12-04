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
    /** The form the answer must be in, besides being right: "factorised" or "square" (completed square), or null. */
    val form: String? = null,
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
    /** The line with its answers written in, as [segments] sets them out. */
    fun filled(): String = segments().joinToString("") { it.first + (it.second ?: "") }

    /**
     * The line in pieces: each bit of its text, and the answer written in after it (null after the last bit). They're
     * written as an examiner would: "x − (−2)" as "x + 2", "x + −3" as "x − 3", "(x − 0)" as "x", "1x" as "x"; a
     * negative number after a times or divide sign in brackets, "−8 × (−2)".
     */
    fun segments(): List<Pair<String, String?>> {
        val parts = Regex("⟦\\d+⟧").split(text).toMutableList()
        val values: MutableList<String?> = Regex("⟦(\\d+)⟧").findAll(text)
            .map { boxes.getOrNull(it.groupValues[1].toInt())?.answer?.trim()?.replace("-", "−") ?: "" }.toMutableList<String?>()
        values += null
        for (k in 0 until values.size - 1) {
            var v = values[k] ?: continue
            val before = parts[k].trimEnd()
            val after = parts[k + 1]
            // What's written before it, the answers before it included ("⟦0⟧ − ⟦1⟧").
            val written = buildString { for (j in 0 until k) append(parts[j]).append(values[j]); append(before) }
            val sign = before.lastOrNull()?.takeIf { it == '−' || it == '-' || it == '+' }
            // The sign joins two things ("x − ⟦0⟧"), rather than being the sign of the answer ("= −⟦0⟧").
            val joins = sign != null && written.dropLast(1).trimEnd().lastOrNull()?.let { it.isLetterOrDigit() || it in ")²³]|" } == true
            // + (−8)² is + 64: a negative that's raised to a power keeps its brackets.
            val raised = after.firstOrNull()?.let { it == '^' || it == '²' || it == '³' } == true
            when {
                v.startsWith("−") && raised -> v = "($v)"
                // x − (−2) → x + 2; x + −3 → x − 3
                v.startsWith("−") && joins -> {
                    parts[k] = before.dropLast(1) + (if (sign == '+') "− " else "+ ")
                    v = v.drop(1)
                    // − (1/2)x, not − 1/2x
                    if ('/' in v && after.firstOrNull()?.let { it.isLetter() || it == '(' } == true) v = "($v)"
                }
                // = −(−3) → = 3
                v.startsWith("−") && sign == '−' -> {
                    val rest = before.dropLast(1).trimEnd()
                    parts[k] = if (rest.isEmpty() || rest.last() in "^(") rest else "$rest "
                    v = v.drop(1)
                }
                v.startsWith("−") && (sign != null || before.endsWith("×") || before.endsWith("/")) -> v = "($v)"
                // (x − 0) → x; y + 0 → y
                v == "0" && joins && before.dropLast(1).trimEnd().lastOrNull()?.let { it.isLetter() || it == ')' } == true &&
                    after.firstOrNull()?.let { it.isLetter() || it in "(√." } != true -> {
                    parts[k] = before.dropLast(1).trimEnd()
                    v = ""
                    // 3(x + 2)(x) → 3(x + 2)x and (x)² → x², but f(x) and f′(x) stay.
                    val bracket = Regex("(^|.)\\(([A-Za-zθ])$").find(parts[k])
                    val by = bracket?.groupValues?.get(1)?.firstOrNull()
                    val loose = by == null || by.isDigit() || by == ')' ||
                        ((by.isWhitespace() || by in "=+−-(") && after.drop(1).firstOrNull()?.let { it in "^²³" } == true)
                    if (bracket != null && after.startsWith(")") && loose) {
                        parts[k] = parts[k].dropLast(2) + bracket.groupValues[2]
                        parts[k + 1] = after.drop(1)
                    }
                }
            }
            // 1x → x; −1x → −x (a number before a letter is its coefficient)
            if ((v == "1" || v == "−1") && parts[k + 1].firstOrNull()?.let { it.isLetter() } == true &&
                !Regex("^[A-Za-z]{2}").containsMatchIn(parts[k + 1])) v = v.dropLast(1)
            values[k] = v
        }
        return parts.zip(values)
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
