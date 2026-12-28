package app.sankalp.quotes

import android.content.Context
import androidx.core.content.edit
import app.sankalp.BuildConfig
import app.sankalp.cloud.quoteFeed
import kotlinx.coroutines.*

private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
internal val languages = listOf("English", "Hindi", "Hinglish", "Bengali")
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
    if (BuildConfig.CLIENT_URL.isNotEmpty()) background.launch { cache.refill() }
}

internal class Quotes(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("quotes", Context.MODE_PRIVATE)
    val language get() = prefs.getString("language", null) ?: "English"

    init {
        if (prefs.contains("key")) clear()
    }

    fun clear() = synchronized(prefs) { prefs.edit { clear() } }

    fun select(option: String) = synchronized(prefs) {
        require(option in languages)
        if (option != language) prefs.edit { clear(); putString("language", option) }
    }

    private fun lines(key: String) = prefs.getString(key, null)?.lines().orEmpty()

    fun take(): String = synchronized(prefs) {
        val pool = lines("lines")
        if (pool.isNotEmpty()) {
            prefs.edit {
                if (pool.size == 1) remove("lines") else putString("lines", pool.drop(1).joinToString("\n"))
                putString("used", (lines("used") + pool.first()).takeLast(120).joinToString("\n"))
            }
            pool.first()
        } else {
            val local = when (language) {
                "Hindi" -> listOf("कल भी यही कहा था। आज पाँच मिनट लगाओ।", "एक छोटा कदम लो। बाकी बाद में देखेंगे।", "स्क्रॉल को छुट्टी दो, काम को पाँच मिनट।")
                "Bengali" -> listOf("আর পাঁচ মিনিট? এবার কাজটাকে সময় দাও।", "আজ একটা ছোট কাজ শেষ করো।", "স্ক্রল পরে হবে। এবার শুরু করো।")
                "Hinglish" -> listOf("Kal bhi kal bola tha. Aaj shuru karein?", "Scroll ko break do. Bas ek step.", "Plan mast hai. Ab thoda kaam bhi?")
                else -> fallback
            }
            val i = prefs.getInt("index", 0) % local.size
            prefs.edit { putInt("index", (i + 1) % local.size) }
            local[i]
        }
    }

    fun refill() {
        val selected = synchronized(prefs) {
            val now = System.currentTimeMillis()
            if (now - prefs.getLong("attempt", 0) in 0 until 900_000L || lines("lines").size > 5) return
            prefs.edit { putLong("attempt", now) }
            language
        }
        val fresh = runCatching { quoteFeed(BuildConfig.CLIENT_URL, selected) }.getOrNull() ?: return
        synchronized(prefs) {
            if (selected != language) return
            val pool = (lines("lines") + fresh.shuffled()).distinct().minus(lines("used").toSet()).take(24)
            if (pool.isNotEmpty()) prefs.edit { putString("lines", pool.joinToString("\n")) }
        }
    }
}
