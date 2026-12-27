package app.sankalp.alarm

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri
import androidx.core.content.edit
import android.os.Build
import android.provider.Settings
import app.sankalp.data.Store
import kotlinx.coroutines.flow.asStateFlow
import kotlin.concurrent.thread

internal const val CHECK = "app.sankalp.DELIVER"
internal const val END_QUIET = "app.sankalp.END_QUIET"
internal const val STOP = "app.sankalp.STOP"
private const val MAX_LATENESS = 15 * 60_000L

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == STOP) return Alarms.stop(context)
        val token = goAsync()
        thread(name = "Sankalp reminders") {
            try {
                Alarms.refresh(context, intent.action)
            } finally {
                token.finish()
            }
        }
    }
}

object Alarms {
    val ringing = RingService.active.asStateFlow()

    fun stop(context: Context) {
        context.stopService(Intent(context, RingService::class.java))
    }

    fun notificationsAllowed(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED)

    fun reminderChannelEnabled(context: Context) = channelEnabled(context, notificationChannel(context, CHECK_INS))
    fun alarmChannelEnabled(context: Context) = channelEnabled(context, WAKE_UP)

    private fun channelEnabled(context: Context, channel: String) =
        context.getSystemService(NotificationManager::class.java)
            .getNotificationChannel(channel)?.importance != NotificationManager.IMPORTANCE_NONE

    fun exactAllowed(context: Context) = Build.VERSION.SDK_INT < 31 ||
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun requestExact(context: Context) {
        if (Build.VERSION.SDK_INT >= 31) {
            open(context, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri(context)))
        }
    }

    fun openSettings(context: Context, alarm: Boolean, appOnly: Boolean = false) {
        createChannels(context)
        val intent = if (!appOnly && notificationsAllowed(context)) {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_CHANNEL_ID, if (alarm) WAKE_UP else notificationChannel(context, CHECK_INS))
        } else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        open(context, intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }

    private fun packageUri(context: Context) = "package:${context.packageName}".toUri()

    private fun open(context: Context, intent: Intent) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(context))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun sync(context: Context) = refresh(context, null)

    /** Only an actual alarm broadcast may start playback, including after a reboot. */
    @Synchronized
    internal fun refresh(context: Context, event: String?) {
        createChannels(context)
        val store = Store(context)
        val now = System.currentTimeMillis()
        val prefs = context.getSharedPreferences(CHECK_INS, Context.MODE_PRIVATE)
        var planner = store.read()
        val quiet = planner.quiet
        if (quiet != null) {
            context.getSystemService(NotificationManager::class.java).cancel(CHECK_IN_ID)
            prefs.edit { clear() }
            schedule(context, CHECK, null)
            val ring = quiet.ring && AlarmSound.enabled(context)
            val late = now - quiet.until
            if (late < 0 || (event != END_QUIET && ring && late <= MAX_LATENESS)) {
                if (ringing.value) stop(context)
                schedule(context, END_QUIET, maxOf(now, quiet.until), ring)
                return
            }
            var ended = false
            planner = store.update {
                ended = it.quiet == quiet
                if (ended) it.copy(quiet = null) else it
            }
            if (planner.quiet != null) return // A newer pause owns the next schedule.
            if (ended && event == END_QUIET && ring && late <= MAX_LATENESS && notificationsAllowed(context) &&
                alarmChannelEnabled(context)
            ) {
                startRinging(context, quiet.label)
            }
        }

        schedule(context, END_QUIET, null)
        val pending = prefs.getLong("due", 0L)
            .takeIf { prefs.getInt("interval", -1) == planner.intervalMinutes }
        val enabled = planner.remindersEnabled && notificationsAllowed(context) && reminderChannelEnabled(context)
        var due = if (enabled) planner.nextCheckIn(now, pending) else null
        if (event == CHECK && due != null && due <= now) {
            notifyCheckIn(context, planner, now)
            prefs.edit { putInt("shownTasks", planner.tasks.hashCode()) }
            due = planner.nextCheckIn(now)
        } else if (!enabled || planner.tasks.none { it.eligible(now) } ||
            (prefs.contains("shownTasks") && prefs.getInt("shownTasks", 0) != planner.tasks.hashCode())) {
            context.getSystemService(NotificationManager::class.java).cancel(CHECK_IN_ID)
            prefs.edit { remove("shownTasks") }
        }
        prefs.edit {
            putLong("due", due ?: 0L)
            putInt("interval", planner.intervalMinutes)
        }
        schedule(context, CHECK, due)
    }

    @SuppressLint("ScheduleExactAlarm")
    private fun schedule(context: Context, event: String, due: Long?, ring: Boolean = false) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val action = PendingIntent.getBroadcast(
            context, 0, Intent(context, AlarmReceiver::class.java).setAction(event),
            PendingIntent.FLAG_IMMUTABLE
        )
        if (due == null) {
            manager.cancel(action)
            return
        }
        if (exactAllowed(context)) {
            try {
                if (ring) {
                    manager.setAlarmClock(AlarmManager.AlarmClockInfo(due, launch(context, WAKE_UP)), action)
                } else {
                    manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, action)
                }
                return
            } catch (_: SecurityException) {
                // Access can be revoked between the permission check and the binder call.
            }
        }
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, action)
    }
}
