package com.scrollrevise.app.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class PackFormatException(message: String) : Exception(message)

/**
 * Reads a subject pack from JSON. Format (see README for the full description):
 *
 * {
 *   "id": "bio-cells", "name": "Biology – Cells", "description": "optional",
 *   "cards": [
 *     { "type": "info", "title": "optional", "text": "..." },
 *     { "type": "question", "question": "...", "choices": ["A", "B"], "answer": 0, "explanation": "optional" },
 *     { "type": "question", "question": "...", "answer": "mitochondria", "also_accept": ["mitochondrion"] },
 *     { "type": "question", "question": "g on Earth in m s^-2?", "answer": "9.81", "tolerance": "2%" },
 *     { "type": "written", "question": "Explain ...", "marks": 2, "model_answer": "...",
 *       "points": [ { "text": "mark scheme point", "keywords": ["phrase", "other wording", "prefix*"] } ] }
 *   ]
 * }
 * Optional "subject" groups packs (topics) under one subject on the home screen.
 */
object PackParser {

    /**
     * @param imageRoot prefix for card "image" paths: "asset:packs/" for built-in packs, or
     *   "file:/…/packs/<id>/" for packs imported from a .zip.
     */
    fun parse(json: String, builtIn: Boolean, imageRoot: String = ""): Pack {
        val root = try {
            JSONObject(json.trim().removePrefix("﻿"))
        } catch (e: JSONException) {
            throw PackFormatException("That file isn't valid JSON (${e.message}).")
        }

        val name = root.optString("name").trim().ifEmpty {
            throw PackFormatException("The pack needs a \"name\".")
        }
        val packId = slug(root.optString("id").ifBlank { name })
        if (packId.isEmpty()) throw PackFormatException("The pack \"id\" must contain letters or numbers.")

        val cardsJson = root.optJSONArray("cards")
            ?: throw PackFormatException("The pack needs a \"cards\" list.")

        val usedIds = HashSet<String>()
        val cards = ArrayList<Card>(cardsJson.length())
        var lastInfoId: String? = null
        for (i in 0 until cardsJson.length()) {
            val obj = cardsJson.optJSONObject(i)
                ?: throw PackFormatException("Card ${i + 1} isn't an object { ... }.")
            val card = parseCard(obj, i, packId, usedIds, imageRoot, lastInfoId).let { c ->
                if (c is QuestionCard) c.copy(variants = parseVariants(obj, i, packId, imageRoot, lastInfoId)) else c
            }
            if (card is InfoCard) lastInfoId = card.id
            cards += card
        }
        if (cards.isEmpty()) throw PackFormatException("The pack has no cards.")

        // "about" may point at an info card by its id; check those all exist.
        val infoIds = cards.filterIsInstance<InfoCard>().map { it.id }.toSet()
        for ((i, c) in cards.withIndex()) {
            if (c is QuestionCard && c.infoId != null && c.infoId !in infoIds) {
                throw PackFormatException("Card ${i + 1}: \"about\" doesn't match the id of any info card in this pack.")
            }
        }

        return Pack(
            id = packId,
            name = name,
            description = root.optString("description").trim(),
            cards = cards,
            builtIn = builtIn,
            subject = root.optString("subject").trim(),
        )
    }

    /**
     * A question's other versions ("variants"): each is read as a question of the same kind, from its own
     * wording, answers or mark points and explanation (everything else is shared with the main version).
     */
    /** The formula sheet lines a question shows: those for every version, then this version's own. */
    private fun formulasOf(obj: JSONObject): List<String> =
        (stringList(obj.optJSONArray("formulas")) + stringList(obj.optJSONArray("own_formulas"))).distinct()

    private fun parseVariants(obj: JSONObject, index: Int, packId: String, imageRoot: String, lastInfoId: String?): List<QuestionVariant> {
        val list = obj.optJSONArray("variants") ?: return emptyList()
        val own = setOf("question", "prompt", "choices", "answer", "also_accept", "explanation", "points", "model_answer", "tolerance", "marks",
            "own_formulas")
        return (0 until list.length()).map { k ->
            val v = list.optJSONObject(k) ?: throw PackFormatException("Card ${index + 1}: version ${k + 2} isn't an object { ... }.")
            val merged = JSONObject(obj.toString())
            merged.remove("variants")
            merged.remove("id")
            own.forEach { merged.remove(it) }
            v.keys().forEach { key -> merged.put(key, v.get(key)) }
            val q = parseCard(merged, index, packId, HashSet(), imageRoot, lastInfoId) as? QuestionCard
                ?: throw PackFormatException("Card ${index + 1}: version ${k + 2} must be a question too.")
            QuestionVariant(q.prompt, q.choices, q.correctChoice, q.accepted, q.explanation, q.points, q.marks, q.modelAnswer, q.tolerance,
                q.formulas)
        }
    }

    private fun parseCard(
        obj: JSONObject,
        index: Int,
        packId: String,
        usedIds: MutableSet<String>,
        imageRoot: String,
        lastInfoId: String?,
    ): Card {
        val where = "Card ${index + 1}"
        val image = imagePath(obj, where, imageRoot)
        val type = obj.optString("type").trim().lowercase().ifEmpty {
            // Be forgiving: guess the type from the fields that are present.
            when {
                obj.has("points") -> "written"
                obj.has("question") || obj.has("answer") -> "question"
                else -> "info"
            }
        }
        return when (type) {
            "info", "fact", "note" -> {
                val text = obj.optString("text").trim().ifEmpty {
                    throw PackFormatException("$where (info) needs some \"text\".")
                }
                val title = obj.optString("title").trim().ifEmpty { null }
                InfoCard(cardId(obj, packId, "i:" + (title ?: "") + text, usedIds), packId, title, text, image,
                    tier = tier(obj, where), example = obj.optBoolean("example", false),
                    worked = obj.optJSONObject("worked")?.let { skillVersion(it, "$where (worked example)") })
            }

            "question", "q" -> {
                val prompt = (obj.optString("question").ifBlank { obj.optString("prompt") }).trim().ifEmpty {
                    throw PackFormatException("$where needs a \"question\".")
                }
                val choices = stringList(obj.optJSONArray("choices"))
                val answer = obj.opt("answer")
                    ?: throw PackFormatException("$where (\"$prompt\") needs an \"answer\".")
                val explanation = obj.optString("explanation").trim().ifEmpty { null }
                val strict = obj.optBoolean("strict", false)
                val id = cardId(obj, packId, "q:$prompt", usedIds)
                val about = obj.optString("about").trim()
                val infoId = if (about.isNotEmpty()) "$packId/$about" else lastInfoId

                if (choices.isNotEmpty()) {
                    if (choices.size < 2) throw PackFormatException("$where needs at least 2 \"choices\".")
                    val correct = when (answer) {
                        is Number -> answer.toInt()
                        else -> {
                            // Matching the text of a choice wins; otherwise allow "2" to mean index 2.
                            val text = answer.toString().trim()
                            choices.indexOfFirst { it.equals(text, ignoreCase = true) }
                                .takeIf { it >= 0 } ?: text.toIntOrNull() ?: -1
                        }
                    }
                    if (correct !in choices.indices) {
                        throw PackFormatException(
                            "$where: \"answer\" must be the position of the right choice (0 = first) or exactly match one of the choices."
                        )
                    }
                    QuestionCard(
                        id, packId, prompt, choices, correct, emptyList(), explanation, strict, infoId, image,
                        calculator = obj.optBoolean("calculator", false),
                        formulas = formulasOf(obj),
                        tier = tier(obj, where),
                    )
                } else {
                    val accepted = buildList {
                        when (answer) {
                            is JSONArray -> addAll(stringList(answer))
                            else -> add(answer.toString().trim())
                        }
                        addAll(stringList(obj.optJSONArray("also_accept")))
                    }.filter { it.isNotEmpty() }.distinct()
                    if (accepted.isEmpty()) throw PackFormatException("$where (\"$prompt\") has an empty \"answer\".")
                    QuestionCard(
                        id, packId, prompt, emptyList(), -1, accepted, explanation, strict, infoId, image,
                        tolerance = tolerance(obj, where),
                        calculator = obj.optBoolean("calculator", false),
                        formulas = formulasOf(obj),
                        tier = tier(obj, where),
                    )
                }
            }

            "written", "long", "text" -> {
                val prompt = (obj.optString("question").ifBlank { obj.optString("prompt") }).trim().ifEmpty {
                    throw PackFormatException("$where needs a \"question\".")
                }
                val pointsJson = obj.optJSONArray("points")
                    ?: throw PackFormatException("$where (written) needs a \"points\" list: the mark scheme.")
                val points = (0 until pointsJson.length()).map { k ->
                    val pt = pointsJson.optJSONObject(k)
                        ?: throw PackFormatException("$where: mark point ${k + 1} must be { \"text\": ..., \"keywords\": [...] }.")
                    val text = pt.optString("text").trim().ifEmpty {
                        throw PackFormatException("$where: mark point ${k + 1} needs \"text\".")
                    }
                    val keywords = stringList(pt.optJSONArray("keywords"))
                    if (keywords.isEmpty()) throw PackFormatException("$where: mark point ${k + 1} needs some \"keywords\".")
                    MarkPoint(text, keywords)
                }
                if (points.isEmpty()) throw PackFormatException("$where (written) has no mark points.")
                val marks = obj.optInt("marks", points.size)
                if (marks !in 1..points.size) {
                    throw PackFormatException("$where: \"marks\" must be between 1 and the number of points (${points.size}).")
                }
                val about = obj.optString("about").trim()
                QuestionCard(
                    id = cardId(obj, packId, "w:$prompt", usedIds),
                    packId = packId,
                    prompt = prompt,
                    choices = emptyList(),
                    correctChoice = -1,
                    accepted = emptyList(),
                    explanation = obj.optString("explanation").trim().ifEmpty { null },
                    strict = false,
                    infoId = if (about.isNotEmpty()) "$packId/$about" else lastInfoId,
                    image = image,
                    points = points,
                    marks = marks,
                    modelAnswer = obj.optString("model_answer").trim().ifEmpty { null },
                    calculator = obj.optBoolean("calculator", false),
                    formulas = formulasOf(obj),
                        tier = tier(obj, where),
                )
            }

            "skill" -> {
                // A maths skill: built versions, each a question with its steps, answer boxes and slips (tools/skills.py).
                val title = obj.optString("title").trim().ifEmpty { obj.optString("question").trim() }
                    .ifEmpty { throw PackFormatException("$where (skill) needs a \"title\".") }
                val list = obj.optJSONArray("instances")
                    ?: throw PackFormatException("$where (skill \"$title\") needs its \"instances\".")
                val versions = (0 until list.length()).map { k ->
                    skillVersion(list.optJSONObject(k) ?: throw PackFormatException("$where: version ${k + 1} isn't an object."),
                        "$where (skill \"$title\") version ${k + 1}")
                }
                if (versions.isEmpty()) throw PackFormatException("$where (skill \"$title\") has no versions.")
                val first = versions.first()
                QuestionCard(
                    id = cardId(obj, packId, "s:$title", usedIds),
                    packId = packId,
                    prompt = first.question,
                    choices = emptyList(),
                    correctChoice = -1,
                    accepted = emptyList(),
                    explanation = first.explanation,
                    strict = false,
                    infoId = lastInfoId,
                    image = image,
                    calculator = obj.optBoolean("calculator", false),
                    formulas = formulasOf(obj),
                    tier = tier(obj, where),
                    skillVersions = versions,
                    skillVersion = first,
                )
            }

            else -> throw PackFormatException("$where has unknown type \"$type\" (use \"info\", \"question\", \"written\" or \"skill\").")
        }
    }

    private fun skillVersion(o: JSONObject, where: String): SkillVersion {
        fun line(j: JSONObject?, what: String): BoxedLine {
            j ?: throw PackFormatException("$where: missing its $what.")
            val boxes = j.optJSONArray("boxes") ?: JSONArray()
            return BoxedLine(j.optString("text"), mark = j.optString("mark", if (what == "answer") "A1" else "M1"),
                alternatives = stringList(j.optJSONArray("or")), boxes = (0 until boxes.length()).map { k ->
                val b = boxes.getJSONObject(k)
                val answer = b.optString("answer").trim().ifEmpty { throw PackFormatException("$where: a box in its $what has no answer.") }
                AnswerBox(
                    answer = answer,
                    expression = b.optString("kind") == "expression",
                    exact = b.optBoolean("exact", false),
                    sf = b.optInt("sf", 0),
                    dp = b.optInt("dp", 0),
                    tolerance = b.optString("tolerance").trim().removeSuffix("%").trim().toDoubleOrNull()?.let { it / 100 } ?: 0.0,
                    choices = stringList(b.optJSONArray("choices")),
                )
            })
        }
        val steps = o.optJSONArray("steps") ?: JSONArray()
        val slips = o.optJSONArray("slips") ?: JSONArray()
        return SkillVersion(
            question = o.optString("question").trim().ifEmpty { throw PackFormatException("$where has no question.") },
            diagram = o.optString("diagram").trim().ifEmpty { null },
            steps = (0 until steps.length()).map { line(steps.optJSONObject(it), "step ${it + 1}") },
            answer = line(o.optJSONObject("answer"), "answer"),
            explanation = o.optString("explanation").trim().ifEmpty { null },
            slips = (0 until slips.length()).map { k -> slips.getJSONObject(k).let { Slip(it.optString("answer"), it.optString("message")) } },
        )
    }

    /** "tier": "core" (default), "exam" or "stretch". */
    private fun tier(obj: JSONObject, where: String): Tier =
        Tier.parse(obj.optString("tier")) ?: throw PackFormatException("$where: \"tier\" must be core, exam or stretch.")

    /** "tolerance": 0.02, "2%" or "2 %" → 0.02 (relative error allowed for numeric answers). */
    private fun tolerance(obj: JSONObject, where: String): Double {
        val raw = obj.opt("tolerance") ?: return 0.0
        val value = when (raw) {
            is Number -> raw.toDouble()
            else -> {
                val t = raw.toString().trim()
                if (t.endsWith("%")) t.removeSuffix("%").trim().toDoubleOrNull()?.div(100) else t.toDoubleOrNull()
            }
        }
        if (value == null || value < 0 || value >= 1) {
            throw PackFormatException("$where: \"tolerance\" should be like 0.02 or \"2%\".")
        }
        return value
    }

    /** A relative path inside the pack ("images/cell.gif"); never allowed to point outside it. */
    private fun imagePath(obj: JSONObject, where: String, imageRoot: String): String? {
        val path = obj.optString("image").trim().replace('\\', '/').ifEmpty { return null }
        if (path.startsWith("/") || ":" in path || path.split('/').any { it == ".." }) {
            throw PackFormatException("$where: \"image\" must be a file name inside the pack, like \"images/cell.gif\".")
        }
        return imageRoot + path
    }

    /** Stable id so progress survives edits/reordering of a pack. */
    private fun cardId(obj: JSONObject, packId: String, content: String, used: MutableSet<String>): String {
        val base = obj.optString("id").trim().ifEmpty { "auto-" + stableHash(content) }
        var id = base
        var n = 2
        while (!used.add(id)) id = "$base-${n++}"
        return "$packId/$id"
    }

    private fun stringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { arr.opt(it)?.toString()?.trim().orEmpty() }.filter { it.isNotEmpty() }
    }

    fun slug(s: String): String =
        s.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(48)

    /** FNV-1a, so ids are identical on every device and Android version. */
    private fun stableHash(s: String): String {
        var h = 0xcbf29ce484222325uL
        for (c in s) {
            h = h xor c.code.toULong()
            h *= 0x100000001b3uL
        }
        return h.toString(16).take(12)
    }
}
