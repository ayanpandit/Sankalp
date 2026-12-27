package app.sankalp.quotes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import app.sankalp.ui.Corners
import app.sankalp.ui.Orange
import app.sankalp.ui.Panel
import app.sankalp.ui.Pine
import app.sankalp.ui.Primary
import app.sankalp.ui.Soft
import app.sankalp.ui.heading
import app.sankalp.ui.small
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun QuoteSettings() {
    val context = LocalContext.current
    val cache = remember(context) { Quotes(context) }
    val scope = rememberCoroutineScope()
    var saved by remember { mutableStateOf(cache.hasKey) }
    var candidate by remember { mutableStateOf("") }
    var model by remember { mutableStateOf(cache.model) }
    var testing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }

    Panel {
        Text("Gemini quotes", style = heading)
        Text("Get a friendly roast with each reminder. Gemini gets a generic prompt. Your tasks stay private.",
            style = small, color = Soft)
        Text(if (saved) "Key saved on this phone" else "Using built-in quotes", style = small, color = Pine)
        OutlinedTextField(
            candidate, { candidate = it.trim(); message = "" }, Modifier.fillMaxWidth(),
            enabled = !testing, singleLine = true, shape = Corners,
            label = { Text(if (saved) "Replace saved key" else "Gemini API key") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            visualTransformation = PasswordVisualTransformation()
        )
        OutlinedTextField(
            model, { model = it.trim(); message = "" }, Modifier.fillMaxWidth(),
            enabled = !testing, singleLine = true, shape = Corners, label = { Text("Gemini model") }
        )
        val updating = !saved || candidate.isNotEmpty() || model != cache.model
        val action = when {
            testing -> "Testing…"
            updating -> "Test and save key"
            else -> "Test saved key"
        }
        Primary(action, !testing && (saved || candidate.isNotEmpty()) && model.isNotBlank()) {
            testing = true
            message = ""
            scope.launch {
                try {
                    val sample = cache.testAndSave(candidate, model)
                    candidate = ""
                    saved = true
                    failed = false
                    message = "Key verified. “$sample”"
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    failed = true
                    message = (error as? QuoteFailure)?.message
                        ?: "Couldn’t verify or save the key. Check your connection and try again."
                } finally {
                    testing = false
                }
            }
        }
        AnimatedVisibility(message.isNotBlank()) {
            Text(message, style = small, color = if (failed) Orange else Pine)
        }
        if (saved) TextButton(enabled = !testing, onClick = {
            cache.clear()
            saved = false
            candidate = ""
            model = DEFAULT_MODEL
            failed = false
            message = "Key removed. Reminders will use built-in quotes."
        }) { Text("Remove key from this phone", color = Orange) }
    }
}
