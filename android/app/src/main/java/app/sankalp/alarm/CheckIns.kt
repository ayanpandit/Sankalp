package app.sankalp.alarm

import app.sankalp.data.Planner

/** One digest covers every open reminder window. Edits never postpone a pending notification. */
internal fun Planner.nextCheckIn(now: Long, pending: Long? = null): Long? {
    if (!remindersEnabled || quiet != null) return null
    val next = now + intervalMinutes * 60_000L
    return tasks.asSequence().filter { !it.done && it.dueAt > now }.mapNotNull { task ->
        val start = task.windowStart
        val posted = task.createdAt
        when {
            start > now -> start
            pending != null && pending in start until task.dueAt && pending <= next -> pending
            next < task.dueAt -> next
            // A short task would otherwise expire before its first reminder.
            posted != null && task.dueAt - posted <= intervalMinutes * 60_000L ->
                (posted + (task.dueAt - posted) / 2).takeIf { it > now }
            else -> null
        }
    }.minOrNull()
}
