package app.sankalp.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.core.graphics.withRotation
import androidx.core.graphics.withSave
import androidx.core.graphics.withTranslation
import app.sankalp.weather.Sky
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin

internal enum class PandaTrick(val description: String, val millis: Int) {
    Wave("Waving hello", 1200),
    Peek("Playing peekaboo", 1550),
    Dance("Dancing", 1700),
    Bamboo("Munching bamboo", 1650),
    Kiss("Blowing kisses", 1300),
    Nap("Taking a nap", 1950),
    Hop("Jumping for joy", 1200),
    Juggle("Juggling oranges", 2200),
    Hug("Giving you a hug", 1700),
    Roll("Doing a cartwheel", 980)
}

private val taps = listOf(PandaTrick.Wave, PandaTrick.Peek, PandaTrick.Dance, PandaTrick.Bamboo,
    PandaTrick.Kiss, PandaTrick.Nap)
private val hints = listOf("Swipe to roll", "Hold for a hug", "Try a double tap")

private class Play(val trick: PandaTrick, val drag: Float = 0f, val hint: String? = null) {
    // A new gesture can replace an unfinished trick without inheriting its last frame.
    val progress = Animatable(0f)
}

@Composable
internal fun Panda(modifier: Modifier, sky: Sky? = null) {
    PlayfulPanda(modifier, sky, avatar = false, open = null)
}

@Composable
internal fun PandaAvatar(modifier: Modifier, open: (() -> Unit)?) {
    PlayfulPanda(modifier.clip(CircleShape).background(Color(0xFFFFE398)), null, avatar = true, open)
}

@Composable
private fun PlayfulPanda(modifier: Modifier, sky: Sky?, avatar: Boolean, open: (() -> Unit)?) {
    val painter = remember { PandaPainter() }
    val haptic = LocalHapticFeedback.current
    val motion = rememberCoroutineScope().coroutineContext[MotionDurationScale]
    val reduced = motion?.scaleFactor == 0f || !android.animation.ValueAnimator.areAnimatorsEnabled()
    var nextTap by remember { mutableIntStateOf(0) }
    var juggle by remember { mutableStateOf(false) }
    var play by remember { mutableStateOf<Play?>(null) }
    var pressed by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    val pressure = animateFloatAsState(if (pressed) 1f else 0f, tween(if (pressed) 90 else 240), label = "press")
    val idle = if (reduced || avatar) null else rememberInfiniteTransition(label = "panda").animateFloat(
        0f, 1f, infiniteRepeatable(tween(6200, easing = LinearEasing)), label = "breathing")
    val active = play
    LaunchedEffect(active, reduced) {
        if (active == null) return@LaunchedEffect
        if (reduced) {
            // A still expression and its description give feedback even with animations disabled.
            delay(1300)
        } else {
            active.progress.animateTo(1f, tween(active.trick.millis, easing = LinearEasing))
        }
        if (play === active) play = null
    }

    fun perform(trick: PandaTrick, hint: String? = null) {
        play = Play(trick, hint = hint)
    }
    val description = when {
        open != null -> "Open profile"
        avatar -> "Panda avatar"
        else -> "Play with panda"
    }
    val touch = Modifier.semantics {
        contentDescription = description
        active?.let { stateDescription = it.trick.description }
        customActions = listOf(
            CustomAccessibilityAction("Wave hello") { perform(PandaTrick.Wave); true },
            CustomAccessibilityAction("Play peekaboo") { perform(PandaTrick.Peek); true },
            CustomAccessibilityAction("Dance") { perform(PandaTrick.Dance); true },
            CustomAccessibilityAction("Jump") { perform(PandaTrick.Hop); true },
            CustomAccessibilityAction("Juggle oranges") { perform(PandaTrick.Juggle); true },
            CustomAccessibilityAction("Do a cartwheel") { perform(PandaTrick.Roll); true }
        )
    }.combinedClickable(
        interactionSource = null, indication = null, role = Role.Button,
        onClickLabel = if (open != null) "Open profile" else "Do a trick",
        onClick = open ?: {
            perform(taps[nextTap % taps.size], hints.getOrNull(nextTap))
            nextTap += 1
        },
        onLongClickLabel = "Give panda a hug",
        onLongClick = { perform(PandaTrick.Hug) },
        onDoubleClick = {
            perform(if (juggle) PandaTrick.Juggle else PandaTrick.Hop)
            juggle = !juggle
        }
    ).pointerInput(haptic) {
        // Only claim a drag after its direction is known. Leave vertical drags to the page.
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            pressed = true
            var horizontal = false
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val finger = event.changes.singleOrNull() ?: break
                    if (finger.id != down.id || finger.isConsumed) break
                    if (!finger.pressed) {
                        if (horizontal) {
                            finger.consume()
                            play = Play(PandaTrick.Roll, drag)
                            haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                        }
                        break
                    }
                    val delta = finger.position - down.position
                    if (!horizontal) {
                        if (delta.getDistance() < viewConfiguration.touchSlop) continue
                        if (abs(delta.x) < 1.2f * abs(delta.y)) break
                        horizontal = true
                    }
                    finger.consume()
                    drag = (delta.x * 2f / size.width.coerceAtLeast(1)).coerceIn(-1f, 1f)
                }
            } finally {
                pressed = false
                drag = 0f
            }
        }
    }

    Box(modifier.then(touch)) {
        // Read the continuous animation values only while drawing, on the panda's own layer.
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val t = when {
                active == null -> 1f
                reduced -> .45f
                else -> active.progress.value
            }
            val side = size.minDimension
            painter.draw(drawContext.canvas.nativeCanvas, center.x,
                center.y + if (avatar) side * .146f else 0f, if (avatar) side * 1.31f else side,
                idle?.value ?: 0f, t, active?.trick ?: PandaTrick.Wave, sky,
                if (reduced) 0f else pressure.value, if (reduced) 0f else drag,
                active?.drag ?: 0f, reduced)
        }
        if (!avatar && active?.hint != null) {
            BoxWithConstraints(Modifier.matchParentSize(), contentAlignment = Alignment.BottomCenter) {
                val fontScale = LocalDensity.current.fontScale
                if (maxWidth >= 134.dp * fontScale && maxHeight >= 108.dp * fontScale) {
                    Text(active.hint, style = small, color = Pine, maxLines = 1,
                        modifier = Modifier.padding(bottom = 3.dp).graphicsLayer {
                            alpha = if (reduced) 1f else envelope(active.progress.value, .15f, .10f)
                        }.background(Paper, CircleShape).padding(horizontal = 10.dp, vertical = 3.dp))
                }
            }
        }
    }
}

private fun smooth(value: Float): Float {
    val x = value.coerceIn(0f, 1f)
    return x * x * (3 - 2 * x)
}

private fun envelope(t: Float, enter: Float = .22f, exit: Float = .25f) =
    smooth(t / enter) * smooth((1 - t) / exit)

private fun wave(cycles: Float) = sin(cycles * (2 * PI)).toFloat()

/** Shared vector artwork for the live mascot and the frozen report card, in a 200-unit square. */
internal class PandaPainter {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val ink = 0xff182732.toInt()
    private val blush = 0xffff9b8c.toInt()
    private val honey = 0xffffb52e.toInt()
    private val leaf = 0xff148a64.toInt()

    // Every frame reuses this painter's shaders, paths and paint.
    private fun light(x: Float, y: Float, radius: Float, a: Long, b: Long, c: Long) =
        RadialGradient(x, y, radius, intArrayOf(a.toInt(), b.toInt(), c.toInt()),
            floatArrayOf(0f, .72f, 1f), Shader.TileMode.CLAMP)
    private val coat = light(85f, 50f, 85f, 0xfffffff8, 0xfffff7e7, 0xffebceb5)
    private val belly = light(89f, 151f, 38f, 0xfffffcf0, 0xfffbead2, 0xffd9bda7)
    private val charcoal = light(-.36f, -.55f, 1.75f, 0xff48555c, 0xff23313d, 0xff14202b)
    private val pad = light(-.35f, -.4f, 1.55f, 0xffffc9aa, 0xffed8c7e, 0xffb85c59)
    private val cheek = light(0f, 0f, 1f, 0xffff9081, 0xafffa28b, 0x00ffa28b)
    private val coin = light(-.36f, -.45f, 1.5f, 0xfffff49d, 0xffffc039, 0xffee7a1b)
    private val shadow = light(0f, 0f, 1f, 0x57234b3c, 0x33234b3c, 0x00234b3c)
    private val face = Path().apply {
        moveTo(100f, 24f)
        cubicTo(142f, 24f, 167f, 53f, 169f, 84f)
        cubicTo(172f, 116f, 140f, 132f, 100f, 132f)
        cubicTo(60f, 132f, 28f, 116f, 31f, 84f)
        cubicTo(33f, 53f, 58f, 24f, 100f, 24f)
        close()
    }
    private val heart = Path().apply {
        moveTo(0f, 10f)
        cubicTo(-22f, -2f, -8f, -16f, 0f, -7f)
        cubicTo(8f, -16f, 22f, -2f, 0f, 10f)
        close()
    }

    private fun solid(color: Int) {
        paint.shader = null
        paint.color = color
    }

    private fun Canvas.oval(x: Float, y: Float, rx: Float, ry: Float, color: Int) {
        solid(color)
        drawOval(x - rx, y - ry, x + rx, y + ry, paint)
    }

    private fun Canvas.shaded(x: Float, y: Float, rx: Float, ry: Float, shader: Shader = charcoal) {
        withTranslation(x, y) {
            scale(rx, ry)
            paint.color = -1
            paint.shader = shader
            drawCircle(0f, 0f, 1f, paint)
        }
    }

    private fun Canvas.line(x: Float, y: Float, u: Float, v: Float, endX: Float, endY: Float,
                            width: Float, color: Int = ink) {
        path.rewind()
        path.moveTo(x, y)
        path.quadTo(u, v, endX, endY)
        solid(color)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        drawPath(path, paint)
        paint.style = Paint.Style.FILL
    }

    fun draw(c: Canvas, cx: Float, cy: Float, size: Float, phase: Float = 0f, t: Float = 1f,
             trick: PandaTrick = PandaTrick.Wave, sky: Sky? = null, press: Float = 0f,
             drag: Float = 0f, release: Float = 0f, reduced: Boolean = false) = c.withSave {
        translate(cx, cy)
        scale(size / 200f, size / 200f)
        translate(-100f, -100f)
        val beat = envelope(t)
        val bounce = wave(t * 2.5f) * beat
        val breath = wave(phase * 2f)
        val dance = if (trick == PandaTrick.Dance) bounce else 0f
        val peek = if (trick == PandaTrick.Peek) envelope(t, .23f, .38f) else 0f
        val nap = if (trick == PandaTrick.Nap) beat else 0f
        val roll = if (trick == PandaTrick.Roll && !reduced) smooth(t) else 0f
        val lean = drag + release * (1f - smooth(t * 4f))
        val hop = if (trick == PandaTrick.Hop && !reduced)
            abs(wave(t - .09f)) * envelope(t, .2f, .15f) else 0f
        val lift = if (reduced) 0f else 16 * hop + 4 * abs(dance) + 4 * beat
        val squash = .065f * press + .065f * hop + .05f * nap
        val shrink = if (trick == PandaTrick.Roll) 1 - .14f * beat else 1f
        shaded(100f, 183f, 78f - lift, 12f - lift * .2f, shadow)
        withSave {
            translate(8 * lean + 6 * dance, -lift)
            scale(shrink, shrink, 100f, 101f)
            rotate(360 * roll * if (release < 0) -1 else 1, 100f, 101f)
            scale(1 + squash * .66f, 1 - squash, 100f, 184f)
            rotate(9 * lean + 6 * dance + 4 * nap, 100f, 138f)
            shaded(100f, 141f, 56f, 46f)
            paint.shader = belly
            drawOval(60f, 120f, 140f, 183f, paint)
            oval(100f, 127f, 51f, 16f, 0xff126252.toInt())
            oval(100f, 122f, 52f, 16f, 0xff23977a.toInt())
            for (side in -1..1 step 2) {
                foot(side, hop, dance)
            }
            withSave {
                translate(2f * lean, 1.6f * breath + 6 * nap + 4 * peek)
                val tilt = when (trick) {
                    PandaTrick.Wave -> -7 * beat + 2 * bounce
                    PandaTrick.Peek -> -9 * wave(t) * beat
                    PandaTrick.Dance -> -13 * dance
                    PandaTrick.Bamboo -> 5 * bounce
                    PandaTrick.Nap -> 13 * nap
                    else -> 3 * bounce
                }
                rotate(tilt + 1.7f * breath + 5 * lean, 100f, 91f)
                head(phase, t, trick, beat, lean, sky)
            }
            shaded(100f, 142f, 11.5f, 11.5f, coin)
            line(95f, 142f, 97f, 144f, 99f, 146f, 2.6f, 0xff9f5015.toInt())
            line(99f, 146f, 103f, 142f, 105f, 139f, 2.6f, 0xff9f5015.toInt())
            if (trick == PandaTrick.Bamboo && beat > 0f) bamboo(beat, bounce)
            for (side in -1..1 step 2) arm(side, t, trick, beat, bounce)
            if (trick == PandaTrick.Hug && beat > 0) heart(100f, 140f, 1.6f * beat + .15f * bounce)
        }
        if (beat > 0f) accents(trick, t, beat)
    }

    private fun Canvas.foot(side: Int, hop: Float, dance: Float) {
        withTranslation(100f + side * (41f + 7 * hop), 166f - 7 * hop - 6 * side * dance) {
            rotate(side * (23f + 16 * hop) + 11 * dance)
            shaded(0f, 0f, 21f, 24f)
            shaded(0f, 5f, 10f, 8f, pad)
            for (i in -1..1) shaded(i * 8f, -8f + i * i * 2f, 3.2f, 4f, pad)
        }
    }

    private fun Canvas.arm(side: Int, t: Float, trick: PandaTrick, beat: Float, bounce: Float) {
        val shoulder = 100f + side * 47f
        var x = 55f
        var y = 141f
        when (trick) {
            PandaTrick.Wave -> if (side == 1) {
                x += 20 * beat + 9 * bounce
                y -= 58 * beat
            }
            PandaTrick.Peek -> {
                val hide = envelope(t, .23f, .38f)
                x -= 26 * hide
                y -= 58 * hide
            }
            PandaTrick.Dance -> {
                x += 20 * beat
                y -= 28 * beat + 24 * side * bounce
            }
            PandaTrick.Bamboo -> {
                x -= 32 * beat + side * 10 * beat
                y -= (9 - 6 * side) * beat + bounce * 3
            }
            PandaTrick.Kiss -> if (side == -1) {
                val blow = smooth((t - .36f) * 3.5f)
                x += (57 * blow - 41) * beat
                y -= (32 - 11 * blow) * beat
            }
            PandaTrick.Nap -> if (side == 1) {
                x -= 15 * beat
                y -= 23 * beat
            }
            PandaTrick.Hop, PandaTrick.Roll -> {
                x += 17 * beat
                y -= 51 * beat
            }
            PandaTrick.Juggle -> {
                x += 17 * beat
                y -= 30 * beat + 9 * side * bounce
            }
            PandaTrick.Hug -> {
                x -= 38 * beat
                y -= 1 * beat + 2 * bounce
            }
        }
        val dx = 100f + side * x - shoulder
        val dy = y - 124f
        val length = hypot(dx, dy)
        withTranslation(shoulder, 124f) {
            rotate(atan2(dy, dx) * 180f / PI.toFloat())
            shaded(length * .5f, 0f, length * .5f + 14f, 15f)
            if (trick == PandaTrick.Wave && side == 1 && beat > 0f) {
                shaded(length, 0f, 6f * beat, 7f * beat, pad)
                for (i in -1..1) shaded(length + 9f - i * i, i * 5f, 2.3f * beat, 2f * beat, pad)
            }
        }
    }

    private fun Canvas.head(phase: Float, t: Float, trick: PandaTrick, beat: Float, lean: Float, sky: Sky?) {
        for (side in -1..1 step 2) {
            val x = 100f + 49f * side
            shaded(x, 44f, 23.5f, 23f)
            oval(x, 45f, 14f, 13f, 0xff16202a.toInt())
            oval(x, 46f, 12f, 11f, 0xff836469.toInt())
        }
        solid(ink)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5.5f
        drawPath(face, paint)
        paint.style = Paint.Style.FILL
        paint.shader = coat
        drawPath(face, paint)
        // Slightly uneven intervals keep the two blinks from feeling mechanical.
        val blink = maxOf(0f, 1f - abs(phase - .29f) * 64f, 1f - abs(phase - .87f) * 75f)
        val happy = when (trick) {
            PandaTrick.Hug, PandaTrick.Kiss, PandaTrick.Hop, PandaTrick.Dance, PandaTrick.Nap -> beat
            else -> 0f
        }
        for (side in -1..1 step 2) {
            val x = 100f + side * 29
            withRotation(-side * 34f, x, 80f) { shaded(x, 80f, 18f, 23f) }
            val closed = maxOf(blink, happy, if (trick == PandaTrick.Wave && side == 1) beat else 0f)
            val eyeX = x - side * 2 + 3 * lean
            if (closed < .65f) withSave {
                scale(1f, 1f - smooth(closed / .68f), eyeX, 81f)
                oval(eyeX, 81f, 10.7f, 12.6f, 0xff0e1720.toInt())
                oval(eyeX, 85f, 8.5f, 7f, 0xff805344.toInt())
                oval(eyeX, 80f, 9f, 10f, 0xff10161d.toInt())
                oval(eyeX - 3.4f, 76.8f, 4.1f, 4.1f, -1)
                oval(eyeX + 4.5f, 84f, 1.8f, 1.8f, -1)
            }
            if (closed >= .65f) {
                val curve = if (trick == PandaTrick.Nap && beat > .3f) 9f else -12f
                line(x - 8, 83f, x, 83f + curve * closed, x + 8, 83f, 3.6f * closed, -1)
            }
            val cheekX = 100f + side * 46
            shaded(cheekX, 99f, 14f, 8.5f, cheek)
            oval(cheekX - 3f, 97f, 1.5f, 1.2f, 0xaafff6df.toInt())
            oval(cheekX + 1f, 96f, 1f, .9f, 0xaafff6df.toInt())
        }
        shaded(100f, 93f, 7f, 5.3f)
        oval(98f, 91.5f, 2.4f, 1.2f, 0x8afffff6.toInt())
        val smile = when (trick) {
            PandaTrick.Nap, PandaTrick.Kiss -> 0f
            PandaTrick.Bamboo -> beat * (.55f + .45f * wave(t * 4))
            else -> beat
        }
        if (trick == PandaTrick.Kiss && beat > .55f) {
            oval(100f, 105f, 4.8f, 5f, ink)
            oval(100f, 106.5f, 2.6f, 2.3f, blush)
        } else {
            if (smile > .1f) {
                oval(100f, 105f + 3 * smile, 8.3f * smile, 8f * smile, ink)
                oval(100f, 105f + 7 * smile, 5.3f * smile, 3f * smile, blush)
            }
            line(89f, 102f, 94f, 110f, 100f, 101f, 3f)
            line(100f, 101f, 106f, 110f, 111f, 102f, 3f)
        }
        when (sky) {
            Sky.Rain, Sky.Drizzle, Sky.Storm, Sky.Ice, Sky.Hail -> {
                shaded(100f, 29f, 36f, 19f, coin)
                oval(100f, 37f, 49f, 7f, 0xffdc711b.toInt())
                oval(100f, 34f, 49f, 6f, 0xffffd95d.toInt())
                oval(84f, 21f, 7f, 3f, 0xfffff6c3.toInt())
            }
            Sky.Snow -> {
                oval(100f, 29f, 37f, 20f, 0xffcf4545.toInt())
                oval(100f, 38f, 43f, 8f, 0xfffc7164.toInt())
                oval(100f, 13f, 9f, 9f, 0xfffffae9.toInt())
            }
            else -> withRotation(5 * wave(phase * 2) + 9 * lean, 100f, 28f) {
                sprout(100f, 29f, 1f)
            }
        }
    }

    private fun Canvas.sprout(x: Float, y: Float, amount: Float) = withTranslation(x, y) {
        scale(amount, amount)
        for (side in -1..1 step 2) withSave {
            scale(side.toFloat(), if (side == 1) 1f else .72f)
            path.rewind()
            path.moveTo(0f, 0f)
            path.quadTo(1f, -21f, 26f, -19f)
            path.quadTo(24f, 2f, 0f, 0f)
            solid(if (side == 1) 0xff71b941.toInt() else leaf)
            drawPath(path, paint)
            line(0f, 0f, 6f, -7f, 17f, -12f, 1.8f, 0x6644732a)
        }
    }

    private fun Canvas.bamboo(beat: Float, bounce: Float) = withTranslation(99f, 106f + bounce * 3) {
        scale(beat, beat)
        rotate(-29f)
        line(0f, 0f, 0f, 25f, 0f, 52f, 10f, leaf)
        line(-2f, 0f, -2f, 25f, -2f, 52f, 4f, 0xff9aca4f.toInt())
        for (i in 1..3) line(-4f, 15f * i, 0f, 15f * i + 1, 4f, 15f * i, 2f, 0xff467a39.toInt())
        withRotation(64f, 2f, 35f) { sprout(2f, 35f, .75f) }
    }

    private fun Canvas.heart(x: Float, y: Float, amount: Float) = withTranslation(x, y) {
        scale(amount, amount)
        solid(0xffed5266.toInt())
        drawPath(heart, paint)
        oval(-6f, -5.5f, 2f, 1.6f, 0xffffb9a7.toInt())
    }

    private fun Canvas.accents(trick: PandaTrick, t: Float, beat: Float) {
        if (trick == PandaTrick.Juggle) {
            for (i in 0..2) {
                val progress = (t * 2.5f + i / 3f) % 1f
                val x = 100f + 74f * wave(progress)
                val y = 52f - 40f * wave(progress * 2 + .25f)
                shaded(x, y, 10f * beat, 10f * beat, coin)
                sprout(x, y - 8 * beat, .32f * beat)
            }
            return
        }
        for (side in -1..1 step 2) {
            val x = 100f + side * (81f + 4f * wave(t))
            val y = 64f - 40f * t + side * 7f
            when (trick) {
                PandaTrick.Hug, PandaTrick.Kiss -> heart(x, y, beat)
                PandaTrick.Dance -> withTranslation(x, y) {
                    scale(beat, beat)
                    rotate(12f + 16f * wave(t * 2))
                    oval(-4f, 5f, 5.5f, 4f, ink)
                    line(0f, 5f, 0f, -3f, 0f, -11f, 3f)
                    line(0f, -11f, 4f, -9f, 7f, -6f, 3f)
                }
                PandaTrick.Nap -> if (side == -1) withTranslation(x, y) {
                    scale(beat, beat)
                    line(-6f, -8f, 0f, -8f, 6f, -8f, 3f)
                    line(6f, -8f, 0f, 0f, -6f, 8f, 3f)
                    line(-6f, 8f, 0f, 8f, 6f, 8f, 3f)
                }
                else -> withTranslation(x, y) {
                    rotate(50 * t)
                    scale(beat, beat)
                    oval(0f, 0f, 3f, 11f, honey)
                    oval(0f, 0f, 10f, 3f, honey)
                    oval(0f, 0f, 2f, 2f, -1)
                }
            }
        }
    }
}
