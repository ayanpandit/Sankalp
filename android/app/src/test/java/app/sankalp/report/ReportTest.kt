package app.sankalp.report

import app.sankalp.data.DAY_MS
import app.sankalp.data.Planner
import app.sankalp.data.Task
import app.sankalp.usage.AppUsage
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class ReportTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val date = LocalDate.of(2026, 12, 27)
    private val today = DateRange(Period.Day, date, zone)

    @Test fun completionIsDatedOnToggleAndRemovedOnReopen() {
        val task = Task("Read", createdAt = today.from - 10)
        val saved = Planner().upsert(task).toggleTask(task.id, today.from)
        val loaded = Planner.decode(saved.encode())
        assertEquals(today.from, loaded.tasks.single().completedAt)
        val tomorrow = DateRange(Period.Day, date.plusDays(1), zone)
        val reopened = loaded.toggleTask(task.id, today.endExclusive)
        assertNull(reopened.tasks.single().completedAt)
        val finished = reopened.toggleTask(task.id, tomorrow.from)
        assertEquals(0, reportFor(finished.tasks, today, tomorrow.from, null).completed)
        assertEquals(1, reportFor(finished.tasks, tomorrow, tomorrow.from, null).completed)
    }

    @Test fun completionCreationAndDeadlineBelongToIndependentPeriods() {
        val tasks = listOf(
            Task("Early", createdAt = today.from - 50, dueAt = today.endExclusive, done = true, completedAt = today.from),
            Task("Late", createdAt = today.from - DAY_MS, done = true, completedAt = today.from + 10),
            Task("Late and open", createdAt = today.from, dueAt = today.from + 50),
            Task("Later", createdAt = today.from, dueAt = today.endExclusive - 1),
            Task("Unknown", createdAt = null, dueAt = today.from - 1, done = true)
        )
        val report = reportFor(tasks, today, today.from + 60, null)
        assertEquals(2, report.created)
        assertEquals(2, report.completed)
        assertEquals(1, report.onTime)
        assertEquals(3, report.due)
        assertEquals(1, report.missed)
        assertNull(report.apps)
    }

    @Test fun periodsFollowLocalCalendarIncludingDstAndMonthAndYearChanges() {
        val week = DateRange(Period.Week, LocalDate.of(2027, 1, 1), zone)
        assertEquals(LocalDate.of(2026, 12, 28), week.start)
        assertEquals(LocalDate.of(2027, 1, 4), week.next)
        val february = DateRange(Period.Month, LocalDate.of(2028, 2, 12), zone)
        assertEquals(29 * DAY_MS, february.endExclusive - february.from)
        val spring = DateRange(Period.Day, LocalDate.of(2026, 3, 29), ZoneId.of("Europe/Berlin"))
        assertEquals(23 * 3_600_000L, spring.endExclusive - spring.from)
        assertFalse(spring.endExclusive in spring)
    }

    @Test fun totalsRankAppsAndKeepAppNamesOutOfTheRoast() {
        val apps = listOf(AppUsage("a", "Private", 1234, 2), AppUsage("b", "Secret", 5432, 10))
        val report = reportFor(emptyList(), today, today.from, apps)
        assertEquals(apps.reversed(), report.apps)
        assertEquals(6666L, report.usageMillis)
        assertEquals(12, report.opens)
        assertTrue(apps.none { it.label in report.roast })
    }
}
