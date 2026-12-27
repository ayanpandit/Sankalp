package app.sankalp.ui

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.content.edit
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.sankalp.PlannerModel
import app.sankalp.quotes.QuoteSettings

@Composable
fun Settings(model: PlannerModel, back: () -> Unit, open: (Screen) -> Unit) {
    val context = LocalContext.current
    val name = model.name.orEmpty()
    val plan = model.planner
    val profile = remember { context.getSharedPreferences("profile", Context.MODE_PRIVATE) }
    var developer by remember { mutableStateOf(profile.getBoolean("developer", false)) }
    var taps by rememberSaveable { mutableIntStateOf(0) }
    var deleting by remember { mutableStateOf(false) }
    var keepPhone by remember { mutableStateOf<Boolean?>(null) }
    Page {
        Header("Profile", back)
        Panel(color = Mint) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(name, Modifier.size(58.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(name, style = heading)
                    Text(model.status, style = small, color = Pine)
                }
            }
            val id = model.account
            if (id == null) {
                if (model.host != null) {
                    Primary("Create cloud account") { open(Screen.Create) }
                    TextButton({ open(Screen.Restore) }) { Text("Restore account") }
                } else Text("Using local storage on this phone.", style = small)
            } else {
                Text("Keep this ID and your password to restore your planner.", style = small)
                Surface({
                    context.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText("Sankalp account ID", id))
                }, shape = Corners, color = Color.White) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(id, Modifier.weight(1f), style = small)
                        Symbol(Mark.Copy, Pine, 18.dp, "Copy account ID")
                    }
                }
                if (model.conflict) {
                    Text("Choose which version to keep. This replaces the other copy.", style = body)
                    Primary("Keep this phone’s version") { keepPhone = true }
                    TextButton({ keepPhone = false }) { Text("Use cloud version") }
                } else TextButton(model::sync) {
                    Symbol(Mark.Sync, Pine, 18.dp)
                    Text("  Sync now")
                }
            }
        }
        Setting(Mark.Chart, "Reports", "Your day, week or month in review") { open(Screen.Reports) }
        Setting(Mark.Shield, "Permissions", "Access, weather location and blocking") { open(Screen.Permissions) }
        Setting(Mark.Bell, "Notifications",
            if (plan.remindersEnabled) "Every ${duration(plan.intervalMinutes)} • task notifications"
            else "Task reminders off") { open(Screen.Reminders) }
        Setting(Mark.Moon, "Alarms", "Quiet time, alarm sound and volume") { open(Screen.Alarms) }
        Setting(Mark.Clock, "App controls", "Limits, extensions and alerts") { open(Screen.AppControls) }
        Setting(Mark.Info, "About app", when {
            taps == 6 -> "Developer mode unlocked"
            taps >= 2 -> "$taps out of 6 to unlock developer mode"
            else -> "Sankalp · ${app.sankalp.BuildConfig.VERSION_NAME}"
        }) {
            if (developer) taps = if (taps == 0) 1 else 0
            else {
                taps++
                if (taps == 6) {
                    profile.edit { putBoolean("developer", true) }
                    developer = true
                }
            }
        }
        AnimatedVisibility(taps > 0) {
            Panel(color = Lilac) {
                Text("One day at a time", style = heading)
                Text("I once heard someone say to make a big goal small enough to fit into one day. I forget who said it, but it stuck. I made Sankalp so I could pick one thing to finish today, take real breaks and laugh a little when I get distracted.")
                Text("Weather by Open-Meteo · Place search by GeoNames", style = small, color = Soft)
            }
        }
        if (developer) Setting(Mark.Settings, "Developer", "Gemini, DB URL and reset options") { open(Screen.Developer) }
        TextButton({ deleting = true }) { Text("Delete account", color = Orange) }
    }
    if (deleting) {
        val scope = if (model.account == null) "this offline profile and its data on this phone"
            else "this cloud account, its planner, every sign-in session and this phone’s local data"
        Confirm("Delete account?", "Permanently erase $scope? This cannot be undone. Files you exported stay on your device.",
            "Delete forever", { deleting = false }) {
            deleting = false
            model.deleteAccount()
        }
    }
    keepPhone?.let {
        Confirm("Replace the ${if (it) "cloud" else "phone"} copy?",
            "This will replace all tasks, notes, quiet time and reminders in that copy.",
            "Replace", { keepPhone = null }) { model.resolve(it); keepPhone = null }
    }
}

@Composable
private fun Setting(icon: Mark, label: String, detail: String, action: () -> Unit) {
    Surface(action, color = Color.White, shape = Corners) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            val background = when (icon) {
                Mark.Moon -> Lilac
                Mark.Bell -> Peach
                Mark.Chart -> Mint
                else -> Paper
            }
            Surface(color = background, shape = androidx.compose.foundation.shape.CircleShape) {
                Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) { Symbol(icon, Ink) }
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(label, style = strong)
                Text(detail, style = small, color = Soft)
            }
            Symbol(Mark.Next, Soft, 18.dp)
        }
    }
}

@Composable
fun Developer(model: PlannerModel, back: () -> Unit) {
    var url by remember { mutableStateOf("") }
    var switching by remember { mutableStateOf<String?>(null) }
    var reset by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    Page {
        Header("Developer", back)
        QuoteSettings()
        Panel {
            Text("DB URL", style = heading)
            Text(model.host ?: "No default database", style = small, color = Soft)
            Text("Enter the restricted Neon URL from client.properties. Keep the owner password on your Mac.")
            OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), singleLine = true, shape = Corners,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                label = { Text("New DB URL") })
            Primary("Test and switch", url.isNotBlank()) { switching = url }
            TextButton({ switching = "" }) { Text("Use build default") }
            if (message.isNotEmpty()) Text(message, color = Pine)
        }
        Panel(color = Peach) {
            Text("Reset DB", style = heading)
            Text("Erase all tasks, notes, quiet time and reminders ${if (model.account != null) "on this phone and in this cloud account" else "on this phone"}. Your profile and API key stay. App limits, usage history and custom sounds will reset.")
            TextButton({ reset = true }) { Text("Reset DB", color = Orange) }
        }
    }
    switching?.let { target ->
        Confirm("Switch database?", "Your current account will disconnect. Your local planner will stay on the phone. Save your account ID first.",
            "Switch", { switching = null }) {
            switching = null
            model.changeUrl(target) { url = ""; message = "Database updated. Connect an account in Profile." }
        }
    }
    if (reset) Confirm("Erase your planner?", "This can’t be undone. Only this profile will be affected.",
        "Erase planner", { reset = false }) { reset = false; model.reset(back) }
}
