package com.scrollrevise.app.detect

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A short in-memory log of what the Shorts counter saw: one line per swipe and per screen change.
 * It only holds layout names and numbers (never text from YouTube), it's never saved, and it only
 * leaves the phone if you tap "Copy" and paste it somewhere yourself.
 */
object DetectionLog {
    private const val MAX_LINES = 150
    private val lines = ArrayDeque<String>()
    private val time = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    fun add(message: String) {
        lines.addLast("${time.format(Date())}  $message")
        while (lines.size > MAX_LINES) lines.removeFirst()
        _version.value++
    }

    fun snapshot(): List<String> = lines.toList()

    fun clear() {
        lines.clear()
        _version.value++
    }
}
