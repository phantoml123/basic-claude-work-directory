package com.scrollrevise.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.ZoneId
import java.util.zip.ZipFile

class WrittenLogTest {
    private val dir = Files.createTempDirectory("written").toFile()
    private fun log() = WrittenLog(File(dir, "written.json"))
    private val utc = ZoneId.of("UTC")

    private fun entry(card: String, answer: String, marks: Int, at: Long, subject: String = "Physics A (H556)", variant: Int = 0) =
        WrittenLog.Entry(card, variant, subject, "4.4 Waves", 3, "Explain why the waves are coherent.", answer, marks, 2, at)

    @Test fun aReMarkUpdatesTheAttemptAndANewAttemptReplacesIt() {
        val log = log()
        log.record(entry("a", "Same frequency", 1, 1000))
        log.record(entry("a", "Same frequency", 2, 5000)) // the AI marker found another mark
        assertEquals(1, log.all().size)
        assertEquals(2, log.all().single().marks)
        assertEquals(1000, log.all().single().at)
        log.record(entry("a", "Constant phase difference and same frequency", 2, 9000))
        assertEquals(1, log.all().size)
        assertEquals(9000, log.all().single().at)
        // Another version of the same card is a different question.
        log.record(entry("a", "Fixed phase relationship", 1, 9500, variant = 1))
        assertEquals(2, log.all().size)
        // Blank answers aren't kept, and everything survives reloading.
        log.record(entry("b", "  ", 0, 9600))
        assertEquals(2, log().all().size)
    }

    @Test fun eachSubjectExportsItsOwnPlainQuestionAnswerMarkDocument() {
        val log = log()
        log.record(entry("a", "They have the same frequency & a constant phase difference <so> they interfere.", 2, 1_700_000_000_000))
        log.record(entry("c", "Recursion uses a stack", 1, 1_700_000_100_000, subject = "Computer Science (H446)"))
        assertEquals(listOf("Computer Science (H446)", "Physics A (H556)"), log.subjects())
        val out = File(dir, "physics.docx")
        log.exportDocx("Physics A (H556)", out, utc)
        ZipFile(out).use { zip ->
            val names = zip.entries().toList().map { it.name }.toSet()
            assertTrue(names.containsAll(listOf("[Content_Types].xml", "_rels/.rels", "word/document.xml", "word/styles.xml")))
            val xml = zip.getInputStream(zip.getEntry("word/document.xml")).readBytes().toString(Charsets.UTF_8)
            assertTrue(xml.contains("Physics A (H556): written answers"))
            assertTrue(xml.contains("4.4 Waves"))
            assertTrue(xml.contains("Explain why the waves are coherent."))
            assertTrue(xml.contains("same frequency &amp; a constant phase difference &lt;so&gt;"))
            assertTrue(xml.contains("2 / 2"))
            assertFalse(xml.contains("Recursion")) // only this subject
            for (word in listOf("game", "Game", "research", "ScrollRevise", "Shorts")) assertFalse(word, xml.contains(word))
        }
        out.copyTo(File("build/written-answers-sample.docx"), overwrite = true) // to look at by hand
    }
}
