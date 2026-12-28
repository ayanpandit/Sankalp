package app.sankalp.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import app.sankalp.data.Quiet
import app.sankalp.data.Store
import app.sankalp.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlarmReceiverTest {
    @Test
    fun checkInUsesTheLatestPlanAndClearsWhenItsTasksChange() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val manager = app.getSystemService(NotificationManager::class.java)
        val store = Store(app)
        val task = Task("Practice", createdAt = System.currentTimeMillis() - 20 * 60_000L)
        val later = Task("Not yet", dueAt = task.dueAt + 3 * 86_400_000L)
        store.update { it.upsert(task).upsert(later) }
        app.getSharedPreferences(CHECK_INS, Context.MODE_PRIVATE).edit()
            .putInt("interval", 60).putLong("due", System.currentTimeMillis()).apply()
        Alarms.refresh(app, CHECK)
        val extras = checkNotNull(shadowOf(manager).getNotification(CHECK_IN_ID)).extras
        assertTrue(extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("1 task remaining"))
        assertEquals(listOf("Open plan", "Quiet time"), checkNotNull(shadowOf(manager).getNotification(CHECK_IN_ID)).actions.map { it.title.toString() })
        val digest = extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString()
        assertTrue(digest.contains("Practice — 20m elapsed"))
        assertTrue(digest.contains("left") && digest.contains("“"))
        assertTrue(!digest.contains("Not yet"))
        assertTrue(manager.getNotificationChannel(CHECK_INS).sound != null)
        assertNull(manager.getNotificationChannel(WAKE_UP).sound)
        assertNull(shadowOf(app).nextStartedService)
        store.update { it.toggleTask(task.id).upsert(Task("Another task")) }
        Alarms.sync(app)
        assertNull(shadowOf(manager).getNotification(CHECK_IN_ID))
    }

    @Test
    fun bootRestoresOneAlarmAndCancellationRemovesIt() {
        val app = RuntimeEnvironment.getApplication()
        val manager = app.getSystemService(AlarmManager::class.java)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val store = Store(app)
        val end = System.currentTimeMillis() + 7 * 3_600_000L
        store.update { it.pause(Quiet("Sleep", end)) }
        Alarms.refresh(app, Intent.ACTION_BOOT_COMPLETED)
        Alarms.sync(app)
        assertEquals(end, manager.nextAlarmClock?.triggerTime)
        assertEquals(1, shadowOf(manager).scheduledAlarms.size)
        store.update { it.copy(quiet = null) }
        Alarms.sync(app)
        assertNull(manager.nextAlarmClock)
    }

    @Test
    fun aDueAlarmStartsPlaybackOnlyOnce() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val store = Store(app)
        store.update { it.copy(quiet = Quiet("Rest", System.currentTimeMillis())) }
        repeat(2) { Alarms.refresh(app, END_QUIET) }
        assertNull(store.read().quiet)
        assertEquals(RingService::class.java.name, shadowOf(app).nextStartedService?.component?.className)
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test
    fun silentAndStalePausesEndWithoutSound() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val now = System.currentTimeMillis()
        val store = Store(app)
        for (quiet in listOf(Quiet("Ride", now, false), Quiet("Sleep", now - 16 * 60_000))) {
            store.update { it.copy(quiet = quiet) }
            Alarms.refresh(app, END_QUIET)
            assertNull(store.read().quiet)
            assertNull(shadowOf(app).nextStartedService)
        }
    }
}
