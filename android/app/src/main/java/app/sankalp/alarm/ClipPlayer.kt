package app.sankalp.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings

/** Shared by the one-shot preview and looping alarm. Each seek completes before audio starts. */
internal class ClipPlayer(
    private val context: Context, private val looping: Boolean,
    private val use: SoundUse = SoundUse.Alarm
) {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null

    fun play(sound: AlarmSound, finished: (failed: Boolean) -> Unit) {
        stop()
        val track = sound.clip
        val media = runCatching { MediaPlayer() }.getOrElse { return finished(true) }
        player = media
        fun finish(failed: Boolean) {
            if (media !== player) return
            stop()
            finished(failed)
        }
        fun safely(action: () -> Unit) {
            if (media !== player) return
            try {
                action()
            } catch (_: Exception) {
                finish(true)
            }
        }

        fun restart() {
            handler.removeCallbacksAndMessages(null)
            if (!looping) return finish(false)
            if (media.isPlaying) media.pause()
            media.seekTo(track?.startMs?.toLong() ?: 0L, MediaPlayer.SEEK_CLOSEST)
        }

        fun begin() {
            media.start()
            if (track != null && track.endMs < media.duration) {
                handler.postDelayed({ safely { restart() } }, (track.endMs - track.startMs).toLong())
            }
        }

        safely {
            val alarm = use == SoundUse.Alarm
            val usage = if (alarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION
            media.setAudioAttributes(AudioAttributes.Builder().setUsage(usage)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            if (looping) media.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
            val gain = sound.volume / 100f
            media.setVolume(gain, gain)
            val default = if (alarm) Settings.System.DEFAULT_ALARM_ALERT_URI else Settings.System.DEFAULT_NOTIFICATION_URI
            if (track == null) media.setDataSource(context, default)
            else media.setDataSource(track.path(context).absolutePath)
            media.isLooping = looping && (track == null || track.startMs == 0 && track.endMs == track.lengthMs)
            media.setOnErrorListener { _, _, _ -> finish(true); true }
            media.setOnCompletionListener { safely { restart() } }
            media.setOnSeekCompleteListener { safely { begin() } }
            media.setOnPreparedListener {
                safely {
                    if (track == null || track.startMs == 0) begin()
                    else media.seekTo(track.startMs.toLong(), MediaPlayer.SEEK_CLOSEST)
                }
            }
            media.prepareAsync()
        }
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        val old = player
        player = null
        old?.release()
    }
}
