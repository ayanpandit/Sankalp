package app.sankalp.report

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.sankalp.R
import app.sankalp.data.Task
import app.sankalp.ui.*
import app.sankalp.usage.AppIcon
import app.sankalp.usage.AppUsage
import app.sankalp.usage.usageBetween
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun Reports(tasks: List<Task>, now: Long, back: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    var period by rememberSaveable { mutableStateOf(Period.Day) }
    var anchor by rememberSaveable { mutableStateOf<Long?>(null) }
    val range = remember(period, anchor, today, zone) {
        DateRange(period, anchor?.let(LocalDate::ofEpochDay) ?: today, zone)
    }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var usage by remember(range) { mutableStateOf<List<AppUsage>?>(null) }
    var loading by remember(range) { mutableStateOf(true) }
    LaunchedEffect(range, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            do {
                usage = withContext(Dispatchers.IO) {
                    usageBetween(context, range.from, range.endExclusive)
                }
                loading = false
                if (range.next <= today) break
                delay(60_000)
            } while (true)
        }
    }
    val report = remember(tasks, range, now / 60_000, usage) { reportFor(tasks, range, now, usage) }
    var expanded by remember(range) { mutableStateOf(false) }
    val completed = remember(tasks, range, expanded) {
        if (expanded) tasks.filter { it.done && it.completedAt in range }.sortedByDescending { it.completedAt }
        else emptyList()
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Header("Reports", back)
            Spacer(Modifier.height(12.dp))
            PeriodPicker(period) { period = it }
            DateSelector(range, today) { anchor = it?.toEpochDay() }
            IllustratedCard(R.drawable.valley) {
                Text(report.period, style = small, color = Pine)
                AnimatedContent(report.completed, label = "completed tasks") { Text("$it", style = title) }
                Text(if (report.completed == 1) "task finished" else "tasks finished", style = strong)
            }
        }
        item {
            Surface(color = Color.White, shape = Corners) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(report.roast, style = strong)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Stat("Created", report.created, Mint)
                        Stat("On time", report.onTime, Lilac)
                        Stat("Overdue", report.missed, Peach)
                    }
                    Text(when (report.due) {
                        0 -> "No deadlines in this period."
                        1 -> "1 task due in this period."
                        else -> "${report.due} tasks due in this period."
                    }, style = small, color = Soft)
                }
            }
        }
        if (!loading) item { ReportActions(report) }
        if (report.completed > 0) {
            item {
                Surface({ expanded = !expanded }, color = Lilac, shape = Corners) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Symbol(Mark.Tick)
                        Text("Completed tasks (${report.completed})", Modifier.weight(1f).padding(horizontal = 10.dp), style = strong)
                        Box(Modifier.rotate(if (expanded) 180f else 0f)) { Symbol(Mark.Down) }
                    }
                }
            }
            if (expanded) items(completed, key = { it.id }) { task ->
                Column(Modifier.animateItem().padding(horizontal = 10.dp)) {
                    Text(task.title, style = strong, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val time = requireNotNull(task.completedAt)
                    val status = if (time <= task.dueAt) "On time" else "Late"
                    Text("${timeStamp(time)}  ·  $status", style = small, color = Soft)
                }
            }
        }
        item {
            Text("Where time went", style = heading)
            Spacer(Modifier.height(6.dp))
            when {
                loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                report.apps == null -> Text("Usage data is unavailable. Check Usage Access in Profile → Permissions.", color = Soft)
                report.apps.isEmpty() -> Text("Choose apps in Profile → App controls to see screen time and opens here.", color = Soft)
                else -> Text("${screenTime(report.usageMillis)} in selected apps  ·  ${report.opens} recorded opens", style = strong, color = Pine)
            }
        }
        if (report.extraMinutes > 0) item {
            Text("Extra time granted · ${duration(report.extraMinutes)}", style = strong, color = Orange)
        }
        items(report.apps.orEmpty(), key = { it.packageName }) { app ->
            UsageBar(app, report.usageMillis)
        }
        if (!report.apps.isNullOrEmpty()) item {
            Text("Based on available Android history. Older days may have fewer recorded opens or missing usage.", style = small, color = Soft)
        }
    }
}

@Composable
private fun PeriodPicker(period: Period, choose: (Period) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Mint, CircleShape).padding(4.dp)) {
        Period.entries.forEach { item ->
            val selected = period == item
            val tint by animateColorAsState(if (selected) Pine else Color.Transparent, label = "period")
            Text(item.name, Modifier.weight(1f).clip(CircleShape).background(tint)
                .selectable(selected, role = Role.Tab) { choose(item) }.padding(vertical = 10.dp),
                textAlign = TextAlign.Center, style = strong, color = if (selected) Color.White else Pine)
        }
    }
}

@Composable
private fun DateSelector(range: DateRange, today: LocalDate, select: (LocalDate?) -> Unit) {
    val current = range.next > today
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ select(range.period.shift(range.start, -1)) }) {
            Box(Modifier.rotate(180f)) { Symbol(Mark.Next, Pine, label = "Previous period") }
        }
        TextButton({ select(null) }, Modifier.weight(1f), enabled = !current) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(range.dates, style = strong, color = Ink, textAlign = TextAlign.Center)
                if (!current) Text("Back to today", style = small, color = Pine)
            }
        }
        IconButton({ select(range.next) }, enabled = !current) {
            Symbol(Mark.Next, if (current) Line else Pine, label = "Next period")
        }
    }
}

@Composable
private fun RowScope.Stat(label: String, value: Int, tint: Color) {
    Column(Modifier.weight(1f).background(tint, Corners).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$value", style = heading)
        Text(label, style = small, textAlign = TextAlign.Center)
    }
}

private fun screenTime(millis: Long) = if (millis in 1..59_999) "<1m" else duration((millis / 60_000).toInt())

@Composable
private fun UsageBar(app: AppUsage, total: Long) {
    val fraction by animateFloatAsState(if (total == 0L) 0f else app.millis.toFloat() / total,
        tween(400), label = "screen time")
    Row(Modifier.fillMaxWidth().background(Color.White, Corners).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        AppIcon(app.packageName)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row {
                Text(app.label, Modifier.weight(1f), style = strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(screenTime(app.millis), style = strong, color = Pine)
            }
            Box(Modifier.fillMaxWidth().height(7.dp).background(Mint, CircleShape)) {
                Spacer(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(Pine, CircleShape))
            }
            if (app.extraMinutes > 0) Text("+${duration(app.extraMinutes)} granted", style = small, color = Orange)
            Text(if (app.opens == 1) "1 recorded open" else "${app.opens} recorded opens", style = small, color = Soft)
        }
    }
}
