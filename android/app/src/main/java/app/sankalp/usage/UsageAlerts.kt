package app.sankalp.usage

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.edit
import app.sankalp.MainActivity
import app.sankalp.R
import app.sankalp.alarm.Alarms
import app.sankalp.alarm.notificationChannel
import app.sankalp.data.Store
import java.time.ZonedDateTime
import kotlin.concurrent.thread
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val CHANNEL = "app_usage"
private const val SAMPLE = "app.sankalp.SAMPLE"
private const val NOTICE = 30

class UsageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val token = goAsync()
        thread(name = "Sankalp usage") {
            try {
                if (intent.action == SAMPLE) UsageAlerts.sample(context)
                else UsageAlerts.sync(context)
            } finally {
                token.finish()
            }
        }
    }
}

object UsageAlerts {
    // Older installs can have retired options in a saved rule. Keep their limits and alerts.
    private val ruleJson = Json { ignoreUnknownKeys = true }

    internal fun prefs(context: Context) = context.getSharedPreferences(CHANNEL, Context.MODE_PRIVATE)

    internal fun rules(context: Context): List<AppRule> =
        ruleJson.decodeFromString(prefs(context).getString("apps", null) ?: "[]")

    @Synchronized
    internal fun update(context: Context, rule: AppRule, removing: Boolean = false) {
        val others = rules(context).filterNot { it.packageName == rule.packageName }
        val next = if (removing) others else others + rule
        prefs(context).edit {
            putString("apps", ruleJson.encodeToString(next))
            remove(rule.packageName)
        }
        if (removing) {
            UsageHistory(context).forget(rule.packageName)
            Extensions(context).forget(rule.packageName)
        }
        cancel(context, rule)
        sync(context)
    }

    @Synchronized
    internal fun extend(context: Context, rule: AppRule, minutes: Int) {
        Extensions(context).grant(rule, minutes)
        cancel(context, rule)
        sync(context)
    }

    @Synchronized
    fun reset(context: Context) {
        rules(context).forEach { cancel(context, it) }
        schedule(context, null)
        prefs(context).edit { clear(); putString("apps", "[]") }
        UsageHistory(context).clear()
        Extensions(context).clear()
    }

    private fun cancel(context: Context, rule: AppRule) {
        context.getSystemService(NotificationManager::class.java).cancel(rule.packageName, NOTICE)
    }

    internal fun hasChannel(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL) != null

    internal fun channelEnabled(context: Context) =
        context.getSystemService(NotificationManager::class.java).getNotificationChannel(notificationChannel(context, CHANNEL))
            ?.importance != NotificationManager.IMPORTANCE_NONE

    internal fun channelSettings(context: Context) {
        val screen = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, notificationChannel(context, CHANNEL))
        if (runCatching { context.startActivity(screen) }.isFailure) {
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
    }

    @Synchronized
    fun sync(context: Context) = refresh(context, ZonedDateTime.now(), deliver = false)

    @Synchronized
    internal fun sample(context: Context, now: ZonedDateTime = ZonedDateTime.now()) =
        refresh(context, now, deliver = true)

    private fun refresh(context: Context, now: ZonedDateTime, deliver: Boolean) {
        val selected = rules(context)
        if (selected.isEmpty()) return schedule(context, null)
        if (!context.hasUsageAccess()) {
            selected.forEach { cancel(context, it) }
            return schedule(context, null)
        }
        UsageHistory(context).archive(selected, now)
        val tomorrow = now.toLocalDate().plusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli()
        val extensions = Extensions(context)
        val apps = selected.filter { it.alerts }.map { extensions.effective(it, now.toLocalDate()) }
        if (apps.isEmpty()) return schedule(context, tomorrow, exact = false)
        if (!hasChannel(context)) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(
                CHANNEL, "App usage", NotificationManager.IMPORTANCE_DEFAULT
            ))
        }
        if (!Alarms.notificationsAllowed(context) || !channelEnabled(context)) {
            apps.forEach { cancel(context, it) }
            return schedule(context, tomorrow, exact = false)
        }

        val millis = now.toInstant().toEpochMilli()
        val quiet = Store(context).read().quiet?.until
        if (quiet != null && quiet > millis) {
            apps.forEach { cancel(context, it) }
            return schedule(context, quiet + MINUTE)
        }
        val windows = apps.associateWith { it.nextWindow(now) }
        val active = apps.filter { windows.getValue(it) == millis }
        val earliest = windows.values.min()
        if (active.isEmpty()) return schedule(context, earliest)

        val prefs = prefs(context)
        if (!deliver) {
            val pending = prefs.getLong("due", 0)
            return schedule(context, if (pending in (millis + 1)..(millis + MINUTE)) pending else millis + MINUTE)
        }

        val totals = context.usageToday(active, now) ?: return schedule(context, millis + 5 * MINUTE)
        val date = now.toLocalDate().toEpochDay()
        var next = windows.values.filter { it > millis }.minOrNull() ?: Long.MAX_VALUE
        for (rule in active) {
            val count = totals.getValue(rule.packageName)
            val threshold = rule.threshold(count.minutes)
            val last = if (prefs.getLong("day", -1) == date) prefs.getInt(rule.packageName, 0) else 0
            if (threshold > last) notify(context, rule, count)
            val remaining = rule.nextThreshold(count.minutes) * MINUTE - count.millis
            next = minOf(next, millis + remaining.coerceAtLeast(MINUTE))
        }
        prefs.edit {
            if (prefs.getLong("day", -1) != date) apps.forEach { remove(it.packageName) }
            putLong("day", date)
            active.forEach { putInt(it.packageName, it.threshold(totals.getValue(it.packageName).minutes)) }
        }
        schedule(context, minOf(next, tomorrow))
    }

    @SuppressLint("ScheduleExactAlarm")
    private fun schedule(context: Context, at: Long?, exact: Boolean = true) {
        val settings = prefs(context)
        if (at == null && !settings.contains("due")) return
        val manager = context.getSystemService(AlarmManager::class.java)
        val action = PendingIntent.getBroadcast(
            context, NOTICE, Intent(context, UsageReceiver::class.java).setAction(SAMPLE),
            PendingIntent.FLAG_IMMUTABLE
        )
        if (at == null) {
            manager.cancel(action)
            settings.edit { remove("due") }
            return
        }
        settings.edit { putLong("due", at) }
        // Usage reminders never wake the phone or create a user-visible alarm clock.
        if (exact && Alarms.exactAllowed(context)) {
            try {
                manager.setExact(AlarmManager.RTC, at, action)
                return
            } catch (_: SecurityException) {
                // Exact access may have changed since the check.
            }
        }
        manager.set(AlarmManager.RTC, at, action)
    }

    @SuppressLint("MissingPermission")
    private fun notify(context: Context, rule: AppRule, count: Usage) {
        val launch = PendingIntent.getActivity(
            context, NOTICE, Intent(context, MainActivity::class.java).setAction("app.sankalp.APP_CONTROLS")
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE
        )
        val left = rule.limit - count.minutes
        val title = if (left > 0) "${rule.label} • ${left}m left" else "${rule.label} • Daily limit reached"
        val text = "${count.minutes} of ${rule.limit} minutes used today. Time for a break?"
        val message = Notification.Builder(context, notificationChannel(context, CHANNEL))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setProgress(rule.limit, minOf(rule.limit, count.minutes), false)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(launch)
            .setAutoCancel(true)
            .setTimeoutAfter(rule.interval * MINUTE)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(rule.packageName, NOTICE, message)
    }
}
