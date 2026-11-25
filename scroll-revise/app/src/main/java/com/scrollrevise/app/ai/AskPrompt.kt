package com.scrollrevise.app.ai

import com.scrollrevise.app.data.Card
import com.scrollrevise.app.data.InfoCard
import com.scrollrevise.app.data.QuestionCard

/**
 * What Ask AI tells the model: how to answer (as a tutor who adds to the card rather than reading it back), the card
 * (for a question, its answer too, marked secret), and the chat so far. Pure text, so it can be tested off the phone.
 */
object AskPrompt {
    /** One exchange in an Ask AI chat: what the student asked, and the AI's answer to it. */
    data class Exchange(val question: String, val answer: String)

    /** Room for Ask AI's answer, after its reasoning. */
    const val ANSWER_TOKENS = 450

    const val SYSTEM = "You are an expert A Level tutor inside a revision app, talking to a student. They have " +
        "just read the card below, so they already know everything it says: never repeat it, paraphrase it, or read " +
        "their question back to them. Answer the question they actually asked, and teach them something the card " +
        "doesn't say: the reason or mechanism behind it, a worked example with real numbers, how it links to another " +
        "topic, a comparison, a common exam mistake, or a clear way to picture it, whichever answers their question " +
        "best. Go beyond the card, at A Level standard (OCR), and be correct: if you're not sure of a fact, leave it " +
        "out rather than guess. Start with the answer itself, in plain, friendly words: a short paragraph, or a few " +
        "short points. Write maths as plain text (no LaTeX or $ signs). In a follow-up, build on what you've already " +
        "said instead of saying it again. If they're answering a question, NEVER reveal, hint at, confirm or rule out " +
        "its answer, even if asked directly: explain the ideas they need so they can work it out themselves, and if " +
        "they ask for the answer, kindly say you can't give it away."

    /** The card as the model is told it, with [where] it is in the course (subject and topic). */
    fun about(card: Card, where: String): String = when (card) {
        is InfoCard -> "($where)\nThe student has just read this revision card:\n" + listOfNotNull(card.title, card.text).joinToString("\n")
        is QuestionCard -> buildString {
            append("(").append(where).append(")\nThe student is answering this exam-style question:\n").append(card.prompt)
            if (card.choices.isNotEmpty()) append("\nOptions: ").append(card.choices.joinToString(" | "))
            append("\n\nTHE ANSWER (secret: never say it, hint at it, confirm or rule out any option or value): ")
            append(
                when {
                    card.choices.isNotEmpty() -> card.choices.getOrNull(card.correctChoice) ?: ""
                    card.points.isNotEmpty() -> card.modelAnswer ?: card.points.joinToString("; ") { it.text }
                    else -> card.accepted.firstOrNull() ?: ""
                }
            )
            card.explanation?.let { append("\nWhy: ").append(it) }
        }
    }

    /**
     * The chat as the model sees it: the card ([about]) and the first question, then each answer and question after it.
     * Only the latest exchanges are kept if it's grown long (the model's memory is [Llm.CONTEXT] tokens, and it needs
     * room to think and answer); the card always stays, at the start (so a card read ahead is used).
     */
    fun conversation(about: String, earlier: List<Exchange>, question: String): List<Llm.Turn> {
        var from = 0
        // About four characters a token: keep the earlier chat under about 1,500 tokens.
        while (from < earlier.size && earlier.drop(from).sumOf { it.question.length + it.answer.length } > 6000) from++
        val kept = earlier.drop(from)
        val asked = kept.map { it.question } + question
        val turns = ArrayList<Llm.Turn>()
        for (i in asked.indices) {
            turns += Llm.Turn(fromStudent = true, text = if (i == 0) "$about\n\nThe student asks: ${asked[i]}" else asked[i])
            if (i < kept.size) turns += Llm.Turn(fromStudent = false, text = kept[i].answer)
        }
        return turns
    }
}
