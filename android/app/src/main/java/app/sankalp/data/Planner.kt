package app.sankalp.data

import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

const val DAY_MS = 86_400_000L

@Serializable
data class Task(
    val title: String,
    val description: String = "",
    val createdAt: Long? = System.currentTimeMillis(),
    val dueAt: Long = requireNotNull(createdAt) + DAY_MS,
    val remindBeforeMinutes: Int = 1_440,
    val done: Boolean = false,
    val completedAt: Long? = null,
    val id: String = UUID.randomUUID().toString()
) {
    init {
        require(title.isNotBlank() && remindBeforeMinutes in 1..525_600)
        require(createdAt == null || createdAt < dueAt)
    }

    val windowStart: Long
        get() = maxOf(createdAt ?: Long.MIN_VALUE, dueAt - remindBeforeMinutes * 60_000L)

    fun eligible(now: Long) = !done && now in windowStart until dueAt
}

@Serializable
data class Note(
    val title: String,
    val body: String,
    val id: String = UUID.randomUUID().toString()
)

@Serializable
data class Quiet(val label: String, val until: Long, val ring: Boolean = true)

@Serializable
data class Planner(
    val tasks: List<Task> = emptyList(),
    val notes: List<Note> = emptyList(),
    val quiet: Quiet? = null,
    val remindersEnabled: Boolean = true,
    val intervalMinutes: Int = 60,
    val revision: Long = 0,
    val format: Int = 2
) {
    init {
        require(intervalMinutes in 1..1_440 && format == 2)
    }

    fun upsert(task: Task) = copy(tasks = tasks.filterNot { it.id == task.id } + task)

    fun deleteTask(id: String) = copy(tasks = tasks.filterNot { it.id == id })

    fun toggleTask(id: String, now: Long = System.currentTimeMillis()) = copy(tasks = tasks.map {
        if (it.id == id) it.copy(done = !it.done, completedAt = if (it.done) null else now) else it
    })

    fun upsert(note: Note) = copy(notes = listOf(note) + notes.filterNot { it.id == note.id })

    fun deleteNote(id: String) = copy(notes = notes.filterNot { it.id == id })

    fun pause(quiet: Quiet, now: Long = System.currentTimeMillis()) =
        if (quiet.until > now) copy(quiet = quiet) else this

    fun remindersAt(now: Long) = tasks.filter { it.eligible(now) }.sortedBy { it.dueAt }

    fun encode(): String = json.encodeToString(this)

    companion object {
        private val json = Json { encodeDefaults = true }

        fun decode(text: String): Planner {
            val document = json.parseToJsonElement(text).jsonObject
            return if ("format" !in document && "startHour" in document) migratePlanner(document)
            else json.decodeFromJsonElement(serializer(), document)
        }
    }
}
