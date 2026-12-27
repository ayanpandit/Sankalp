package app.sankalp.usage

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import java.time.ZonedDateTime
import kotlinx.coroutines.*

internal fun Context.blockingEnabled() = getSystemService(AccessibilityManager::class.java)
    .getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
    .any { it.resolveInfo.serviceInfo.packageName == packageName }

internal fun Context.canBlock(app: String): Boolean {
    if (app == packageName || app == "android" || app.startsWith("com.android.") ||
        app.contains("permissioncontroller") || app.contains("launcher") || app.contains("systemui") ||
        app == getSystemService(TelecomManager::class.java)?.defaultDialerPackage) return false
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    return packageManager.queryIntentActivities(home, 0).none { it.activityInfo.packageName == app }
}

/** Observes window package changes only. No node trees, content, gestures or network access. */
class LimitService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watching: Job? = null
    private var current: String? = null
    private val preferences by lazy { UsageAlerts.prefs(this) }
    private var selected = emptyMap<String, AppRule>()
    private val changes = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "apps" || key == null) refreshRules()
    }

    public override fun onServiceConnected() {
        preferences.registerOnSharedPreferenceChangeListener(changes)
        refreshRules()
    }

    private fun refreshRules() {
        selected = UsageAlerts.rules(this).filter { it.block }.associateBy { it.packageName }
        if (current !in selected) watching?.cancel()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val app = event.packageName?.toString() ?: return
        if (app == current && watching?.isActive == true) return
        watching?.cancel()
        current = app.takeIf { it in selected }
        if (current == null) return
        watching = scope.launch {
            if (!canBlock(app)) return@launch
            while (isActive && app == current) {
                val rule = selected[app] ?: break
                val now = ZonedDateTime.now()
                val remaining = withContext(Dispatchers.IO) {
                    if (!hasUsageAccess()) return@withContext null
                    val used = usageToday(listOf(rule), now)?.get(app) ?: return@withContext null
                    Extensions(this@LimitService).effective(rule, now.toLocalDate()).limit * MINUTE - used.millis
                } ?: break
                if (remaining <= 0) {
                    if (current == app && getSystemService(PowerManager::class.java).isInteractive &&
                        !getSystemService(KeyguardManager::class.java).isKeyguardLocked &&
                        performGlobalAction(GLOBAL_ACTION_HOME)) {
                        Toast.makeText(this@LimitService,
                            "${rule.label} reached its limit. Extend in Sankalp → Profile → App controls.",
                            Toast.LENGTH_LONG).show()
                    }
                    break
                }
                delay(remaining.coerceIn(1_000L, 60_000L))
            }
        }
    }

    override fun onInterrupt() { watching?.cancel() }
    override fun onDestroy() {
        preferences.unregisterOnSharedPreferenceChangeListener(changes)
        scope.cancel()
        super.onDestroy()
    }
}
