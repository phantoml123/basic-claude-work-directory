package com.scrollrevise.app.ai

import com.scrollrevise.app.data.SkillVersion

/**
 * The prompts for marking a maths question's working from a picture of the scratch pad: the model copies out the
 * handwriting ([READ_SYSTEM], [read]), then [WorkingMarker] marks the copy, asking the model ([METHOD_SYSTEM], [method])
 * only which line does a method, its numbers left out. The answer mark isn't asked about: the typed answer decides
 * that. VisionMarkingTest measures it on pictures of handwriting.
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

    const val METHOD_SYSTEM =
        "You are an A level Maths examiner checking a student's working for method marks. Each method is described " +
            "with its numbers left out (…): the student's own numbers may be different, even wrong, and the method " +
            "still counts. For each method, find the line of the working where the student does it. Reply with one " +
            "line for each method, in order: the method's number, a colon, then the number of the line where it is " +
            "done, or 0 if no line does it. Nothing else. For example:\n1: 3\n2: 0"

    /** The marks the working is judged on: the question's marked steps (by their index in [SkillVersion.steps]). */
    fun marks(version: SkillVersion): List<Int> = version.steps.indices.filter { version.steps[it].mark != "-" }

    /** The user's message for the method marks: the question, the working's lines (numbered) and the methods. */
    fun method(question: String, lines: List<String>, methods: List<String>): String = buildString {
        append("Question: ").append(question).append("\n\nThe student's working:\n")
        lines.forEachIndexed { i, l -> append("Line ").append(i + 1).append(": ").append(l).append('\n') }
        append("\nMethods:\n")
        methods.forEachIndexed { i, m -> append(i + 1).append(". ").append(m).append('\n') }
        append("\nFor each method, the line where it is done (or 0).")
    }

    /** How long the method marks' reply can be, for [n] methods. */
    fun methodTokens(n: Int) = 8 + 8 * n

    /** The copy says nothing is written. */
    fun empty(working: String) = working.isBlank() || working.trim().trim('.').equals("NOTHING", ignoreCase = true)
}
