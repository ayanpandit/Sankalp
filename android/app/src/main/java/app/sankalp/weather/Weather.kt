package app.sankalp.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.resume
import kotlin.math.round
import kotlin.math.roundToInt
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*

private const val REFRESH_MS = 15 * 60_000L
private const val EXPIRY_MS = 60 * 60_000L
private const val RETRY_MS = 3 * 60_000L

internal enum class Sky(val label: String) {
    Sun("Sunny"), Clear("Clear"), Cloud("Cloudy"), Fog("Fog"), Drizzle("Drizzle"),
    Rain("Rain"), Ice("Freezing rain"), Snow("Snow"), Storm("Thunderstorm"), Hail("Hail"), Wind("Windy")
}

@Serializable
internal data class Weather(val place: String, val degrees: Int, val sky: Sky, val night: Boolean, val time: Long)

internal enum class WeatherStatus { Starting, PermissionRequired, LocationOff, Loading, NoFix, Unavailable, Ready }

internal data class WeatherState(
    val status: WeatherStatus,
    val weather: Weather? = null,
    val retry: () -> Unit = {}
)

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

internal fun Context.hasLocation() = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
    PackageManager.PERMISSION_GRANTED

private inline fun <T> attempt(block: () -> T): T? = try {
    block()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

private val providers = listOf("fused", LocationManager.NETWORK_PROVIDER)

@SuppressLint("MissingPermission")
internal fun LocationManager.recentFix(now: Long = SystemClock.elapsedRealtimeNanos()): Location? =
    (providers + LocationManager.PASSIVE_PROVIDER).mapNotNull { attempt { getLastKnownLocation(it) } }
        .filter { it.elapsedRealtimeNanos > 0 && now - it.elapsedRealtimeNanos in 0..REFRESH_MS * 1_000_000L }
        .maxByOrNull { it.elapsedRealtimeNanos }

@SuppressLint("MissingPermission")
private suspend fun LocationManager.locate(): Location? {
    for (provider in providers) {
        currentCoroutineContext().ensureActive()
        val fix = attempt {
            if (!isProviderEnabled(provider)) return@attempt null
            withTimeoutOrNull(5_000L) {
                suspendCancellableCoroutine<Location?> { result ->
                    val cancel = CancellationSignal()
                    result.invokeOnCancellation { cancel.cancel() }
                    LocationManagerCompat.getCurrentLocation(this@locate, provider, cancel, { it.run() }) {
                        result.resume(it)
                    }
                }
            }
        }
        if (fix != null) return fix
    }
    return recentFix()
}

@Suppress("DEPRECATION")
private suspend fun Context.placeName(lat: Double, lon: Double): String = attempt {
    if (!Geocoder.isPresent()) return@attempt null
    val geocoder = Geocoder(this)
    val address = withTimeoutOrNull(2_500L) {
        if (Build.VERSION.SDK_INT >= 33) {
            suspendCancellableCoroutine<Address?> { result ->
                geocoder.getFromLocation(lat, lon, 1, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: List<Address>) = result.resume(addresses.firstOrNull())
                    override fun onError(errorMessage: String?) = result.resume(null)
                })
            }
        } else runInterruptible { geocoder.getFromLocation(lat, lon, 1)?.firstOrNull() }
    }
    address?.run { listOfNotNull(locality, subAdminArea, adminArea).firstOrNull { it.isNotBlank() } }
} ?: "Nearby"

private fun forecast(lat: Double, lon: Double): JsonObject {
    val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
        "&current=temperature_2m,weather_code,is_day,wind_speed_10m"
    val request = URL(url).openConnection() as HttpsURLConnection
    return try {
        request.connectTimeout = 7_000
        request.readTimeout = 9_000
        request.instanceFollowRedirects = false
        request.inputStream.bufferedReader().use {
            Json.parseToJsonElement(it.readText()).jsonObject.getValue("current").jsonObject
        }
    } finally { request.disconnect() }
}

private fun SharedPreferences.cached(): Weather? {
    if (!contains("local")) return null
    val reading = attempt {
        getString("local", null)?.let { Json.decodeFromString<Weather>(it) }
    }?.takeIf { System.currentTimeMillis() - it.time in 0 until EXPIRY_MS }
    if (reading == null) edit { remove("local") }
    return reading
}

// One foreground refresh. Only weather derived from the phone can populate "local".
internal fun Context.weatherReadings(
    locate: suspend (LocationManager) -> Location? = { it.locate() },
    fetch: (Double, Double) -> JsonObject = ::forecast
): Flow<WeatherState> = flow {
    val prefs = getSharedPreferences("weather", Context.MODE_PRIVATE)
    if (prefs.contains("city") || prefs.contains("auto") || prefs.contains("last")) {
        prefs.edit { remove("city"); remove("auto"); remove("last") }
    }
    val manager = getSystemService(LocationManager::class.java)
    fun blocked(): WeatherState? = when {
        !hasLocation() -> {
            if (prefs.contains("local")) prefs.edit { clear() }
            WeatherState(WeatherStatus.PermissionRequired)
        }
        manager == null -> WeatherState(WeatherStatus.NoFix)
        !LocationManagerCompat.isLocationEnabled(manager) -> WeatherState(WeatherStatus.LocationOff)
        else -> null
    }

    blocked()?.let { emit(it); return@flow }
    val cached = prefs.cached()
    if (cached != null && System.currentTimeMillis() - cached.time < REFRESH_MS) {
        emit(WeatherState(WeatherStatus.Ready, cached))
        return@flow
    }

    emit(WeatherState(WeatherStatus.Loading, cached))
    val fix = attempt { locate(manager) }
    blocked()?.let { emit(it); return@flow }
    if (fix == null) {
        emit(WeatherState(WeatherStatus.NoFix, prefs.cached()))
        return@flow
    }
    val lat = round(fix.latitude * 100) / 100
    val lon = round(fix.longitude * 100) / 100
    val reading = attempt {
        coroutineScope {
            val label = async { placeName(lat, lon) }
            val current = fetch(lat, lon)
            val day = current.getValue("is_day").jsonPrimitive.int == 1
            val degrees = current.getValue("temperature_2m").jsonPrimitive.double.roundToInt()
            val sky = condition(current.getValue("weather_code").jsonPrimitive.int, day,
                current.getValue("wind_speed_10m").jsonPrimitive.double)
            Weather(label.await(), degrees, sky, !day, System.currentTimeMillis())
        }
    }
    currentCoroutineContext().ensureActive()
    blocked()?.let { emit(it); return@flow }
    if (reading == null) {
        emit(WeatherState(WeatherStatus.Unavailable, prefs.cached()))
    } else {
        prefs.edit { putString("local", Json.encodeToString(reading)) }
        emit(WeatherState(WeatherStatus.Ready, reading))
    }
}.flowOn(Dispatchers.IO)

@Composable
internal fun currentWeather(visible: Boolean): WeatherState {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var request by remember { mutableIntStateOf(0) }
    // Retain the last scene across tab changes, while stopping all location work off Plan.
    var state by remember(lifecycle, context) { mutableStateOf(WeatherState(WeatherStatus.Starting)) }
    val retry: () -> Unit = remember { { request++ } }
    LaunchedEffect(visible, lifecycle, context, request) {
        if (!visible) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // Quick Settings can toggle location without pausing this Activity.
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = retry()
            }
            ContextCompat.registerReceiver(context, receiver, IntentFilter(LocationManager.MODE_CHANGED_ACTION),
                ContextCompat.RECEIVER_NOT_EXPORTED)
            try {
                while (isActive) {
                    context.weatherReadings().collect { state = it }
                    val age = state.weather?.let { System.currentTimeMillis() - it.time } ?: 0L
                    when (state.status) {
                        WeatherStatus.PermissionRequired, WeatherStatus.LocationOff -> awaitCancellation()
                        WeatherStatus.Ready -> delay(REFRESH_MS - age)
                        else -> delay(minOf(RETRY_MS, EXPIRY_MS - age))
                    }
                }
            } finally {
                context.unregisterReceiver(receiver)
            }
        }
    }
    return remember(state, visible, request) {
        if (visible && !context.hasLocation()) WeatherState(WeatherStatus.PermissionRequired)
        else state.copy(retry = retry)
    }
}
