package app.sankalp.usage

import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.sankalp.ui.*
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ControlsState(
    val rules: List<AppRule>,
    val totals: Map<String, Usage>?,
    val access: Boolean,
    val blocking: Boolean,
    val extra: Map<String, Int>
)

private fun Context.controlsState(): ControlsState {
    val selected = UsageAlerts.rules(this)
    val access = hasUsageAccess()
    return ControlsState(
        selected, if (access) usageToday(selected, ZonedDateTime.now()) else null, access,
        blockingEnabled(), selected.associate { it.packageName to Extensions(this).minutes(it.packageName, java.time.LocalDate.now()) }
    )
}

@Composable
fun AppControls(back: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<ControlsState?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var appLabel by rememberSaveable { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(lifecycle, refresh) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                data = withContext(Dispatchers.IO) { context.controlsState() }
                delay(MINUTE)
            }
        }
    }

    val state = data
    if (state == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    fun choose(rule: AppRule) {
        picking = false
        appLabel = rule.label
        editing = rule.packageName
    }
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Header("App controls", back) }
        item {
            Panel(color = Mint) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Today • Selected apps", style = small, color = Pine)
                        val totals = state.totals
                        if (totals == null || totals.isEmpty()) {
                            Text("Know your habits", style = heading)
                        } else {
                            Text(usageText(totals.values.sumOf { it.millis }), style = title)
                            Text(opensText(totals.values.sumOf { it.opens }), style = strong)
                        }
                    }
                    Panda(Modifier.size(82.dp))
                }
                if (!state.access) {
                    Text("Usage data is off. Manage access in Profile → Permissions.")
                }
                if (state.rules.isEmpty()) {
                    Text("Choose apps to see your screen time and get a reminder when you reach a limit.")
                    Primary("Choose an app", mark = Mark.Plus) { picking = true }
                } else {
                    if (state.access && state.totals == null) Text("Usage data is unavailable.")
                    Primary("Add app", mark = Mark.Plus) { picking = true }
                }
            }
        }
        if (!state.blocking && state.rules.any { it.block }) item {
            Text("Blocking is off in Profile → Permissions.", color = Orange, style = small)
        }
        items(state.rules, key = { it.packageName }) { rule ->
            val bonus = state.extra.getValue(rule.packageName)
            val limit = minOf(1440, rule.limit + bonus)
            UsageCard(rule.copy(limit = limit), state.totals?.get(rule.packageName), bonus, Modifier.animateItem(),
                edit = { choose(rule) }, extend = { minutes ->
                    scope.launch {
                        withContext(Dispatchers.IO) { UsageAlerts.extend(context, rule, minutes) }
                        refresh++
                    }
                })
        }
    }
    if (picking) AppPicker(state.rules, { picking = false }, ::choose)
    editing?.let { name ->
        val current = state.rules.find { it.packageName == name }
        RuleEditor(current ?: AppRule(name, appLabel), current != null, { editing = null }) { rule, remove ->
            editing = null
            scope.launch {
                withContext(Dispatchers.IO) { UsageAlerts.update(context, rule, remove) }
                refresh++
            }
        }
    }
}

private fun usageText(millis: Long): String =
    if (millis in 1 until MINUTE) "<1m" else duration((millis / MINUTE).toInt())

private fun opensText(count: Int) = if (count == 1) "1 open" else "$count opens"

@Composable
internal fun AppIcon(name: String) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, name) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(name).toBitmap(96, 96).asImageBitmap() }.getOrNull()
        }
    }
    Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
        val bitmap = icon
        if (bitmap == null) Symbol(Mark.Clock, Soft)
        else Image(bitmap, null, Modifier.fillMaxSize())
    }
}

@Composable
private fun UsageCard(rule: AppRule, usage: Usage?, bonus: Int, modifier: Modifier, edit: () -> Unit, extend: (Int) -> Unit) {
    val used = usage?.minutes ?: 0
    val over = used >= rule.limit
    val fraction by animateFloatAsState((used.toFloat() / rule.limit).coerceAtMost(1f), tween(480), label = "usage")
    Surface(edit, modifier, shape = Corners, color = Color.White) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(rule.packageName)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(rule.label, style = strong, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (usage != null) Text(opensText(usage.opens), style = small, color = Soft)
                }
                Symbol(Mark.Next, Soft, 18.dp)
            }
            if (usage != null) {
                Text("${usageText(usage.millis)} of ${duration(rule.limit)} used", style = strong,
                    color = if (over) Orange else Pine)
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(if (over) Peach else Mint)) {
                    Spacer(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(if (over) Orange else Pine, CircleShape))
                }
            }
            if (bonus > 0) Text("+${duration(bonus)} granted today", style = small, color = Pine)
            if (rule.block) Text("Block at limit", style = small, color = Orange)
            if (rule.limit < 1440) {
                Text("Extend today", style = small)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf(5, 15, 30).map { minOf(1440 - rule.limit, it) }.distinct().forEach { amount ->
                        Choice("+${amount}m", false) { extend(amount) }
                    }
                }
            }
            val hours = if (rule.from == rule.until) "All day" else "${timeText(rule.from)} – ${timeText(rule.until)}"
            Text(if (rule.alerts) "Every ${duration(rule.interval)} of use  •  $hours" else "Alerts off", style = small, color = Soft)
        }
    }
}

@Composable
private fun AppPicker(selected: List<AppRule>, close: () -> Unit, pick: (AppRule) -> Unit) {
    val context = LocalContext.current
    val apps by produceState<List<AppRule>?>(null) {
        value = withContext(Dispatchers.IO) {
            val excluded = selected.mapTo(mutableSetOf()) { it.packageName }
            context.availableApps().filterNot { it.packageName in excluded }
        }
    }
    var search by rememberSaveable { mutableStateOf("") }
    AlertDialog(onDismissRequest = close, title = { Text("Choose an app", style = heading) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), singleLine = true,
                    shape = Corners, placeholder = { Text("Search apps") })
                val matches = apps?.filter { it.label.contains(search, true) || it.packageName.contains(search, true) }
                when {
                    matches == null -> CircularProgressIndicator()
                    matches.isEmpty() -> Text("No more matching apps.")
                    else -> LazyColumn(Modifier.heightIn(max = 380.dp)) {
                        items(matches, key = { it.packageName }) { app ->
                            Surface({ pick(app) }, shape = Corners) {
                                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    AppIcon(app.packageName)
                                    Text(app.label, Modifier.padding(start = 10.dp), style = strong)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(close) { Text("Cancel") } })
}

@Composable
private fun RuleEditor(
    rule: AppRule, existing: Boolean, close: () -> Unit, save: (AppRule, Boolean) -> Unit
) {
    var limit by rememberSaveable { mutableStateOf(rule.limit.toString()) }
    var interval by rememberSaveable { mutableStateOf(rule.interval.toString()) }
    val context = LocalContext.current
    val canBlock = remember(rule.packageName) { context.canBlock(rule.packageName) }
    var block by rememberSaveable { mutableStateOf(rule.block && canBlock) }
    var alerts by rememberSaveable { mutableStateOf(rule.alerts) }
    var from by rememberSaveable { mutableIntStateOf(rule.from) }
    var until by rememberSaveable { mutableIntStateOf(rule.until) }
    val valid = limit.toIntOrNull() in 1..1440 && (!alerts || interval.toIntOrNull() in 1..1440)
    AlertDialog(onDismissRequest = close,
        title = { Text(rule.label, style = heading, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MinuteField("Daily limit (min)", limit) { limit = it }
                if (canBlock) {
                    Toggle("Block at limit", block) { block = it }
                    if (block) Text("Returns you Home at the daily limit. Requires Usage Access and App blocking in Profile → Permissions.", style = small)
                }
                Toggle("Usage alerts", alerts) { alerts = it }
                AnimatedVisibility(alerts) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MinuteField("Interval (min)", interval) { interval = it }
                        Text("Remind me after each interval of actual use and at my limit.", style = small)
                        Text("Alert hours", style = strong)
                        TimeChoice("From", from) { from = it }
                        TimeChoice("Until", until) { until = it }
                        Text("Matching times allow alerts all day. Usage always counts from midnight.", style = small)
                    }
                }
                if (!valid) Text("Choose 1 to 1,440 minutes.", color = Orange)
                if (existing) TextButton({ save(rule, true) }) { Text("Remove app", color = Orange) }
            }
        },
        dismissButton = { TextButton(close) { Text("Cancel") } },
        confirmButton = {
            Button({
                save(rule.copy(limit = limit.toInt(), interval = if (alerts) interval.toInt() else rule.interval,
                    from = from, until = until, alerts = alerts, block = block), false)
            }, enabled = valid) { Text("Save") }
        })
}

@Composable
private fun MinuteField(label: String, value: String, change: (String) -> Unit) {
    OutlinedTextField(value, { if (it.length <= 4 && it.all(Char::isDigit)) change(it) },
        Modifier.fillMaxWidth(), label = { Text(label, style = small) }, singleLine = true, shape = Corners,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
}

private fun timeText(minute: Int): String =
    LocalTime.ofSecondOfDay(minute * 60L).format(DateTimeFormatter.ofPattern("h:mm a"))

@Composable
private fun TimeChoice(label: String, minute: Int, change: (Int) -> Unit) {
    val context = LocalContext.current
    OutlinedButton({
        TimePickerDialog(context, { _, hour, minutes -> change(hour * 60 + minutes) },
            minute / 60, minute % 60, DateFormat.is24HourFormat(context)).show()
    }, Modifier.fillMaxWidth()) { Text("$label  ${timeText(minute)}") }
}
