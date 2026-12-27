package app.sankalp.report

import android.content.ContentUris
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import app.sankalp.usage.AppUsage
import app.sankalp.usage.MINUTE
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReportImageTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val report = Report(
        "Weekly report", "21 – 27 Dec 2026", 15, 12, 10, 14, 2,
        listOf(
            AppUsage("example.video", "Video Diary", 183 * MINUTE, 28, 15),
            AppUsage("example.music", "Pocket Radio", 92 * MINUTE, 12),
            AppUsage("example.chat", "Chat", 27 * MINUTE, 51),
            AppUsage("example.maps", "Maps", 8 * MINUTE, 1)
        ), "Nice work. The overdue squad would also love a little attention."
    )

    private fun capture(name: String, image: Bitmap) {
        val file = File("build/screenshots/$name.png")
        file.parentFile?.mkdirs()
        file.outputStream().use { assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    @Test fun previewsRespectAppPrivacyAndOmitUnavailableStats() {
        val named = reportImage(context, report, false)
        assertEquals(1080, named.width)
        assertEquals(1350, named.height)
        capture("report-share", named)
        val masked = reportImage(context, report, true)
        assertFalse(named.sameAs(masked))
        val renamed = report.copy(apps = report.apps!!.map { it.copy(packageName = "private", label = "Private") })
        assertTrue(masked.sameAs(reportImage(context, renamed, true)))
        val tasks = reportImage(context, report.copy(apps = null), false)
        assertEquals(1080, tasks.height)
        assertTrue(tasks.sameAs(reportImage(context, report.copy(apps = emptyList()), false)))
        capture("report-tasks", tasks)
    }

    @Test fun sharesGrantReadAccessOnlyToOnePngInTheReportsDirectory() {
        val folder = reportCache(context).apply { mkdirs() }
        val old = File.createTempFile("old-", ".png", folder).apply { setLastModified(1000L) }
        val image = reportImage(context, report, true)
        val intent = reportShareIntent(context, image)
        assertFalse(old.exists())
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("image/png", intent.type)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, intent.flags)
        val uri = requireNotNull(intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals("content", uri.scheme)
        assertEquals("${context.packageName}.reports", uri.authority)
        assertEquals(uri, intent.clipData!!.getItemAt(0).uri)
        val file = File(folder, requireNotNull(uri.lastPathSegment))
        assertTrue(image.sameAs(BitmapFactory.decodeFile(file.path)))
        assertThrows(IllegalArgumentException::class.java) {
            FileProvider.getUriForFile(context, uri.authority!!, File(context.cacheDir, "private.txt"))
        }
    }

    @Suppress("DEPRECATION") // Inspect pending rows and rollback in Robolectric's simulated MediaStore.
    @Test fun downloadPublishesOnlyTheFinishedPngAndCleansUpFailures() {
        val resolver = shadowOf(context.contentResolver)
        resolver.setNextDatabaseIdForInserts(0)
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val stream = ByteArrayOutputStream()
        resolver.registerOutputStream(ContentUris.withAppendedId(collection, 1), stream)
        val image = reportImage(context, report, false)
        downloadReport(context, image)
        val bytes = stream.toByteArray()
        assertTrue(image.sameAs(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)))
        val inserted = resolver.insertStatements.last().contentValues
        assertEquals("Download/Sankalp", inserted.getAsString(MediaStore.MediaColumns.RELATIVE_PATH))
        assertEquals(1, inserted.getAsInteger(MediaStore.MediaColumns.IS_PENDING))
        assertEquals(0, resolver.updateStatements.last().contentValues.getAsInteger(MediaStore.MediaColumns.IS_PENDING))
        val failed = ContentUris.withAppendedId(collection, 2)
        resolver.registerOutputStreamSupplier(failed) { error("Disk full") }
        assertThrows(IllegalStateException::class.java) { downloadReport(context, image) }
        assertTrue(failed in resolver.deletedUris)
    }
}
