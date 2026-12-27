package app.sankalp.data

import java.io.File
import java.util.concurrent.Executors
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StoreTest {
    @get:Rule val directory = TemporaryFolder()
    private fun store() = Store(directory.root)

    @Test fun staleSyncCannotReplaceALocalEditOrUndoReset() {
        val original = store().read()
        val local = store().update { it.upsert(Note("Test", "Body")) }
        assertFalse(store().replaceIfUnchanged(original.revision, original))
        assertEquals(local, store().read())
        assertTrue(store().replaceIfUnchanged(local.revision, original.copy(revision = 90)))
        assertEquals(2L, store().read().revision)
        val cleared = store().clear()
        assertFalse(store().replaceIfUnchanged(2L, local))
        assertEquals(Planner(revision = 3), cleared)
    }

    @Test fun failedOrInterruptedWriteKeepsLastCommittedVersion() {
        val saved = store().update { it.upsert(Note("Saved", "5")) }
        File(directory.root, "planner.json.tmp").writeText("{")
        assertThrows(IllegalStateException::class.java) { store().update { error("Aborted") } }
        assertEquals(saved, store().read())
        assertEquals(saved, store().update { it })
        assertEquals(2L, store().update { it.upsert(Note("Saved", "5")) }.revision)
    }

    @Test fun unrecognizedSnapshotIsPreserved() {
        val file = File(directory.root, "planner.json")
        val newer = """{"futureField":true}"""
        file.writeText(newer)
        assertThrows(SerializationException::class.java) { store().update { it.upsert(Note("Saved", "5")) } }
        assertEquals(newer, file.readText())
    }

    @Test fun concurrentWritersDoNotLoseUpdates() {
        val workers = Executors.newFixedThreadPool(4)
        try {
            val jobs = List(20) { workers.submit { store().update { it.upsert(Note("Saved", "5")) } } }
            jobs.forEach { it.get() }
            val saved = store().read()
            assertEquals(20L, saved.revision)
            assertEquals(20, saved.notes.size)
        } finally {
            workers.shutdownNow()
        }
    }
}
