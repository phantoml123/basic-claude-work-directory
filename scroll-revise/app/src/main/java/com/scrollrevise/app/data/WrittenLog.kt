package com.scrollrevise.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Every written (explain/describe) answer you give: the question, your answer word for word, and the
 * marks it got. Kept on the phone, one entry per question version (a later attempt replaces an
 * earlier one, so an export never lists the same question twice). Exported per subject as a Word
 * document of plain question / answer / mark entries.
 */
class WrittenLog(private val file: File) {
    data class Entry(
        val cardId: String,
        val variant: Int,
        val subject: String,
        val topic: String,
        /** Where the topic comes in the subject (for ordering the export). */
        val topicOrder: Int,
        val question: String,
        val answer: String,
        val marks: Int,
        val outOf: Int,
        val at: Long,
    ) {
        val key get() = "$cardId#$variant"
    }

    private var cache: MutableMap<String, Entry>? = null

    @Synchronized
    fun all(): List<Entry> = load().values.sortedBy { it.at }

    /** Record (or update, e.g. when the AI marker adds a mark) the answer to one question version. */
    @Synchronized
    fun record(e: Entry) {
        if (e.answer.isBlank()) return
        val map = load()
        val old = map[e.key]
        // A re-marking of the same attempt keeps its time; a new attempt replaces the old one.
        map[e.key] = if (old != null && old.answer == e.answer) e.copy(at = old.at) else e
        save(map)
    }

    fun subjects(): List<String> = all().map { it.subject }.distinct().sorted()

    fun count(subject: String) = all().count { it.subject == subject }

    @Synchronized
    fun clear() {
        cache = mutableMapOf()
        file.delete()
    }

    private fun load(): MutableMap<String, Entry> {
        cache?.let { return it }
        val map = LinkedHashMap<String, Entry>()
        runCatching {
            val a = JSONArray(file.readText())
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val e = Entry(
                    o.getString("card"), o.optInt("variant", 0), o.getString("subject"), o.getString("topic"),
                    o.optInt("order", 0), o.getString("question"), o.getString("answer"), o.getInt("marks"),
                    o.getInt("outOf"), o.getLong("at"),
                )
                map[e.key] = e
            }
        }
        cache = map
        return map
    }

    private fun save(map: Map<String, Entry>) {
        val a = JSONArray()
        for (e in map.values) {
            a.put(
                JSONObject().put("card", e.cardId).put("variant", e.variant).put("subject", e.subject).put("topic", e.topic)
                    .put("order", e.topicOrder).put("question", e.question).put("answer", e.answer).put("marks", e.marks)
                    .put("outOf", e.outOf).put("at", e.at),
            )
        }
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(a.toString())
        tmp.renameTo(file)
    }

    /**
     * One subject's answers as a Word document: a title, then each topic (in specification order) with
     * its questions, the answers given and the marks awarded. Nothing about how the revision was done.
     */
    fun exportDocx(subject: String, out: File, zone: ZoneId = ZoneId.systemDefault()) {
        val entries = all().filter { it.subject == subject }
        val day = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK)
        val doc = Docx()
        doc.title("$subject: written answers")
        val total = entries.sumOf { it.marks }
        val possible = entries.sumOf { it.outOf }
        if (entries.isNotEmpty()) {
            val first = Instant.ofEpochMilli(entries.minOf { it.at }).atZone(zone).toLocalDate()
            val last = Instant.ofEpochMilli(entries.maxOf { it.at }).atZone(zone).toLocalDate()
            val span = if (first == last) "on ${day.format(first)}" else "between ${day.format(first)} and ${day.format(last)}"
            doc.paragraph(
                "${entries.size} question${if (entries.size == 1) "" else "s"} answered $span: $total out of $possible marks " +
                    "(${if (possible > 0) 100 * total / possible else 0}%).",
            )
        } else {
            doc.paragraph("No written answers yet.")
        }
        var n = 0
        for ((topic, list) in entries.groupBy { it.topic }.entries.sortedBy { (_, l) -> l.first().topicOrder }) {
            doc.heading(topic)
            for (e in list.sortedBy { it.at }) {
                n++
                val date = day.format(Instant.ofEpochMilli(e.at).atZone(zone).toLocalDate())
                doc.question("Question $n", "[${e.outOf} mark${if (e.outOf == 1) "" else "s"}]  $date")
                doc.paragraph(e.question)
                doc.labelled("Answer: ", e.answer)
                doc.labelled("Mark: ", "${e.marks} / ${e.outOf}")
            }
        }
        doc.write(out)
    }
}
