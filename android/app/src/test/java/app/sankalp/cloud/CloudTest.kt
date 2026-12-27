package app.sankalp.cloud

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class CloudTest {
    private val password = "a".repeat(64)
    private val host = "ep-demo-pooler.c-1.region.aws.neon.tech"
    private val url = "postgresql://sankalp_client:$password@$host/planner?sslmode=require"

    @Test fun endpointUsesTheRegionalNeonApi() {
        assertEquals("https://api.c-1.region.aws.neon.tech/sql", apiUrl(url).toString())
    }

    @Test fun rejectOwnerCredentialsAndUntrustedHostsBeforeOpeningAConnection() {
        listOf(
            url.replace("sankalp_client", "neondb_owner"),
            url.replace(host, "$host.example.org"),
            url.replace(host, "localhost"),
            url.replace(host, "$host:5432"),
            url.replace("require", "disable"),
            url + "#fragment",
            url + "\n"
        ).forEach {
            val error = assertThrows(CloudFailure::class.java) { apiUrl(it) }
            assertFalse(error.message.contains(password))
        }
    }

    @Test fun aNewDefaultProjectCannotReuseTheOldSession() {
        val saved = Credentials(endpoint = url, account = "id", token = "token")
        assertEquals("id", saved.accountAt(url))
        assertNull(saved.accountAt(url.replace("demo", "another")))
        assertNull(saved.accountAt(url.replace("planner", "personal")))
        assertNull(saved.copy(token = null).accountAt(url))
    }

    @Test fun serverConflictsAndAuthenticationFailuresHaveDifferentRecoveryPaths() {
        assertTrue(parseResult(row("""{"ok":true}""")).getValue("ok").jsonPrimitive.boolean)
        val stale = assertThrows(CloudFailure::class.java) { parseResult(row("""{"error":"conflict"}""")) }
        assertTrue(stale.conflict)
        val denied = assertThrows(CloudFailure::class.java) { parseResult(row("""{"error":"unauthorized"}""")) }
        assertFalse(denied.conflict)
    }

    private fun row(value: String) = buildJsonObject {
        putJsonArray("rows") { addJsonObject { put("result", value) } }
    }.toString()
}
