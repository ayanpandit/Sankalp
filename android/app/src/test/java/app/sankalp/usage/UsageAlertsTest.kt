package app.sankalp.usage

import android.Manifest
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.Notification
import android.app.NotificationManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.os.Process
import app.sankalp.data.Quiet
import app.sankalp.data.Store
import java.time.ZonedDateTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowUsageStatsManager
import org.robolectric.shadows.ShadowUsageStatsManager.EventBuilder
import org.robolectric.shadows.ShadowUsageStatsManager.UsageStatsBuilder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UsageAlertsTest {
    private val app get() = RuntimeEnvironment.getApplication()

    private fun access(mode: Int = AppOpsManager.MODE_ALLOWED) {
        shadowOf(app.getSystemService(AppOpsManager::class.java)).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, mode
        )
    }

    private fun event(pkg: String, at: Long, type: Int) {
        shadowOf(app.getSystemService(UsageStatsManager::class.java)).addEvent(
            EventBuilder.buildEvent().setPackage(pkg).setClass("Screen")
                .setTimeStamp(at).setEventType(type).build()
        )
    }

    @After fun cleanup() {
        UsageAlerts.reset(app)
        Store(app).clear()
    }

    @Test fun blockerReturnsHomeOnlyForAnOverLimitOptInApp() {
        access()
        val rule = AppRule("example.social", "Social", limit = 1, block = true)
        UsageAlerts.update(app, rule)
        val now = System.currentTimeMillis()
        val today = ZonedDateTime.now().toLocalDate().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        org.junit.Assume.assumeTrue(now - today > 2 * MINUTE)
        event(rule.packageName, now - 2 * MINUTE, UsageEvents.Event.ACTIVITY_RESUMED)
        val controller = org.robolectric.Robolectric.buildService(LimitService::class.java).create()
        val service = controller.get()
        service.onServiceConnected()
        fun open(name: String) {
            service.onAccessibilityEvent(android.view.accessibility.AccessibilityEvent(
                android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            ).apply { packageName = name })
        }
        open("example.other")
        val actions = shadowOf(service).globalActionsPerformed
        assertTrue(actions.isEmpty())
        open(rule.packageName)
        val loop = shadowOf(android.os.Looper.getMainLooper())
        repeat(60) { if (actions.isEmpty()) { Thread.sleep(10); loop.idle() } }
        assertEquals(listOf(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME), actions)
        controller.destroy()
    }

    @Test fun extraTimeCountsOnceAcrossPeriodsAndResetsAtMidnight() {
        access()
        val phone = RuntimeEnvironment.getApplication()
        val rule = AppRule("example.social", "Social", limit = 25, block = true)
        val now = ZonedDateTime.now()
        val today = now.toLocalDate()
        UsageAlerts.update(phone, rule)
        UsageAlerts.extend(phone, rule, 15)
        val extra = Extensions(phone)
        assertEquals(40, extra.effective(rule, today).limit)
        assertEquals(25, extra.effective(rule, today.plusDays(1)).limit)
        val from = today.minusDays(2).atStartOfDay(now.zone).toInstant().toEpochMilli()
        val until = now.toInstant().toEpochMilli()
        assertEquals(15, usageBetween(phone, from, until)!!.single().extraMinutes)
        assertEquals(false, phone.canBlock(phone.packageName))
        assertEquals(false, phone.canBlock("com.android.settings"))
        UsageAlerts.update(phone, rule, removing = true)
        assertEquals(0, extra.minutes(rule.packageName, today))
    }

    @Test fun systemEventsProduceOnlySelectedApps() {
        val noon = ZonedDateTime.parse("2026-12-27T12:00:00+05:30[Asia/Kolkata]")
        val end = noon.toInstant().toEpochMilli()
        event("example.video", end - 5 * MINUTE, UsageEvents.Event.ACTIVITY_RESUMED)
        event("example.video", end - MINUTE, UsageEvents.Event.ACTIVITY_PAUSED)
        event("example.game", end - MINUTE, UsageEvents.Event.ACTIVITY_RESUMED)
        val totals = app.usageToday(listOf(AppRule("example.video", "Video")), noon)
        assertEquals(mapOf("example.video" to Usage(4 * MINUTE, 1)), totals)

        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        access()
        val alerts = app.getSystemService(NotificationManager::class.java)
        UsageAlerts.update(app, AppRule("example.video", "Video", limit = 4, interval = 3))
        UsageAlerts.sample(app, noon)
        val notice = alerts.activeNotifications.single().notification
        assertTrue(notice.extras.getString(Notification.EXTRA_TITLE)!!.contains("Daily limit reached"))
        alerts.cancelAll()
        UsageAlerts.sample(app, noon.plusMinutes(1))
        assertTrue(alerts.activeNotifications.isEmpty())
    }

    @Test fun reportsClipBothEndsAndRespectPermissionChanges() {
        val end = System.currentTimeMillis() - 2 * MINUTE
        val start = end - 4 * MINUTE
        val rule = AppRule("example.video", "Video", alerts = false)
        assertTrue(usageBetween(app, start, end)!!.isEmpty())
        access()
        event(rule.packageName, start - MINUTE, UsageEvents.Event.ACTIVITY_RESUMED)
        event(rule.packageName, end + MINUTE, UsageEvents.Event.ACTIVITY_PAUSED)
        UsageAlerts.update(app, rule)
        assertEquals(AppUsage(rule.packageName, rule.label, 4 * MINUTE, 0), usageBetween(app, start, end)!!.single())
        access(AppOpsManager.MODE_IGNORED)
        assertNull(usageBetween(app, start, end))
    }

    @Test fun dailyArchiveSurvivesEventExpiryAndRemovingAnAppErasesItsTotals() {
        access()
        val midnight = ZonedDateTime.now().let { it.toLocalDate().atStartOfDay(it.zone) }
        val start = midnight.minusDays(1).toInstant().toEpochMilli()
        val end = midnight.toInstant().toEpochMilli()
        val rule = AppRule("example.video", "Video", alerts = false)
        event(rule.packageName, start + MINUTE, UsageEvents.Event.ACTIVITY_RESUMED)
        event(rule.packageName, start + 8 * MINUTE, UsageEvents.Event.ACTIVITY_PAUSED)
        UsageAlerts.update(app, rule)
        val history = UsageHistory(app)
        assertEquals(Usage(7 * MINUTE, 1), history.read(start, end)?.get(rule.packageName))
        ShadowUsageStatsManager.reset()
        assertEquals(AppUsage(rule.packageName, rule.label, 7 * MINUTE, 1), usageBetween(app, start, end)!!.single())
        UsageAlerts.update(app, rule, removing = true)
        assertNull(history.read(start, end))
    }

    @Test fun olderReportsUseOnlyWholeAndroidBucketsWithinTheRequestedRange() {
        access()
        val rule = AppRule("example.video", "Video", alerts = false)
        UsageAlerts.update(app, rule)
        val start = ZonedDateTime.now().minusDays(14).toInstant().toEpochMilli()
        val end = start + 120 * MINUTE
        val manager = shadowOf(app.getSystemService(UsageStatsManager::class.java))
        fun bucket(first: Long, last: Long, duration: Long) = manager.addUsageStats(
            UsageStatsManager.INTERVAL_DAILY, UsageStatsBuilder.newBuilder().setPackageName(rule.packageName)
                .setFirstTimeStamp(first).setLastTimeStamp(last).setTotalTimeInForeground(duration).build()
        )
        bucket(start - MINUTE, start + 10 * MINUTE, 5 * MINUTE)
        bucket(start + 10 * MINUTE, end - 10 * MINUTE, 14 * MINUTE)
        bucket(end - 10 * MINUTE, end + MINUTE, 5 * MINUTE)
        assertEquals(AppUsage(rule.packageName, rule.label, 14 * MINUTE, 0), usageBetween(app, start, end)!!.single())
    }

    @Test fun schedulingNeverCreatesAWakeAlarmAndRespectsRevocationAndReset() {
        val manager = app.getSystemService(AlarmManager::class.java)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        access()
        val rule = AppRule("example.video", "Video")
        UsageAlerts.update(app, rule)
        assertEquals(listOf(rule), UsageAlerts.rules(app))
        assertEquals(1, shadowOf(manager).scheduledAlarms.size)
        assertNull(manager.nextAlarmClock)
        val end = System.currentTimeMillis() + 7 * 60 * MINUTE
        Store(app).update { it.copy(quiet = Quiet("Sleep", end)) }
        UsageAlerts.sample(app)
        assertTrue(shadowOf(manager).scheduledAlarms.single().triggerAtMs > end)
        assertTrue(app.getSystemService(NotificationManager::class.java).activeNotifications.isEmpty())
        access(AppOpsManager.MODE_IGNORED)
        UsageAlerts.sync(app)
        assertTrue(shadowOf(manager).scheduledAlarms.isEmpty())
        access(AppOpsManager.MODE_ALLOWED)
        UsageAlerts.sync(app)
        assertEquals(1, shadowOf(manager).scheduledAlarms.size)
        UsageAlerts.reset(app)
        assertTrue(UsageAlerts.rules(app).isEmpty())
        assertTrue(shadowOf(manager).scheduledAlarms.isEmpty())
    }
}
