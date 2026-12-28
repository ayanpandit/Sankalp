package app.sankalp.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.sankalp.data.DAY_MS
import app.sankalp.data.Task
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

fun pickDate(context: Context, date: LocalDate, select: (LocalDate) -> Unit) {
    DatePickerDialog(context, { _, year, month, day ->
        select(LocalDate.of(year, month + 1, day))
    }, date.year, date.monthValue - 1, date.dayOfMonth).show()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskEditor(task: Task?, close: () -> Unit, save: (Task) -> Unit, delete: (String) -> Unit) {
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf(task?.title.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(task?.description.orEmpty()) }
    var custom by rememberSaveable { mutableStateOf(task != null) }
    var dueAt by rememberSaveable { mutableLongStateOf(task?.dueAt ?: (System.currentTimeMillis() + DAY_MS)) }
    var expired by remember { mutableStateOf(false) }
    val date = remember(dueAt) { Instant.ofEpochMilli(dueAt).atZone(ZoneId.systemDefault()) }
    Page {
        Header(if (task == null) "New task" else "Edit task", close, task?.let { { delete(it.id) } })
        Field(name, "Task title") { name = it.take(180) }
        Field(description, "Description (optional)", 3) { description = it }
        Panel(color = Mint) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Symbol(Mark.Clock, Pine, 19.dp)
                Text("Finish by", style = strong)
            }
            if (task == null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice("In 24 hours", !custom) { custom = false; expired = false }
                    Choice("Set date & time", custom) { custom = true }
                }
            }
            if (!custom) Text("Your 24 hours start when you save.", style = small, color = Pine)
            AnimatedVisibility(custom) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DeadlineField(date.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy"))) {
                        pickDate(context, date.toLocalDate()) {
                            dueAt = it.atTime(date.toLocalTime()).atZone(date.zone).toInstant().toEpochMilli()
                            expired = false
                        }
                    }
                    DeadlineField(clockTime(dueAt)) {
                        TimePickerDialog(context, { _, hour, minute ->
                            dueAt = date.withHour(hour).withMinute(minute).withSecond(0).withNano(0).toInstant().toEpochMilli()
                            expired = false
                        }, date.hour, date.minute, DateFormat.is24HourFormat(context)).show()
                    }
                    if (expired) Text("Choose a future date and time.", color = Orange)
                }
            }
        }
        if (task != null) {
            task.createdAt?.let { Text("Posted ${timeStamp(it)}", style = small, color = Soft) }
        }
        Primary("Save task", name.isNotBlank(), Mark.Tick) {
            val posted = System.currentTimeMillis()
            val deadline = if (custom) dueAt else posted + DAY_MS
            if (deadline <= posted && deadline != task?.dueAt) {
                expired = true
                return@Primary
            }
            val original = task ?: Task(name.trim(), createdAt = posted)
            save(original.copy(title = name.trim(), description = description.trim(),
                dueAt = deadline))
        }
    }
}

@Composable
private fun DeadlineField(label: String, choose: () -> Unit) {
    Surface(choose, shape = RoundedCornerShape(15.dp), color = Color.White, border = Outline) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = strong)
            Symbol(Mark.Down, Pine, 18.dp)
        }
    }
}
