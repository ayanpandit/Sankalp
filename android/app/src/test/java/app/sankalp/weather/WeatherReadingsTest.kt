package app.sankalp.weather

import android.Manifest
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import java.io.IOException
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowGeocoder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WeatherReadingsTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val manager get() = app.getSystemService(LocationManager::class.java)
    private val cache get() = app.getSharedPreferences("weather", 0)
    private val fix = Location(LocationManager.NETWORK_PROVIDER).apply {
        latitude = 22.5726
        longitude = 88.3639
    }
    private val current = buildJsonObject {
        put("temperature_2m", 22.8)
        put("is_day", 0)
        put("weather_code", 61)
        put("wind_speed_10m", 3.0)
    }

    @Before fun enableLocation() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        shadowOf(manager).setLocationEnabled(true)
        ShadowGeocoder.setIsPresent(false)
    }

    private fun read(
        locate: suspend (LocationManager) -> Location? = { throw AssertionError("Unexpected location request") },
        fetch: (Double, Double) -> JsonObject = { _, _ -> throw AssertionError("Unexpected forecast request") }
    ) = runBlocking { app.weatherReadings(locate, fetch).toList() }

    private fun save(age: Long): Weather {
        val reading = Weather("Local", 18, Sky.Fog, false, System.currentTimeMillis() - age)
        cache.edit().putString("local", Json.encodeToString(reading)).apply()
        return reading
    }

    @Test fun automaticWeatherIgnoresAndErasesOldCityEvenWithPermission() {
        val manual = Weather("Old city", 25, Sky.Sun, false, System.currentTimeMillis())
        cache.edit().putBoolean("auto", false).putString("city", "old selection")
            .putString("last", Json.encodeToString(manual)).apply()
        val readings = read(locate = { null })
        assertEquals(listOf(WeatherStatus.Loading, WeatherStatus.NoFix), readings.map { it.status })
        assertTrue(readings.all { it.weather == null })
        assertTrue(cache.all.isEmpty())
    }

    @Test fun roundedRequestWorksWithoutAGeocoderAndReusesFreshLocalCache() {
        shadowOf(manager).setProviderEnabled("fused", false)
        shadowOf(manager).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
        fix.elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        shadowOf(manager).simulateLocation(fix)
        val state = runBlocking {
            app.weatherReadings { lat, lon ->
                assertEquals(22.57, lat, 0.0)
                assertEquals(88.36, lon, 0.0)
                current
            }.toList().last()
        }
        val weather = requireNotNull(state.weather)
        assertEquals(WeatherStatus.Ready, state.status)
        assertEquals(Weather("Nearby", 23, Sky.Rain, true, weather.time), weather)
        assertEquals(weather, read().single().weather)
        assertEquals(setOf("local"), cache.all.keys)
    }

    @Test fun disabledLocationHidesWeatherAndRevocationErasesIt() {
        save(0)
        shadowOf(manager).setLocationEnabled(false)
        val disabled = read().single()
        assertEquals(WeatherStatus.LocationOff, disabled.status)
        assertNull(disabled.weather)
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        val denied = read().single()
        assertEquals(WeatherStatus.PermissionRequired, denied.status)
        assertNull(denied.weather)
        assertTrue(cache.all.isEmpty())
    }

    @Test fun revocationDuringLookupStopsTheForecastAndDuringFetchPreventsSaving() {
        fun revoke() = shadowOf(app).denyPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        assertEquals(WeatherStatus.PermissionRequired, read(locate = { revoke(); fix }).last().status)
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        val denied = read({ fix }) { _, _ -> revoke(); current }.last()
        assertEquals(WeatherStatus.PermissionRequired, denied.status)
        assertNull(denied.weather)
        assertTrue(cache.all.isEmpty())
    }

    @Test fun offlineFallbackExpiresAndRejectsFutureOrMalformedReadings() {
        val saved = save(20 * 60_000L)
        val offline = read({ fix }) { _, _ -> throw IOException("Offline") }.last()
        assertEquals(WeatherStatus.Unavailable, offline.status)
        assertEquals(saved, offline.weather)
        assertEquals(saved, read(locate = { null }).last().weather)
        for (age in listOf(61 * 60_000L, -60_000L)) {
            save(age)
            assertNull(read(locate = { null }).last().weather)
            assertFalse(cache.contains("local"))
        }
        cache.edit().putString("local", "broken").apply()
        assertNull(read(locate = { null }).last().weather)
    }

    @Test fun lastKnownFixUsesElapsedTimeAndRejectsStaleOrFutureLocations() {
        val now = 4_000_000_000_000L
        fun last(ageMinutes: Long): Location? {
            fix.elapsedRealtimeNanos = now - ageMinutes * 60_000_000_000L
            shadowOf(manager).simulateLocation(fix)
            return manager.recentFix(now)
        }
        assertEquals(fix.latitude, requireNotNull(last(5)).latitude, 0.0)
        assertNull(last(16))
        assertNull(last(-1))
    }
}
