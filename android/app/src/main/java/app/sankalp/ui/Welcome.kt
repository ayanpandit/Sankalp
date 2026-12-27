package app.sankalp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sankalp.PlannerModel
import app.sankalp.R

@Composable
fun Welcome(model: PlannerModel) {
    var form by rememberSaveable { mutableStateOf<Screen?>(null) }
    BackHandler(form != null) { form = null }
    AnimatedContent(form, label = "account setup") { page ->
        if (page != null) {
            Box(Modifier.safeDrawingPadding().widthIn(max = 560.dp)) {
                AccountForm(model, page == Screen.Restore) { form = null }
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val side = minOf(maxWidth, maxHeight * .54f, 520.dp)
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(side), contentAlignment = Alignment.TopCenter) {
                        val zoom = remember { Animatable(1.055f) }
                        LaunchedEffect(Unit) { zoom.animateTo(1f, tween(1100, easing = LinearOutSlowInEasing)) }
                        Image(painterResource(R.drawable.welcome), null,
                            Modifier.fillMaxSize().graphicsLayer { scaleX = zoom.value; scaleY = zoom.value },
                            contentScale = if (this@BoxWithConstraints.maxWidth > side * 1.3f) ContentScale.Fit else ContentScale.Crop,
                            alignment = Alignment.BottomCenter)
                        Panda(Modifier.align(Alignment.BottomCenter).padding(bottom = side * .095f).size(side * .61f))
                        Text("Sankalp", Modifier.statusBarsPadding().padding(top = 14.dp), color = Ink, style = title)
                    }
                    Column(Modifier.widthIn(max = 480.dp).padding(horizontal = 28.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("One day at a time.", style = title.copy(fontSize = 30.sp), textAlign = TextAlign.Center)
                        Spacer(Modifier.height(10.dp))
                        Text("Plan your tasks, check in as you go and take a break when you need it.",
                            style = body, textAlign = TextAlign.Center, color = Soft)
                        Spacer(Modifier.height(26.dp))
                        Primary("Start", mark = Mark.Arrow) { form = Screen.Create }
                        TextButton({ form = Screen.Restore }) { Text("I have an account", style = strong) }
                    }
                }
            }
        }
    }
}

@Composable
fun AccountForm(model: PlannerModel, restoring: Boolean, close: () -> Unit) {
    val label = if (restoring) "Restore account" else "Create account"
    var name by rememberSaveable { mutableStateOf(model.name ?: randomName()) }
    var id by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    Page {
        Header(label, close)
        if (restoring) {
            Text("Use the account ID from Profile and the password you chose.", color = Soft)
            Field(id, "Account ID") { id = it.trim() }
        } else {
            Panel(color = Mint) {
                AnimatedContent(name, Modifier.align(Alignment.CenterHorizontally), transitionSpec = {
                    (scaleIn(initialScale = .7f) + fadeIn()).togetherWith(fadeOut(tween(100)))
                }, label = "animal") { profile -> Avatar(profile, Modifier.size(86.dp)) }
                Text(name, Modifier.align(Alignment.CenterHorizontally), style = heading)
                if (model.name == null) {
                    TextButton({ name = randomName() }, Modifier.align(Alignment.CenterHorizontally)) {
                        Symbol(Mark.Sync, size = 18.dp)
                        Text("  Shuffle name", style = small)
                    }
                }
            }
            Text("Set a password once to restore your plans on another device. This phone stays signed in.",
                color = Soft)
        }
        if (model.host != null) {
            OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), singleLine = true,
                shape = Corners, label = { Text("Password") }, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                supportingText = { if (!restoring) Text("At least 8 characters, up to 64 bytes") })
            Primary(label, password.codePointCount(0, password.length) >= 8 && password.toByteArray().size <= 64 && (!restoring || id.isNotBlank()), Mark.Arrow) {
                if (!restoring) model.create(name, password, close)
                else if (model.name != null) confirm = true
                else model.restore(id, password, close)
            }
        } else {
            Text("Choose a database in Profile → Developer to use cloud accounts.", color = Orange)
        }
        if (model.name == null) {
            TextButton({ model.offline(name) }, Modifier.align(Alignment.CenterHorizontally)) {
                Text("Use offline for now")
            }
        }
    }
    if (confirm) Confirm("Replace this phone’s planner?", "All local tasks and notes will be replaced by the restored copy.",
        "Restore", { confirm = false }) { confirm = false; model.restore(id, password, close) }
}
