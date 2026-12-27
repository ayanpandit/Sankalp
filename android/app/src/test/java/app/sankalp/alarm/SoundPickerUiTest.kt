package app.sankalp.alarm

import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.sankalp.MainActivity
import app.sankalp.ui.NotificationSoundSettings
import app.sankalp.ui.SankalpTheme
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h568dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SoundPickerUiTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @After fun cleanUp() = AlarmSound.clear(ui.activity.application)

    @Test fun moveNotificationWindowAndRestorePhoneSoundWithoutChangingAlarm() {
        val app = ui.activity.application
        val copy = File.createTempFile("quiet-", ".audio", app.noBackupFilesDir)
        val clip = AlarmClip(copy.name, "Music.mp3", 90_000, 4_000, 9_000)
        val alarm = AlarmSound(volume = 40)
        alarm.save(app)
        AlarmSound(clip, 60).save(app, SoundUse.Notification,
            File.createTempFile("quiet-", ".wav", app.noBackupFilesDir))
        ui.runOnIdle { ui.activity.setContent { SankalpTheme { NotificationSoundSettings() } } }
        ui.onNodeWithText("Notification sound").performClick()
        ui.onNodeWithText("Choose MP3").assertExists()
        ui.onNodeWithText("Preview").assertExists()
        ui.onNodeWithContentDescription("Start time").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(60_000f) }
        ui.onNodeWithText("Start · 1:00.0").assertExists()
        ui.onNodeWithText("End · 1:05.0").assertExists()
        ui.onNodeWithText("Use phone sound").performScrollTo().performClick()
        ui.onNodeWithText("Save sound").performScrollTo().performClick()
        ui.waitUntil(5_000) { AlarmSound.read(app, SoundUse.Notification).clip == null }
        assertEquals(alarm, AlarmSound.read(app))
        assertFalse(copy.exists())
    }
}
