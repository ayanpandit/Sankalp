package app.sankalp.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents.Event
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import androidx.core.net.toUri
import java.time.ZonedDateTime

@Suppress("DEPRECATION")
internal fun Context.hasUsageAccess(): Boolean {
    val ops = getSystemService(AppOpsManager::class.java)
    val op = AppOpsManager.OPSTR_GET_USAGE_STATS
    val mode = if (Build.VERSION.SDK_INT >= 29) {
        ops.unsafeCheckOpNoThrow(op, Process.myUid(), packageName)
    } else ops.checkOpNoThrow(op, Process.myUid(), packageName)
    return mode == AppOpsManager.MODE_ALLOWED
}

internal fun Context.openUsageAccess(): Boolean {
    val screen = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
    if (Build.VERSION.SDK_INT >= 29) {
        val specific = Intent(screen).setData("package:$packageName".toUri())
        if (openSettingsScreen(specific)) return true
    }
    return openSettingsScreen(screen)
}

internal fun Context.openAppTimer(app: String) {
    if (Build.VERSION.SDK_INT >= 29) {
        val usage = Intent(Settings.ACTION_APP_USAGE_SETTINGS).putExtra(Intent.EXTRA_PACKAGE_NAME, app)
        if (openSettingsScreen(usage)) return
    }
    openSettingsScreen(Intent(Settings.ACTION_SETTINGS))
    Toast.makeText(this, "Look for Digital Wellbeing → App timers in Settings.", Toast.LENGTH_LONG).show()
}

private fun Context.openSettingsScreen(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

internal fun Context.availableApps(): List<AppRule> {
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return packageManager.queryIntentActivities(home, 0)
        .distinctBy { it.activityInfo.packageName }
        .filterNot { it.activityInfo.packageName == packageName }
        .map { AppRule(it.activityInfo.packageName, it.loadLabel(packageManager).toString()) }
        .sortedBy { it.label.lowercase() }
}

internal fun Context.usageToday(rules: List<AppRule>, now: ZonedDateTime): Map<String, Usage>? {
    if (rules.isEmpty()) return emptyMap()
    val midnight = now.toLocalDate().atStartOfDay(now.zone).toInstant().toEpochMilli()
    return eventUsage(rules, midnight, now.toInstant().toEpochMilli())
}

@Suppress("DEPRECATION")
internal fun Context.eventUsage(rules: List<AppRule>, from: Long, end: Long): Map<String, Usage>? {
    val start = from - 60 * MINUTE
    val manager = getSystemService(UsageStatsManager::class.java)
    val events = try {
        if (Build.VERSION.SDK_INT >= 35) {
            manager.queryEvents(UsageEventsQuery.Builder(start, end).setEventTypes(
                Event.ACTIVITY_RESUMED, Event.ACTIVITY_PAUSED, Event.SCREEN_NON_INTERACTIVE,
                Event.KEYGUARD_SHOWN, Event.DEVICE_SHUTDOWN, Event.DEVICE_STARTUP
            ).build())
        } else manager.queryEvents(start, end)
    } catch (_: SecurityException) {
        null
    } ?: return null

    val day = DailyUsage(rules.mapTo(mutableSetOf()) { it.packageName }, from)
    val event = Event()
    while (events.getNextEvent(event)) {
        when (event.eventType) {
            Event.MOVE_TO_FOREGROUND -> day.foreground(event.packageName, event.timeStamp)
            Event.MOVE_TO_BACKGROUND -> day.background(event.packageName, event.timeStamp)
            Event.SCREEN_NON_INTERACTIVE, Event.KEYGUARD_SHOWN,
            Event.DEVICE_SHUTDOWN, Event.DEVICE_STARTUP -> day.stop(event.timeStamp)
        }
    }
    return day.finish(end)
}
