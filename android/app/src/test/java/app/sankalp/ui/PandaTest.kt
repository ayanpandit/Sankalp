package app.sankalp.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import app.sankalp.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PandaTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun gesturesPlayDistinctTricksAndLeaveScrollingToThePage() {
        val scroll = ScrollState(0)
        ui.runOnUiThread {
            ui.activity.setContent {
                Column(Modifier.verticalScroll(scroll)) {
                    Panda(Modifier.size(220.dp))
                    Spacer(Modifier.height(1000.dp))
                }
            }
        }
        ui.waitForIdle()
        ui.mainClock.autoAdvance = false
        val panda = ui.onNodeWithContentDescription("Play with panda")
        fun checkGesture(expected: String, gesture: TouchInjectionScope.() -> Unit) {
            panda.performTouchInput(gesture)
            ui.waitForIdle()
            ui.mainClock.advanceTimeBy(400)
            panda.assert(hasStateDescription(expected))
            ui.mainClock.advanceTimeBy(2400)
        }
        checkGesture("Waving hello") { click() }
        checkGesture("Playing peekaboo") { click() }
        checkGesture("Jumping for joy") { doubleClick() }
        checkGesture("Juggling oranges") { doubleClick() }
        checkGesture("Giving you a hug") { longClick() }
        checkGesture("Doing a cartwheel") { swipeLeft() }
        checkGesture("Doing a cartwheel") { swipeRight() }
        assertEquals(0, scroll.value)
        panda.performTouchInput { swipeUp() }
        ui.mainClock.advanceTimeBy(400)
        assertTrue(scroll.value > 0)
    }

    @Test fun avatarKeepsProfileNavigationSeparateFromPlay() {
        var opens = 0
        ui.runOnUiThread {
            ui.activity.setContent { ProfileButton("Kiwi_Panda") { opens++ } }
        }
        ui.waitForIdle()
        ui.mainClock.autoAdvance = false
        val profile = ui.onNodeWithContentDescription("Open profile")
        profile.performTouchInput { doubleClick() }
        ui.mainClock.advanceTimeBy(400)
        profile.assert(hasStateDescription("Jumping for joy"))
        val actions = profile.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        ui.runOnUiThread { actions.single { it.label == "Dance" }.action() }
        ui.mainClock.advanceTimeBy(120)
        profile.assert(hasStateDescription("Dancing"))
        assertEquals(0, opens)
        profile.performTouchInput { click() }
        ui.mainClock.advanceTimeBy(400)
        assertEquals(1, opens)
    }
}
