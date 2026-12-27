package app.sankalp.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import kotlin.math.sin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sankalp.PlannerModel
import app.sankalp.R
import app.sankalp.data.Task
import app.sankalp.weather.*
import androidx.compose.ui.graphics.Brush
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

fun dayLabel(date: LocalDate): String = when (date) {
    LocalDate.now() -> "Today"
    LocalDate.now().plusDays(1) -> "Tomorrow"
    LocalDate.now().minusDays(1) -> "Yesterday"
    else -> date.format(DateTimeFormatter.ofPattern("d MMM"))
}

@Composable
fun DayPlan(
    model: PlannerModel, date: String?, now: Long, select: (String?) -> Unit,
    settings: () -> Unit, task: (String?) -> Unit, quiet: () -> Unit
) {
    val context = LocalContext.current
    val compact = LocalConfiguration.current.run { screenWidthDp < 360 || screenHeightDp < 700 }
    val day = date?.let(LocalDate::parse)
    val plan = model.planner
    val zone = ZoneId.systemDefault()
    val tasksByDate = remember(plan.tasks, zone) {
        plan.tasks.groupBy { Instant.ofEpochMilli(it.dueAt).atZone(zone).toLocalDate() }
    }
    val tasks = remember(plan.tasks, day, zone) {
        val visible = if (day == null) plan.tasks else tasksByDate[day].orEmpty()
        visible.sortedWith(compareBy<Task> { it.done }.thenBy { it.dueAt })
    }
    val done = tasks.count { it.done }
    val paused = plan.quiet?.takeIf { it.until > now }
    val weather = currentWeather()
    WeatherPage(weather) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(if (compact) 14.dp else 18.dp, 12.dp, if (compact) 14.dp else 18.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 12.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable { pickDate(context, day ?: LocalDate.now()) { select(it.toString()) } }) {
                        Text((day ?: LocalDate.now()).format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), style = small, color = Soft)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(day?.let(::dayLabel) ?: "My tasks", style = if (compact) heading.copy(fontSize = 25.sp) else title,
                                modifier = Modifier.weight(1f, fill = false))
                            Spacer(Modifier.width(6.dp))
                            Symbol(Mark.Down, Pine, 19.dp, "Choose date")
                        }
                    }
                    ProfileButton(model.name.orEmpty(), settings)
                }
            }
            item {
                val today = LocalDate.now()
                val first = if (day == null || day in today.minusDays(2)..today.plusDays(4)) today.minusDays(2) else day.minusDays(3)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(7) { index ->
                        val current = first.plusDays(index.toLong())
                        val chosen = current == day
                        val color by animateColorAsState(if (chosen) Pine else if (current == today) Mint else Color.Transparent, label = "date")
                        val ink = if (chosen) Color.White else Ink
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(17.dp)).background(color)
                            .clickable { select(if (chosen) null else current.toString()) }.padding(vertical = if (compact) 3.dp else 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(current.format(DateTimeFormatter.ofPattern("EEE")).take(2), style = small,
                                color = if (chosen) Mint else Soft)
                            Text(current.dayOfMonth.toString(), style = strong, color = ink)
                            Spacer(Modifier.padding(top = 2.dp).size(4.dp).background(
                                if (current in tasksByDate) if (chosen) Color(0xFFFFCE59) else Pine
                                else Color.Transparent, CircleShape))
                        }
                    }
                }
            }
            if (weather != null) item { WeatherStrip(weather) }
            item { key(date) { Progress(tasks.size, done, compact, weather) } }
            if (paused != null) item {
                Banner("${paused.label} until ${clockTime(paused.until)}", Mark.Moon, Lilac, quiet)
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (day == null) "All tasks" else "Due ${dayLabel(day).lowercase()}", style = heading)
                        if (day == null) {
                            val overdue = tasks.count { !it.done && now >= it.dueAt }
                            Text("${tasks.size - done} remaining · $overdue overdue", style = small,
                                color = if (overdue > 0) Orange else Soft)
                        } else TextButton({ select(null) }, contentPadding = PaddingValues(0.dp)) {
                            Text("Show all tasks", style = small)
                        }
                    }
                    Button({ task(null) }) {
                        Symbol(Mark.Plus, size = 18.dp)
                        Text("New task", style = small)
                    }
                }
            }
            if (tasks.isEmpty()) item {
                Surface(onClick = { task(null) }, color = Color.White, shape = Corners,
                    border = BorderStroke(1.dp, Line)) {
                    Row(Modifier.padding(18.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).background(Mint, CircleShape), contentAlignment = Alignment.Center) {
                            Symbol(Mark.Plus, Pine)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(if (day == null) "Add your first task" else "No deadlines this day", style = strong)
                            Text("What would you like to finish?", style = small, color = Soft)
                        }
                    }
                }
            }
            items(tasks, key = { it.id }) { item ->
                TaskCard(item, now, Modifier.animateItem(), edit = { task(item.id) },
                    toggle = { model.change { it.toggleTask(item.id) } })
            }
        }
    }
}

@Composable
private fun Progress(total: Int, done: Int, compact: Boolean, weather: Weather?) {
    val fraction = if (total == 0) 0f else done.toFloat() / total
    val burst = remember { Animatable(1f) }
    var previous by remember { mutableIntStateOf(done) }
    LaunchedEffect(done) {
        val celebrate = done > previous
        previous = done
        if (celebrate) {
            burst.snapTo(0f)
            burst.animateTo(1f, tween(850, easing = LinearOutSlowInEasing))
        } else burst.snapTo(1f)
    }
    val progress by animateFloatAsState(fraction, tween(550), label = "daily progress")
    Box(Modifier.fillMaxWidth().clip(Corners)) {
        Image(painterResource(R.drawable.valley), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
        if (weather?.night == true) Spacer(Modifier.matchParentSize().background(Color(0x8a243267)))
        Spacer(Modifier.matchParentSize().background(Brush.horizontalGradient(
            listOf(Color(0xebdef7f5), Color(0xa3e3f8ef), Color.Transparent))))
        Spacer(Modifier.fillMaxWidth().aspectRatio(2.45f))
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
            Panda(Modifier.fillMaxWidth(.48f).fillMaxHeight(), weather?.sky)
        }
        Canvas(Modifier.matchParentSize()) {
            val t = burst.value
            if (t >= 1f) return@Canvas
            repeat(16) { i ->
                val x = size.width * (.75f + (i - 8) * .033f * t)
                val y = size.height * (.64f - (.32f + i % 4 * .09f) * sin(t * 3.14f))
                val tint = when (i % 3) {
                    0 -> Color.White
                    1 -> Color(0xFFFFCB45)
                    else -> Pine
                }
                drawCircle(tint, 3.dp.toPx() * (1f - t), Offset(x, y))
            }
        }
        Column(Modifier.fillMaxWidth(.54f).padding(start = if (compact) 12.dp else 18.dp, top = if (compact) 9.dp else 16.dp, bottom = if (compact) 22.dp else 33.dp)) {
            Text(if (fraction == 1f) "All done!" else "Task progress", style = small, color = Ink)
            Text("${(progress * 100 + .5f).toInt()}%", style = if (compact) heading.copy(fontSize = 26.sp, lineHeight = 30.sp) else title.copy(fontSize = 36.sp, lineHeight = 42.sp))
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth(.9f).height(9.dp).background(Color.White.copy(.8f), CircleShape)) {
                Spacer(Modifier.fillMaxWidth(progress).fillMaxHeight().background(Pine, CircleShape))
            }
            Text("${done} of ${total} complete", Modifier.padding(top = 6.dp), style = small)
        }
    }
}

@Composable
private fun Banner(label: String, icon: Mark, color: Color, action: () -> Unit) {
    Surface(action, shape = Corners, color = color) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Symbol(icon, Ink, 19.dp)
            Text(label, Modifier.weight(1f).padding(horizontal = 10.dp), style = strong,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Symbol(Mark.Next, Ink, 16.dp)
        }
    }
}

@Composable
private fun TaskCard(
    task: Task, now: Long, modifier: Modifier, edit: () -> Unit, toggle: () -> Unit
) {
    val overdue = now >= task.dueAt && !task.done
    val accent = if (overdue) Orange else Pine
    val check by animateColorAsState(if (task.done) Pine else Color.White, label = "check")
    Row(modifier.fillMaxWidth().clip(Corners).background(Color.White).clickable(onClick = edit)
        .padding(horizontal = 6.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(toggle, Modifier.semantics { contentDescription = if (task.done) "Reopen task" else "Complete task" }) {
            Box(Modifier.size(24.dp).background(check, CircleShape).border(2.dp,
                if (task.done) Pine else Color(0xFFA0AFA8), CircleShape), contentAlignment = Alignment.Center) {
                androidx.compose.animation.AnimatedVisibility(task.done, enter = scaleIn(), exit = scaleOut()) {
                    Symbol(Mark.Tick, Color.White, 18.dp)
                }
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(task.title, style = strong, color = if (task.done) Soft else Ink,
                textDecoration = if (task.done) TextDecoration.LineThrough else null,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (task.description.isNotBlank()) {
                Text(task.description, style = small, color = Soft, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (task.done) {
                task.completedAt?.let { Text("Finished ${timeStamp(it)}", style = small, color = Pine) }
            } else {
                Spacer(Modifier.height(8.dp))
                Text("Due ${timeStamp(task.dueAt)}", style = small, color = accent)
                val start = task.createdAt
                if (start != null) {
                    val elapsed = (now - start).coerceAtLeast(0)
                    val fraction = (elapsed.toFloat() / (task.dueAt - start)).coerceIn(0f, 1f)
                    val fill by animateFloatAsState(fraction, tween(450), label = "elapsed")
                    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(5.dp).background(Line, CircleShape)) {
                        Spacer(Modifier.fillMaxWidth(fill).fillMaxHeight().background(accent, CircleShape))
                    }
                }
                val left = if (overdue) "${span(now - task.dueAt)} overdue" else "${span(task.dueAt - now)} left"
                Text(if (start != null) "${span(now - start)} elapsed  ·  $left" else left, style = small, color = Soft)
            }
        }
        Box(Modifier.padding(end = 8.dp)) { Symbol(Mark.Next, Soft, 17.dp) }
    }
}
