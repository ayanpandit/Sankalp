package app.sankalp.ui

import androidx.compose.animation.animateColorAsState
import androidx.annotation.DrawableRes
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sankalp.R

val Ink = Color(0xFF1B3431)
val Pine = Color(0xFF14624F)
val Mint = Color(0xFFDDF3E5)
val Paper = Color(0xFFF5F8F4)
val Soft = Color(0xFF606F6B)
val Line = Color(0xFFD1DED6)
val Outline = BorderStroke(1.dp, Line)
val Orange = Color(0xFFB54B23)
val Lilac = Color(0xFFEDE9FD)
val Peach = Color(0xFFFFEBD7)
val Corners = RoundedCornerShape(22.dp)

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val Nunito = FontFamily(listOf(500, 700, 800, 900).map {
    Font(R.font.nunito, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
})

val title = TextStyle(fontFamily = Nunito, fontSize = 32.sp, lineHeight = 36.sp,
    fontWeight = FontWeight.Black, letterSpacing = (-1).sp)
val heading = title.copy(fontSize = 22.sp, lineHeight = 27.sp, letterSpacing = (-0.4).sp)
val body = TextStyle(fontFamily = Nunito, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
val strong = body.copy(fontWeight = FontWeight.ExtraBold)
val small = body.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold)

@Composable
fun SankalpTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Pine, onPrimary = Color.White, primaryContainer = Mint, onPrimaryContainer = Ink,
            surface = Paper, background = Paper, onSurface = Ink, onBackground = Ink,
            onSurfaceVariant = Soft, outline = Soft, error = Orange
        ),
        typography = Typography(bodyLarge = body, bodyMedium = body, labelLarge = strong),
        content = content
    )
}

@Composable
fun Primary(
    text: String, enabled: Boolean = true, mark: Mark? = null, color: Color = Pine, onClick: () -> Unit
) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled,
        colors = ButtonDefaults.buttonColors(containerColor = color), shape = RoundedCornerShape(18.dp)) {
        Text(text, style = strong, textAlign = TextAlign.Center)
        if (mark != null) {
            Spacer(Modifier.width(12.dp))
            Symbol(mark, size = 20.dp)
        }
    }
}

@Composable
fun Choice(text: String, selected: Boolean, onClick: () -> Unit) {
    val tint by animateColorAsState(if (selected) Pine else Color.White, label = "selection")
    Surface(onClick, color = tint, shape = CircleShape,
        border = BorderStroke(1.dp, if (selected) Pine else Line)) {
        Text(text, Modifier.padding(horizontal = 15.dp, vertical = 10.dp), style = small,
            color = if (selected) Color.White else Ink)
    }
}

@Composable
fun Panel(
    modifier: Modifier = Modifier, color: Color = Color.White,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier.fillMaxWidth().clip(Corners).background(color).border(Outline, Corners).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
}

@Composable
fun Toggle(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = strong)
        Switch(checked, change)
    }
}

@Composable
fun Confirm(
    title: String, message: String, action: String,
    dismiss: () -> Unit, confirm: () -> Unit
) {
    AlertDialog(onDismissRequest = dismiss, title = { Text(title, style = heading) },
        text = { Text(message, style = body) },
        confirmButton = { TextButton(onClick = confirm) { Text(action, color = Orange) } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}

@Composable
fun RoundButton(icon: Mark, label: String, tint: Color = Ink, action: () -> Unit) {
    IconButton(action, Modifier.size(48.dp).clip(CircleShape).background(Color.White).border(Outline, CircleShape)) {
        Symbol(icon, tint, label = label)
    }
}

@Composable
fun IllustratedCard(
    @DrawableRes art: Int, shade: Color = Mint, content: @Composable ColumnScope.() -> Unit
) {
    Box(Modifier.fillMaxWidth().clip(Corners).background(shade).border(1.dp, Ink.copy(.15f), Corners),
        contentAlignment = Alignment.CenterStart) {
        Artwork(art, Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
            0f to shade, .42f to shade.copy(.91f), .85f to Color.Transparent)),
            contentAlignment = Alignment.CenterEnd) {
            Panda(Modifier.fillMaxWidth(.45f).fillMaxHeight().padding(5.dp))
        }
        Spacer(Modifier.fillMaxWidth().aspectRatio(2.45f))
        Column(Modifier.fillMaxWidth(.55f).padding(start = 16.dp, top = 14.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
    }
}
