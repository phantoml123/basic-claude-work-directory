package com.scrollrevise.app.detect

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A short log of what the Shorts counter saw: one line per swipe and per screen change. It only holds layout names and
 * numbers (never text from YouTube), and it only leaves the phone if you tap "Copy" and paste it somewhere yourself.
 * The counter runs in its own process, so the log is kept in a small file the home screen can read.
 */
object DetectionLog {
    private const val MAX_LINES = 150
    private val memory = ArrayDeque<String>()
    private val time = SimpleDateFormat("HH:mm:ss", Locale.US)
    private var file: File? = null
    private var writes = 0

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    /** Keep the log in the app's files (call once in each process that uses it). */
    fun init(context: Context) {
        if (file == null) file = File(context.applicationContext.filesDir, "detection_log.txt")
    }

    @Synchronized
    fun add(message: String) {
        val line = "${time.format(Date())}  $message"
        val f = file
        if (f == null) {
            memory.addLast(line)
            while (memory.size > MAX_LINES) memory.removeFirst()
        } else {
            runCatching {
                f.appendText(line + "\n")
                // Trim it back now and then, rather than on every line.
                if (++writes % 50 == 0) {
                    val lines = f.readLines()
                    if (lines.size > MAX_LINES) f.writeText(lines.takeLast(MAX_LINES).joinToString("\n", postfix = "\n"))
                }
            }
        }
        _version.value++
    }

    @Synchronized
    fun snapshot(): List<String> = file?.let { f -> runCatching { f.readLines().takeLast(MAX_LINES) }.getOrNull() } ?: memory.toList()

    @Synchronized
    fun clear() {
        memory.clear()
        file?.let { runCatching { it.writeText("") } }
        _version.value++
    }
}
