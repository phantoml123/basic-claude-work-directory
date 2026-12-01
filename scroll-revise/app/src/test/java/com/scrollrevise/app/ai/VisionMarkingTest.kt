package com.scrollrevise.app.ai

import com.scrollrevise.app.data.BoxedLine
import com.scrollrevise.app.data.SkillVersion
import org.json.JSONArray
import org.junit.Assert.assertNotEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Can the quick model mark handwritten working? The real engine (LLM_TEST_LIB) with Bonsai 2 4B (LLM_TEST_MODEL) and
 * its vision part (LLM_TEST_MMPROJ) marks pictures of working (VISION_CASES: a cases.json listing each picture as raw RGB, its
 * question, mark scheme and the marks an examiner would give) with the app's own prompt, and says how many marks it got
 * right and how long each took. VISION_FONTS limits it to some handwriting styles; VISION_MAX_TOKENS sets the picture's
 * token limit. Opt-in and slow.
 */
class VisionMarkingTest {
    @Test fun marksHandwrittenWorking() {
        val lib = System.getenv("LLM_TEST_LIB")?.let(::File)
        val model = System.getenv("LLM_TEST_MODEL")?.let(::File)
        val mmproj = System.getenv("LLM_TEST_MMPROJ")?.let(::File)
        val cases = System.getenv("VISION_CASES")?.let(::File)
        assumeTrue("set LLM_TEST_LIB, LLM_TEST_MODEL, LLM_TEST_MMPROJ and VISION_CASES to run",
            lib?.exists() == true && model?.exists() == true && mmproj?.exists() == true && cases?.exists() == true)
        System.load(lib!!.absolutePath)
        LlamaNative.init(lib.parent)
        val threads = System.getenv("VISION_THREADS")?.toInt() ?: 4
        val h = LlamaNative.load(model!!.absolutePath, Llm.CONTEXT, threads)
        assertNotEquals(0L, h)
        val maxTokens = System.getenv("VISION_MAX_TOKENS")?.toInt() ?: 0
        var t = System.nanoTime()
        check(LlamaNative.loadVision(h, mmproj!!.absolutePath, threads, maxTokens)) { "vision didn't load" }
        println("VISION loaded in %.1f s".format((System.nanoTime() - t) / 1e9))
        val fonts = System.getenv("VISION_FONTS")?.split(',')?.toSet()

        val all = JSONArray(File(cases!!, "cases.json").readText())
        var right = 0
        var total = 0
        var exact = 0
        var n = 0
        var seconds = 0.0
        for (i in 0 until all.length()) {
            val c = all.getJSONObject(i)
            if (fonts != null && c.getString("font") !in fonts) continue
            val marks = c.getJSONArray("marks")
            val steps = (0 until marks.length()).map { k ->
                val m = marks.getJSONArray(k)
                val alts = m.getJSONArray(2)
                BoxedLine(m.getString(1), emptyList(), mark = m.getString(0), alternatives = (0 until alts.length()).map { alts.getString(it) })
            }
            val version = SkillVersion(c.getString("question"), null, steps, BoxedLine("", emptyList()), null, emptyList())

            val rgb = File(c.getString("rgb")).readBytes()
            val w = c.getInt("width")
            val hgt = c.getInt("height")
            t = System.nanoTime()
            // As AiMarker.markWorking: copy out the handwriting, then mark the copy.
            val working = String(LlamaNative.generateWithImage(h, Llm.prompt(WorkingPrompt.READ_SYSTEM, WorkingPrompt.read()).toByteArray(),
                rgb, w, hgt, WorkingPrompt.READ_TOKENS, 0f, 1, 1f, 0f, 0f, 0, null), Charsets.UTF_8).trim()
            val read = (System.nanoTime() - t) / 1e9
            val out = if (WorkingPrompt.empty(working)) steps.indices.joinToString("\n") { "${it + 1}: none - NO" }
            else String(LlamaNative.generate(h, Llm.prompt(WorkingPrompt.JUDGE_SYSTEM, WorkingPrompt.judge(c.getString("question"), version, working)).toByteArray(),
                WorkingPrompt.judgeTokens(steps.size), 0f, 1, 1f, 0f, 0f, 0, 0, null), Charsets.UTF_8).trim()
            val took = (System.nanoTime() - t) / 1e9
            println("VISION   read in %.1f s: %s".format(read, working.replace('\n', '|')))
            seconds += took
            n++
            val got = MarkingPrompt.parse(out, final = true)
            val expect = c.getJSONArray("expect")
            val verdicts = (0 until expect.length()).map { got[it + 1] }
            val ok = (0 until expect.length()).count { verdicts[it] == (expect.getInt(it) == 1) }
            right += ok
            total += expect.length()
            if (ok == expect.length()) exact++
            println("VISION %-18s %-16s %4.1f s  expect %s got %s  %s".format(c.getString("name"), c.getString("font"), took,
                (0 until expect.length()).map { expect.getInt(it) == 1 }, verdicts, out.replace('\n', ' ')))
        }
        println("VISION SUMMARY: $right of $total marks right; $exact of $n pictures all right; %.1f s each on average".format(seconds / n))
        LlamaNative.free(h)
    }
}
