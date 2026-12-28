package app.sankalp.alarm

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.graphics.drawable.Icon
import app.sankalp.MainActivity
import app.sankalp.R
import app.sankalp.data.Planner
import android.media.AudioAttributes
import android.provider.Settings
import app.sankalp.quotes.nextQuote
import app.sankalp.ui.span

internal const val CHECK_INS = "check_ins"
internal const val WAKE_UP = "wake_up"
internal const val CHECK_IN_ID = 10
internal const val RING_ID = 11

internal fun createChannels(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java)
    if (manager.getNotificationChannel(CHECK_INS) != null &&
        manager.getNotificationChannel(WAKE_UP) != null
    ) return

    val reminders = NotificationChannel(CHECK_INS, "Task reminders", NotificationManager.IMPORTANCE_HIGH)
    reminders.setSound(Settings.System.DEFAULT_NOTIFICATION_URI, AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
    reminders.enableVibration(true)
    val alarms = NotificationChannel(WAKE_UP, "End of quiet time", NotificationManager.IMPORTANCE_HIGH)
    // RingService owns the looping audio and respects the device's alarm volume.
    alarms.setSound(null, null)
    alarms.enableVibration(true)
    manager.createNotificationChannels(listOf(reminders, alarms))
}

internal fun launch(context: Context, channel: String): PendingIntent = PendingIntent.getActivity(
    context, 0, Intent(context, MainActivity::class.java)
        .setAction(if (channel == WAKE_UP) "app.sankalp.QUIET" else "app.sankalp.TASKS")
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
    PendingIntent.FLAG_IMMUTABLE
)

private fun notification(context: Context, channel: String) =
    Notification.Builder(context, if (channel == CHECK_INS) notificationChannel(context, channel) else channel)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentIntent(launch(context, channel))
        .setVisibility(Notification.VISIBILITY_PRIVATE)

@SuppressLint("MissingPermission") // Checked in Alarms.refresh before delivery.
internal fun notifyCheckIn(context: Context, planner: Planner, now: Long) {
    val tasks = planner.remindersAt(now)
    if (tasks.isEmpty() || !planner.remindersEnabled || planner.quiet != null) return
    val quote = nextQuote(context)
    val lines = tasks.take(4).map { task ->
        val elapsed = task.createdAt?.let { "${span(now - it)} elapsed · " }.orEmpty()
        val title = if (task.title.length <= 48) task.title else task.title.take(47) + "…"
        "$title — $elapsed${span(task.dueAt - now)} left"
    }
    val summary = buildString {
        append("“$quote”\n\n")
        append(lines.joinToString("\n"))
        if (tasks.size > lines.size) append("\n+${tasks.size - lines.size} more due soon")
    }
    val completed = planner.tasks.count { it.done }
    val message = notification(context, CHECK_INS)
        .setLargeIcon(Icon.createWithResource(context, R.drawable.ic_launcher))
        .setCategory(Notification.CATEGORY_REMINDER)
        .setColor(0xFF14624F.toInt())
        .setContentTitle(if (tasks.size == 1) "1 task remaining" else "${tasks.size} tasks remaining")
        .setSubText("$completed of ${planner.tasks.size} complete")
        .setContentText("${tasks.first().title.take(36)} · ${span(tasks.first().dueAt - now)} left")
        .setProgress(planner.tasks.size, completed, false)
        .addAction(Notification.Action.Builder(null, "Open plan", launch(context, CHECK_INS)).build())
        .addAction(Notification.Action.Builder(null, "Quiet time", launch(context, WAKE_UP)).build())
        .setStyle(Notification.BigTextStyle().bigText(summary))
        .setAutoCancel(true)
        .setTimeoutAfter(minOf(tasks.first().dueAt - now, planner.intervalMinutes * 60_000L))
        .build()
    context.getSystemService(NotificationManager::class.java).notify(CHECK_IN_ID, message)
}

internal fun alarmNotification(context: Context, label: String, ringing: Boolean): Notification {
    val builder = notification(context, WAKE_UP)
        .setCategory(Notification.CATEGORY_ALARM)
        .setContentTitle("$label is over")
        .setOngoing(ringing)
        .setAutoCancel(!ringing)
    if (ringing) {
        val stop = PendingIntent.getBroadcast(
            context, 0, Intent(context, AlarmReceiver::class.java).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        builder.setContentText("Your quiet time has ended.")
            .setDeleteIntent(stop)
            .addAction(Notification.Action.Builder(null, "Stop alarm", stop).build())
        if (Build.VERSION.SDK_INT >= 31) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
    } else {
        builder.setContentText("Android blocked alarm playback. Check your alarm permissions.")
    }
    return builder.build()
}
