package app.sankalp.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun Header(label: String, back: () -> Unit, delete: (() -> Unit)? = null) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        RoundButton(Mark.Back, "Back", action = back)
        Text(label, Modifier.weight(1f).padding(horizontal = 12.dp), style = heading)
        if (delete != null) RoundButton(Mark.Delete, "Delete", Orange) { confirming = true }
    }
    if (confirming && delete != null) {
        Confirm("Delete this item?", "This can’t be undone.", "Delete", { confirming = false }, delete)
    }
}

@Composable
fun Field(value: String, label: String, lines: Int = 1, change: (String) -> Unit) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), label = { Text(label) },
        shape = RoundedCornerShape(18.dp), minLines = lines, singleLine = lines == 1,
        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White, unfocusedBorderColor = Color(0xFFAABDB3)),
        textStyle = if (lines == 1) strong else body,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Minutes(value: String, choices: List<Int>, change: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        choices.forEach { minutes ->
            Choice(duration(minutes), value.toIntOrNull() == minutes) { change(minutes.toString()) }
        }
    }
    OutlinedTextField(value, { if (it.length <= 4 && it.all(Char::isDigit)) change(it) },
        Modifier.fillMaxWidth(), singleLine = true, shape = Corners,
        label = { Text("Minutes") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        isError = value.isNotEmpty() && value.toIntOrNull() !in 1..1440,
        trailingIcon = { value.toIntOrNull()?.let { Text(duration(it), Modifier.padding(end = 14.dp), style = small) } })
}
