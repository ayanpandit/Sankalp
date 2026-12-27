package app.sankalp.usage

import java.time.ZonedDateTime
import kotlinx.serialization.Serializable

internal const val MINUTE = 60_000L

@Serializable
internal data class AppRule(
    val packageName: String,
    val label: String,
    val limit: Int = 60,
    val interval: Int = 15,
    val from: Int = 0,
    val until: Int = 0,
    val alerts: Boolean = true,
    val block: Boolean = false
) {
    init {
        require(packageName.isNotBlank() && limit in 1..1440 && interval in 1..1440)
        require(from in 0..1439 && until in 0..1439)
    }

    // Equal endpoints mean all day. Crossing midnight is supported.
    fun nextWindow(now: ZonedDateTime): Long {
        val minute = now.hour * 60 + now.minute
        val inside = when {
            from == until -> true
            from < until -> minute >= from && minute < until
            else -> minute >= from || minute < until
        }
        if (inside) return now.toInstant().toEpochMilli()
        val day = if (minute < from) now.toLocalDate() else now.toLocalDate().plusDays(1)
        return day.atStartOfDay().plusMinutes(from.toLong()).atZone(now.zone).toInstant().toEpochMilli()
    }

    fun threshold(used: Int): Int {
        val repeated = used / interval * interval
        return if (used >= limit) maxOf(repeated, limit) else repeated
    }

    fun nextThreshold(used: Int): Int {
        val repeated = (used / interval + 1) * interval
        return if (used < limit) minOf(repeated, limit) else repeated
    }
}

@Serializable
internal data class Usage(val millis: Long = 0, val opens: Int = 0) {
    val minutes: Int get() = (millis / MINUTE).toInt()
}

/** Count one foreground app at a time. Discard unselected package names immediately. */
internal class DailyUsage(packages: Set<String>, private val start: Long) {
    private val totals = packages.associateWith { Usage() }.toMutableMap()
    private var active: String? = null
    private var since = start
    private var paused: String? = null
    private var pausedAt = 0L

    fun foreground(name: String, time: Long) {
        if (active == name) return
        val transition = paused == name && time - pausedAt in 0L..1_000L
        stop(time)
        val previous = totals[name] ?: return
        active = name
        since = maxOf(time, start)
        if (!transition && time >= start) totals[name] = previous.copy(opens = previous.opens + 1)
    }

    fun background(name: String, time: Long) {
        if (active != name) return
        stop(time)
        // Android emits a pause/resume pair when navigating within the same app.
        paused = name
        pausedAt = time
    }

    fun stop(time: Long) {
        paused = null
        val name = active ?: return
        val previous = totals.getValue(name)
        totals[name] = previous.copy(millis = previous.millis + (time - since).coerceAtLeast(0))
        active = null
    }

    fun finish(now: Long): Map<String, Usage> {
        stop(now)
        return totals
    }
}
