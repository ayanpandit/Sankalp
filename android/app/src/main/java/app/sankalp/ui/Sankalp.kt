package app.sankalp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.activity.compose.LocalActivity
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
import app.sankalp.weather.currentWeather
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    val planScroll = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(Tab.Plan) }
    var screen by rememberSaveable { mutableStateOf<Screen?>(null) }
    var weatherShortcut by rememberSaveable { mutableStateOf(false) }
    var date by rememberSaveable { mutableStateOf<String?>(null) }
    var editId by rememberSaveable { mutableStateOf<String?>(null) }
    val plan = model.planner
    val showPlan = tab == Tab.Plan && screen == null
    val weather = currentWeather(visible = showPlan)
    val window = LocalActivity.current?.window
    val view = LocalView.current
    val night = showPlan && weather.weather?.night == true
    DisposableEffect(window, view, night) {
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.isAppearanceLightStatusBars = !night
        onDispose { bars?.isAppearanceLightStatusBars = true }
    }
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
    val counting = tab == Tab.Quiet && screen == null
    LaunchedEffect(plan.quiet, lifecycle, counting) {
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
                val tick = if (active && counting) 1_000L else 15_000L
                delay(if (active) minOf(tick, quiet.until - now) else tick)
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
            Screen.Permissions -> if (weatherShortcut) null else Screen.Profile
            else -> Screen.Profile
        }
    }
    BackHandler(screen != null || tab != Tab.Plan) {
        if (screen == null) tab = Tab.Plan else close()
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        AnimatedContent(
            targetState = tab to screen,
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
            transitionSpec = {
                val back = initialState.second != null && targetState.second == null ||
                    initialState.second == targetState.second && targetState.first < initialState.first
                val travel = if (back) -1 else 1
                (slideInHorizontally(tween(235, easing = LinearOutSlowInEasing)) { travel * it / 14 } +
                    fadeIn(tween(165))).togetherWith(fadeOut(tween(105))).using(null)
            },
            label = "page"
        ) { (current, page) ->
            val layout = if (page == null && current == Tab.Plan) Modifier.fillMaxSize()
            else Modifier.safeDrawingPadding().widthIn(max = 620.dp).fillMaxSize()
                .padding(bottom = if (page == null) DockSpace else 0.dp)
            Box(layout) {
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
                        Settings(model, close) { weatherShortcut = false; open(it) }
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
                            Tab.Plan -> DayPlan(model, date, now, weather, planScroll, select = { date = it },
                                settings = { open(Screen.Profile) }, permissions = { weatherShortcut = true; open(Screen.Permissions) },
                                task = { open(Screen.Task, it) },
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
        AnimatedVisibility(screen == null, modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(160)) + slideInVertically(tween(180)) { it / 3 },
            exit = fadeOut(tween(100)) + slideOutVertically(tween(140)) { it / 3 }) {
            Navigation(tab) {
                if (it == Tab.Plan && tab == Tab.Plan) {
                    date = null
                    scope.launch { planScroll.animateScrollToItem(0) }
                }
                tab = it
            }
        }
    }
}

internal val DockSpace = 80.dp

@Composable
private fun Navigation(tab: Tab, select: (Tab) -> Unit) {
    val compact = LocalConfiguration.current.run { screenWidthDp / fontScale < 315 }
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val indicator = animateFloatAsState(tab.ordinal.toFloat(),
        tween(235, easing = FastOutSlowInEasing), label = "selected tab")
    Surface(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(
        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
        .widthIn(max = 456.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        color = Ink, contentColor = Color.White, shadowElevation = 9.dp, shape = CircleShape,
        border = BorderStroke(1.dp, Color.White.copy(.24f))) {
        Box(Modifier.padding(6.dp).height(48.dp)) {
            Spacer(Modifier.fillMaxWidth(1f / Tab.entries.size).fillMaxHeight().graphicsLayer {
                translationX = direction * indicator.value * size.width
            }.background(Color(0xFFBCF2CA), CircleShape))
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                Tab.entries.forEach { item ->
                    val active = item == tab
                    val tint by animateColorAsState(if (active) Ink else Color.White,
                        tween(150), label = "tab icon")
                    Row(Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                        .selectable(active, role = Role.Tab) { select(item) },
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        if (!compact) {
                            Symbol(item.icon, tint, 20.dp)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(item.name, style = strong.copy(fontSize = 14.sp), color = tint, maxLines = 1)
                    }
                }
            }
        }
    }
}
