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
 *     { "type": "question", "question": "...", "answer": "mitochondria", "also_accept": ["mitochondrion"] }
 *   ]
 * }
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
            val card = parseCard(obj, i, packId, usedIds, imageRoot, lastInfoId)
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
        )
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
            if (obj.has("question") || obj.has("answer")) "question" else "info"
        }
        return when (type) {
            "info", "fact", "note" -> {
                val text = obj.optString("text").trim().ifEmpty {
                    throw PackFormatException("$where (info) needs some \"text\".")
                }
                val title = obj.optString("title").trim().ifEmpty { null }
                InfoCard(cardId(obj, packId, "i:" + (title ?: "") + text, usedIds), packId, title, text, image)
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
                    QuestionCard(id, packId, prompt, choices, correct, emptyList(), explanation, strict, infoId, image)
                } else {
                    val accepted = buildList {
                        when (answer) {
                            is JSONArray -> addAll(stringList(answer))
                            else -> add(answer.toString().trim())
                        }
                        addAll(stringList(obj.optJSONArray("also_accept")))
                    }.filter { it.isNotEmpty() }.distinct()
                    if (accepted.isEmpty()) throw PackFormatException("$where (\"$prompt\") has an empty \"answer\".")
                    QuestionCard(id, packId, prompt, emptyList(), -1, accepted, explanation, strict, infoId, image)
                }
            }

            else -> throw PackFormatException("$where has unknown type \"$type\" (use \"info\" or \"question\").")
        }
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
