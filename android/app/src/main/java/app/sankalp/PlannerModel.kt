package app.sankalp

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.sankalp.alarm.AlarmSound
import app.sankalp.alarm.Alarms
import app.sankalp.quotes.Quotes
import app.sankalp.quotes.refreshQuotes
import app.sankalp.report.reportCache
import app.sankalp.usage.UsageAlerts
import app.sankalp.cloud.Cloud
import app.sankalp.cloud.CloudFailure
import app.sankalp.cloud.Snapshot
import app.sankalp.data.Planner
import app.sankalp.data.Store
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PlannerModel(private val app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val cloud = Cloud(app)
    private val prefs = app.getSharedPreferences("profile", Context.MODE_PRIVATE)
    private val network = Mutex()
    @OptIn(ExperimentalCoroutinesApi::class)
    private val disk = Dispatchers.IO.limitedParallelism(1)
    private var scheduled: Job? = null

    var planner by mutableStateOf(Planner())
        private set
    var ready by mutableStateOf(false)
        private set
    var name by mutableStateOf(prefs.getString("name", null))
        private set
    var account by mutableStateOf<String?>(null)
        private set
    var host by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var status by mutableStateOf("Saved on this phone")
        private set
    var conflict by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)

    private val remoteRevision get() = prefs.getLong("remote", -1)
    private val savedRevision get() = prefs.getLong("saved", -1)

    init {
        viewModelScope.launch {
            runCatching {
                planner = withContext(disk) { store.read() }
                val connection = withContext(disk) { cloud.host() to cloud.accountId() }
                host = connection.first
                account = connection.second
                ready = true
                resume()
            }.onFailure { error = "Couldn’t open your planner. Your saved files are unchanged." }
        }
    }

    fun resume() {
        if (!ready || name == null) return
        refreshQuotes(app)
        viewModelScope.launch {
            refresh()
            if (account != null) sync()
        }
    }

    private suspend fun refresh() {
        val current = withContext(disk) {
            Alarms.sync(app)
            UsageAlerts.sync(app)
            store.read()
        }
        if (current.revision >= planner.revision) planner = current
    }

    fun change(edit: (Planner) -> Planner) {
        if (busy) return
        viewModelScope.launch {
            try {
                val next = withContext(disk) {
                    var quietChanged = false
                    var remindersChanged = false
                    val updated = store.update { previous ->
                        val next = edit(previous)
                        quietChanged = previous.quiet != next.quiet
                        remindersChanged = previous.tasks != next.tasks ||
                            previous.intervalMinutes != next.intervalMinutes ||
                            previous.remindersEnabled != next.remindersEnabled
                        next
                    }
                    if (quietChanged || remindersChanged) Alarms.sync(app)
                    if (quietChanged) UsageAlerts.sync(app)
                    updated
                }
                if (planner.revision <= next.revision) planner = next
                if (account != null) {
                    status = "Saved locally • sync pending"
                    scheduled?.cancel()
                    scheduled = launch { delay(850); sync() }
                }
            } catch (_: Exception) {
                error = "Couldn’t save this change. Check your storage and try again."
            }
        }
    }

    private fun record(snapshot: Snapshot, local: Planner) {
        prefs.edit {
            putString("name", snapshot.name)
            putLong("remote", snapshot.revision)
            putLong("saved", local.revision)
        }
        name = snapshot.name
        account = snapshot.id
        conflict = false
        status = "Synced with Neon"
    }

    private suspend fun useRemote(snapshot: Snapshot, local: Planner) {
        val incoming = withContext(disk) { Planner.decode(snapshot.planner) }
        val changed = withContext(disk) { store.replaceIfUnchanged(local.revision, incoming) }
        if (!changed) {
            conflict = true
            status = "Both copies changed"
            return
        }
        planner = incoming.copy(revision = local.revision + 1)
        record(snapshot, planner)
        refresh()
    }

    fun sync() {
        if (account == null || busy || conflict) return
        viewModelScope.launch {
            network.withLock {
                if (account == null || busy || conflict) return@withLock
                status = "Syncing…"
                try {
                    val local = withContext(disk) { store.read() }
                    if (local.revision != savedRevision) {
                        record(cloud.write(remoteRevision, withContext(disk) { local.encode() }), local)
                    } else {
                        val remote = cloud.read()
                        if (remote.revision != remoteRevision) useRemote(remote, local)
                        else record(remote, local)
                    }
                } catch (failure: Exception) {
                    conflict = (failure as? CloudFailure)?.conflict == true
                    status = if (conflict) "Both copies changed" else "Sync paused • saved on this phone"
                }
            }
        }
    }

    private fun exclusive(done: () -> Unit = {}, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scheduled?.cancel()
        viewModelScope.launch {
            try {
                network.withLock { block() }
                done()
            } catch (failure: CloudFailure) {
                if (failure.conflict) conflict = true
                error = failure.message
            } catch (_: Exception) {
                error = "Couldn’t finish. Check the connection and try again."
            } finally {
                busy = false
            }
        }
    }

    fun offline(profile: String) {
        prefs.edit { putString("name", profile) }
        name = profile
        resume()
    }

    fun create(profile: String, password: String, done: () -> Unit) = exclusive(done) {
        val local = withContext(disk) { store.read() }
        val document = withContext(disk) { local.encode() }
        record(cloud.create(profile, password, document), local)
        refresh()
    }

    fun restore(id: String, password: String, done: () -> Unit) = exclusive(done) {
        val local = withContext(disk) { store.read() }
        useRemote(cloud.restore(id.trim(), password), local)
    }

    fun resolve(keepLocal: Boolean) = exclusive {
        val local = withContext(disk) { store.read() }
        val remote = cloud.read()
        if (keepLocal) record(cloud.write(remote.revision, withContext(disk) { local.encode() }), local)
        else useRemote(remote, local)
    }

    fun changeUrl(url: String, done: () -> Unit) = exclusive(done) {
        cloud.setUrl(url.trim())
        host = withContext(disk) { cloud.host() }
        account = null
        conflict = false
        status = "Saved on this phone"
        prefs.edit { remove("remote").remove("saved") }
    }

    fun deleteAccount() = exclusive {
        if (account != null) cloud.deleteAccount()
        clearPlanner()
        withContext(disk) {
            Quotes(app).clear()
            app.getSharedPreferences("cloud", Context.MODE_PRIVATE).edit { clear() }
            app.getSharedPreferences("weather", Context.MODE_PRIVATE).edit { clear() }
            prefs.edit { clear() }
        }
        account = null
        host = withContext(disk) { cloud.host() }
        status = "Saved on this phone"
        conflict = false
        name = null
    }

    fun reset(done: () -> Unit) = exclusive(done) {
        val remote = if (account != null) cloud.write(remoteRevision, Planner().encode()) else null
        clearPlanner()
        if (remote != null) record(remote, planner)
    }

    private suspend fun clearPlanner() {
        Alarms.stop(app)
        planner = withContext(disk) {
            UsageAlerts.reset(app)
            AlarmSound.clear(app)
            reportCache(app).deleteRecursively()
            store.clear()
        }
        refresh()
    }
}
