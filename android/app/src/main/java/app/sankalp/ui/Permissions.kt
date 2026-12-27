package app.sankalp.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.sankalp.alarm.Alarms
import app.sankalp.usage.*
import app.sankalp.weather.*
import kotlinx.coroutines.*

@Composable
fun Permissions(back: () -> Unit) {
    val context = LocalContext.current
    val weather = remember { WeatherStore(context) }
    var version by remember { mutableIntStateOf(0) }
    var requested by rememberSaveable { mutableStateOf(listOf<String>()) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it && context.hasLocation() && weather.place == null && requested.lastOrNull() == Manifest.permission.ACCESS_COARSE_LOCATION) {
            weather.select(auto = true)
        }
        version++
    }
    LifecycleResumeEffect(context) { version++; onPauseOrDispose {} }
    fun details() = context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        "package:${context.packageName}".toUri()))
    fun manage(name: String, enabled: Boolean) {
        if (enabled || name in requested) details() else {
            requested = requested + name
            permission.launch(name)
        }
    }
    var disclosure by remember { mutableStateOf(false) }
    Page {
        Header("Permissions", back)
        Text("Android confirms access. Tap an enabled switch to manage it in your phone settings.", style = small, color = Soft)
        key(version) {
            Panel {
                val alerts = Alarms.notificationsAllowed(context)
                Toggle("Notifications", alerts) {
                    if (Build.VERSION.SDK_INT >= 33 && !alerts) manage(Manifest.permission.POST_NOTIFICATIONS, false)
                    else Alarms.openSettings(context, false, appOnly = true)
                }
                if (alerts) {
                    TextButton({ Alarms.openSettings(context, false) }) { Text("Task notification channel") }
                    TextButton({ Alarms.openSettings(context, true) }) { Text("Alarm channel") }
                    if (UsageAlerts.hasChannel(context)) TextButton({ UsageAlerts.channelSettings(context) }) { Text("App alert channel") }
                }
                if (Build.VERSION.SDK_INT >= 31) Toggle("Exact alarms", Alarms.exactAllowed(context)) {
                    Alarms.requestExact(context)
                }
            }
            Panel(color = Mint) {
                Toggle("Usage Access", context.hasUsageAccess()) { if (!context.openUsageAccess()) details() }
                Text("Measures time and opens for apps you select. Usage stays on your phone.", style = small)
                Toggle("App blocking", context.blockingEnabled()) {
                    if (it) disclosure = true else context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                Text("Optional. Returns Home when a selected app reaches its limit. Choose apps in App controls.", style = small)
            }
            Panel {
                Toggle("Approximate location", context.hasLocation()) {
                    manage(Manifest.permission.ACCESS_COARSE_LOCATION, context.hasLocation())
                }
                Text("For local weather, Open-Meteo receives rounded coordinates. You can also choose a city without giving location access.", style = small, color = Soft)
            }
        }
        WeatherOptions(weather, version)
        TextButton({ details() }) { Text("Open Android app settings") }
    }
    if (disclosure) Confirm("Enable app blocking?",
        "Sankalp’s accessibility service checks the active app’s package name against your limits on this phone. It can return you Home. It cannot read screen text. Enable Sankalp app limits in Android Accessibility to continue.",
        "Open Accessibility", { disclosure = false }) {
        disclosure = false
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }
}

@Composable
private fun WeatherOptions(store: WeatherStore, version: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var city by rememberSaveable { mutableStateOf("") }
    var matches by remember { mutableStateOf(emptyList<Place>()) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var selected by remember(version) { mutableStateOf(store.place?.name ?: if (store.automatic) "Phone location" else "Off") }
    fun choose(place: Place? = null, auto: Boolean = false) {
        store.select(place, auto)
        selected = place?.name ?: if (auto) "Phone location" else "Off"
        matches = emptyList()
        message = ""
        city = ""
    }
    Panel(color = Lilac) {
        Text("Plan weather", style = heading)
        Text(selected, style = strong, color = Pine)
        if (context.hasLocation()) TextButton({ choose(auto = true) }) { Text("Use phone location") }
        OutlinedTextField(city, { city = it; matches = emptyList(); message = "" }, Modifier.fillMaxWidth(),
            enabled = !busy, singleLine = true, shape = Corners, label = { Text("City or town") })
        Primary(if (busy) "Searching…" else "Find city", !busy && city.trim().length >= 2) {
            busy = true
            val query = city.trim()
            scope.launch {
                try {
                    matches = withContext(Dispatchers.IO) { searchCities(query) }
                    if (matches.isEmpty()) message = "No match. Try a nearby city."
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { message = "Search unavailable. Check your connection." }
                finally { busy = false }
            }
        }
        matches.forEach { place -> TextButton({ choose(place) }) { Text(place.name) } }
        if (message.isNotEmpty()) Text(message, style = small, color = Orange)
        if (selected != "Off") TextButton({ choose() }) { Text("Turn off weather") }
    }
}
