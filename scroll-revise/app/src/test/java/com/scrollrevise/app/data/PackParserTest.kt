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

    @Test fun builtInPacksParseAndAreSensible() {
        val files = assetPacks()
        assertTrue(files.size >= 3)
        val ids = HashSet<String>()
        val problems = ArrayList<String>()
        fun check(ok: Boolean, msg: String) { if (!ok) problems += msg }
        for (f in files) {
            val pack = PackParser.parse(f.readText(), builtIn = true)
            assertTrue("${pack.id} has a subject", pack.subject.isNotEmpty())
            assertTrue("${pack.id} starts with info", pack.cards.first() is InfoCard)
            val position = pack.cards.withIndex().associate { (i, c) -> c.id to i }
            for (c in pack.cards) {
                assertTrue("duplicate id ${c.id}", ids.add(c.id))
                if (c is InfoCard && !c.example) {
                    // Facts are bite-sized and every one has a diagram (a skill's worked example is laid out as steps).
                    val words = c.text.split(Regex("\\s+")).size
                    check(words <= 40, "FACT '${c.title}' is $words words (max 40)")
                    check(c.image != null, "FACT '${c.title}' has no diagram")
                }
                if (c is QuestionCard) {
                    val info = c.infoId
                    assertTrue("${c.id} isn't linked to a fact", info != null && position.containsKey(info))
                    assertTrue("${c.id} comes before its fact", position.getValue(info!!) < position.getValue(c.id))
                    when {
                        c.isMultipleChoice -> assertTrue(c.correctChoice in c.choices.indices)
                        c.isWritten && c.marks > 4 -> check(false, "MARKS '${c.prompt.take(60)}' is worth ${c.marks} (max 4)")
                        c.isWritten -> {
                            // The model answer should score full marks with the automatic marker.
                            val model = c.modelAnswer
                            check(model != null, "${c.prompt} needs a model answer")
                            val hits = AnswerMarker.markWritten(model.orEmpty(), c)
                            check(
                                hits.count { it } >= c.marks,
                                "MODEL '${c.prompt.take(60)}' ${hits.count { it }}/${c.marks} missed: ${c.points.filterIndexed { i, _ -> !hits[i] }.map { it.text.take(50) }}",
                            )
                        }
                        else -> c.accepted.forEach { a ->
                            check(AnswerMarker.mark(a, c).isCorrect, "TYPED '${c.prompt.take(60)}' doesn't accept '$a'")
                        }
                    }
                }
            }
        }
        assertTrue(problems.size.toString() + " problems:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    @Test fun builtInPackImagesExist() {
        val missing = assetPacks().flatMap { f ->
            PackParser.parse(f.readText(), builtIn = true).cards.mapNotNull { c ->
                val img = (c as? InfoCard)?.image ?: (c as? QuestionCard)?.image
                img?.takeIf { !File(f.parentFile, it).isFile }
            }
        }.toSet()
        assertTrue("missing images: $missing", missing.isEmpty())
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

    @Test fun questionVersionsKeepTheirOwnAnswersAndCycleRound() {
        val pack = PackParser.parse(
            """
            {"id": "v", "name": "V", "cards": [
              {"type": "info", "text": "Acceleration is the rate of change of velocity."},
              {"type": "question", "question": "0 to 20 m/s in 5 s: acceleration?", "answer": ["4"], "explanation": "20/5", "calculator": true,
               "formulas": ["v = u + at"],
               "own_formulas": ["s = ut + ½at²"],
               "variants": [{"question": "2 to 8 m/s in 3 s: acceleration?", "answer": ["2"], "explanation": "6/3", "own_formulas": ["v² = u² + 2as"]}]},
              {"type": "question", "question": "Unit of acceleration?", "choices": ["m s⁻²", "m s⁻¹"], "answer": "m s⁻²",
               "variants": [{"question": "Which unit is acceleration measured in?", "choices": ["N", "J", "m/s²"], "answer": "m/s²"}]},
              {"type": "written", "question": "Explain acceleration.", "points": [{"text": "rate", "keywords": ["rate"]}],
               "variants": [{"question": "Define acceleration.", "points": [{"text": "change", "keywords": ["change"]}, {"text": "time", "keywords": ["time"]}], "marks": 2}]}
            ]}
            """.trimIndent(), false,
        )
        val (typed, mc, written) = pack.cards.filterIsInstance<QuestionCard>()
        assertEquals(2, typed.versions)
        val t1 = typed.withVariant(1)
        assertEquals(typed.id, t1.id)
        assertEquals("2 to 8 m/s in 3 s: acceleration?", t1.prompt)
        assertEquals(listOf("2"), t1.accepted)
        assertEquals("6/3", t1.explanation)
        assertTrue(t1.calculator)
        assertEquals(listOf("v = u + at", "v² = u² + 2as"), t1.formulas) // the shared lines, then the version's own
        assertEquals(listOf("v = u + at", "s = ut + ½at²"), typed.formulas)
        assertEquals(typed.formulas, typed.withVariant(2).formulas)
        assertTrue(mc.formulas.isEmpty())
        assertEquals(typed.prompt, typed.withVariant(2).prompt) // wraps round to the main version
        val m1 = mc.withVariant(1)
        assertEquals(2, m1.correctChoice)
        assertEquals(listOf("N", "J", "m/s²"), m1.choices)
        val w1 = written.withVariant(1)
        assertEquals(2, w1.marks)
        assertEquals(listOf("change", "time"), w1.points.map { it.text })
        assertEquals(1, written.marks)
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

    @Test fun questionsAreLinkedToTheirFactAndImagesResolve() {
        val pack = PackParser.parse(
            """{"id":"x","name":"X","cards":[
                {"type":"info","id":"f1","text":"fact 1","image":"images/one.gif"},
                {"question":"q1","answer":"a"},
                {"type":"info","id":"f2","text":"fact 2"},
                {"question":"q2","answer":"a"},
                {"question":"q3","answer":"a","about":"f1"}
            ]}""",
            builtIn = true, imageRoot = "asset:packs/",
        )
        val q = pack.cards.filterIsInstance<QuestionCard>()
        assertEquals(listOf("x/f1", "x/f2", "x/f1"), q.map { it.infoId })
        assertEquals("asset:packs/images/one.gif", (pack.cards[0] as InfoCard).image)
    }

    @Test fun imagePathsCantEscapeThePack() {
        for (bad in listOf("../secret.gif", "/sdcard/x.gif", "http://x/y.gif", "a/../../b.gif")) {
            try {
                PackParser.parse("""{"name":"X","cards":[{"text":"t","image":"$bad"}]}""", false)
                fail("accepted $bad")
            } catch (e: PackFormatException) { }
        }
        try {
            PackParser.parse("""{"name":"X","cards":[{"text":"t"},{"question":"q","answer":"a","about":"nope"}]}""", false)
            fail("accepted a bad about")
        } catch (e: PackFormatException) { }
    }
}
