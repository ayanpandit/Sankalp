package app.sankalp.alarm

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow

private const val LABEL = "label"
private const val TIMEOUT = 5 * 60_000L

@SuppressLint("MissingPermission") // The receiver checked notification access.
internal fun startRinging(context: Context, label: String) {
    try {
        context.startForegroundService(Intent(context, RingService::class.java).putExtra(LABEL, label))
        return
    } catch (_: IllegalStateException) {
        // Android can block a background start if an inexact alarm fired.
    } catch (_: SecurityException) {
        // Permissions may have changed since scheduling.
    }
    context.getSystemService(NotificationManager::class.java)
        .notify(RING_ID, alarmNotification(context, label, false))
}

class RingService : Service() {
    internal companion object {
        val active = MutableStateFlow(false)
    }

    private val player = ClipPlayer(this, looping = true)
    private var fallbackTone: ToneGenerator? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val label = intent?.getStringExtra(LABEL) ?: "Quiet time"
        startForeground(RING_ID, alarmNotification(this, label, true))
        if (!AlarmSound.enabled(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (active.value) return START_NOT_STICKY
        active.value = true
        handler.postDelayed({ stopSelf() }, TIMEOUT)
        play(AlarmSound.read(this))
        return START_NOT_STICKY
    }

    private fun play(sound: AlarmSound) {
        player.play(sound) {
            if (sound.clip != null) {
                play(sound.copy(clip = null))
            } else {
                fallbackTone = runCatching {
                    ToneGenerator(AudioManager.STREAM_ALARM, sound.volume)
                }.getOrNull()
                playFallbackTone()
            }
        }
    }

    private fun playFallbackTone() {
        val tone = fallbackTone ?: return
        tone.startTone(ToneGenerator.TONE_CDMA_HIGH_SS, 1_000)
        handler.postDelayed(::playFallbackTone, 2_000)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        player.stop()
        fallbackTone?.release()
        active.value = false
        super.onDestroy()
    }
}
