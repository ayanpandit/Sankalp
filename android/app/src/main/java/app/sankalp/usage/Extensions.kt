package app.sankalp.usage

import android.content.Context
import androidx.core.content.edit
import java.time.LocalDate

/** Extra minutes are grants for a local calendar date. They never change the recurring limit. */
internal class Extensions(context: Context) {
    private val prefs = context.getSharedPreferences("extensions", Context.MODE_PRIVATE)
    private fun key(app: String, day: LocalDate) = "$day/$app"

    fun minutes(app: String, day: LocalDate) = prefs.getInt(key(app, day), 0)

    fun effective(rule: AppRule, day: LocalDate) =
        rule.copy(limit = minOf(1440, rule.limit + minutes(rule.packageName, day)))

    fun grant(rule: AppRule, amount: Int, today: LocalDate = LocalDate.now()) = synchronized(prefs) {
        require(amount > 0)
        val app = rule.packageName
        val total = minOf(1440 - rule.limit, minutes(app, today) + amount)
        prefs.edit { putInt(key(app, today), total) }
    }

    fun forget(app: String) = prefs.edit {
        prefs.all.keys.filter { it.endsWith("/$app") }.forEach { remove(it) }
    }

    fun clear() = prefs.edit { clear() }
}
