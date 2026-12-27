package app.sankalp.cloud

import android.content.Context
import app.sankalp.BuildConfig
import app.sankalp.data.Planner
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

data class Snapshot(val id: String, val name: String, val revision: Long, val planner: String)

class CloudFailure(override val message: String, val conflict: Boolean = false) : Exception(message)

class Cloud(context: Context) {
    private val vault = Vault(context.applicationContext)
    private val Credentials.url get() = overrideUrl ?: BuildConfig.CLIENT_URL

    fun host(): String? = runCatching {
        val url = vault.read().url
        if (url.isBlank()) null else java.net.URI(url).host
    }.getOrNull()

    fun accountId(): String? = runCatching { vault.read().run { accountAt(url) } }.getOrNull()

    suspend fun setUrl(url: String) = io {
        val next = Credentials(overrideUrl = url.ifBlank { null })
        if (next.url.isNotBlank()) check(query(next.url, "check")["ok"]?.jsonPrimitive?.boolean == true)
        vault.save(next)
    }

    suspend fun create(name: String, password: String, planner: String) =
        signIn("create", UUID.randomUUID().toString(), password, name, planner)

    suspend fun restore(id: String, password: String) = signIn("restore", id.lowercase(), password)

    private suspend fun signIn(
        operation: String, id: String, password: String, name: String? = null, planner: String? = null
    ) = io {
        if (runCatching { UUID.fromString(id).toString() }.getOrNull() != id)
            throw CloudFailure("Enter the account ID copied from Profile.")
        if (password.codePointCount(0, password.length) < 8 || password.encodeToByteArray().size > 64)
            throw CloudFailure("Use at least 8 characters and at most 64 UTF-8 bytes.")
        val saved = vault.read()
        val result = query(saved.url, operation, id, password, name, planner = planner)
        val profile = result.snapshot(id)
        Planner.decode(profile.planner)
        val token = result.getValue("token").jsonPrimitive.content
        check(token.matches(Regex("[a-f0-9]{64}")))
        vault.save(saved.copy(endpoint = saved.url, account = id, token = token))
        profile
    }

    suspend fun deleteAccount() = io {
        val saved = vault.read()
        val id = saved.accountAt(saved.url) ?: throw CloudFailure("Restore the account before deleting it.")
        val response = query(saved.url, "delete", id, saved.token)
        if (response["deleted"]?.jsonPrimitive?.booleanOrNull != true) {
            throw CloudFailure("Deletion was not confirmed. Your local copy is still here.")
        }
    }

    suspend fun read() = sync("read")

    suspend fun write(expected: Long, planner: String) = sync("write", expected, planner)

    private suspend fun sync(operation: String, expected: Long? = null, planner: String? = null) = io {
        val saved = vault.read()
        val id = saved.accountAt(saved.url) ?: throw CloudFailure("Restore your account to sync.")
        query(saved.url, operation, id, saved.token, expected = expected, planner = planner).snapshot(id)
    }

    private fun JsonObject.snapshot(id: String): Snapshot {
        check(getValue("id").jsonPrimitive.content == id)
        return Snapshot(
            id,
            getValue("name").jsonPrimitive.content,
            getValue("revision").jsonPrimitive.long,
            getValue("planner").jsonObject.toString()
        )
    }

    private suspend fun <T> io(work: () -> T): T = withContext(Dispatchers.IO) {
        try {
            work()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: CloudFailure) {
            throw failure
        } catch (_: Exception) {
            // Transport exceptions can contain sensitive connection details.
            throw CloudFailure("Couldn’t sync. Check your connection and try again.")
        }
    }
}
