package app.sankalp.alarm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlarmSoundStorageTest {
    @Test fun editingRetainsTheTrackWhileReplacementAndResetRemovePrivateCopies() {
        val app = RuntimeEnvironment.getApplication()
        fun imported() = AlarmClip(File.createTempFile("quiet-", ".audio", app.noBackupFilesDir).name,
            "Alarm.mp3", 55_000)
        val first = imported()
        AlarmSound(first).save(app)
        val edit = AlarmSound(first.trim(5_000, 25_000), 60)
        edit.save(app)
        assertEquals(edit, AlarmSound.read(app))
        assertTrue(first.path(app).exists())
        val second = imported()
        AlarmSound(second).save(app)
        assertFalse(first.path(app).exists())
        assertTrue(second.path(app).exists())
        AlarmSound.clear(app)
        assertFalse(second.path(app).exists())
        assertEquals(AlarmSound(), AlarmSound.read(app))
    }
}
