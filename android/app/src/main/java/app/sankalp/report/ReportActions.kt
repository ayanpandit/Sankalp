package app.sankalp.report

import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.sankalp.ui.*
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ReportActions(report: Report) {
    var preview by rememberSaveable { mutableStateOf(false) }
    Primary("Save or share report") { preview = true }
    // Freeze the preview if the live usage counters update while the sheet is open.
    if (preview) ReportPreview(remember { report }) { preview = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportPreview(report: Report, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var hideNames by rememberSaveable { mutableStateOf(false) }
    var image by remember(hideNames) { mutableStateOf<Bitmap?>(null) }
    var pendingFile by rememberSaveable { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    val busy = working || pendingFile != null

    fun message(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    LaunchedEffect(hideNames) {
        try {
            image = withContext(Dispatchers.Default) { reportImage(context, report, hideNames, preview = true) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            message("Couldn’t create the report image.")
            close()
        }
    }

    fun export(action: suspend () -> Unit) {
        working = true
        scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message("Couldn’t export the report. Try again.")
            } finally {
                working = false
            }
        }
    }

    // Android 8–9 uses the system file picker. Keep the exact preview across picker recreation.
    val chooseFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(REPORT_TYPE)) { uri ->
        val name = pendingFile ?: return@rememberLauncherForActivityResult
        pendingFile = null
        export {
            withContext(Dispatchers.IO) {
                val file = File(reportCache(context), name)
                try {
                    if (uri != null) file.inputStream().use { input ->
                        checkNotNull(context.contentResolver.openOutputStream(uri)).use { input.copyTo(it) }
                    }
                } finally {
                    file.delete()
                }
            }
            if (uri != null) message("Report saved")
        }
    }

    fun exportImage(action: suspend (Bitmap) -> Unit) = export {
        val png = withContext(Dispatchers.Default) { reportImage(context, report, hideNames) }
        action(png)
    }

    fun download() = exportImage { bitmap ->
        if (Build.VERSION.SDK_INT >= 29) {
            withContext(Dispatchers.IO) { downloadReport(context, bitmap) }
            message("Saved to Downloads/Sankalp")
        } else {
            val file = withContext(Dispatchers.IO) { cacheReport(context, bitmap) }
            pendingFile = file.name
            try {
                chooseFile.launch(reportFilename())
            } catch (failure: Exception) {
                pendingFile = null
                withContext(Dispatchers.IO) { file.delete() }
                throw failure
            }
        }
    }

    val available = LocalWindowInfo.current.containerSize.height
    val height = with(LocalDensity.current) { (available.toDp() * .54f).coerceIn(192.dp, 520.dp) }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Paper) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Report preview", Modifier.weight(1f), style = heading)
                TextButton(close) { Text("Done", style = strong) }
            }
            val bitmap = image
            val ratio = if (report.apps.isNullOrEmpty()) 1f else .8f
            BoxWithConstraints(Modifier.widthIn(max = height * ratio).fillMaxWidth().aspectRatio(ratio)
                .clip(Corners).border(1.dp, Line, Corners),
                contentAlignment = Alignment.Center) {
                if (bitmap == null) CircularProgressIndicator()
                else {
                    Image(bitmap.asImageBitmap(), "${report.period}, ${report.dates}", Modifier.fillMaxSize())
                    val scale = maxWidth / bitmap.width
                    with(ReportPanda) {
                        Panda(Modifier.align(AbsoluteAlignment.TopLeft)
                            .absoluteOffset(scale * (cx - size / 2), scale * (cy - size / 2))
                            .size(scale * size))
                    }
                }
            }
            if (!report.apps.isNullOrEmpty()) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .toggleable(hideNames, enabled = !busy, role = Role.Switch) { hideNames = it },
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Hide app names", Modifier.weight(1f), style = strong)
                    Switch(hideNames, null, enabled = !busy)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val style = Modifier.weight(1f).heightIn(min = 56.dp)
                val shape = RoundedCornerShape(18.dp)
                val enabled = bitmap != null && !busy
                OutlinedButton(::download, style, enabled, shape = shape,
                    contentPadding = PaddingValues(8.dp)) { Text("Download", style = strong) }
                Button({
                    exportImage { png ->
                        val send = withContext(Dispatchers.IO) { reportShareIntent(context, png) }
                        context.startActivity(Intent.createChooser(send, "Share report"))
                    }
                }, style, enabled, shape = shape, contentPadding = PaddingValues(8.dp)) {
                    Text("Share", style = strong)
                }
            }
        }
    }
}
