package app.sankalp.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.sankalp.alarm.Alarms
import app.sankalp.usage.*
import app.sankalp.weather.hasLocation

@Composable
fun Permissions(back: () -> Unit) {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var requested by rememberSaveable { mutableStateOf(listOf<String>()) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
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
                Text("Optional. Android shares device-wide app activity. Sankalp saves time and opens only for apps you choose in App controls, on this phone.", style = small)
            }
            Panel {
                Toggle("Approximate location", context.hasLocation()) {
                    manage(Manifest.permission.ACCESS_COARSE_LOCATION, context.hasLocation())
                }
                Text("Plan uses your approximate location for local weather while you’re on that screen. Open-Meteo receives rounded coordinates.", style = small, color = Soft)
            }
        }
        TextButton({ details() }) { Text("Open Android app settings") }
    }
}
