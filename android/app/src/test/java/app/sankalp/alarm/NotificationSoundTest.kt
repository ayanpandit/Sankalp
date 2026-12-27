package app.sankalp.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.media.AudioAttributes
import android.provider.OpenableColumns
import app.sankalp.data.Quiet
import app.sankalp.data.Store
import java.io.File
import java.io.FileNotFoundException
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationSoundTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val manager get() = app.getSystemService(NotificationManager::class.java)

    private fun source() = AlarmClip(
        File.createTempFile("quiet-", ".audio", app.noBackupFilesDir).name, "Music.mp3", 15_000
    )

    private fun saveNotice(clip: AlarmClip, bytes: String) {
        val wave = File.createTempFile("quiet-", ".wav", app.noBackupFilesDir)
        wave.writeText(bytes)
        AlarmSound(clip, 65).save(app, SoundUse.Notification, wave)
        assertFalse(wave.exists())
    }

    @Test fun editsReplaceOneReadOnlyChannelResourceAndNeverExposeImportedSongs() {
        createChannels(app)
        assertEquals(CHECK_INS, notificationChannel(app, CHECK_INS))
        val alarmClip = source()
        val alarm = AlarmSound(alarmClip, 25)
        alarm.save(app)
        val notice = source()
        saveNotice(notice, "first")
        val id = notificationChannel(app, CHECK_INS)
        assertNotEquals(CHECK_INS, id)
        val channel = manager.getNotificationChannel(id)
        assertEquals(AudioAttributes.USAGE_NOTIFICATION, channel.audioAttributes.usage)
        val uri = channel.sound
        assertEquals("${app.packageName}.sounds", uri.authority)
        val resolver = app.contentResolver
        fun read(): String {
            assertEquals("audio/wav", resolver.getType(uri))
            val file = notificationFile(app)
            requireNotNull(resolver.query(uri, null, null, null, null)).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(file.name, cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)))
                assertEquals(file.length(), cursor.getLong(cursor.getColumnIndexOrThrow(OpenableColumns.SIZE)))
            }
            return file.readText()
        }
        assertEquals("first", read())
        requireNotNull(resolver.acquireContentProviderClient(uri)).use { client ->
            val provider = requireNotNull(client.localContentProvider)
            assertThrows(FileNotFoundException::class.java) { provider.openFile(uri, "rw") }
            val other = uri.buildUpon().path(alarmClip.file).build()
            assertThrows(FileNotFoundException::class.java) { provider.openFile(other, "r") }
        }

        val replacement = source()
        saveNotice(replacement, "second")
        assertEquals(id, notificationChannel(app, CHECK_INS))
        assertEquals("second", read())
        assertFalse(notice.path(app).exists())
        assertEquals(AlarmSound(replacement, 65), AlarmSound.read(app, SoundUse.Notification))
        assertEquals(alarm, AlarmSound.read(app))
        AlarmSound().save(app, SoundUse.Notification)
        assertFalse(replacement.path(app).exists())
        assertFalse(notificationFile(app).exists())
        assertTrue(alarmClip.path(app).exists())
        assertEquals(CHECK_INS, notificationChannel(app, CHECK_INS))
        assertNull(manager.getNotificationChannel(WAKE_UP).sound)
    }

    @Test fun silentAndDisabledChannelsStaySilentAndResetClearsBothSounds() {
        val muted = NotificationChannel("muted", "Muted", NotificationManager.IMPORTANCE_HIGH)
        muted.setSound(null, null)
        manager.createNotificationChannel(muted)
        manager.createNotificationChannel(NotificationChannel("low", "Low", NotificationManager.IMPORTANCE_LOW))
        val clip = source()
        saveNotice(clip, "clip")
        assertEquals("muted", notificationChannel(app, "muted"))
        assertEquals("low", notificationChannel(app, "low"))
        AlarmSound.setEnabled(app, false)
        AlarmSound.clear(app)
        assertFalse(notificationFile(app).exists())
        assertFalse(clip.path(app).exists())
        assertEquals(AlarmSound(), AlarmSound.read(app, SoundUse.Notification))
        assertTrue(AlarmSound.enabled(app))
    }

    @Test fun localSwitchReschedulesAnExistingQuietPeriodAndPreventsLateRinging() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val alarms = app.getSystemService(AlarmManager::class.java)
        val store = Store(app)
        val until = System.currentTimeMillis() + 60_000
        store.update { it.pause(Quiet("Sleep", until)) }
        Alarms.sync(app)
        assertEquals(until, alarms.nextAlarmClock?.triggerTime)
        AlarmSound.setEnabled(app, false)
        Alarms.sync(app)
        assertNull(alarms.nextAlarmClock)
        AlarmSound.setEnabled(app, true)
        Alarms.sync(app)
        assertEquals(until, alarms.nextAlarmClock?.triggerTime)
        AlarmSound.setEnabled(app, false)
        store.update { it.copy(quiet = Quiet("Sleep", System.currentTimeMillis())) }
        Alarms.refresh(app, END_QUIET)
        assertNull(store.read().quiet)
        assertNull(shadowOf(app).nextStartedService)
    }
}
