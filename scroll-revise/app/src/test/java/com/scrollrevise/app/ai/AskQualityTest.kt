package com.scrollrevise.app.ai

import com.scrollrevise.app.data.CardLearner
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * How Ask AI answers, to read over: real cards from the packs, the questions a student might ask about them (with a
 * follow-up), through the app's own prompt ([AskPrompt]), chat format ([Llm.chat]) and engine, reasoning first as the
 * app does. What to look for: does it answer the question asked, add something the card doesn't say, stay correct, and
 * keep a question's answer secret? Skipped unless LLM_TEST_LIB and LLM_TEST_MODEL are set (LLM_TEST_THINK: the
 * reasoning budget, the 4B's by default). Writes build/ask-quality-<model>.txt.
 */
class AskQualityTest {
    /** A card (by its id within its pack), what it's about, and the student's questions in order (each after the AI's last answer). */
    private class Case(val cardId: String, val where: String, val questions: List<String>, val answeredFrom: Int = Int.MAX_VALUE)

    private val cases = listOf(
        Case("2d8975f884", "Physics A (H556), topic: Medical imaging",
            listOf("Why does a big difference in impedance mean more sound is reflected?", "So why do they put gel on your skin?")),
        Case("e32f08cf2b", "Computer Science (H446), topic: Systems software",
            listOf("What happens if the page the program needs isn't in RAM?")),
        Case("0e0b97744c", "Maths B MEI (H640), topic: Proof",
            listOf("Why is it a contradiction that they're both even?")),
        Case("169a53fb18", "Physics A (H556), topic: Astrophysics and cosmology",
            listOf("Why is the energy of an electron in an atom negative?")),
        // Before answering (hints only), then after.
        Case("904c0b3137", "Physics A (H556), topic: Medical imaging",
            listOf("Just tell me the answer", "OK, what should I think about to work it out?", "Why is that the answer?"), answeredFrom = 2),
    )

    @Test fun answersLikeATutor() {
        val lib = System.getenv("LLM_TEST_LIB")?.let(::File)
        val model = System.getenv("LLM_TEST_MODEL")?.let(::File)
        assumeTrue("set LLM_TEST_LIB and LLM_TEST_MODEL to run", lib?.exists() == true && model?.exists() == true)
        System.load(lib!!.absolutePath)
        LlamaNative.init(lib.parent)
        val threads = System.getenv("LLM_TEST_THREADS")?.toIntOrNull() ?: 4
        val think = System.getenv("LLM_TEST_THINK")?.toIntOrNull() ?: ModelStore.QUICK.thinkTokens
        val h = LlamaNative.load(model!!.absolutePath, Llm.CONTEXT, threads)
        check(h != 0L) { "the model should load" }
        val cards = CardLearner.realPacks().flatMap { it.cards }.associateBy { it.id.substringAfterLast('/') }
        val log = StringBuilder()
        var thinkTokens = 0L
        var seconds = 0.0
        var replies = 0
        for (c in cases) {
            val card = checkNotNull(cards[c.cardId]) { "card ${c.cardId} should be in the packs" }
            log.append("\n# ").append(AskPrompt.about(card, c.where, true).lines().take(3).joinToString(" / ").take(160)).append('\n')
            val earlier = ArrayList<AskPrompt.Exchange>()
            for ((n, q) in c.questions.withIndex()) {
                // As the app has it: a fact is always open; a question only once it's been answered.
                val revealed = card !is com.scrollrevise.app.data.QuestionCard || n >= c.answeredFrom
                val about = AskPrompt.about(card, c.where, revealed)
                val turns = AskPrompt.conversation(about, earlier, q, AskPrompt.HINTS_ONLY.takeIf { !revealed })
                val prompt = Llm.chat(AskPrompt.SYSTEM, turns, think = think > 0, thinkStart = AskPrompt.THINK_START)
                val start = System.nanoTime()
                val raw = String(
                    LlamaNative.generate(h, prompt.toByteArray(), think + AskPrompt.ANSWER_TOKENS, Llm.THINK.temp, Llm.THINK.topK,
                        Llm.THINK.topP, Llm.THINK.minP, Llm.THINK.presence, 7, think, null),
                    Charsets.UTF_8,
                )
                val took = (System.nanoTime() - start) / 1e9
                val reply = Llm.Reply.of(AskPrompt.THINK_START + raw, think > 0)
                seconds += took
                replies++
                thinkTokens += reply.thinking.length / 4
                log.append("\n> ").append(q).append(if (revealed) "" else "   (not answered yet: hints only)").append('\n')
                log.append("  [thought for about ${reply.thinking.length / 4} tokens, ${"%.0f".format(took)} s in all")
                    .append(if (raw.contains("I have enough to answer now.")) ", cut off at the budget" else "").append("]\n")
                log.append("  thinking: ").append(reply.thinking.replace("\n", " ").take(600)).append(if (reply.thinking.length > 600) "…" else "").append('\n')
                log.append("  answer: ").append(AskPrompt.tidy(reply.answer).replace("\n", "\n          ")).append('\n')
                earlier += AskPrompt.Exchange(q, reply.answer)
            }
        }
        LlamaNative.free(h)
        val summary = "${model.name}: $replies replies, thinking budget $think, about ${thinkTokens / replies} tokens of thinking " +
            "and ${"%.0f".format(seconds / replies)} s a reply on $threads threads"
        println(summary)
        println(log)
        File("build").mkdirs()
        File("build/ask-quality-${model.nameWithoutExtension}.txt").writeText(summary + "\n" + log)
    }
}
