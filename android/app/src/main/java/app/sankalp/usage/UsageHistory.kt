package app.sankalp.usage

import android.app.usage.UsageStatsManager
import android.content.Context
import androidx.core.content.edit
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class AppUsage(val packageName: String, val label: String, val millis: Long, val opens: Int, val extraMinutes: Int = 0)

/** Save completed local days while Android still has detailed events. Only UsageAlerts writes. */
internal class UsageHistory(private val context: Context) {
    private val days = context.getSharedPreferences("usage_days", Context.MODE_PRIVATE)

    private fun key(start: Long, end: Long) = "$start:$end"

    fun read(start: Long, end: Long): Map<String, Usage>? =
        days.getString(key(start, end), null)?.let { Json.decodeFromString(it) }

    fun archive(rules: List<AppRule>, now: ZonedDateTime) {
        val today = now.toLocalDate()
        val end = today.atStartOfDay(now.zone).toInstant().toEpochMilli()
        val start = today.minusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli()
        val key = key(start, end)
        if (days.contains(key)) return
        val totals = context.eventUsage(rules, start, end) ?: return
        val cutoff = today.minusMonths(3).atStartOfDay(now.zone).toInstant().toEpochMilli()
        days.edit {
            days.all.keys.filter { it.substringBefore(':').toLong() < cutoff }.forEach { remove(it) }
            putString(key, Json.encodeToString(totals))
        }
    }

    fun forget(packageName: String) {
        days.edit {
            for ((date, raw) in days.all) {
                val totals = Json.decodeFromString<Map<String, Usage>>(raw as String)
                if (packageName !in totals) continue
                if (totals.size == 1) remove(date)
                else putString(date, Json.encodeToString(totals - packageName))
            }
        }
    }

    fun clear() = days.edit { clear() }
}

/** Read-only, half-open epoch millisecond range. Run on an I/O dispatcher. */
fun usageBetween(context: Context, from: Long, until: Long): List<AppUsage>? {
    val rules = UsageAlerts.rules(context)
    if (rules.isEmpty()) return emptyList()
    if (!context.hasUsageAccess()) return null
    val zone = ZoneId.systemDefault()
    val now = ZonedDateTime.now(zone)
    val end = minOf(until, now.toInstant().toEpochMilli())
    val history = UsageHistory(context)
    val recent = now.minusDays(7).toInstant().toEpochMilli()
    val selected = rules.associate { it.packageName to Usage() }.toMutableMap()
    val grants = Extensions(context)
    val extra = mutableMapOf<String, Int>()
    val covered = selected.keys.associateWith { mutableListOf<LongRange>() }
    var needsSummary = false
    var start = from
    while (start < end) {
        val date = Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
        val next = minOf(end, date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
        val saved = history.read(start, next).orEmpty()
        val missing = rules.filterNot { it.packageName in saved }
        val events = if (missing.isNotEmpty() && next > recent) context.eventUsage(missing, start, next) else null
        for (app in selected.keys) {
            extra[app] = extra.getOrDefault(app, 0) + grants.minutes(app, date)
            val usage = saved[app] ?: events?.get(app)
            if (usage == null || (app !in saved && usage.millis == 0L && usage.opens == 0)) {
                needsSummary = true
                continue
            }
            val previous = selected.getValue(app)
            selected[app] = Usage(previous.millis + usage.millis, previous.opens + usage.opens)
            covered.getValue(app).add(start until next)
        }
        start = next
    }

    if (needsSummary) {
        val manager = context.getSystemService(UsageStatsManager::class.java)
        val stats = try {
            manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, from, end)
        } catch (_: SecurityException) {
            null
        } ?: return null
        // Android may expand the range. Never count a partial bucket or already measured time.
        for (stat in stats) {
            val app = stat.packageName
            val previous = selected[app] ?: continue
            val first = stat.firstTimeStamp
            val last = stat.lastTimeStamp
            if (first < from || last > end || last <= first) continue
            val spans = covered.getValue(app)
            if (spans.any { first <= it.last && last > it.first }) continue
            val millis = stat.totalTimeInForeground.coerceIn(0, last - first)
            selected[app] = previous.copy(millis = previous.millis + millis)
            spans.add(first until last)
        }
    }
    return rules.map {
        val total = selected.getValue(it.packageName)
        AppUsage(it.packageName, it.label, total.millis, total.opens, extra.getOrDefault(it.packageName, 0))
    }
}
