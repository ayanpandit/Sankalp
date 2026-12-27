package app.sankalp.alarm

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.edit
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val MAX_BYTES = 32 * 1024 * 1024
private const val MIN_CLIP = 1_000
internal const val MAX_NOTICE_MS = 30_000

internal enum class SoundUse(val key: String) {
    Alarm("sound"), Notification("notification")
}

@Serializable
internal data class AlarmClip(
    val file: String,
    val name: String,
    val lengthMs: Int,
    val startMs: Int = 0,
    val endMs: Int = lengthMs
) {
    init {
        require(file.startsWith("quiet-") && file.endsWith(".audio") && '/' !in file)
        require(lengthMs >= MIN_CLIP && startMs in 0..lengthMs - MIN_CLIP)
        require(endMs in startMs + MIN_CLIP..lengthMs)
    }

    fun trim(start: Int, end: Int): AlarmClip {
        val from = start.coerceIn(0, lengthMs - MIN_CLIP)
        return copy(startMs = from, endMs = end.coerceIn(from + MIN_CLIP, lengthMs))
    }

    fun noticeAt(start: Int, duration: Int): AlarmClip {
        val from = start.coerceIn(0, lengthMs - MIN_CLIP)
        return trim(from, from + duration.coerceIn(MIN_CLIP, minOf(MAX_NOTICE_MS, lengthMs - from)))
    }

    fun path(context: Context) = File(context.noBackupFilesDir, file)
}

@Serializable
internal data class AlarmSound(val clip: AlarmClip? = null, val volume: Int = 100) {
    init { require(volume in 10..100) }

    fun save(context: Context, use: SoundUse = SoundUse.Alarm, rendered: File? = null) {
        val previous = read(context, use).clip
        if (use == SoundUse.Notification) {
            if (clip == null) {
                removeNotificationAudio(context)
            } else {
                // Only publish a fully rendered, readable clip. Existing readers keep their open file.
                Files.move(requireNotNull(rendered).toPath(), notificationFile(context).toPath(),
                    ATOMIC_MOVE, REPLACE_EXISTING)
            }
        }
        preferences(context).edit { putString(use.key, Json.encodeToString(this@AlarmSound)) }
        if (previous != null && previous.file != clip?.file) previous.path(context).delete()
    }

    companion object {
        private fun preferences(context: Context) =
            context.getSharedPreferences("alarm_sound", Context.MODE_PRIVATE)

        fun enabled(context: Context) = preferences(context).getBoolean("enabled", true)

        fun setEnabled(context: Context, enabled: Boolean) {
            preferences(context).edit { putBoolean("enabled", enabled) }
        }

        fun read(context: Context, use: SoundUse = SoundUse.Alarm): AlarmSound {
            val saved = preferences(context).getString(use.key, null) ?: return AlarmSound()
            return runCatching { Json.decodeFromString<AlarmSound>(saved) }.getOrDefault(AlarmSound())
        }

        fun clear(context: Context) {
            preferences(context).edit { clear() }
            removeNotificationAudio(context)
            context.noBackupFilesDir.listFiles { _, file ->
                file.startsWith("quiet-") && (file.endsWith(".audio") || file.endsWith(".wav"))
            }?.forEach { it.delete() }
        }
    }
}

/** Copy before decoding so a temporary provider grant is enough even for a future offline alarm. */
internal suspend fun importClip(context: Context, uri: Uri): AlarmClip {
    require(uri.scheme == "content")
    val resolver = context.contentResolver
    val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0)?.take(150) else null
    } ?: "Custom audio"
    val source = File.createTempFile("quiet-", ".audio", context.noBackupFilesDir)
    try {
        val job = currentCoroutineContext()
        (resolver.openInputStream(uri) ?: throw IOException()).use { input ->
            source.outputStream().buffered().use { output ->
                val buffer = ByteArray(32 * 1024)
                var total = 0
                while (true) {
                    job.ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= MAX_BYTES)
                    output.write(buffer, 0, count)
                }
            }
        }
        val probe = MediaPlayer()
        try {
            probe.setDataSource(source.absolutePath)
            probe.prepare()
            require(probe.trackInfo.any { it.trackType == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO })
            job.ensureActive()
            return AlarmClip(source.name, name, probe.duration)
        } finally {
            probe.release()
        }
    } catch (failure: Exception) {
        source.delete()
        throw failure
    }
}
