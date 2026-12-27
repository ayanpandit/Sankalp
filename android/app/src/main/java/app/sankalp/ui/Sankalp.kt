package app.sankalp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sankalp.PlannerModel
import app.sankalp.report.Reports
import app.sankalp.usage.AppControls
import app.sankalp.alarm.Alarms
import kotlinx.coroutines.delay

enum class Tab(val icon: Mark) {
    Plan(Mark.Plan), Notes(Mark.Notes), Quiet(Mark.Moon)
}

enum class Screen { Task, Note, Profile, Permissions, Reports, Developer, Create, Restore, Reminders, Alarms, AppControls }

@Composable
fun Sankalp(model: PlannerModel, destination: String?, consumed: () -> Unit) {
    val context = LocalContext.current
    val ringing by Alarms.ringing.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        model.resume()
        onPauseOrDispose {}
    }
    Surface(Modifier.fillMaxSize(), color = Paper) {
        Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.TopCenter) {
            if (!model.ready) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                AnimatedContent(model.name != null, label = "welcome") { started ->
                    if (started) {
                        PlannerApp(model, destination, consumed)
                    } else Welcome(model)
                }
            }
            if (model.busy) {
                Surface(Modifier.fillMaxSize().clickable(enabled = true) {}, color = Ink.copy(alpha = .15f)) {
                    Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
            }
        }
    }
    model.error?.let {
        AlertDialog(onDismissRequest = { model.error = null }, text = { Text(it) },
            confirmButton = { TextButton({ model.error = null }) { Text("OK") } })
    }
    if (ringing) {
        AlertDialog(onDismissRequest = {}, title = { Text("Time’s up!", style = title) },
            text = { Text("Your quiet time has ended.") },
            confirmButton = { Primary("Stop alarm") { Alarms.stop(context) } })
    }
}

@Composable
private fun PlannerApp(
    model: PlannerModel, destination: String?, consumed: () -> Unit
) {
    val savedTabs = rememberSaveableStateHolder()
    var tab by rememberSaveable { mutableStateOf(Tab.Plan) }
    var screen by rememberSaveable { mutableStateOf<Screen?>(null) }
    var date by rememberSaveable { mutableStateOf<String?>(null) }
    var editId by rememberSaveable { mutableStateOf<String?>(null) }
    val plan = model.planner
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(destination) {
        when (destination) {
            "app.sankalp.TASKS" -> { tab = Tab.Plan; date = null; screen = null }
            "app.sankalp.APP_CONTROLS" -> { tab = Tab.Plan; screen = Screen.AppControls }
            "app.sankalp.QUIET" -> { tab = Tab.Quiet; screen = null }
        }
        consumed()
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(plan.quiet, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var reconciled = false
            while (true) {
                now = System.currentTimeMillis()
                val quiet = plan.quiet
                val active = quiet != null && now < quiet.until
                if (quiet != null && !active && !reconciled) {
                    reconciled = true
                    model.resume()
                }
                delay(if (active) 1_000 else 15_000)
            }
        }
    }
    fun open(next: Screen, id: String? = null) {
        editId = id
        screen = next
    }
    val close: () -> Unit = {
        screen = when (screen) {
            null, Screen.Task, Screen.Note, Screen.Profile -> null
            else -> Screen.Profile
        }
    }
    BackHandler(screen != null || tab != Tab.Plan) {
        if (screen == null) tab = Tab.Plan else close()
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).widthIn(max = 620.dp).fillMaxWidth()) {
            AnimatedContent(
                targetState = tab to screen,
                transitionSpec = {
                    val direction = if (initialState.second != null && targetState.second == null) -1 else 1
                    (slideInHorizontally(tween(230)) { it * direction / 7 } + fadeIn(tween(210)))
                        .togetherWith(fadeOut(tween(115)))
                },
                label = "page"
            ) { (current, page) ->
                when (page) {
                    Screen.Task -> TaskEditor(plan.tasks.find { it.id == editId }, close,
                        save = { task ->
                            model.change { it.upsert(task) }
                            date = null
                            tab = Tab.Plan
                            close()
                        }, delete = { id -> model.change { it.deleteTask(id) }; close() })
                    Screen.Note -> NoteEditor(plan.notes.find { it.id == editId }, close,
                        save = { note -> model.change { it.upsert(note) }; close() },
                        delete = { id -> model.change { it.deleteNote(id) }; close() })
                    Screen.Profile -> savedTabs.SaveableStateProvider("profile") {
                        Settings(model, close) { open(it) }
                    }
                    Screen.Permissions -> Permissions(close)
                    Screen.Reports -> Reports(plan.tasks, now, close)
                    Screen.Developer -> Developer(model, close)
                    Screen.Create, Screen.Restore -> AccountForm(model, page == Screen.Restore, close)
                    Screen.Reminders -> ReminderSettings(model, close)
                    Screen.Alarms -> AlarmSettings(close)
                    Screen.AppControls -> AppControls(close)
                    null -> savedTabs.SaveableStateProvider(current.name) {
                        when (current) {
                            Tab.Plan -> DayPlan(model, date, now, select = { date = it },
                                settings = { open(Screen.Profile) }, task = { open(Screen.Task, it) },
                                quiet = { tab = Tab.Quiet })
                            Tab.Notes -> Notes(plan.notes, model.name.orEmpty(), { open(Screen.Profile) }, { open(Screen.Note, it) }) { id ->
                                model.change { it.deleteNote(id) }
                            }
                            Tab.Quiet -> QuietTime(model, now) { open(Screen.Profile) }
                        }
                    }
                }
            }
        }
        AnimatedVisibility(screen == null, enter = expandVertically(), exit = shrinkVertically()) {
            Navigation(tab) {
                if (it == Tab.Plan && tab == Tab.Plan) date = null
                tab = it
            }
        }
    }
}

@Composable
private fun Navigation(tab: Tab, select: (Tab) -> Unit) {
    Surface(color = Color.White, shadowElevation = 5.dp, shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Tab.entries.forEach { item ->
                val active = item == tab
                val tint by animateColorAsState(if (active) Pine else Soft, label = "tab")
                Column(Modifier.weight(1f).clip(Corners).clickable { select(item) }.padding(vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.clip(CircleShape).background(if (active) Mint else Color.Transparent)
                        .padding(horizontal = 13.dp, vertical = 4.dp)) {
                        Symbol(item.icon, tint, 21.dp)
                    }
                    Text(item.name, style = small.copy(fontSize = 12.sp), color = tint, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
