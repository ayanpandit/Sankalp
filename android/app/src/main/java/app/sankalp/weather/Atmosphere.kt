package app.sankalp.weather

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sankalp.R
import app.sankalp.ui.*
import kotlin.math.*

@Composable
internal fun WeatherBadge(state: WeatherState, permissions: () -> Unit) {
    val context = LocalContext.current
    val weather = state.weather
    val label = when (state.status) {
        WeatherStatus.PermissionRequired -> "Enable weather"
        WeatherStatus.LocationOff -> "Turn on location"
        WeatherStatus.Starting, WeatherStatus.Loading -> "Looking outside…"
        WeatherStatus.NoFix -> "Find me again"
        WeatherStatus.Unavailable -> "Retry weather"
        WeatherStatus.Ready -> ""
    }
    val action = when (state.status) {
        WeatherStatus.PermissionRequired -> Modifier.clickable(onClick = permissions)
        WeatherStatus.LocationOff -> Modifier.clickable {
            runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                .onFailure { permissions() }
        }
        WeatherStatus.Unavailable, WeatherStatus.NoFix -> Modifier.clickable(onClick = state.retry)
        else -> Modifier
    }
    Surface(shape = RoundedCornerShape(18.dp), color = Color(0xECFFFFFF), border = BorderStroke(1.dp, Color.White)) {
        Row(action.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically) {
            WeatherIcon(weather)
            Spacer(Modifier.width(7.dp))
            Column(Modifier.weight(1f)) {
                if (weather == null) {
                    Text(label, style = small, color = Pine, maxLines = 2, overflow = TextOverflow.Ellipsis)
                } else {
                    Text("${weather.degrees}°C · ${weather.sky.label}", style = small,
                        color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(weather.place, style = small, color = Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (state.status != WeatherStatus.Ready) {
                        Text("Saved · $label", style = small, color = Pine)
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherIcon(weather: Weather?) {
    Canvas(Modifier.size(24.dp)) {
        val r = size.width / 4
        if (weather?.night == true) {
            drawCircle(Color(0xFF363D7F), r * 1.7f)
            drawCircle(Color(0xFFFFECAC), r, center - Offset(r * .4f, r * .3f))
        } else drawCircle(Color(0xFFFFB22E), r * 1.34f, center - Offset(r * .44f, r * .43f))
        if (weather?.sky != Sky.Sun && weather?.sky != Sky.Clear) {
            val tint = Color(0xFF71A8C4)
            drawRoundRect(tint, Offset(0f, r * 2), Size(4 * r, r * 1.45f), androidx.compose.ui.geometry.CornerRadius(r))
            drawCircle(tint, r * 1.12f, center + Offset(r * .5f, 0f))
            drawCircle(tint, r * .75f, center - Offset(r * .63f, -r * .36f))
        }
    }
}

@Composable
internal fun Landscape(weather: Weather?, scroll: LazyListState) {
    val sky = weather?.sky
    val night = weather?.night == true
    val scene = when (sky) {
        Sky.Snow, Sky.Ice -> R.drawable.frost
        Sky.Sun, Sky.Wind, null -> R.drawable.meadow
        else -> R.drawable.lake
    }
    val reduced = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    val cycle = if (reduced || sky == null) null else rememberInfiniteTransition(label = "landscape")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(24_000, easing = LinearEasing)), label = "weather")
    val light = if (night) Color(0xFF142044) else Color(0xFFECFAF7)
    Box(Modifier.fillMaxSize().background(light)) {
        Artwork(scene, Modifier.matchParentSize().graphicsLayer {
            val travel = 14.dp.toPx()
            val y = if (scroll.firstVisibleItemIndex == 0) scroll.firstVisibleItemScrollOffset * .09f else travel
            scaleX = 1f + 2 * travel / size.height.coerceAtLeast(1f)
            scaleY = scaleX
            translationY = if (reduced) 0f else -min(y, travel)
        }, crossfade = true)
        val tone = when {
            night && scene != R.drawable.frost -> Color(0x92302558)
            night -> Color(0x140D1635)
            scene == R.drawable.frost -> Color(0x568ADEF8)
            sky == Sky.Storm || sky == Sky.Hail -> Color(0x493C426D)
            sky == Sky.Fog -> Color(0x669DC6D1)
            else -> Color.Transparent
        }
        Spacer(Modifier.matchParentSize().background(tone).background(Brush.verticalGradient(
            0f to light.copy(.9f), .094f to light.copy(.68f), .28f to Color.Transparent)))
        if (sky != null) {
            Spacer(Modifier.matchParentSize().graphicsLayer().drawWithCache {
                val emitter = Atmosphere(size, density, sky, night)
                onDrawBehind {
                    val depthShift = if (reduced) 0f else if (scroll.firstVisibleItemIndex > 0) 1f
                        else min(scroll.firstVisibleItemScrollOffset / (170 * density), 1f)
                    with(emitter) { frame(cycle?.value ?: .16f, depthShift) }
                }
            })
        }
    }
}

/** Distances are in camera space. Near objects project larger and travel farther as Plan scrolls. */
private class Atmosphere(size: Size, val unit: Float, val sky: Sky, val night: Boolean) {
    private val w = size.width
    private val h = size.height
    private val source = Offset(w / 2 + min(.17f * w, 100 * unit), min(.073f * h, 54 * unit))
    private val radius = min(.054f * w, unit * 23)
    private val glow = if (night) Color(0xFFDCDBFF) else Color(0xFFFFD867)
    private val halo = Brush.radialGradient(listOf(glow.copy(.92f), glow.copy(.35f), Color.Transparent),
        source, radius * 4.5f)
    private val orb = Brush.radialGradient(listOf(Color.White, if (night) glow else Color(0xFFFFB622)),
        source - Offset(radius * .3f, radius * .5f), radius * 1.65f)
    private val rays = if (sky == Sky.Sun) Path().apply {
        for (i in -3..3) {
            val x = source.x + w * (.23f * i - .32f)
            moveTo(source.x, source.y)
            lineTo(x - radius * .9f, h)
            lineTo(x + radius * .9f, h)
            close()
        }
    } else null
    private val sunlight = Brush.verticalGradient(0f to glow.copy(.24f), .79f to Color.Transparent)
    private val mist = Brush.radialGradient(listOf(Color.White.copy(.29f), Color.Transparent),
        Offset.Zero, w * .63f)
    private val ring = Stroke(width = unit)
    private val particles = Array(when (sky) {
        Sky.Storm, Sky.Rain, Sky.Hail -> 112
        Sky.Drizzle, Sky.Ice, Sky.Snow -> 68
        else -> 36
    }) { index ->
        val z = 1f + ((index * .38573f) % 1f) * 3.4f
        Particle((index * .618034f) % 1, (index * .35355f) % 1, 1f / z)
    }

    private class Particle(val x: Float, val y: Float, val scale: Float)

    fun DrawScope.frame(t: Float, scroll: Float) {
        if (night || sky == Sky.Sun || sky == Sky.Clear) lights(t)
        when (sky) {
            Sky.Sun, Sky.Clear -> Unit
            Sky.Wind -> leaves(t, scroll)
            Sky.Cloud, Sky.Fog -> vapor(t)
            else -> precipitation(t, scroll)
        }
    }

    private fun DrawScope.lights(t: Float) {
        val warm = if (night) Color(0xFFFFF9ED) else Color(0xFFFFF3A0)
        if (rays != null) rotate(6f * sin(t * TAU), source) { drawPath(rays, sunlight) }
        particles.forEachIndexed { i, p ->
            val pulse = .5f + .5f * sin((t * (3 + i % 6) + p.x) * TAU)
            val y = if (night) p.y * .31f else (p.y + t) % 1f
            val point = Offset((p.x + .026f * sin(t * TAU + i)) * w, y * h)
            val r = (1.2f + pulse * 2) * p.scale * unit
            drawCircle(warm.copy(.15f * pulse), r * 3, point)
            drawCircle(warm.copy(pulse), r, point)
        }
        if (sky != Sky.Clear && sky != Sky.Sun) return
        drawCircle(halo, radius * 4.5f, source)
        drawCircle(orb, radius, source)
        if (night) {
            drawCircle(Color(0xFF343B66), radius * .86f, source - Offset(radius * .4f, radius * .25f))
        } else repeat(12) { i ->
            rotate(30 * i + 90 * t, source) {
                drawLine(Color(0xFFFFBC3D), source + Offset(radius * 1.28f, 0f),
                    source + Offset(radius * 1.68f, 0f), unit * 2, StrokeCap.Round)
            }
        }
    }

    private fun DrawScope.vapor(t: Float) {
        repeat(if (sky == Sky.Fog) 13 else 7) { i ->
            val x = ((t + i * .41f) % 1f * 2.4f - .7f) * w
            val y = if (sky == Sky.Fog) (i + .5f) * h / 13 else .058f * h + .039f * h * i
            withTransform({
                translate(x, y)
                scale(1f, .24f, Offset.Zero)
            }) { drawCircle(mist, w * .63f, Offset.Zero) }
        }
    }

    private fun DrawScope.leaves(t: Float, scroll: Float) {
        particles.forEachIndexed { i, p ->
            val path = (p.x + t * (2 + (p.scale * 4).toInt())) % 1f
            val angle = (t * 5 + p.x) * TAU
            val at = Offset((path * 1.24f - .12f) * w,
                h * (p.y + sin(angle) * .04f) - scroll * unit * 60 * p.scale)
            val r = p.scale * unit * 9
            val height = r * (.1f + .52f * abs(cos(angle)))
            rotate(45f * sin(angle) - 16f, at) {
                val tint = if (i % 2 == 0) Color(0xFFFFD368) else Color(0xFF7EBE6A)
                drawOval(tint, at - Offset(r, height), Size(2 * r, height * 2))
                drawLine(Color(0xA1417654), at - Offset(r, 0f), at + Offset(.7f * r, 0f), unit * .7f)
            }
        }
    }

    private fun DrawScope.precipitation(t: Float, scroll: Float) {
        val snow = sky == Sky.Snow
        val storm = sky == Sky.Storm || sky == Sky.Hail
        if (storm) {
            val lightning = (1f - abs((t * 3f) % 1 - .56f) * 19).coerceAtLeast(0f)
            drawRect(Color.White.copy(lightning * .27f))
        }
        particles.forEachIndexed { i, p ->
            val speed = when {
                snow -> 2 + (p.scale * 4).toInt()
                sky == Sky.Drizzle -> 7 + (p.scale * 7).toInt()
                else -> 11 + (p.scale * 17).toInt()
            }
            val y = (1 + p.y + t * speed - scroll * .1f * p.scale) % 1f
            val drift = if (snow) sin((t * 4 + p.x) * TAU) * .074f else -y * if (storm) .38f else .15f
            // Drops approach the camera as they fall. Project about the distant ridge.
            val zoom = 1f / (1f + (.28f - y) * p.scale * .34f)
            val scale = p.scale * zoom
            val x = (1f + p.x + drift) % 1f
            val point = Offset(((x - .5f) * zoom + .5f) * w,
                ((y - .28f) * zoom + .28f) * (h + unit * 64) - unit * 32)
            val r = scale * unit
            if (snow || sky == Sky.Hail || sky == Sky.Ice && i % 3 == 0) {
                drawCircle(Color(0x608ACBEE), r * 5f, point)
                drawCircle(Color.White.copy(min(.98f, .5f + .49f * scale)), r * if (snow) 3.6f else 2.6f, point)
            } else {
                val tail = Offset(if (storm) -8f else -3.6f, if (sky == Sky.Drizzle) 12f else 26f) * r
                drawLine(Color.White.copy(.34f + scale * .44f), point, point + tail, r * 1.62f, StrokeCap.Round)
                if (scale > .67f) drawCircle(Color(0xC6DAF4FF), 1.47f * r, point + tail)
            }
            if (!snow && i % 6 == 0) {
                val phase = (t * 16 + p.x) % 1
                val spread = (4 + 26 * phase) * r
                val at = Offset((.18f + p.x * .6f) * w, (.58f + .4f * p.y) * h)
                drawOval(Color.White.copy(.63f * (1f - phase)), at - Offset(spread, spread * .22f),
                    Size(spread * 2, spread * .44f), style = ring)
            }
        }
    }
}

private const val TAU = 6.2831855f
