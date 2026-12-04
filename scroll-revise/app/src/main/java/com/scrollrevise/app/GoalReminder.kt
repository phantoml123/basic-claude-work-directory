package com.scrollrevise.app

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.scrollrevise.app.ui.formatDuration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * A small reminder about your daily revision goal: at about 6 pm, if you didn't reach your goal
 * yesterday and haven't reached it yet today, a notification says how far off you were. At most one
 * a day; switch it off with "Remind me" on the home screen.
 */
object GoalReminder {
    private const val CHANNEL = "goal"
    private const val NOTIFICATION = 7
    private val TIME: LocalTime = LocalTime.of(18, 0)

    /** Whether to remind, given yesterday's and today's revision time and the goal. */
    fun shouldRemind(yesterdayMillis: Long, todayMillis: Long, goalMinutes: Int): Boolean {
        val goal = goalMinutes * 60_000L
        return yesterdayMillis < goal && todayMillis < goal
    }

    /** What the reminder says. */
    fun message(yesterdayMillis: Long, todayMillis: Long, goalMinutes: Int): String =
        "Yesterday: ${formatDuration(yesterdayMillis)} of your ${formatDuration(goalMinutes * 60_000L)} goal. " +
            "Today so far: ${formatDuration(todayMillis)}."

    /** (Re)arm the daily check. Safe to call often: it replaces the same alarm. */
    fun schedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val zone = ZoneId.systemDefault()
        var next = LocalDate.now(zone).atTime(TIME).atZone(zone)
        if (!next.toInstant().isAfter(java.time.Instant.now())) next = next.plusDays(1)
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), AlarmManager.INTERVAL_DAY, pending(context))
    }

    private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, Receiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Look at yesterday and today, and remind if both are short of the goal. */
    fun check(context: Context) {
        val graph = AppGraph.get(context)
        val settings = graph.settings
        if (!settings.goalReminder) return
        val today = LocalDate.now()
        if (settings.lastGoalReminder == today.toString()) return
        val yesterday = graph.revision.day(today.minusDays(1)).millis
        val now = graph.revision.day(today).millis
        val goal = settings.dailyGoalMinutes
        if (!shouldRemind(yesterday, now, goal)) return
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Daily revision goal", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A reminder the day after you didn't reach your daily revision goal"
            },
        )
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = android.app.Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_goal)
            .setContentTitle("Time for some revision")
            .setContentText(message(yesterday, now, goal))
            .setStyle(android.app.Notification.BigTextStyle().bigText(message(yesterday, now, goal)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIFICATION, n)
        settings.lastGoalReminder = today.toString()
    }

    /** The daily alarm, and re-arming it after the phone restarts. */
    class Receiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
                schedule(context)
                return
            }
            check(context)
        }
    }
}
