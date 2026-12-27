package app.sankalp.weather

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sankalp.ui.*
import kotlin.math.PI
import kotlin.math.sin

@Composable
internal fun WeatherStrip(weather: Weather) {
    Row(Modifier.fillMaxWidth().background(Color.White.copy(.77f), CircleShape)
        .padding(horizontal = 13.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(26.dp)) {
            val r = size.width / 4
            if (weather.night) {
                drawCircle(Color(0xff55558e), r * 1.5f)
                drawCircle(Color(0xffffecac), r, center - Offset(r * .4f, r * .3f))
            } else drawCircle(Color(0xffffb22e), r * 1.25f, center - Offset(r * .4f, r * .4f))
            if (weather.sky != Sky.Sun && weather.sky != Sky.Clear)
                cloud(center.x, center.y + r * .6f, r, Color(0xff87b8ce))
        }
        Spacer(Modifier.width(8.dp))
        Text("${weather.degrees}°C  ·  ${weather.sky.label}", style = small, color = Pine)
        Text(weather.place, Modifier.weight(1f).padding(start = 10.dp), style = small,
            textAlign = androidx.compose.ui.text.style.TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun DrawScope.cloud(x: Float, y: Float, r: Float, color: Color) {
    drawOval(color, Offset(x-r*1.9f, y-r*.55f), Size(r*3.8f, r*1.3f))
    drawCircle(color, r, Offset(x, y-r*.35f))
    drawCircle(color, r*.74f, Offset(x-r, y))
    drawCircle(color, r*.65f, Offset(x+r, y))
}

@Composable
internal fun WeatherPage(weather: Weather?, content: @Composable () -> Unit) {
    val tint = when {
        weather == null -> Paper
        weather.night -> Color(0xffdadcf8)
        weather.sky == Sky.Sun -> Color(0xffffedb7)
        weather.sky == Sky.Snow -> Color(0xffd7effe)
        else -> Color(0xffcce9ed)
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(tint, Paper, tint.copy(.4f))))) {
        content()
        if (weather != null) Atmosphere(weather, Modifier.matchParentSize())
    }
}

@Composable
private fun Atmosphere(weather: Weather, modifier: Modifier) {
    val cycle by rememberInfiniteTransition(label = "sky").animateFloat(0f, 1f,
        infiniteRepeatable(tween(12_000, easing = LinearEasing)), label = "weather")
    Canvas(modifier) {
        val sky = weather.sky
        val w = size.width
        val h = size.height
        val unit = 1.dp.toPx()
        val t = cycle
        val blue = Color(0xff387391)
        when (sky) {
            Sky.Sun, Sky.Clear -> {
                val sun = Offset(.72f * w, .052f * h)
                val radius = 15 * unit
                val glow = if (weather.night) Color(0xff8586c7) else Color(0xfff4ad21)
                drawCircle(Brush.radialGradient(listOf(glow.copy(.26f), Color.Transparent), sun, radius*5), radius*5, sun)
                drawCircle(glow, radius, sun)
                if (weather.night) drawCircle(Color(0xffe1e1f6), radius * .9f, sun - Offset(5*unit, 4*unit))
                else repeat(10) { i ->
                    rotate(i * 36f + t * 72, sun) {
                        drawLine(glow, sun + Offset(radius*1.27f,0f), sun + Offset(radius*1.54f,0f), unit*2, StrokeCap.Round)
                    }
                }
                repeat(26) { i ->
                    val glowSize = (1 + sin((i + t * 4) * PI)).toFloat() * unit * 1.2f
                    val pos = Offset(((i * .733f + t) % 1) * w, ((i * .267f + t) % 1) * h)
                    drawCircle(glow.copy(.4f), glowSize, pos)
                }
            }
            Sky.Cloud, Sky.Fog, Sky.Wind -> repeat(9) { i ->
                val x = ((t + i * .387f) % 1) * (w + 280 * unit) - 140 * unit
                val y = (i + .5f) * h / 9
                if (sky == Sky.Wind) drawLine(blue.copy(.18f), Offset(x,y), Offset(x + 58 * unit,y), 2 * unit, StrokeCap.Round)
                else if (sky == Sky.Fog) drawOval(Color.White.copy(.22f), Offset(x,y), Size(w*.8f, h*.05f))
                else cloud(x,y,unit * (17 + i % 3 * 8), if (i % 2 == 0) Color.White.copy(.17f) else blue.copy(.034f))
            }
            else -> {
                val frozen = sky == Sky.Snow || sky == Sky.Hail
                val count = if (sky == Sky.Drizzle) 32 else 68
                repeat(count) { i ->
                    val depth = 1 + i % 3
                    val y = (i * .427f + t * (if (sky == Sky.Snow) depth else 6 + depth)) % 1
                    val drift = if (frozen) sin((y * 4 + i).toDouble()).toFloat() * .05f else -.19f * y
                    val pos = Offset(((1 + i * .618f + drift) % 1) * w, y * h)
                    if (frozen) {
                        drawCircle(blue.copy(.18f), (depth + 1) * unit, pos)
                        drawCircle(Color.White.copy(.9f), depth * unit, pos)
                    } else {
                        drawLine(blue.copy(if (sky == Sky.Drizzle) .12f else .19f), pos,
                            pos + Offset(-depth * unit, depth * 4 * unit), unit, StrokeCap.Round)
                        if (sky == Sky.Ice) drawCircle(blue.copy(.2f), 1.6f * unit, pos)
                    }
                }
                if (sky == Sky.Storm || sky == Sky.Hail) {
                    val flash = (1f - kotlin.math.abs(t - .54f) * 24).coerceAtLeast(0f)
                    drawRect(Color(0xff7968b1).copy(.05f + flash * .09f))
                }
            }
        }
    }
}
