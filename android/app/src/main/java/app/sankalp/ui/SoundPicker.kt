package app.sankalp.ui

import android.media.AudioManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.sankalp.R
import app.sankalp.alarm.*
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun AlarmSettings(back: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(AlarmSound.enabled(context)) }
    var muted by remember { mutableStateOf(false) }
    LifecycleResumeEffect(context) {
        muted = context.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_ALARM) == 0
        onPauseOrDispose {}
    }
    Page {
        Header("Alarms", back)
        Panel(color = Mint) {
            Toggle("Ring at the end", enabled) {
                enabled = it
                AlarmSound.setEnabled(context, it)
                if (!it) Alarms.stop(context)
                scope.launch(Dispatchers.IO) { Alarms.sync(context) }
            }
            Text(if (enabled) "An alarm repeats when quiet time ends, for up to five minutes."
                else "Quiet time ends silently on this phone.")
        }
        SoundPicker(SoundUse.Alarm)
        if (enabled) {
            if (muted) Text("Your phone’s alarm volume is muted.", color = Orange)
        }
    }
}

@Composable
fun NotificationSoundSettings() {
    SoundPicker(SoundUse.Notification)
}

private val SoundUse.label get() = if (this == SoundUse.Alarm) "Alarm sound" else "Notification sound"
private val SoundUse.phoneSound get() = if (this == SoundUse.Alarm) "Phone alarm" else "Phone notification"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SoundPicker(use: SoundUse) {
    val context = LocalContext.current
    var sound by remember(use) { mutableStateOf(AlarmSound.read(context, use)) }
    var open by rememberSaveable { mutableStateOf(false) }
    Surface({ open = true }, color = Lilac, shape = Corners) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Symbol(Mark.Bell, Ink)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(use.label, style = strong)
                Text("${sound.volume}% · ${sound.clip?.name ?: use.phoneSound}", style = small,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Symbol(Mark.Next, Soft, 18.dp)
        }
    }
    if (open) {
        ModalBottomSheet({ open = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Paper) {
            SoundControls(use, sound, saved = {
                sound = it
                open = false
            })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoundControls(use: SoundUse, original: AlarmSound, saved: (AlarmSound) -> Unit) {
    val context = LocalContext.current
    val alarm = use == SoundUse.Alarm
    val preview = remember { ClipPlayer(context, looping = false, use = use) }
    var playing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var sound by remember { mutableStateOf(original) }
    var imported by remember { mutableStateOf<AlarmClip?>(null) }

    fun stop() {
        preview.stop()
        playing = false
    }
    fun change(next: AlarmSound) {
        stop()
        error = null
        if (imported?.file != next.clip?.file) {
            imported?.path(context)?.delete()
            imported = null
        }
        sound = next
    }
    LifecycleResumeEffect(preview) { onPauseOrDispose { stop() } }
    DisposableEffect(Unit) { onDispose { imported?.path(context)?.delete() } }

    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            error = null
            var pending: AlarmClip? = null
            try {
                withContext(Dispatchers.IO) { pending = importClip(context, uri) }
                val track = requireNotNull(pending)
                change(sound.copy(clip = if (alarm) track else track.noticeAt(0, 5_000)))
                imported = track
                pending = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = "Choose a playable audio file at least one second long and up to 32 MB."
            } finally {
                pending?.path(context)?.delete()
                busy = false
            }
        }
    }

    fun save() {
        stop()
        val selected = sound
        scope.launch {
            busy = true
            error = null
            var rendered: File? = null
            try {
                if (!alarm && selected.clip != null) {
                    withContext(Dispatchers.IO) {
                        val output = File.createTempFile("quiet-", ".wav", context.noBackupFilesDir)
                        rendered = output
                        renderNotification(context, selected, output)
                    }
                }
                selected.save(context, use, rendered)
                imported = null
                saved(selected)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = "Couldn’t save this clip. Check storage or try another MP3."
            } finally {
                rendered?.delete()
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        .padding(horizontal = 22.dp).padding(bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        IllustratedCard(R.drawable.lake, Lilac) {
            Text(use.label, style = heading)
            Text(if (alarm) "Loops when quiet time ends." else "Plays once for task and app alerts.", style = small)
        }
        val clip = sound.clip
        Text(clip?.name ?: use.phoneSound, style = strong, maxLines = 2, overflow = TextOverflow.Ellipsis)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({
                stop()
                pick.launch(arrayOf("audio/*"))
            }, enabled = !busy) { Text("Choose MP3", style = small) }
            if (clip != null) TextButton({
                change(if (alarm) sound.copy(clip = null) else AlarmSound())
            }, enabled = !busy) { Text(if (alarm) "Use phone alarm" else "Use phone sound", style = small) }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (clip != null) {
            ClipRange(clip, alarm, !busy) { change(sound.copy(clip = it)) }
        }
        if (alarm || clip != null) {
            val level = if (alarm) "Alarm" else "Notification"
            Text("$level level · ${sound.volume}% of phone volume", style = small)
            Slider(sound.volume.toFloat(), { change(sound.copy(volume = it.roundToInt())) },
                enabled = !busy, valueRange = 10f..100f)
        }
        error?.let { Text(it, style = small, color = Orange) }
        OutlinedButton({
            if (playing) stop() else {
                error = null
                playing = true
                preview.play(sound) { failed ->
                    playing = false
                    if (failed) error = "Can’t preview this sound. Try another audio file."
                }
            }
        }, Modifier.fillMaxWidth(), enabled = !busy) {
            Symbol(if (playing) Mark.Pause else Mark.Play, size = 18.dp)
            Spacer(Modifier.width(8.dp))
            Text(if (playing) "Stop preview" else "Preview")
        }
        Primary("Save sound", !busy, onClick = ::save)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClipRange(clip: AlarmClip, alarm: Boolean, enabled: Boolean, change: (AlarmClip) -> Unit) {
    Panel {
        Text(if (alarm) "Loop this section" else "Select 1 to 30 seconds", style = strong)
        if (alarm) {
            RangeSlider(
                value = clip.startMs.toFloat()..clip.endMs.toFloat(),
                onValueChange = { change(clip.trim(it.start.roundToInt(), it.endInclusive.roundToInt())) },
                enabled = enabled, valueRange = 0f..clip.lengthMs.toFloat()
            )
        }
        val lastStart = (if (alarm) clip.endMs else clip.lengthMs) - 1_000
        ClipEdge("Start", clip.startMs, 0, lastStart, enabled, !alarm) {
            change(if (alarm) clip.trim(it, clip.endMs) else clip.noticeAt(it, clip.endMs - clip.startMs))
        }
        val lastEnd = if (alarm) clip.lengthMs else clip.startMs + minOf(MAX_NOTICE_MS, clip.lengthMs - clip.startMs)
        ClipEdge("End", clip.endMs, clip.startMs + 1_000, lastEnd, enabled, !alarm) {
            change(clip.trim(clip.startMs, it))
        }
    }
}

@Composable
private fun ClipEdge(
    label: String, millis: Int, min: Int, max: Int, enabled: Boolean, slider: Boolean, set: (Int) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val time = "%d:%02d.%d".format(millis / 60_000, millis / 1000 % 60, millis / 100 % 10)
        Text("$label · $time", Modifier.weight(1f), style = small)
        TextButton({ set(maxOf(min, millis - 1000)) }, enabled = enabled && millis > min) { Text("−1s", style = small) }
        TextButton({ set(minOf(max, millis + 1000)) }, enabled = enabled && millis < max) { Text("+1s", style = small) }
    }
    if (slider && max > min) {
        Slider(millis.toFloat(), { set(it.roundToInt()) },
            Modifier.semantics { contentDescription = "$label time" },
            enabled = enabled, valueRange = min.toFloat()..max.toFloat())
    }
}
