package app.sankalp.cloud

import android.content.Context
import app.sankalp.security.DeviceCipher
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class Credentials(
    val overrideUrl: String? = null,
    val endpoint: String? = null,
    val account: String? = null,
    val token: String? = null
) {
    // A rebuild with a different default project must never forward a saved token to it.
    fun accountAt(url: String) = account?.takeIf { endpoint == url && token != null }
}

internal class Vault(context: Context) {
    private val prefs by lazy { context.getSharedPreferences("cloud", Context.MODE_PRIVATE) }
    private val cipher = DeviceCipher("sankalp.sync")

    fun read(): Credentials {
        val blob = prefs.getString("session", null) ?: return Credentials()
        return Json.decodeFromString(cipher.decrypt(blob))
    }

    fun save(credentials: Credentials) {
        val blob = cipher.encrypt(Json.encodeToString(credentials))
        check(prefs.edit().putString("session", blob).commit())
    }
}
