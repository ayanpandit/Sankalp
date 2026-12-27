package app.sankalp.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val things = listOf(
    "Waffle", "Mango", "Pebble", "Mochi", "Taco", "Cocoa", "Pickle", "Tofu",
    "Biscuit", "Toast", "Muffin", "Bagel", "Chai", "Noodle", "Kiwi", "Cookie",
    "Jelly", "Pumpkin", "Boba", "Peanut", "Pancake", "Sushi", "Chutney", "Dosa"
)

private enum class Animal(val sky: Color, val coat: Color, val ear: Color) {
    Capybara(Color(0xFFACECFF), Color(0xFFFFAD4D), Color(0xFFC57440)),
    Otter(Color(0xFFAFEBD9), Color(0xFFB87851), Color(0xFF865338)),
    Bunny(Color(0xFFE1D4FF), Color(0xFFFFFAE9), Color(0xFFFFACAD)),
    Panda(Color(0xFFFFE398), Color(0xFFFFFAE9), Color(0xFF483638)),
    Tiger(Color(0xFFFFD3D0), Color(0xFFFFA24B), Color(0xFFFFD080))
}

fun randomName(): String = "${things.random()}_${Animal.entries.random().name}"

private val ink = Color(0xFF4F2A19)
private val cream = Color(0xFFFFEAC4)
private val outline = Stroke(3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
private val smile = Stroke(2.8f, cap = StrokeCap.Round)

@Composable
fun ProfileButton(name: String, open: () -> Unit) {
    Box {
        Avatar(name, Modifier.clip(CircleShape), open)
        Box(Modifier.align(Alignment.BottomEnd).size(18.dp).background(Pine, CircleShape),
            contentAlignment = Alignment.Center) {
            Symbol(Mark.Settings, Color.White, 12.dp)
        }
    }
}

@Composable
fun Avatar(name: String, modifier: Modifier = Modifier, open: (() -> Unit)? = null) {
    val suffix = name.substringAfterLast('_')
    val animal = Animal.entries.firstOrNull { it.name == suffix } ?: Animal.Capybara
    val bounce = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Canvas(modifier.size(48.dp).semantics {
        contentDescription = if (open != null) "Open profile" else "${animal.name} avatar"
    }.clickable {
        if (open != null) open() else scope.launch {
            bounce.snapTo(1f)
            bounce.animateTo(0f, tween(640))
        }
    }.graphicsLayer {
        rotationZ = kotlin.math.sin(bounce.value * 11f) * 15f * bounce.value
        scaleX = 1f + bounce.value * .15f
        scaleY = scaleX
    }) {
        val unit = size.minDimension / 100f
        drawCircle(animal.sky)
        withTransform({
            translate(center.x - 50 * unit, center.y - 50 * unit)
            scale(unit, unit, Offset.Zero)
        }) {
            ears(animal)
            translate(top = if (animal == Animal.Bunny) 7f else 0f) {
                head(animal)
                expression(animal)
            }
        }
    }
}

private fun DrawScope.ears(animal: Animal) {
    for (side in listOf(-1, 1)) {
        if (animal == Animal.Bunny) {
            val center = Offset(50f + 16 * side, 28f)
            rotate(side * 14f, center) {
                val topLeft = center - Offset(10f, 21f)
                drawOval(animal.coat, topLeft, Size(20f, 42f))
                drawOval(ink, topLeft, Size(20f, 42f), style = outline)
                drawOval(animal.ear, center - Offset(5f, 14f), Size(10f, 30f))
            }
        } else {
            val center = Offset(50f + 25 * side, 32f)
            val radius = if (animal == Animal.Panda || animal == Animal.Tiger) 13f else 10f
            drawCircle(if (animal == Animal.Panda) animal.ear else animal.coat, radius, center)
            drawCircle(ink, radius, center, style = outline)
            drawCircle(animal.ear, radius - 4, center)
        }
    }
}

private fun DrawScope.head(animal: Animal) {
    val face = Path().apply {
        moveTo(12f, 59f)
        cubicTo(12f, 40f, 27f, 25f, 46f, 25f)
        if (animal == Animal.Capybara) {
            cubicTo(41f, 17f, 50f, 18f, 54f, 24f)
            cubicTo(53f, 17f, 61f, 20f, 61f, 26f)
        }
        cubicTo(77f, 29f, 88f, 44f, 88f, 60f)
        cubicTo(88f, 80f, 70f, 86f, 50f, 86f)
        cubicTo(30f, 86f, 12f, 80f, 12f, 59f)
        close()
    }
    drawPath(face, animal.coat)
    drawPath(face, ink, style = outline)
    if (animal == Animal.Tiger) {
        for (i in -1..1) {
            val x = 50f + i * 10
            drawLine(ink, Offset(x, 28f), Offset(x - i, if (i == 0) 40f else 35f), 5f, StrokeCap.Round)
        }
    }
}

private fun DrawScope.expression(animal: Animal) {
    when (animal) {
        Animal.Capybara -> drawCircle(animal.ear, 14f, Offset(50f, 61f))
        Animal.Otter, Animal.Tiger -> drawOval(cream, Offset(31f, 52f), Size(38f, 25f))
        else -> Unit
    }
    for (side in listOf(-1, 1)) {
        val x = 50f + 17 * side
        when (animal) {
            Animal.Capybara, Animal.Tiger -> drawPath(Path().apply {
                moveTo(x - 4f, 52f)
                cubicTo(x - 3f, 48f, x + 3f, 48f, x + 4f, 52f)
            }, ink, style = outline)
            Animal.Panda -> {
                val center = Offset(x, 52f)
                rotate(side * -30f, center) {
                    drawOval(animal.ear, center - Offset(9f, 12f), Size(18f, 24f))
                }
                drawCircle(Color.White, 2.6f, center - Offset(1f, 2f))
            }
            else -> drawOval(ink, Offset(x - 3.3f, 46f), Size(6.6f, 9f))
        }
        val cheek = Offset(50f + side * 25, 63f)
        drawOval(Color(0xFFFF907F), cheek - Offset(7f, 5f), Size(14f, 10f))
        for (shift in listOf(-2, 2)) {
            drawLine(
                Color(0xFFE46C58), cheek + Offset(shift - 1f, 1.5f),
                cheek + Offset(shift + 1f, -1.5f), 1.7f, StrokeCap.Round
            )
        }
    }
    drawOval(ink, Offset(45.5f, 54f), Size(9f, 6f))
    drawLine(ink, Offset(50f, 58f), Offset(50f, 64f), 2.8f)
    drawPath(Path().apply {
        moveTo(42f, 63f)
        cubicTo(43f, 68f, 48f, 68f, 50f, 64f)
        cubicTo(52f, 68f, 57f, 68f, 58f, 63f)
    }, ink, style = smile)
}
