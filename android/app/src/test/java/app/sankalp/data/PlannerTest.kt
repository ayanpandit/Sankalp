package app.sankalp.data

import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class PlannerTest {
    private val start = 1_800_000_000_000L

    @Test fun postingStartsAFull24HoursEvenAcrossMidnight() {
        val task = Task("Draft", createdAt = start)
        assertEquals(start + DAY_MS, task.dueAt)
        assertEquals(start, task.windowStart)
        assertFalse(task.eligible(start - 1))
        assertTrue(task.eligible(start))
        assertTrue(task.eligible(task.dueAt - 1))
        assertFalse(task.eligible(task.dueAt))
    }

    @Test fun editingKeepsTheOriginalPostingTimeAndIdentity() {
        val task = Task("Draft", createdAt = start)
        val updated = task.copy(description = "Add examples", dueAt = start + 2 * DAY_MS)
        val plan = Planner().upsert(task).upsert(updated)
        assertEquals(updated, plan.tasks.single())
        assertEquals(start, plan.tasks.single().createdAt)
        assertFalse(plan.toggleTask(task.id).tasks.single().eligible(start + DAY_MS))
        assertTrue(plan.deleteTask(task.id).tasks.isEmpty())
    }

    @Test fun remindersRespectEachDeadlineAndWindowAndPrioritizeSoonest() {
        val later = Task("Review", createdAt = start, dueAt = start + 3 * DAY_MS, remindBeforeMinutes = 60)
        val sooner = Task("Read", createdAt = start, dueAt = later.dueAt - 5_000)
        val plan = Planner(tasks = listOf(later, sooner, sooner.copy(done = true)))
        assertTrue(plan.remindersAt(start).isEmpty())
        assertEquals(listOf(sooner), plan.remindersAt(later.windowStart - 1))
        assertEquals(listOf(sooner, later), plan.remindersAt(later.windowStart))
        assertEquals(listOf(later), plan.remindersAt(sooner.dueAt))
        assertTrue(plan.remindersAt(later.dueAt).isEmpty())
    }

    @Test fun rejectsInvalidDeadlinesAndWindows() {
        assertThrows(IllegalArgumentException::class.java) { Task("Task", createdAt = start, dueAt = start) }
        assertThrows(IllegalArgumentException::class.java) { Task("Task", remindBeforeMinutes = 0) }
        assertThrows(IllegalArgumentException::class.java) { Task("  ") }
        assertThrows(IllegalArgumentException::class.java) { Planner(intervalMinutes = 0) }
    }

    @Test fun independentNotesCanHaveTheSameTitle() {
        val a = Note("Idea", "First")
        val b = Note("Idea", "Second")
        val edited = a.copy(body = "Changed")
        val plan = Planner().upsert(a).upsert(b).upsert(edited)
        assertEquals(listOf(edited, b), plan.notes)
        assertEquals(listOf(b), plan.deleteNote(a.id).notes)
        assertEquals(plan, Planner.decode(plan.encode()))
    }

    @Test fun quietOnlyStartsInTheFutureAndPreservesThePlan() {
        val plan = Planner().upsert(Task("Practice", createdAt = start))
        assertEquals(plan, plan.pause(Quiet("Ride", start), start))
        val paused = plan.pause(Quiet("Sleep", start + 7 * 3_600_000), start)
        assertNotNull(paused.quiet)
        assertEquals(plan.tasks, paused.tasks)
        assertEquals(paused, Planner.decode(paused.encode()))
    }

    @Test fun legacySnapshotsKeepTasksNotesAndTimersWithoutInventingPostTimes() {
        val json = """{
          "tasks":[{"title":"Read","date":"2026-12-27","minutes":30,"note":"Pages 1–10",
          "category":"Study","done":false,"id":"a"}],"notes":[{"title":"List","body":"Milk","id":"b"}],
          "focus":null,"quiet":{"label":"Sleep","until":1800000000000,"ring":true},
          "intervalMinutes":15,"remindersEnabled":true,"startHour":8,"endHour":22,"revision":7,
          "offTrack":[{"minutes":10,"date":"2026-12-27","id":"c"}],"sessions":[]
        }"""
        val plan = Planner.decode(json)
        val task = plan.tasks.single()
        assertEquals(7L, plan.revision)
        assertNull(task.createdAt)
        assertEquals("Study\nPages 1–10", task.description)
        assertEquals("a", task.id)
        assertEquals(15, plan.intervalMinutes)
        assertEquals("Sleep", plan.quiet?.label)
        assertEquals("Milk", plan.notes.first().body)
        assertTrue(plan.notes.last().body.contains("10 min"))
        assertEquals(plan, Planner.decode(plan.encode()))
        val zone = ZoneId.of("Asia/Kolkata")
        val expected = LocalDate.parse("2026-12-28").atStartOfDay(zone).toInstant().toEpochMilli() - 1
        assertEquals(expected, migratePlanner(Json.parseToJsonElement(json).jsonObject, zone).tasks.single().dueAt)
    }
}
