package app.sankalp.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.graphics.withSave
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import app.sankalp.weather.Sky
import kotlin.math.PI
import kotlin.math.sin

@Composable
internal fun Panda(modifier: Modifier, sky: Sky? = null) {
    var taps by remember { mutableIntStateOf(0) }
    val reaction = remember { Animatable(1f) }
    val panda = remember { PandaPainter() }
    val idle = rememberInfiniteTransition(label = "panda").animateFloat(
        0f, 1f, infiniteRepeatable(tween(4600, easing = LinearEasing)), label = "blink")
    LaunchedEffect(taps) {
        if (taps != 0) {
            reaction.snapTo(0f)
            reaction.animateTo(1f, tween(1050, easing = LinearEasing))
        }
    }
    Box(modifier.semantics { contentDescription = "Play with panda" }
        .clickable(interactionSource = null, indication = null) { taps++ }) {
        Box(Modifier.fillMaxSize().drawBehind {
            panda.draw(drawContext.canvas.nativeCanvas, center.x, center.y, size.minDimension,
                idle.value, reaction.value, taps % 3, sky)
        })
    }
}

/** Shared vector artwork for the interactive mascot and the frozen report card. */
internal class PandaPainter {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val path = Path()
    private val charcoal = 0xff233238.toInt()
    private val fur = 0xfffff9e9.toInt()
    private val light = 0xff46595a.toInt()
    private val blush = 0xffff9b87.toInt()
    private val leaf = 0xff198765.toInt()
    private val gold = 0xffffb934.toInt()

    fun draw(c: Canvas, cx: Float, cy: Float, size: Float, phase: Float = 0f, t: Float = 1f, trick: Int = 0, sky: Sky? = null) {
        val breath = sin(phase * 4 * PI).toFloat()
        val lift = sin(t * PI).toFloat()
        val wave = sin(t * 6 * PI).toFloat() * lift
        fun oval(x: Float, y: Float, w: Float, h: Float, color: Int, angle: Float = 0f) {
            c.withSave {
                if (angle != 0f) rotate(angle, x, y)
                paint.color = color
                drawOval(x - w, y - h, x + w, y + h, paint)
            }
        }
        fun stroke(x: Float, y: Float, u: Float, v: Float, w: Float, h: Float, width: Float = 3f) {
            path.rewind()
            path.moveTo(x, y)
            path.quadTo(u, v, w, h)
            paint.color = charcoal
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = width
            c.drawPath(path, paint)
            paint.style = Paint.Style.FILL
        }
        c.save()
        c.translate(cx, cy)
        c.scale(size / 200f, size / 200f)
        c.translate(-100f, -100f)
        oval(100f, 184f, 65f - 15f * lift, 10f, 0x36204737)
        c.translate(0f, -lift * if (trick == 1) 18f else 7f)
        c.rotate(if (trick == 2) wave * 13 else -lift * 5, 100f, 160f)
        oval(100f, 139f, 53f, 48f, charcoal)
        oval(100f, 149f, 39f, 33f, fur)
        for (side in -1..1 step 2) {
            val x = 100f + side * 42
            oval(x, 166f, 21f, 24f, charcoal, side * 23f)
            oval(x, 171f, 10f, 8f, 0xffbd8573.toInt())
            for (i in -1..1) oval(x + i * 8, 159f + i * i * 2, 3f, 3.5f, blush)
            val reach = if (side == 1 || trick == 1) 115 * lift + 31 * wave else 12 * lift
            c.withRotation(side * reach, x, 118f) {
                oval(x + side * 9, 130f, 16f, 26f, charcoal, -side * 22f)
                oval(x + side * 16, 143f, 6f, 5f, light)
            }
        }
        c.save()
        c.translate(0f, 1.9f * breath)
        c.rotate(2 * breath + wave * 6, 100f, 90f)
        for (side in -1..1 step 2) {
            oval(100f + side * 49, 46f, 23f, 22f, charcoal)
            oval(100f + side * 49, 46f, 14f, 13f, light)
        }
        oval(100f, 80f, 69f, 57f, charcoal)
        oval(100f, 80f, 65f, 53f, 0xffeddcc0.toInt())
        oval(100f, 77f, 64f, 50f, fur)
        for (side in -1..1 step 2) {
            val x = 100f + side * 29
            oval(x, 80f, 18f, 23f, charcoal, -side * 36f)
            if (phase in .45f.. .49f || (lift > .38f && (trick != 0 || side == 1))) {
                paint.color = -1
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3.5f
                c.drawArc(x - 8, 77f, x + 8, 90f, 195f, 150f, false, paint)
                paint.style = Paint.Style.FILL
            } else {
                oval(x - side * 2, 80f, 10f, 12f, 0xff10181a.toInt())
                oval(x - side * 2 - 3, 76f, 4.4f, 4.4f, -1)
                oval(x - side * 2 + 4, 84f, 2f, 2f, -1)
            }
            oval(100f + side * 45, 100f, 10f, 6f, blush)
        }
        oval(100f, 94f, 7f, 5f, charcoal)
        if (lift > .35f) {
            oval(100f, 107f, 10f, 9f, charcoal)
            oval(100f, 111f, 6f, 4f, blush)
        } else {
            stroke(89f, 103f, 94f, 111f, 100f, 101f)
            stroke(100f, 101f, 106f, 111f, 111f, 103f)
        }
        when (sky) {
            Sky.Rain, Sky.Drizzle, Sky.Storm, Sky.Ice, Sky.Hail -> {
                oval(99f, 28f, 35f, 18f, 0xffff9f23.toInt())
                oval(99f, 24f, 32f, 13f, gold)
                oval(100f, 37f, 49f, 7f, 0xffe67a20.toInt())
                oval(100f, 34f, 49f, 6f, 0xffffd95d.toInt())
                oval(84f, 21f, 7f, 3f, fur, -20f)
            }
            Sky.Snow -> {
                oval(100f, 28f, 37f, 20f, 0xffd85150.toInt())
                oval(100f, 37f, 43f, 8f, 0xfffc7164.toInt())
                oval(100f, 10f, 9f, 9f, fur)
            }
            else -> {
                oval(90f, 24f, 13f, 6f, leaf, 27f)
                oval(111f, 19f, 15f, 7f, 0xff61b643.toInt(), -34f)
                oval(100f, 27f, 4f, 4f, leaf)
            }
        }
        c.restore()
        oval(100f, 141f, 12f, 11f, gold)
        stroke(94f, 141f, 100f, 149f, 107f, 137f, 2.6f)
        c.restore()
        if (lift > .01f) c.withTranslation(cx, cy) {
            scale(size / 200f, size / 200f)
            for (i in 0..4) {
                c.withTranslation((i - 2) * 43f, -35f - 47f * t + (i - 2) * (i - 2) * 6) {
                    scale(lift, lift)
                    path.rewind()
                    path.moveTo(0f, 9f)
                    path.cubicTo(-23f, -4f, -7f, -17f, 0f, -7f)
                    path.cubicTo(7f, -17f, 23f, -4f, 0f, 9f)
                    paint.color = if (i % 2 == 0) 0xffef6175.toInt() else gold
                    drawPath(path, paint)
                }
            }
        }
    }
}
