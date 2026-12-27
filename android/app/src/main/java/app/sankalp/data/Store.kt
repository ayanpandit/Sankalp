package app.sankalp.data

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/** Serializes UI, receiver and sync writes across instances in the app process. */
class Store internal constructor(directory: File) {
    constructor(context: Context) : this(context.noBackupFilesDir)

    private val file = File(directory, "planner.json")
    private val pending = File(directory, "planner.json.tmp")

    fun read(): Planner = synchronized(lock) { load() }

    fun update(transform: (Planner) -> Planner): Planner = synchronized(lock) {
        val current = load()
        val next = transform(current)
        if (next == current) current else save(next.copy(revision = current.revision + 1))
    }

    fun replaceIfUnchanged(expectedRevision: Long, remote: Planner): Boolean = synchronized(lock) {
        if (load().revision != expectedRevision) return false
        save(remote.copy(revision = expectedRevision + 1))
        true
    }

    fun clear(): Planner = synchronized(lock) { save(Planner(revision = load().revision + 1)) }

    private fun load() = if (file.exists()) Planner.decode(file.readText()) else Planner()

    private fun save(planner: Planner): Planner {
        FileOutputStream(pending).use {
            it.write(planner.encode().toByteArray())
            it.fd.sync()
        }
        Files.move(pending.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        return planner
    }

    private companion object {
        val lock = Any()
    }
}
