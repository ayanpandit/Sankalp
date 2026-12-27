package app.sankalp.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.json.*

/** V1 recorded a calendar day but no creation instant. Preserve unknown dates as unknown. */
internal fun migratePlanner(old: JsonObject, zone: ZoneId = ZoneId.systemDefault()): Planner {
    fun JsonObject.value(key: String) = getValue(key).jsonPrimitive.content
    fun localTime(millis: String) = Instant.ofEpochMilli(millis.toLong()).atZone(zone).toLocalDateTime()
    val tasks = old.getValue("tasks").jsonArray.map { item ->
        val task = item.jsonObject
        val day = LocalDate.parse(task.value("date"))
        Task(
            title = task.value("title"),
            description = listOf(task.value("category"), task.value("note")).filter { it.isNotBlank() }.joinToString("\n"),
            createdAt = null,
            dueAt = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1,
            done = task.value("done").toBooleanStrict(),
            id = task.value("id")
        )
    }
    val history = buildList {
        fun session(entry: JsonObject, end: String) {
            val name = tasks.firstOrNull { it.id == entry.value("taskId") }?.title ?: "Deleted task"
            add("$name · ${localTime(entry.value("startedAt"))} – $end")
        }
        old["sessions"]?.jsonArray?.forEach {
            session(it.jsonObject, localTime(it.jsonObject.value("endedAt")).toString())
        }
        (old["focus"] as? JsonObject)?.let { session(it, "unfinished") }
        old["offTrack"]?.jsonArray?.forEach {
            add("${it.jsonObject.value("date")} · ${it.jsonObject.value("minutes")} min off track")
        }
    }
    val notes = Json.decodeFromJsonElement<List<Note>>(old.getValue("notes"))
    return Planner(
        tasks = tasks,
        notes = if (history.isEmpty()) notes else notes + Note("Previous time log", history.joinToString("\n"), "v1-log"),
        quiet = old["quiet"]?.let { Json.decodeFromJsonElement<Quiet?>(it) },
        remindersEnabled = old.value("remindersEnabled").toBooleanStrict(),
        intervalMinutes = old.value("intervalMinutes").toInt(),
        revision = old.value("revision").toLong()
    )
}
