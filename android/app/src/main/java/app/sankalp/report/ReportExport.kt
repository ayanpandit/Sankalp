package app.sankalp.report

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import java.io.File
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

internal const val REPORT_TYPE = "image/png"

internal fun reportFilename() =
    "Sankalp-${LocalDateTime.now().format(DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss"))}.png"

private fun Bitmap.writePng(stream: OutputStream) {
    stream.use { check(compress(Bitmap.CompressFormat.PNG, 100, it)) }
}

@RequiresApi(29)
internal fun downloadReport(context: Context, image: Bitmap): Uri {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, reportFilename())
        put(MediaStore.MediaColumns.MIME_TYPE, REPORT_TYPE)
        put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Sankalp")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values))
    try {
        image.writePng(checkNotNull(resolver.openOutputStream(uri)))
        val publish = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        check(resolver.update(uri, publish, null, null) == 1)
        return uri
    } catch (failure: Exception) {
        resolver.delete(uri, null, null)
        throw failure
    }
}

internal fun reportCache(context: Context) = File(context.cacheDir, "reports")

/** Leave shared files readable while the recipient imports them. Never overwrite a live grant. */
internal fun cacheReport(context: Context, image: Bitmap): File {
    val folder = reportCache(context)
    folder.mkdirs()
    val cutoff = System.currentTimeMillis() - 86_400_000L
    folder.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
    val file = File.createTempFile("Sankalp-", ".png", folder)
    try {
        image.writePng(file.outputStream())
        return file
    } catch (failure: Exception) {
        file.delete()
        throw failure
    }
}

internal fun reportShareIntent(context: Context, image: Bitmap): Intent {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.reports", cacheReport(context, image))
    return Intent(Intent.ACTION_SEND).apply {
        type = REPORT_TYPE
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newUri(context.contentResolver, "Sankalp report", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
