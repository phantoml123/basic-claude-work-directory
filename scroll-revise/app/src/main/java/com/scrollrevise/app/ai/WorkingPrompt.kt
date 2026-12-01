package com.scrollrevise.app.ai

import com.scrollrevise.app.data.SkillVersion

/**
 * Marking a maths question's working from a picture of the scratch pad, as an examiner gives method marks, in two
 * steps (one reply each): the model first copies out the handwriting ([READ_SYSTEM], [read]), then marks that copy
 * against the mark scheme's method marks, each with the other methods an examiner accepts ([JUDGE_SYSTEM], [judge]),
 * quoting the line of working that earns each mark, or "none" (so it can't give a mark for working that isn't there).
 * Its verdicts ("2: "m = −7" - YES") are read by [MarkingPrompt.parse]. The answer mark isn't asked about: the typed
 * answer decides that. VisionMarkingTest measures it on pictures of handwriting.
 */
object WorkingPrompt {
    const val READ_SYSTEM =
        "You copy out handwritten maths exactly. Write each line of the handwriting on its own line, as it is written: " +
            "powers with ^ (x^2), square roots as sqrt( ), fractions with /. Don't correct, finish, solve or explain " +
            "anything, and don't add anything that isn't written. If nothing is written, reply NOTHING."

    /** The user's message for copying out the working: the picture. */
    fun read(): String = "${LlamaNative.IMAGE}\nCopy out the handwriting."

    /** The longest copy of the working it may write, in tokens. */
    const val READ_TOKENS = 200

    const val JUDGE_SYSTEM =
        "You are an experienced A level Maths examiner giving method marks for a student's working. For each mark you " +
            "are asked about, look for the line of the working that earns it.\n" +
            "- M1 (method): earned if the working shows that method being used, even if a number in it is wrong or it " +
            "carries on from an earlier mistake. Any of the alternatives listed, or another valid method that does the " +
            "same job, earns it too.\n" +
            "- A1 or B1: earned only if that correct value or statement is written in the working.\n" +
            "- Only what is written counts. If no line of the working shows it, it is not earned.\n" +
            "Reply with one line for each mark, in order, and nothing else: the mark's number, a colon, the line of " +
            "working that earns it in quotes (or none), a dash, then YES or NO. For example:\n" +
            "2: \"m = -7\" - YES\n3: none - NO"

    /** The marks the working is judged on: the question's marked steps (by their index in [SkillVersion.steps]). */
    fun marks(version: SkillVersion): List<Int> = version.steps.indices.filter { version.steps[it].mark != "-" }

    /** The user's message for marking: the question, the student's working (as copied out), the marks to judge. */
    fun judge(question: String, version: SkillVersion, working: String): String = buildString {
        append("Question: ").append(question).append("\n\nThe student's working:\n").append(working.trim()).append("\n\nMark scheme:\n")
        val marks = marks(version)
        marks.forEachIndexed { i, k ->
            val step = version.steps[k]
            append(i + 1).append(". ").append(step.mark).append(": ").append(step.filled()).append('\n')
            for (alt in step.alternatives) append("   or: ").append(alt).append('\n')
        }
        append('\n').append(
            when (marks.size) {
                1 -> "Judge mark 1: one line."
                2 -> "Judge marks 1 and 2: one line each."
                else -> "Judge marks 1 to ${marks.size}: one line each."
            }
        )
    }

    /** How long a marking reply can be, for [n] marks (each quotes a line of working). */
    fun judgeTokens(n: Int) = 30 + 40 * n

    /** The copy says nothing is written. */
    fun empty(working: String) = working.isBlank() || working.trim().trim('.').equals("NOTHING", ignoreCase = true)
}
