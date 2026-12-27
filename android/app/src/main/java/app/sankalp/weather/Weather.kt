package app.sankalp.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.CancellationSignal
import androidx.core.content.edit
import androidx.core.location.LocationManagerCompat
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.resume
import kotlin.math.round
import kotlin.math.roundToInt
import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*

@Serializable
internal data class Place(val name: String, val latitude: Double, val longitude: Double)

internal enum class Sky(val label: String) {
    Sun("Sunny"), Clear("Clear"), Cloud("Cloudy"), Fog("Fog"), Drizzle("Drizzle"),
    Rain("Rain"), Ice("Freezing rain"), Snow("Snow"), Storm("Thunderstorm"), Hail("Hail"), Wind("Windy")
}

@Serializable
internal data class Weather(val place: String, val degrees: Int, val sky: Sky, val night: Boolean, val time: Long)

internal fun condition(code: Int, day: Boolean, wind: Double): Sky = when (code) {
    0, 1 -> if (wind >= 35) Sky.Wind else if (day) Sky.Sun else Sky.Clear
    45, 48 -> Sky.Fog
    51, 53, 55 -> Sky.Drizzle
    56, 57, 66, 67 -> Sky.Ice
    61, 63, 65, 80, 81, 82 -> Sky.Rain
    71, 73, 75, 77, 85, 86 -> Sky.Snow
    95 -> Sky.Storm
    96, 99 -> Sky.Hail
    else -> if (wind >= 35) Sky.Wind else Sky.Cloud
}

private fun fetch(url: String): JsonObject {
    val request = URL(url).openConnection() as HttpsURLConnection
    return try {
        request.connectTimeout = 7_000
        request.readTimeout = 9_000
        request.instanceFollowRedirects = false
        request.inputStream.bufferedReader().use { Json.parseToJsonElement(it.readText()).jsonObject }
    } finally { request.disconnect() }
}

internal fun searchCities(query: String): List<Place> =
    fetch("https://geocoding-api.open-meteo.com/v1/search?name=${Uri.encode(query)}&count=5&language=en")
        .get("results")?.jsonArray.orEmpty().map { item ->
            val city = item.jsonObject
            val name = listOf("name", "admin1", "country_code")
                .mapNotNull { city[it]?.jsonPrimitive?.contentOrNull }.distinct().joinToString(", ")
            Place(name, city.getValue("latitude").jsonPrimitive.double, city.getValue("longitude").jsonPrimitive.double)
        }

internal fun Context.hasLocation() = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
    PackageManager.PERMISSION_GRANTED

@SuppressLint("MissingPermission")
@Suppress("DEPRECATION")
private suspend fun Context.locate(): Place? {
    if (!hasLocation()) return null
    val manager = getSystemService(LocationManager::class.java)
    val provider = listOf("fused", LocationManager.NETWORK_PROVIDER)
        .firstOrNull { manager.isProviderEnabled(it) } ?: return null
    val fix = withTimeoutOrNull(9_000L) {
        suspendCancellableCoroutine<Location?> { result ->
            val cancel = CancellationSignal()
            result.invokeOnCancellation { cancel.cancel() }
            LocationManagerCompat.getCurrentLocation(manager, provider, cancel, { it.run() }) { result.resume(it) }
        }
    } ?: return null
    val lat = round(fix.latitude * 100) / 100
    val lon = round(fix.longitude * 100) / 100
    val city = runCatching {
        Geocoder(this).getFromLocation(lat, lon, 1)?.firstOrNull()?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
    }.getOrNull()
    return Place(city ?: "Nearby", lat, lon)
}

internal class WeatherStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("weather", Context.MODE_PRIVATE)
    val automatic get() = prefs.getBoolean("auto", false)
    val place get() = prefs.getString("city", null)?.let { Json.decodeFromString<Place>(it) }
    fun select(city: Place? = null, auto: Boolean = false) {
        prefs.edit {
            clear()
            putBoolean("auto", auto)
            if (city != null) putString("city", Json.encodeToString(city))
        }
    }

    fun cached(): Weather? {
        if (automatic && !context.hasLocation()) return null
        return prefs.getString("last", null)?.let { Json.decodeFromString<Weather>(it) }
            ?.takeIf { System.currentTimeMillis() - it.time in 0..3_600_000L }
    }

    suspend fun update(): Weather? {
        val auto = automatic
        val city = if (auto) context.locate() else place
        if (city == null) return null
        val current = fetch("https://api.open-meteo.com/v1/forecast?latitude=${city.latitude}&longitude=${city.longitude}" +
            "&current=temperature_2m,weather_code,is_day,wind_speed_10m").getValue("current").jsonObject
        val day = current.getValue("is_day").jsonPrimitive.int == 1
        val weather = Weather(city.name.substringBefore(','), current.getValue("temperature_2m").jsonPrimitive.double.roundToInt(),
            condition(current.getValue("weather_code").jsonPrimitive.int, day, current.getValue("wind_speed_10m").jsonPrimitive.double),
            !day, System.currentTimeMillis())
        currentCoroutineContext().ensureActive()
        if (auto != automatic || (auto && !context.hasLocation()) || (!auto && city != place)) return null
        prefs.edit { putString("last", Json.encodeToString(weather)) }
        return weather
    }
}

@Composable
internal fun currentWeather(): Weather? {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val store = remember(context) { WeatherStore(context) }
    var weather by remember { mutableStateOf(store.cached()) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (store.automatic && !context.hasLocation()) store.select()
            if (!store.automatic && store.place == null) {
                weather = null
                return@repeatOnLifecycle
            }
            while (true) {
                val cache = store.cached()
                weather = cache
                val age = cache?.let { System.currentTimeMillis() - it.time } ?: Long.MAX_VALUE
                if (age >= 900_000) {
                    val fresh = withContext(Dispatchers.IO) {
                        try { store.update() } catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) { null }
                    }
                    weather = fresh ?: store.cached()
                    delay(if (fresh == null) 180_000 else 900_000)
                } else delay(900_000 - age)
            }
        }
    }
    return weather
}
