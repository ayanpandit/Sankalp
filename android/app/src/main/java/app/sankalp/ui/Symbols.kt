package app.sankalp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class Mark(val path: String) {
    Shield("M12 3L21 7V11Q21 18 12 22Q3 18 3 11V7Z M8 12L11 15L16 9"),
    Info("M3 12A9 9 0 1 1 21 12A9 9 0 1 1 3 12 M12 11V16 M12 8V8.1"),
    Plan("M8 5H6Q4 5 4 7V19Q4 21 6 21H18Q20 21 20 19V7Q20 5 18 5H16 M10 3H14Q16 3 16 5Q16 7 14 7H10Q8 7 8 5Q8 3 10 3Z M8 14L11 17L16 11"),
    Notes("M6 3H18Q20 3 20 5V15L14 21H6Q4 21 4 19V5Q4 3 6 3Z M14 21V17Q14 15 16 15H20 M8 8H16 M8 12H13"),
    Moon("M20.8 14A9 9 0 1 1 10 3.2A8 8 0 0 0 20.8 14Z M17 3V8 M14.5 5.5H19.5"),
    Settings("M3 6H8 M14 6H21 M3 18H11 M17 18H21 M8 6A3 3 0 1 1 14 6A3 3 0 1 1 8 6 M11 18A3 3 0 1 1 17 18A3 3 0 1 1 11 18"),
    Plus("M12 5V19 M5 12H19"),
    Clock("M3 12A9 9 0 1 1 21 12A9 9 0 1 1 3 12 M12 7V12L15 14"),
    Bell("M5.5 10C5.5 1 18.5 1 18.5 10Q18.5 14 21 16Q21.5 18 19 18H5Q2.5 18 3 16Q5.5 14 5.5 10 M10 21Q12 22.5 14 21 M12 2V3"),
    Back("M20 12H4 M11 5L4 12L11 19"),
    Next("M9 6L15 12L9 18"),
    Arrow("M4 12H20 M13 5L20 12L13 19"),
    Down("M6 9L12 15L18 9"),
    Play("M7 5Q7 3 9 4L20 11Q21 12 20 13L9 20Q7 21 7 19Z"),
    Pause("M7 5H9V19H7Z M15 5H17V19H15Z"),
    Tick("M5 12L10 17L19 7"),
    Delete("M3 6H21 M9 6V3H15V6 M6 6L7 21H17L18 6 M10 10V17 M14 10V17"),
    Copy("M8 8H20V21H8Z M4 16V3H15"),
    Sync("M4 10A8 8 0 0 1 19 8L20 10 M20 5V10H15 M20 14A8 8 0 0 1 5 16L4 14 M4 19V14H9"),
    Chart("M4 4V20H21 M9 15V11 M14 15V5 M19 15V8"),
    Search("M3 10A7 7 0 1 1 17 10A7 7 0 1 1 3 10 M15 15L21 21")
}

@Composable
fun Symbol(
    mark: Mark, color: Color = LocalContentColor.current, size: Dp = 22.dp, label: String? = null
) {
    val path = remember(mark) { PathParser().parsePathString(mark.path).toPath() }
    Canvas(Modifier.size(size).semantics { if (label != null) contentDescription = label }) {
        scale(this.size.width / 24, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(path, color, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (mark == Mark.Play || mark == Mark.Pause) drawPath(path, color)
        }
    }
}
