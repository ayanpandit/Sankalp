package app.sankalp.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.sankalp.PlannerModel
import app.sankalp.R
import app.sankalp.alarm.AlarmSound
import app.sankalp.alarm.Alarms
import app.sankalp.data.Quiet
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal fun quietUntil(
    now: Long, date: LocalDate, hour: Int, minute: Int, zone: ZoneId = ZoneId.systemDefault()
): Long {
    val current = Instant.ofEpochMilli(now).atZone(zone)
    val target = date.atTime(hour, minute).atZone(zone)
    val passedToday = date == current.toLocalDate() && !target.isAfter(current)
    return (if (passedToday) target.plusDays(1) else target).toInstant().toEpochMilli()
}

private fun Long.localTime() = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault())
private val shortDate = DateTimeFormatter.ofPattern("EEE, d MMM")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuietTime(model: PlannerModel, now: Long, profile: () -> Unit) {
    val context = LocalContext.current
    val current = model.planner.quiet?.takeIf { it.until > now }
    var mode by rememberSaveable { mutableStateOf("Sleep") }
    var minutes by rememberSaveable { mutableStateOf("420") }
    val ring = remember { AlarmSound.enabled(context) }
    var needsAccess by remember { mutableStateOf(false) }
    LifecycleResumeEffect(context) {
        needsAccess = ring && !(Alarms.notificationsAllowed(context) &&
            Alarms.alarmChannelEnabled(context) && Alarms.exactAllowed(context))
        onPauseOrDispose {}
    }
    var fixed by rememberSaveable { mutableStateOf<Long?>(null) }
    val length = minutes.toLongOrNull()?.takeIf { it in 1..1440 }?.times(60_000)
    val deadline = fixed ?: length?.plus(now)

    fun chooseTime() {
        val initial = (deadline ?: now).localTime()
        TimePickerDialog(context, { _, hour, minute ->
            val date = fixed?.localTime()?.toLocalDate() ?: LocalDate.now()
            fixed = quietUntil(System.currentTimeMillis(), date, hour, minute)
        }, initial.hour, initial.minute, DateFormat.is24HourFormat(context)).show()
    }

    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Quiet time", Modifier.weight(1f), style = title)
            ProfileButton(model.name.orEmpty(), profile)
        }
        Box(Modifier.fillMaxWidth().clip(Corners)) {
            Image(painterResource(R.drawable.night), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
            Column(Modifier.fillMaxWidth(.55f).heightIn(min = 134.dp).padding(16.dp)) {
                Text(current?.label ?: "A little rest", style = heading, color = Color.White)
                Spacer(Modifier.height(6.dp))
                if (current == null) {
                    Text("Pause Sankalp notifications.", style = body, color = Color.White)
                } else {
                    val seconds = (current.until - now + 999) / 1000
                    Text("%02d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60),
                        style = strong, color = Color.White)
                }
            }
        }
        AnimatedContent(current, label = "quiet mode") { active ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (active != null) {
                    val end = clockTime(active.until)
                    Text(if (active.ring && ring && !needsAccess) "Alarm set for $end" else "Quiet until $end", style = heading)
                    Text(shortDate.format(active.until.localTime()), color = Soft)
                    if (active.ring && needsAccess) Text("Alarm unavailable. Check Profile → Permissions or turn off ringing in Alarms.", style = small, color = Orange)
                    Primary("End quiet time") { model.change { it.copy(quiet = null) } }
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Sleep", "Riding", "Other").forEach { label ->
                            Choice(label, label == mode) {
                                mode = label
                                minutes = if (label == "Sleep") "420" else "30"
                            }
                        }
                    }
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("How long?", Modifier.align(Alignment.CenterVertically), style = strong)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Choice("Duration", fixed == null) { fixed = null }
                            Choice("Until", fixed != null, ::chooseTime)
                        }
                    }
                    Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val absolute = fixed
                        if (absolute == null) {
                            Minutes(minutes, if (mode == "Sleep") listOf(360, 420, 480, 540)
                                else listOf(15, 30, 60, 90)) { minutes = it }
                        } else {
                            val time = absolute.localTime()
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Choice(clockTime(absolute), true, ::chooseTime)
                                Choice(shortDate.format(time), false) {
                                    DatePickerDialog(context, { _, year, month, day ->
                                        fixed = LocalDate.of(year, month + 1, day).atTime(time.toLocalTime())
                                            .atZone(time.zone).toInstant().toEpochMilli()
                                    }, time.year, time.monthValue - 1, time.dayOfMonth).apply {
                                        datePicker.minDate = System.currentTimeMillis()
                                        show()
                                    }
                                }
                            }
                        }
                    }
                    if (deadline == null) {
                        Text("Choose 1 to 1,440 minutes.", color = Orange)
                    } else if (deadline <= now) {
                        Text("Choose a time in the future.", color = Orange)
                    } else {
                        val remaining = duration(((deadline - now + 59_999) / 60_000).toInt())
                        val end = clockTime(deadline)
                        val date = shortDate.format(deadline.localTime())
                        Text(if (ring) "Alarm in $remaining · $date at $end" else "Silent for $remaining · $date until $end",
                            style = small, color = Pine)
                    }
                    if (needsAccess) {
                        Text("Alarm unavailable. Check Profile → Permissions or turn off ringing in Alarms.", style = small, color = Orange)
                    } else {
                        Primary("Start quiet time", deadline != null && deadline > now, Mark.Moon) {
                            val start = System.currentTimeMillis()
                            val end = fixed ?: start + requireNotNull(length)
                            if (end > start) {
                                // The phone's alarm preference stays local, including during an active pause.
                                val pause = Quiet(mode, end)
                                model.change { it.pause(pause) }
                                fixed = null
                            } else chooseTime()
                        }
                    }
                }
            }
        }
    }
}
