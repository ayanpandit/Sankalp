package app.sankalp.alarm

import android.media.AudioAttributes
import android.os.Looper
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlarmSoundPlaybackTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val clip = AlarmClip("quiet-test.audio", "Song", 30_000, 12_000, 14_000)
    private lateinit var media: ShadowMediaPlayer

    private fun start(loop: Boolean, use: SoundUse = SoundUse.Alarm, finish: (Boolean) -> Unit): ClipPlayer {
        ShadowMediaPlayer.setCreateListener { _, shadow -> media = shadow }
        val source = DataSource.toDataSource(clip.path(app).absolutePath)
        ShadowMediaPlayer.addMediaInfo(source, ShadowMediaPlayer.MediaInfo(clip.lengthMs, 0))
        val player = ClipPlayer(app, loop, use)
        player.play(AlarmSound(clip, 75), finish)
        shadowOf(Looper.getMainLooper()).idle()
        return player
    }

    @Test fun notificationPreviewUsesNotificationVolumeAndPlaysOnce() {
        var completed = 0
        start(false, SoundUse.Notification) { if (!it) completed++ }
        assertEquals(AudioAttributes.USAGE_NOTIFICATION, media.audioAttributes.usage)
        assertEquals(12_000, media.currentPositionRaw)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10))
        assertEquals(1, completed)
        assertEquals(ShadowMediaPlayer.State.END, media.state)
    }

    @Test fun previewStartsAtSelectedFrameAndStopsAtClipEnd() {
        var result: Boolean? = null
        start(loop = false) { result = it }
        assertEquals(AudioAttributes.USAGE_ALARM, media.audioAttributes.usage)
        assertEquals(.75f, media.leftVolume)
        assertEquals(12_000, media.currentPositionRaw)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(2_000))
        assertEquals(false, result)
        assertEquals(ShadowMediaPlayer.State.END, media.state)
    }

    @Test fun alarmRestartsAtSelectionAndStopsWithoutLateCallbacks() {
        val player = start(loop = true) { error("Unexpected stop") }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(4_100))
        assertTrue(media.isReallyPlaying)
        assertEquals(12_100, media.currentPositionRaw)
        player.stop()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))
        assertEquals(ShadowMediaPlayer.State.END, media.state)
    }
}
