package app.sankalp

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sankalp.ui.Sankalp
import app.sankalp.ui.SankalpTheme

class MainActivity : ComponentActivity() {
    private val destination = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) destination.value = intent.action
        setContent {
            SankalpTheme {
                Sankalp(viewModel { PlannerModel(application) }, destination.value) { destination.value = null }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        destination.value = intent.action
    }
}
