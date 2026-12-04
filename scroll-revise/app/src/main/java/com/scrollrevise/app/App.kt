package com.scrollrevise.app

import android.app.Application
import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Runs first in every process (the app's and the Shorts counter's). If the app ever crashes, it writes down what went
 * wrong, so the home screen can show it next time and you can copy it to send on; and it points the detection log at
 * its file, which both processes share.
 */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        com.scrollrevise.app.detect.DetectionLog.init(this)
    }
}

object CrashLog {
    private fun file(context: Context) = File(context.applicationContext.filesDir, "last_crash.txt")

    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        val app = context.applicationContext
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching {
                val trace = StringWriter().also { e.printStackTrace(PrintWriter(it)) }.toString()
                val version = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "?"
                val process = if (Build.VERSION.SDK_INT >= 28) Application.getProcessName() else "?"
                file(app).writeText(
                    "ScrollRevise $version crashed at ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.UK).format(Date())}\n" +
                        "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL} · " +
                        "process $process · thread ${thread.name}\n\n" + trace.lines().take(60).joinToString("\n"),
                )
            }
            previous?.uncaughtException(thread, e)
        }
    }

    /** What went wrong last time, or null. */
    fun last(context: Context): String? = file(context).takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() }

    fun clear(context: Context) {
        file(context).delete()
    }
}
