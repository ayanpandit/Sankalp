package app.sankalp.report

import app.sankalp.data.Task
import app.sankalp.usage.AppUsage
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

internal enum class Period(val title: String) {
    Day("Daily report"), Week("Weekly report"), Month("Monthly report");

    fun start(date: LocalDate): LocalDate = when (this) {
        Day -> date
        Week -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        Month -> date.withDayOfMonth(1)
    }

    fun shift(start: LocalDate, count: Long): LocalDate = when (this) {
        Day -> start.plusDays(count)
        Week -> start.plusWeeks(count)
        Month -> start.plusMonths(count)
    }
}

internal class DateRange(val period: Period, date: LocalDate, zone: ZoneId) {
    val start = period.start(date)
    val next = period.shift(start, 1)
    val from = start.atStartOfDay(zone).toInstant().toEpochMilli()
    val endExclusive = next.atStartOfDay(zone).toInstant().toEpochMilli()
    val dates = when (period) {
        Period.Day -> start.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy"))
        Period.Month -> start.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
        Period.Week -> {
            val last = next.minusDays(1)
            val pattern = when {
                start.year != last.year -> "d MMM yyyy"
                start.month != last.month -> "d MMM"
                else -> "d"
            }
            start.format(DateTimeFormatter.ofPattern(pattern)) + " – " +
                last.format(DateTimeFormatter.ofPattern("d MMM yyyy"))
        }
    }

    operator fun contains(time: Long?) = time != null && time in from until endExclusive
}

internal data class Report(
    val period: String,
    val dates: String,
    val created: Int,
    val completed: Int,
    val onTime: Int,
    val due: Int,
    val missed: Int,
    val apps: List<AppUsage>?,
    val roast: String
) {
    val usageMillis = apps.orEmpty().sumOf { it.millis }
    val extraMinutes = apps.orEmpty().sumOf { it.extraMinutes }
    val opens = apps.orEmpty().sumOf { it.opens }
}

internal fun reportFor(tasks: List<Task>, range: DateRange, now: Long, apps: List<AppUsage>?): Report {
    val completed = tasks.filter { it.done && it.completedAt in range }
    val onTime = completed.count { requireNotNull(it.completedAt) <= it.dueAt }
    val due = tasks.filter { it.dueAt in range }
    val missed = due.count { !it.done && it.dueAt <= now }
    val created = tasks.count { it.createdAt in range }
    val ranked = apps?.sortedByDescending { it.millis }
    val opens = ranked.orEmpty().sumOf { it.opens }
    val joke = when {
        completed.isEmpty() && missed > 0 -> "Those deadlines waved as they passed. Wave back with a checkmark."
        completed.isEmpty() && opens >= 10 ->
            "$opens app opens. Your thumb has a full-time job. Give it a break and try one task."
        completed.isEmpty() && created > 0 -> "Excellent list. Now for the wildly experimental part where we do it."
        completed.isEmpty() -> "No checkmarks yet. I’ve been practicing my victory dance."
        missed > 0 -> "Nice work. The overdue squad would also love a little attention."
        opens >= 20 && opens > completed.size * 10 ->
            "$opens app opens and ${completed.size} checked off. Imagine if checkboxes had an endless feed."
        onTime < completed.size -> "Fashionably late is still finished. The calendar has agreed to move on."
        completed.size == 1 -> "One down. Look at you, making the checkbox earn its keep."
        else -> "All ${completed.size} finished on time. Who are you and what have you done with my human?"
    }
    return Report(range.period.title, range.dates, created, completed.size, onTime, due.size,
        missed, ranked, joke)
}
