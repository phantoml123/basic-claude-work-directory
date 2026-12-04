package com.scrollrevise.app.ai

import com.scrollrevise.app.data.Card
import com.scrollrevise.app.data.InfoCard
import com.scrollrevise.app.data.QuestionCard

/**
 * What Ask AI tells the model: how to answer (as a tutor who adds to the card rather than reading it back), the card
 * (a question's answer only once the student has answered it; hints until then), and the chat so far. Pure text, so it
 * can be tested off the phone.
 */
object AskPrompt {
    /** One exchange in an Ask AI chat: what the student asked, and the AI's answer to it. */
    data class Exchange(val question: String, val answer: String)

    /** Room for Ask AI's answer, after its reasoning. */
    const val ANSWER_TOKENS = 320

    /**
     * How the model's reasoning starts (written for it): straight into what the student wants, rather than going over
     * its instructions and the card, which a small model otherwise spends all its thinking on.
     */
    const val THINK_START = "The student is really asking"

    const val SYSTEM = "You are an expert A Level tutor inside a revision app, talking to a student about the card " +
        "below. They've just read it, so they know what it says: never repeat it, paraphrase it, or read their question " +
        "back to them. Answer the question they actually asked, and teach them something the card doesn't say: the " +
        "reason or mechanism behind it, a worked example with real numbers, how it links to another topic, a comparison, " +
        "or a common exam mistake, whichever answers their question best. Be correct, at A Level standard (OCR): if " +
        "you're not sure of a fact, leave it out rather than guess. Keep it short: start with the answer itself, then at " +
        "most a few sentences or short points (about 100 words), in plain, friendly words. Write maths as plain text, " +
        "like v = fλ, √(l/g) or x^2 (no LaTeX, no $ signs). In a follow-up, build on what you've already said instead of " +
        "saying it again. Think briefly first, about the subject itself (what they're missing, and the facts, steps or " +
        "example that answer it), not about these instructions."

    /** Added to the student's latest message while a question is unanswered. */
    const val HINTS_ONLY = "(Hints only: I haven't answered yet. Don't give the answer away.)"

    /**
     * The card as the model is told it, with [where] it is in the course (subject and topic). A question the student
     * hasn't answered yet ([revealed] false) is given without its answer, and the model is told to give hints only: a
     * small model given an answer to keep secret tends to explain its way to it. Once they've answered, it's given the
     * answer and why, to explain freely.
     */
    fun about(card: Card, where: String, revealed: Boolean): String = when (card) {
        is InfoCard -> "($where)\nThe student has just read this revision card:\n" + listOfNotNull(card.title, card.text).joinToString("\n")
        is QuestionCard -> buildString {
            append("(").append(where).append(")\n")
            if (!revealed) {
                append("The student is working on this exam-style question and hasn't answered it yet:\n").append(card.prompt)
                if (card.choices.isNotEmpty()) append("\nOptions: ").append(card.choices.joinToString(" | "))
                append("\n\nHINTS ONLY. Help them think it through: point them to the idea or the first step they need, or ")
                append("ask them a guiding question. Never state, describe or work out the answer, and don't compare the ")
                append("options in a way that settles it. If they ask for the answer, kindly say they should have a go ")
                append("first, and that you'll explain it once they have.")
            } else {
                append("The student has just answered this exam-style question:\n").append(card.prompt)
                if (card.choices.isNotEmpty()) append("\nOptions: ").append(card.choices.joinToString(" | "))
                append("\nThe right answer: ")
                append(
                    when {
                        card.choices.isNotEmpty() -> card.choices.getOrNull(card.correctChoice) ?: ""
                        card.points.isNotEmpty() -> card.modelAnswer ?: card.points.joinToString("; ") { it.text }
                        else -> card.accepted.firstOrNull() ?: ""
                    }
                )
                card.explanation?.let { append("\nWhy: ").append(it) }
                append("\n(They've seen the answer, so explain it freely.)")
            }
        }
    }

    /**
     * Model text for the screen, in the cards' own maths notation (which [com.scrollrevise.app.ui.MathText] draws):
     * LaTeX the model slips into ($\\sqrt{2}$, \\frac{a}{b}, ^{2}, \\times, Greek letters) turned into √(2), (a)/(b),
     * ^2, ×, λ..., and markdown bold and headings taken out.
     */
    fun tidy(text: String): String {
        var t = text
        // \frac{a}{b} and \sqrt{x}, innermost first.
        repeat(4) {
            t = Regex("""\\[dt]?frac\{([^{}]*)\}\{([^{}]*)\}""").replace(t) { m -> "${group(m.groupValues[1])}/${group(m.groupValues[2])}" }
            t = Regex("""\\sqrt\{([^{}]*)\}""").replace(t) { m -> "√${group(m.groupValues[1])}" }
        }
        t = Regex("""\^\{([^{}]*)\}""").replace(t) { m -> "^" + group(m.groupValues[1]) }
        t = Regex("""_\{([^{}]*)\}""").replace(t) { m -> m.groupValues[1] }
        t = Regex("""\\(?:text|mathrm|mathbf|operatorname)\{([^{}]*)\}""").replace(t) { m -> m.groupValues[1] }
        for ((tex, plain) in SYMBOLS) t = t.replace(Regex("""\\$tex(?![A-Za-z])"""), plain)
        t = t.replace("\\left", "").replace("\\right", "").replace("\\,", " ").replace("\\;", " ").replace("\\!", "")
        t = t.replace("\\(", "").replace("\\)", "").replace("\\[", "").replace("\\]", "").replace("$", "")
        // Markdown: **bold**, __bold__ and headings.
        t = t.replace("**", "").replace("__", "")
        t = Regex("""(?m)^#{1,6}\s*""").replace(t, "")
        return t.trim()
    }

    /** A bracketed group, unless it's a single number or letter (which needs none). */
    private fun group(s: String): String = s.trim().let { if (Regex("""[A-Za-z0-9.]+|.""").matches(it)) it else "($it)" }

    private val SYMBOLS = listOf(
        "times" to "×", "cdot" to "·", "div" to "÷", "pm" to "±", "approx" to "≈", "neq" to "≠", "ne" to "≠",
        "leq" to "≤", "le" to "≤", "geq" to "≥", "ge" to "≥", "rightarrow" to "→", "to" to "→", "Rightarrow" to "⇒",
        "infty" to "∞", "degree" to "°", "circ" to "°", "propto" to "∝", "sum" to "Σ", "int" to "∫", "partial" to "∂",
        "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ", "Delta" to "Δ", "epsilon" to "ε", "varepsilon" to "ε",
        "theta" to "θ", "lambda" to "λ", "mu" to "μ", "pi" to "π", "rho" to "ρ", "sigma" to "σ", "Sigma" to "Σ",
        "tau" to "τ", "phi" to "φ", "omega" to "ω", "Omega" to "Ω",
    )

    /**
     * The chat as the model sees it: the card ([about]) and the first question, then each answer and question after it.
     * Only the latest exchanges are kept if it's grown long (the model's memory is [Llm.CONTEXT] tokens, and it needs
     * room to think and answer); the card always stays, at the start (so a card read ahead is used).
     */
    fun conversation(about: String, earlier: List<Exchange>, question: String, reminder: String? = null): List<Llm.Turn> {
        var from = 0
        // About four characters a token: keep the earlier chat under about 1,500 tokens.
        while (from < earlier.size && earlier.drop(from).sumOf { it.question.length + it.answer.length } > 6000) from++
        val kept = earlier.drop(from)
        val asked = kept.map { it.question } + question
        val turns = ArrayList<Llm.Turn>()
        for (i in asked.indices) {
            var text = if (i == 0) "$about\n\nThe student asks: ${asked[i]}" else asked[i]
            if (i == asked.lastIndex && reminder != null) text += "\n\n$reminder"
            turns += Llm.Turn(fromStudent = true, text = text)
            if (i < kept.size) turns += Llm.Turn(fromStudent = false, text = kept[i].answer)
        }
        return turns
    }
}
