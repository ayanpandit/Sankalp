package app.sankalp.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sankalp.data.Task
import app.sankalp.PlannerModel

@Composable
fun ReminderSettings(model: PlannerModel, back: () -> Unit) {
    val plan = model.planner
    var minutes by rememberSaveable { mutableStateOf(plan.intervalMinutes.toString()) }
    var enabled by rememberSaveable { mutableStateOf(plan.remindersEnabled) }
    Page {
        Header("Notifications", back)
        Panel(color = Mint) {
            Toggle("Task notifications", enabled) { enabled = it }
            Text("Get one check-in with time elapsed, time left and a friendly roast.")
        }
        if (enabled) {
            Text("Remind me every", style = strong)
            Minutes(minutes, listOf(10, 15, 30, 45, 60)) { minutes = it }
            if (minutes.toIntOrNull() !in 1..1440) Text("Choose 1 to 1,440 minutes.", color = Orange)
        }
        Primary("Save settings", !enabled || minutes.toIntOrNull() in 1..1440) {
            val interval = if (enabled) minutes.toInt() else plan.intervalMinutes
            model.change { it.copy(intervalMinutes = interval, remindersEnabled = enabled) }
            back()
        }
        NotificationSoundSettings()
        if (plan.tasks.any { !it.done }) {
            ReminderWindows(plan.tasks) { id, lead ->
                model.change { current ->
                    current.copy(tasks = current.tasks.map { task ->
                        if (task.id == id) task.copy(remindBeforeMinutes = lead) else task
                    })
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderWindows(tasks: List<Task>, update: (String, Int) -> Unit) {
    val pending = remember(tasks) { tasks.filterNot { it.done }.sortedBy { it.dueAt } }
    var picking by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    Panel {
        Text("Reminder windows", style = heading)
        Text("New tasks join check-ins 24 hours before they’re due. Pick a task to change its window.", style = small, color = Soft)
        TextButton({ picking = true }) { Text("Choose a task") }
    }
    if (picking) AlertDialog(onDismissRequest = { picking = false },
        title = { Text("Choose a task", style = heading) },
        text = {
            LazyColumn {
                items(pending, key = { it.id }) { task ->
                    Surface({ selected = task.id; picking = false }, color = Paper, shape = Corners) {
                        Row(Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(task.title, style = strong, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("Due ${timeStamp(task.dueAt)}", style = small, color = Soft)
                            }
                            Text(duration(task.remindBeforeMinutes), style = small, color = Pine)
                        }
                    }
                }
            }
        }, confirmButton = { TextButton({ picking = false }) { Text("Cancel") } })
    val task = pending.find { it.id == selected } ?: return
    var lead by rememberSaveable(task.id) { mutableStateOf(task.remindBeforeMinutes.toString()) }
    val valid = lead.toIntOrNull() in 1..525_600
    AlertDialog(onDismissRequest = { selected = null }, title = {
        Text(task.title, style = heading, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Start reminders before it’s due", style = strong)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(60, 360, 1440, 2880).forEach { minutes ->
                    Choice(duration(minutes), lead.toIntOrNull() == minutes) { lead = minutes.toString() }
                }
            }
            OutlinedTextField(lead, { if (it.length <= 6 && it.all(Char::isDigit)) lead = it },
                Modifier.fillMaxWidth(), singleLine = true, shape = Corners, isError = !valid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                label = { Text("Minutes before deadline") },
                supportingText = { Text(if (valid) duration(lead.toInt()) else "Use 1 to 525,600 minutes.") })
        }
    }, confirmButton = {
        TextButton({ update(task.id, lead.toInt()); selected = null }, enabled = valid) { Text("Save window") }
    }, dismissButton = { TextButton({ selected = null }) { Text("Cancel") } })
}
