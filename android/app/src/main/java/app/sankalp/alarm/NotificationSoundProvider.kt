package app.sankalp.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.MatrixCursor
import android.media.AudioAttributes
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.provider.Settings
import java.io.File
import java.io.FileNotFoundException

internal fun notificationFile(context: Context) = File(context.noBackupFilesDir, "notification.wav")

private fun notificationUri(context: Context) =
    Uri.Builder().scheme("content").authority("${context.packageName}.sounds").path("notification.wav").build()

internal fun removeNotificationAudio(context: Context) {
    notificationFile(context).delete()
    context.revokeUriPermission(notificationUri(context), Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

/**
 * Android locks channel sounds at creation. Reuse one extra channel per category for all edits.
 * The system plays the excerpt and applies notification volume, DND, and channel overrides.
 */
internal fun notificationChannel(context: Context, base: String): String {
    if (!notificationFile(context).isFile) return base
    val manager = context.getSystemService(NotificationManager::class.java)
    val original = manager.getNotificationChannel(base) ?: return base
    if (original.importance < NotificationManager.IMPORTANCE_DEFAULT ||
        original.sound != Settings.System.DEFAULT_NOTIFICATION_URI) return base

    val id = "${base}_clip"
    val uri = notificationUri(context)
    val custom = manager.getNotificationChannel(id)
    if (custom != null && custom.importance > original.importance) return base

    // Grants expire at reboot. Refresh before each post, including on older System UI versions.
    // Android also grants notification renderers access to the channel URI for each notification.
    try {
        context.grantUriPermission("com.android.systemui", uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } catch (_: SecurityException) {
        // Some vendors supply their own renderer, granted access by NotificationManager.
    }
    if (custom == null) {
        val channel = NotificationChannel(id, "${original.name} · custom sound", original.importance)
        channel.setSound(uri, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        channel.group = original.group
        channel.setShowBadge(original.canShowBadge())
        channel.enableLights(original.shouldShowLights())
        channel.lightColor = original.lightColor
        channel.vibrationPattern = original.vibrationPattern
        channel.enableVibration(original.shouldVibrate())
        manager.createNotificationChannel(channel)
    }
    return id
}

/** A single seekable, read-only resource. No source file or caller-supplied path is exposed. */
class NotificationSoundProvider : ContentProvider() {
    override fun onCreate() = true

    private fun resolve(uri: Uri): File {
        val app = requireNotNull(context)
        if (uri != notificationUri(app)) throw FileNotFoundException()
        return notificationFile(app)
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException()
        return ParcelFileDescriptor.open(resolve(uri), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = if (uri == notificationUri(requireNotNull(context))) "audio/wav" else null

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?): MatrixCursor {
        val file = resolve(uri)
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(columns).apply {
            if (file.isFile) addRow(columns.map { column ->
                when (column) {
                    OpenableColumns.DISPLAY_NAME -> file.name
                    OpenableColumns.SIZE -> file.length()
                    else -> null
                }
            })
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()
}
