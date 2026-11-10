package com.scrollrevise.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class PackParserTest {

    private fun assetPacks(): List<File> {
        // Unit tests run with the module directory as working directory.
        val dir = listOf(File("src/main/assets/packs"), File("app/src/main/assets/packs")).first { it.isDirectory }
        return dir.listFiles { f -> f.name.endsWith(".json") }!!.sortedBy { it.name }
    }

    @Test fun builtInSamplePacksParseAndAreSensible() {
        val files = assetPacks()
        assertTrue(files.size >= 2)
        val ids = HashSet<String>()
        for (f in files) {
            val pack = PackParser.parse(f.readText(), builtIn = true)
            assertTrue(pack.cards.size >= 10)
            assertTrue("pack starts with info", pack.cards.first() is InfoCard)
            for (c in pack.cards) {
                assertTrue("duplicate id ${c.id}", ids.add(c.id))
                if (c is QuestionCard) {
                    if (c.isMultipleChoice) assertTrue(c.correctChoice in c.choices.indices)
                    else {
                        // Every typed question must accept its own displayed answer.
                        assertTrue(AnswerMarker.mark(c.displayAnswer, c).isCorrect)
                    }
                }
            }
        }
    }

    @Test fun multipleChoiceAnswerByIndexOrText() {
        val pack = PackParser.parse(
            """{"name":"T","cards":[
                {"type":"question","question":"Q1","choices":["a","b","c"],"answer":2},
                {"type":"question","question":"Q2","choices":["Red","Blue"],"answer":"blue"},
                {"type":"question","question":"Q3","choices":["True","False"],"answer":false},
                {"type":"question","question":"Q4","choices":["1","2","3"],"answer":"3"}
            ]}""",
            builtIn = false,
        )
        val q = pack.cards.map { it as QuestionCard }
        assertEquals(2, q[0].correctChoice)
        assertEquals(1, q[1].correctChoice)
        assertEquals(1, q[2].correctChoice)
        assertEquals("matching text wins over index", 2, q[3].correctChoice)
    }

    @Test fun typedAnswersAndDefaults() {
        val pack = PackParser.parse(
            """{"name":"My Pack!","cards":[
                {"text":"no type given, so info"},
                {"question":"Capital of France?","answer":["Paris"],"also_accept":["paris france"]}
            ]}""",
            builtIn = false,
        )
        assertEquals("my-pack", pack.id)
        assertTrue(pack.cards[0] is InfoCard)
        val q = pack.cards[1] as QuestionCard
        assertEquals(listOf("Paris", "paris france"), q.accepted)
        assertTrue(q.id.startsWith("my-pack/auto-"))
    }

    @Test fun autoIdsAreStableAndUnique() {
        val json = """{"name":"P","cards":[{"text":"same"},{"text":"same"}]}"""
        val a = PackParser.parse(json, false)
        val b = PackParser.parse(json, false)
        assertEquals(a.cards.map { it.id }, b.cards.map { it.id })
        assertEquals(2, a.cards.map { it.id }.toSet().size)
    }

    @Test fun friendlyErrors() {
        fun expectError(json: String, contains: String) {
            try {
                PackParser.parse(json, false)
                fail("expected error for $json")
            } catch (e: PackFormatException) {
                assertTrue("'${e.message}' should mention '$contains'", e.message!!.contains(contains))
            }
        }
        expectError("not json", "valid JSON")
        expectError("""{"cards":[]}""", "name")
        expectError("""{"name":"x"}""", "cards")
        expectError("""{"name":"x","cards":[]}""", "no cards")
        expectError("""{"name":"x","cards":[{"type":"question","question":"q"}]}""", "answer")
        expectError("""{"name":"x","cards":[{"type":"question","question":"q","choices":["a","b"],"answer":"c"}]}""", "answer")
        expectError("""{"name":"x","cards":[{"type":"poem","text":"t"}]}""", "unknown type")
    }
}
