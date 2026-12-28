package app.sankalp.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import app.sankalp.weather.Sky
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Project two rings of rock around the panda's feet. Cache the mesh until the weather or size changes. */
internal fun Modifier.island(sky: Sky?) = drawWithCache {
    val frost = sky == Sky.Ice || sky == Sky.Snow || sky == Sky.Hail
    val wet = sky == Sky.Rain || sky == Sky.Storm || sky == Sky.Drizzle
    val side = size.minDimension
    val origin = Offset(size.width / 2, size.height / 2 + .408f * side)
    val radius = side * .45f
    val high = when {
        frost -> Color(0xFFF9FFFF)
        wet -> Color(0xFFA1DDBC)
        else -> Color(0xFFDBF179)
    }
    val low = when {
        frost -> Color(0xFF93BCF9)
        wet -> Color(0xFF187A72)
        else -> Color(0xFF4EAA5D)
    }
    val cover = Brush.linearGradient(listOf(high, low),
        origin - Offset(radius * .28f, radius * .22f), origin + Offset(radius * .2f, radius * .21f))
    val stone = if (frost) Color(0xFF3F588B) else Color(0xFF264F49)
    fun vertex(i: Int, lower: Boolean): Offset {
        val theta = PI * i / 10
        val r = if (lower) .72f + .12f * cos(5 * theta).toFloat() else 1f
        val x = r * cos(theta).toFloat()
        val z = r * sin(theta).toFloat()
        val depth = 1f / (1 - z * .09f)
        val y = if (lower) .116f + .038f * (i % 3) else 0f
        return origin + Offset(x, y + .15f * z) * (radius * depth)
    }
    val facets = Array(10) { i ->
        val face = Path().apply {
            val a = vertex(i, false)
            moveTo(a.x, a.y)
            for (v in listOf(vertex(i, true), vertex(i + 1, true), vertex(i + 1, false))) lineTo(v.x, v.y)
            close()
        }
        val light = .04f * (i % 3) + .02f * i
        face to lerp(stone, high, light)
    }
    onDrawBehind {
        for ((path, tint) in facets) drawPath(path, tint)
        val top = origin - Offset(radius, .17f * radius)
        val disk = Size(radius * 2, radius * .34f)
        drawOval(low, top + Offset(0f, .05f * radius), disk)
        drawOval(cover, top, disk)
        for (sign in -1..1 step 2) {
            val edge = origin + Offset(radius * .83f * sign, -.04f * radius)
            if (frost) {
                drawCircle(high, radius * .1f, edge)
                drawCircle(Color.White, radius * .067f, edge + Offset(radius * .08f, 0f))
            } else {
                for (j in -1..1) {
                    drawLine(low, edge, edge + Offset(radius * .09f * j, -radius * (.12f + j * j * .045f)),
                        radius * .053f, StrokeCap.Round)
                }
                drawCircle(Color.White, radius * .065f, edge - Offset(0f, radius * .14f))
                drawCircle(Color(0xFFFFB736), radius * .034f, edge - Offset(0f, radius * .14f))
            }
        }
    }
}
