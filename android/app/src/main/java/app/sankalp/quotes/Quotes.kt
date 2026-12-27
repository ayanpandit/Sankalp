package app.sankalp.quotes

import android.content.Context
import androidx.core.content.edit
import app.sankalp.security.DeviceCipher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val REFILL_DELAY = 30 * 60_000L
private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private val cipher = DeviceCipher("sankalp.gemini")
private val fallback = listOf(
    "Your task called. Apparently you two had plans.",
    "Your thumb has done enough cardio. Give one task five minutes.",
    "Plot twist. You can start before you feel ready.",
    "Do one tiny step. We can call it a productivity montage.",
    "You’ve mastered opening tabs. Try closing a task.",
    "Your future self has filed a very polite complaint.",
    "That checkbox has been standing there with its arms open.",
    "Let’s turn ‘in a minute’ into a suspiciously productive minute.",
    "One small step for you. One giant loss for procrastination.",
    "The scroll will be there later. It has no other plans.",
    "Your to-do list misses you. Send it a checkmark.",
    "Five minutes on that task. I’ll distract the distractions."
)

/** The alarm receiver must never wait for the network or for Android Keystore. */
fun nextQuote(context: Context): String = Quotes(context).take().also { refreshQuotes(context) }

fun refreshQuotes(context: Context) {
    val cache = Quotes(context)
    if (cache.hasKey) background.launch { cache.refill() }
}

internal class Quotes(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("quotes", Context.MODE_PRIVATE)
    val hasKey get() = prefs.contains("key")
    val model get() = prefs.getString("model", DEFAULT_MODEL) ?: DEFAULT_MODEL

    private fun lines() = prefs.getString("lines", null)?.lines().orEmpty()

    fun take(): String = synchronized(prefs) {
        val pool = lines()
        if (pool.isNotEmpty()) {
            prefs.edit {
                if (pool.size == 1) remove("lines")
                else putString("lines", pool.drop(1).joinToString("\n"))
            }
            pool.first()
        } else {
            val i = prefs.getInt("index", 0) % fallback.size
            prefs.edit { putInt("index", (i + 1) % fallback.size) }
            fallback[i]
        }
    }

    fun clear() = synchronized(prefs) { prefs.edit { clear() } }

    suspend fun testAndSave(candidate: String, model: String): String = withContext(Dispatchers.IO) {
        val key = candidate.ifBlank {
            val encrypted = prefs.getString("key", null) ?: throw QuoteFailure("Enter a Gemini key.")
            cipher.decrypt(encrypted)
        }
        val pool = generateQuotes(key, model)
        currentCoroutineContext().ensureActive()
        val encrypted = cipher.encrypt(key)
        synchronized(prefs) {
            prefs.edit {
                putString("key", encrypted)
                putString("model", model)
                putString("lines", pool.joinToString("\n"))
                putLong("attempt", System.currentTimeMillis())
            }
        }
        pool.first()
    }

    fun refill() {
        val encrypted = synchronized(prefs) {
            val now = System.currentTimeMillis()
            val age = now - prefs.getLong("attempt", 0)
            if (age in 0 until REFILL_DELAY || lines().size > 3) return
            val blob = prefs.getString("key", null) ?: return
            prefs.edit { putLong("attempt", now) }
            blob
        }
        // Failures leave unused quotes in place and retry only after the cooldown.
        val fresh = runCatching { generateQuotes(cipher.decrypt(encrypted), model) }.getOrNull() ?: return
        synchronized(prefs) {
            if (prefs.getString("key", null) != encrypted) return
            val pool = (lines() + fresh).distinct()
            prefs.edit { putString("lines", pool.joinToString("\n")) }
        }
    }
}
