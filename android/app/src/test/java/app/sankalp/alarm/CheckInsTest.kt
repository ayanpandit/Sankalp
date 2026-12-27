package app.sankalp.alarm

import app.sankalp.data.DAY_MS
import app.sankalp.data.Planner
import app.sankalp.data.Quiet
import app.sankalp.data.Task
import org.junit.Assert.*
import org.junit.Test

class CheckInsTest {
    private val now = 1_800_000_000_000L
    private val task = Task("Practice", createdAt = now)
    private val plan = Planner(tasks = listOf(task), intervalMinutes = 10)

    @Test fun editsDoNotPostponeExistingNotifications() {
        val due = now + 600_000
        assertEquals(due, plan.nextCheckIn(now))
        assertEquals(due, plan.nextCheckIn(now + 300_000, due))
        assertEquals(due, plan.nextCheckIn(due + 1, due))
    }

    @Test fun opensFutureWindowEvenIfItStartsTomorrow() {
        val future = task.copy(dueAt = now + DAY_MS * 2, remindBeforeMinutes = 60)
        val planner = plan.copy(tasks = listOf(future))
        assertEquals(future.dueAt - 3_600_000, planner.nextCheckIn(now))
        assertEquals(future.windowStart, planner.nextCheckIn(future.windowStart, future.windowStart))
        assertNull(planner.nextCheckIn(future.dueAt + 10, future.windowStart))
    }

    @Test fun pausesCompletedExpiredAndDisabledTasksNeverScheduleReminders() {
        assertNull(plan.pause(Quiet("Ride", now + DAY_MS), now).nextCheckIn(now))
        assertNull(plan.toggleTask(task.id).nextCheckIn(now))
        assertNull(plan.nextCheckIn(task.dueAt))
        assertNull(plan.copy(remindersEnabled = false).nextCheckIn(now))
        assertNull(Planner().nextCheckIn(now))
    }

    @Test fun shortTasksGetOneReminderBeforeTheDeadline() {
        val short = plan.copy(tasks = listOf(task.copy(dueAt = now + 4 * 60_000)))
        val midway = now + 2 * 60_000
        assertEquals(midway, short.nextCheckIn(now))
        assertEquals(midway, short.nextCheckIn(midway, midway))
        assertNull(short.nextCheckIn(midway))
    }
}
