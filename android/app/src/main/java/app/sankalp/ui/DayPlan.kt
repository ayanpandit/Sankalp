package app.sankalp.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sankalp.PlannerModel
import app.sankalp.data.Task
import app.sankalp.weather.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.sin

private val longDate = DateTimeFormatter.ofPattern("EEEE, d MMMM")
private val shortDay = DateTimeFormatter.ofPattern("EEE")
private val glass = Color(0xFAFFFFFF)
private val rim = BorderStroke(1.dp, Color(0xFFD3E2DA))

fun dayLabel(date: LocalDate): String = when (date) {
    LocalDate.now() -> "Today"
    LocalDate.now().plusDays(1) -> "Tomorrow"
    LocalDate.now().minusDays(1) -> "Yesterday"
    else -> date.format(DateTimeFormatter.ofPattern("d MMM"))
}

@Composable
internal fun DayPlan(
    model: PlannerModel, date: String?, now: Long, weather: WeatherState,
    scroll: LazyListState, select: (String?) -> Unit,
    settings: () -> Unit, permissions: () -> Unit, task: (String?) -> Unit, quiet: () -> Unit
) {
    val compact = LocalConfiguration.current.run { screenWidthDp < 360 || screenHeightDp < 700 }
    val day = remember(date) { date?.let(LocalDate::parse) }
    val plan = model.planner
    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val byDate = remember(plan.tasks, zone) {
        plan.tasks.groupBy { Instant.ofEpochMilli(it.dueAt).atZone(zone).toLocalDate() }
    }
    val tasks = remember(plan.tasks, day, zone) {
        val visible = if (day == null) plan.tasks else byDate[day].orEmpty()
        visible.sortedWith(compareBy<Task> { it.done }.thenBy { it.dueAt })
    }
    val done = remember(tasks) { tasks.count { it.done } }
    val overdue = tasks.count { !it.done && now >= it.dueAt }
    val paused = plan.quiet?.takeIf { it.until > now }
    val margin = if (compact) 12.dp else 18.dp
    val gap = if (compact) 8.dp else 12.dp

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (weather.status != WeatherStatus.Starting) Landscape(weather.weather, scroll)
        Spacer(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(
            0f to Color.Transparent, .22f to Paper.copy(.35f), .42f to Paper.copy(.94f))))
        LazyColumn(Modifier.safeDrawingPadding().widthIn(max = 600.dp).fillMaxSize()
            .padding(bottom = DockSpace - 10.dp), state = scroll,
            contentPadding = PaddingValues(margin, gap, margin, gap),
            verticalArrangement = Arrangement.spacedBy(gap)) {
            item("overview") {
                Overview(day, today, model.name.orEmpty(), weather, tasks.size, done,
                    compact, select, settings, permissions)
            }
            item("dates") { DateStrip(day, today, byDate.keys, compact, select) }
            if (paused != null) item("quiet") {
                Surface(quiet, shape = Corners, color = Lilac, border = Outline) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Symbol(Mark.Moon, Ink, 19.dp)
                        Text("${paused.label} until ${clockTime(paused.until)}",
                            Modifier.weight(1f).padding(horizontal = 10.dp), style = strong,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Symbol(Mark.Next, Ink, 16.dp)
                    }
                }
            }
            item("summary") {
                Surface(color = glass, shape = Corners, border = rim, shadowElevation = 2.dp) {
                    Column {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(end = 4.dp)) {
                                Text(if (day == null) "All tasks" else "Due ${dayLabel(day).lowercase()}",
                                    style = if (compact) strong else heading, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (day != null) {
                                    Text("Show all tasks", Modifier.clickable { select(null) }.padding(vertical = 4.dp),
                                        style = small, color = Pine)
                                } else if (tasks.isNotEmpty()) {
                                    Text("${tasks.size - done} left" + if (overdue > 0) "  ·  $overdue overdue" else "",
                                        style = small, color = if (overdue > 0) Orange else Soft)
                                }
                            }
                            Button({ task(null) }, shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp)) {
                                Symbol(Mark.Plus, size = 18.dp)
                                Spacer(Modifier.width(5.dp))
                                Text("New task", style = small)
                            }
                        }
                        if (tasks.isEmpty()) {
                            HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = Line)
                            Column(Modifier.fillMaxWidth().clickable { task(null) }.padding(16.dp)) {
                                Text(if (day == null) "Add your first task" else "No deadlines this day", style = strong)
                                Text("What would you like to finish?", style = small, color = Soft)
                            }
                        }
                    }
                }
            }
            items(tasks, key = { it.id }, contentType = { "task" }) { item ->
                TaskCard(item, now, Modifier.animateItem(), edit = { task(item.id) },
                    toggle = { model.change { it.toggleTask(item.id) } })
            }
        }
    }
}

@Composable
private fun Overview(
    day: LocalDate?, today: LocalDate, name: String, state: WeatherState, total: Int, done: Int,
    compact: Boolean, select: (String?) -> Unit, settings: () -> Unit, permissions: () -> Unit
) {
    val context = LocalContext.current
    val text = if (state.weather?.night == true) Color.White else Ink
    val fraction = if (total == 0) 0f else done.toFloat() / total
    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                    .clickable { pickDate(context, day ?: today) { select(it.toString()) } }) {
                    Text((day ?: today).format(longDate), style = small, color = text,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(day?.let(::dayLabel) ?: "My tasks", color = text,
                            style = if (compact) title.copy(fontSize = 28.sp, lineHeight = 31.sp) else title,
                            modifier = Modifier.weight(1f, fill = false))
                        Spacer(Modifier.width(5.dp))
                        Symbol(Mark.Down, text, 20.dp, "Choose date")
                    }
                }
                ProfileButton(name, settings)
            }
            Spacer(Modifier.height(if (compact) 7.dp else 14.dp))
            Column(Modifier.fillMaxWidth(.60f), verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)) {
                WeatherBadge(state, permissions)
                Surface(shape = Corners, color = glass, border = rim) {
                    Column(Modifier.fillMaxWidth().heightIn(min = if (compact) 80.dp else 94.dp)
                        .padding(horizontal = 13.dp, vertical = if (compact) 8.dp else 12.dp),
                        verticalArrangement = Arrangement.Center) {
                        val progress = when {
                            total == 0 -> "Fresh start"
                            done == total -> "All done!"
                            else -> "${(fraction * 100 + .5f).toInt()}%"
                        }
                        Text(progress, style = if (total == 0) strong else if (compact) heading
                            else title.copy(fontSize = 29.sp, lineHeight = 32.sp), color = Pine)
                        if (total == 0) {
                            Spacer(Modifier.height(4.dp))
                            Text(if (day == null || day == today) "Pick one small win for today." else "No tasks due on this date.", style = small, color = Ink)
                        } else {
                            Timeline(fraction, Pine, Modifier.padding(vertical = 6.dp).height(7.dp))
                            Text("$done of $total complete", style = small, color = Ink)
                        }
                    }
                }
            }
        }
        Box(Modifier.matchParentSize().padding(top = 49.dp), contentAlignment = Alignment.BottomEnd) {
            Panda(Modifier.fillMaxWidth(.37f).fillMaxHeight().island(state.weather?.sky), state.weather?.sky)
            key(day) { Celebrate(done) }
        }
    }
}

@Composable
private fun Celebrate(done: Int) {
    val burst = remember { Animatable(1f) }
    var previous by remember { mutableIntStateOf(done) }
    LaunchedEffect(done) {
        val celebrate = done > previous
        previous = done
        if (celebrate) {
            burst.snapTo(0f)
            burst.animateTo(1f, tween(850, easing = LinearOutSlowInEasing))
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val t = burst.value
        if (t >= 1f) return@Canvas
        repeat(16) { i ->
            val x = size.width * (.76f + (i - 8) * .033f * t)
            val y = size.height * (.57f - (.45f + i % 4 * .1f) * sin(t * 3.14f))
            drawCircle(if (i % 2 == 0) Color.White else Color(0xFFFFCB45), 3.dp.toPx() * (1f - t), Offset(x, y))
        }
    }
}

@Composable
private fun DateStrip(
    day: LocalDate?, today: LocalDate, dates: Set<LocalDate>, compact: Boolean, select: (String?) -> Unit
) {
    val first = if (day == null || day in today.minusDays(2)..today.plusDays(4)) today.minusDays(2) else day.minusDays(3)
    Surface(shape = Corners, color = glass, border = rim, shadowElevation = 2.dp) {
        Row(Modifier.fillMaxWidth().padding(5.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(7) { index ->
                val current = first.plusDays(index.toLong())
                val chosen = current == day
                val color by animateColorAsState(if (chosen) Pine else if (current == today) Color(0xFFD4E7E3)
                    else Color.Transparent, label = "date")
                Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(color)
                    .semantics { selected = chosen; contentDescription = current.format(longDate) }
                    .clickable { select(if (chosen) null else current.toString()) }
                    .padding(vertical = if (compact) 3.dp else 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(current.format(shortDay).take(2), style = small, color = if (chosen) Mint else Soft, maxLines = 1)
                    Text(current.dayOfMonth.toString(), style = strong, color = if (chosen) Color.White else Ink, maxLines = 1)
                    Spacer(Modifier.padding(top = 2.dp).size(4.dp).background(
                        if (current in dates) if (chosen) Color(0xFFFFCE59) else Pine
                        else Color.Transparent, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun Timeline(fraction: Float, tint: Color, modifier: Modifier) {
    val progress = animateFloatAsState(fraction, tween(420), label = "progress")
    Canvas(modifier.fillMaxWidth()) {
        val r = size.height / 2
        drawLine(Line, Offset(r, r), Offset(size.width - r, r), size.height, StrokeCap.Round)
        if (progress.value > 0f) drawLine(tint, Offset(r, r),
            Offset(r + (size.width - size.height) * progress.value, r), size.height, StrokeCap.Round)
    }
}

@Composable
private fun TaskCard(task: Task, now: Long, modifier: Modifier, edit: () -> Unit, toggle: () -> Unit) {
    val overdue = now >= task.dueAt && !task.done
    val accent = if (overdue) Orange else Pine
    val check by animateColorAsState(if (task.done) Pine else Color.White, label = "check")
    Surface(edit, modifier.fillMaxWidth(), shape = Corners, shadowElevation = 2.dp,
        border = if (overdue) BorderStroke(1.dp, Color(0xFFE7B092)) else rim,
        color = if (task.done) Color(0xF5E8F6EB) else Color(0xFCFFFFFF)) {
        Row(Modifier.padding(start = 4.dp, top = 7.dp, bottom = 7.dp, end = 14.dp)) {
            IconButton(toggle, Modifier.semantics { contentDescription = if (task.done) "Reopen task" else "Complete task" }) {
                Box(Modifier.size(24.dp).background(check, CircleShape)
                    .border(2.dp, if (task.done) Pine else Color(0xFF85A79A), CircleShape),
                    contentAlignment = Alignment.Center) {
                    if (task.done) Symbol(Mark.Tick, Color.White, 18.dp)
                }
            }
            Column(Modifier.weight(1f).padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(task.title, Modifier.weight(1f), style = strong, color = if (task.done) Soft else Ink,
                        textDecoration = if (task.done) TextDecoration.LineThrough else null,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Symbol(Mark.Next, Soft, 16.dp)
                }
                if (task.description.isNotBlank()) {
                    Text(task.description, style = small, color = Soft, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (task.done) {
                    task.completedAt?.let { Text("Finished ${timeStamp(it)}", style = small, color = Pine) }
                } else {
                    Row(Modifier.padding(top = 4.dp).background(if (overdue) Peach else Mint, CircleShape)
                        .padding(horizontal = 9.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Symbol(Mark.Clock, accent, 14.dp)
                        Spacer(Modifier.width(5.dp))
                        Text("Due ${timeStamp(task.dueAt)}", style = small, color = accent)
                    }
                    val start = task.createdAt
                    if (start != null) {
                        val elapsed = (now - start).coerceAtLeast(0)
                        val fraction = (elapsed.toFloat() / (task.dueAt - start).coerceAtLeast(1)).coerceIn(0f, 1f)
                        Timeline(fraction, accent, Modifier.padding(vertical = 4.dp).height(4.dp))
                    }
                    val left = if (overdue) "${span(now - task.dueAt)} overdue" else "${span(task.dueAt - now)} left"
                    Text(if (start != null) "${span(now - start)} elapsed  ·  $left" else left, style = small, color = Soft)
                }
            }
        }
    }
}
