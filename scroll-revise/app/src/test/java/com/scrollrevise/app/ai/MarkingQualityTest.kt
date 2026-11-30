package com.scrollrevise.app.ai

import com.scrollrevise.app.data.MarkPoint
import com.scrollrevise.app.data.QuestionCard
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * How well a model marks written answers, for choosing which models to offer: real questions from the packs, answers
 * in everyday words that make the points, answers that don't, and some that make only some of them, each point's right
 * verdict decided beforehand. It runs the app's own prompt and reply parsing through the real engine (as
 * [LlamaBridgeTest]), and reports how many verdicts it got right and how fast it read and wrote. Skipped unless
 * LLM_TEST_LIB and LLM_TEST_MODEL are set. Writes build/marking-quality-<model>.txt.
 */
class MarkingQualityTest {
    private class Case(val question: String, val points: List<String>, val answer: String, val expected: List<Boolean>)

    private val cases = listOf(
        Case("Describe the motion of an oscillator that is displaced and released when it is (a) lightly damped and (b) critically damped.",
            listOf("Light: oscillates with amplitude gradually decreasing", "Critical: returns to equilibrium in the shortest time without oscillating"),
            "If it's lightly damped it keeps swinging back and forth but each swing gets a bit smaller. Critically damped it just goes back to the middle as fast as possible and doesn't swing past.",
            listOf(true, true)),
        Case("Describe the motion of an oscillator that is displaced and released when it is (a) lightly damped and (b) critically damped.",
            listOf("Light: oscillates with amplitude gradually decreasing", "Critical: returns to equilibrium in the shortest time without oscillating"),
            "Lightly damped it stops straight away. Critically damped it keeps oscillating forever.",
            listOf(false, false)),
        Case("Describe the motion of an oscillator that is displaced and released when it is (a) lightly damped and (b) critically damped.",
            listOf("Light: oscillates with amplitude gradually decreasing", "Critical: returns to equilibrium in the shortest time without oscillating"),
            "Lightly damped: the oscillations slowly die away. Critically damped: it oscillates a few times and then stops.",
            listOf(true, false)),
        Case("Explain why ultrasound cannot image structures behind the lungs.",
            listOf("Tissue and air have very different acoustic impedances", "So almost all the ultrasound is reflected at the boundary, and little reaches deeper structures"),
            "The lungs are full of air, and air and soft tissue have hugely different impedance, so nearly all the sound bounces back at the edge and hardly any gets through.",
            listOf(true, true)),
        Case("Explain why ultrasound cannot image structures behind the lungs.",
            listOf("Tissue and air have very different acoustic impedances", "So almost all the ultrasound is reflected at the boundary, and little reaches deeper structures"),
            "The lungs absorb the ultrasound because they are soft.",
            listOf(false, false)),
        Case("Explain why ultrasound cannot image structures behind the lungs.",
            listOf("Tissue and air have very different acoustic impedances", "So almost all the ultrasound is reflected at the boundary, and little reaches deeper structures"),
            "Air and tissue have very different acoustic impedances.",
            listOf(true, false)),
        Case("Explain why a data logger would suit an investigation of the temperature of cooling water over 30 minutes.",
            listOf("Records readings automatically at regular intervals", "Many readings with no reaction-time error / frees the experimenter"),
            "It takes a temperature reading by itself every few seconds so you don't have to sit and watch it, and there's no human timing error.",
            listOf(true, true)),
        Case("Explain why a data logger would suit an investigation of the temperature of cooling water over 30 minutes.",
            listOf("Records readings automatically at regular intervals", "Many readings with no reaction-time error / frees the experimenter"),
            "It is more accurate than a thermometer.",
            listOf(false, false)),
        Case("Explain one advantage of paging over storing each program in a single contiguous block of memory.",
            listOf("Pages can be placed in any free frames/non-contiguous locations", "So no large gap is needed and less memory is wasted by gaps/fragments"),
            "A program's pages can go into whichever frames are free, they don't need to be next to each other, so you don't need one big empty block and less space is wasted.",
            listOf(true, true)),
        Case("Explain one advantage of paging over storing each program in a single contiguous block of memory.",
            listOf("Pages can be placed in any free frames/non-contiguous locations", "So no large gap is needed and less memory is wasted by gaps/fragments"),
            "Paging makes the program run faster.",
            listOf(false, false)),
        Case("Give two advantages of fibre optic cable over copper cable.",
            listOf("Higher bandwidth / faster data transfer", "Not affected by electrical interference", "Signal travels longer distances without loss"),
            "It can carry much more data per second, and it isn't affected by electromagnetic interference.",
            listOf(true, true, false)),
        Case("Give two advantages of fibre optic cable over copper cable.",
            listOf("Higher bandwidth / faster data transfer", "Not affected by electrical interference", "Signal travels longer distances without loss"),
            "It's cheaper and easier to install.",
            listOf(false, false, false)),
        Case("Give an example of a task that suits parallel processing and explain why.",
            listOf("A suitable task, e.g. weather forecasting, rendering, image processing, simulations", "It can be split into independent parts that run at the same time"),
            "Rendering the frames of an animated film, because each frame can be worked on separately at the same time on different cores.",
            listOf(true, true)),
        Case("Give an example of a task that suits parallel processing and explain why.",
            listOf("A suitable task, e.g. weather forecasting, rendering, image processing, simulations", "It can be split into independent parts that run at the same time"),
            "Typing a letter, because it is quicker.",
            listOf(false, false)),
        Case("State the two conditions for a rigid body to be in equilibrium.",
            listOf("The resultant force is zero", "The sum of the moments about any point is zero"),
            "All the forces add up to nothing, and the turning effects about any point cancel out.",
            listOf(true, true)),
        Case("State the two conditions for a rigid body to be in equilibrium.",
            listOf("The resultant force is zero", "The sum of the moments about any point is zero"),
            "It must not be moving and it must be resting on the ground.",
            listOf(false, false)),
        Case("Explain how the scientific community validates a new experimental result.",
            listOf("Peer review: other scientists check the method and conclusions", "Independent reproduction: other groups repeat the experiment and get the same results"),
            "Other scientists read and check the paper before it's published, and other labs repeat the experiment to see if they get the same thing.",
            listOf(true, true)),
        Case("Explain how the scientific community validates a new experimental result.",
            listOf("Peer review: other scientists check the method and conclusions", "Independent reproduction: other groups repeat the experiment and get the same results"),
            "It gets published in a newspaper so everyone knows about it.",
            listOf(false, false)),
        Case("Prove that the product of two odd numbers is always odd.",
            listOf("Let the numbers be 2m + 1 and 2n + 1, with m, n integers", "Product = 4mn + 2m + 2n + 1", "= 2(2mn + m + n) + 1, which is odd"),
            "Odd numbers are 2a+1 and 2b+1 for whole numbers a and b. Multiplying gives 4ab+2a+2b+1 = 2(2ab+a+b)+1, which is one more than an even number, so it's odd.",
            listOf(true, true, true)),
        Case("Prove that the product of two odd numbers is always odd.",
            listOf("Let the numbers be 2m + 1 and 2n + 1, with m, n integers", "Product = 4mn + 2m + 2n + 1", "= 2(2mn + m + n) + 1, which is odd"),
            "3 x 5 = 15 and 7 x 9 = 63 are both odd, so it always works.",
            listOf(false, false, false)),
    )

    @Test fun marksLikeAnExaminer() {
        val lib = System.getenv("LLM_TEST_LIB")?.let(::File)
        val model = System.getenv("LLM_TEST_MODEL")?.let(::File)
        assumeTrue("set LLM_TEST_LIB and LLM_TEST_MODEL to run", lib?.exists() == true && model?.exists() == true)
        System.load(lib!!.absolutePath)
        LlamaNative.init(lib.parent)
        val threads = System.getenv("LLM_TEST_THREADS")?.toIntOrNull() ?: 4
        // LLM_TEST_BRIEF=1: verdicts only, as the 27B marks (see MarkingPrompt.SYSTEM_BRIEF).
        val brief = System.getenv("LLM_TEST_BRIEF") == "1"
        val system = MarkingPrompt.system(brief)
        val h = LlamaNative.load(model!!.absolutePath, Llm.CONTEXT, threads)
        check(h != 0L) { "the model should load" }
        var right = 0
        var total = 0
        var falseYes = 0
        var falseNo = 0
        var readMs = 0L
        var writeMs = 0L
        var aheadMs = 0L
        var promptTokens = 0
        var leftTokens = 0
        var outChars = 0
        val log = StringBuilder()
        for ((n, c) in cases.withIndex()) {
            val card = QuestionCard("q$n", "p", c.question, emptyList(), -1, emptyList(), null, false, points = c.points.map { MarkPoint(it, emptyList()) })
            val prompt = Llm.prompt(system, MarkingPrompt.build(card, card.points.indices.toList(), c.answer))
            // As the app does: the instructions and the question are read while the student types.
            val ahead = System.nanoTime()
            check(LlamaNative.prefill(h, Llm.promptStart(system, MarkingPrompt.start(card)).toByteArray())) { "read ahead" }
            aheadMs += (System.nanoTime() - ahead) / 1_000_000
            val start = System.nanoTime()
            var readAt = 0L
            var total0 = 0
            var from = -1
            val listener = object : LlamaNative.TextListener {
                override fun onText(bytes: ByteArray) {}
                override fun onProgress(done: Int, total: Int) {
                    total0 = total
                    if (from < 0) from = if (done < total) done else 0
                    if (done == total) readAt = System.nanoTime()
                }
            }
            val reply = String(LlamaNative.generate(h, prompt.toByteArray(), MarkingPrompt.maxTokens(brief, c.points.size), 0f, 1, 1f, 0f, 0f, 0, 0, listener), Charsets.UTF_8).trim()
            val end = System.nanoTime()
            readMs += (readAt - start) / 1_000_000
            writeMs += (end - readAt) / 1_000_000
            promptTokens += total0
            leftTokens += total0 - maxOf(from, 0)
            outChars += reply.length
            val got = MarkingPrompt.parse(reply, final = true)
            log.append("\n# ${c.question.take(70)}\n  answer: ${c.answer.take(90)}\n  reply: ${reply.replace("\n", " | ")}\n")
            for ((i, want) in c.expected.withIndex()) {
                // A point it gives no verdict on keeps the keyword marking, as in the app: no mark.
                val v = got[i + 1] ?: false
                total++
                if (v == want) right++ else if (v) falseYes++ else falseNo++
                log.append("  point ${i + 1}: expected ${if (want) "YES" else "NO"}, got ${got[i + 1]?.let { if (it) "YES" else "NO" } ?: "nothing (no mark)"}${if (v == want) "" else "   <-- wrong"}\n")
            }
        }
        LlamaNative.free(h)
        val n = cases.size
        val summary = "${model.name}${if (brief) " (verdicts only)" else ""}: $right/$total verdicts right ($falseYes marks given wrongly, $falseNo missed); " +
            "per answer: read ahead ${"%.1f".format(aheadMs / 1000.0 / n)}s while typing, then after Mark read " +
            "${leftTokens / n} of ${promptTokens / n} tokens in ${"%.1f".format(readMs / 1000.0 / n)}s and wrote in " +
            "${"%.1f".format(writeMs / 1000.0 / n)}s"
        println(summary)
        File("build").mkdirs()
        File("build/marking-quality-${model.nameWithoutExtension}${if (brief) "-brief" else ""}.txt").writeText(summary + "\n" + log)
    }
}
