package app.sankalp.quotes

import android.content.Context
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QuotesTest {
    @Test fun notificationsConsumeSavedLinesThenRotateOfflineQuotes() {
        val app = RuntimeEnvironment.getApplication()
        val prefs = app.getSharedPreferences("quotes", Context.MODE_PRIVATE)
        val cache = Quotes(app)
        prefs.edit().putString("lines", "First reminder\nNext reminder").apply()
        assertEquals("First reminder", nextQuote(app))
        assertEquals("Next reminder", nextQuote(app))
        assertNotEquals(nextQuote(app), nextQuote(app))
        prefs.edit().putString("key", "opaque").putString("model", "alternate").apply()
        assertTrue(cache.hasKey)
        cache.clear()
        assertFalse(cache.hasKey)
        assertEquals(DEFAULT_MODEL, cache.model)
        assertTrue(prefs.all.isEmpty())
    }
}
