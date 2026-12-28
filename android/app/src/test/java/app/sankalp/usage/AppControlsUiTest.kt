package app.sankalp.usage

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.os.Process
import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.sankalp.MainActivity
import app.sankalp.ui.SankalpTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h568dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppControlsUiTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @After fun cleanUp() = UsageAlerts.reset(ui.activity.application)

    private fun waitFor(text: String) {
        ui.waitUntil(5_000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        ui.waitForIdle()
    }

    @Test fun savedLimitIsVisibleWithoutRequestingUsageAccess() {
        val app = ui.activity.application
        shadowOf(app.getSystemService(AppOpsManager::class.java)).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, AppOpsManager.MODE_IGNORED
        )
        UsageAlerts.update(app, AppRule("example.video", "Video Diary", limit = 40))
        ui.runOnIdle { ui.activity.setContent { SankalpTheme { AppControls({}) } } }
        waitFor("Usage Access is off")
        ui.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Daily limit · 40m"))
        ui.onNodeWithText("Android app timer").performScrollTo().assertIsDisplayed()
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test fun chooseEditAndRemoveOneApp() {
        val app = ui.activity.application
        shadowOf(app.getSystemService(AppOpsManager::class.java)).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, AppOpsManager.MODE_ALLOWED
        )
        val packages = shadowOf(app.packageManager)
        val video = ComponentName("example.video", "VideoActivity")
        packages.addActivityIfNotPresent(video).apply {
            enabled = true
            exported = true
            nonLocalizedLabel = "Video Diary"
        }
        packages.addIntentFilterForActivity(video, IntentFilter(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        })
        assertEquals("Video Diary", ui.activity.availableApps().single().label)
        ui.runOnIdle { ui.activity.setContent { SankalpTheme { AppControls({}) } } }
        waitFor("Choose an app")
        ui.onNodeWithText("Choose an app").performScrollTo().performClick()
        waitFor("Video Diary")
        ui.onNodeWithText("Video Diary").performClick()
        waitFor("Daily limit (min)")
        ui.onAllNodes(hasSetTextAction())[0].performTextReplacement("40")
        ui.onAllNodes(hasSetTextAction())[1].performTextReplacement("10")
        ui.onNodeWithText("Save").performClick()
        ui.waitUntil(5_000) { UsageAlerts.rules(app).isNotEmpty() }
        assertEquals(AppRule("example.video", "Video Diary", limit = 40, interval = 10),
            UsageAlerts.rules(app).single())
        waitFor("Video Diary")
        ui.onNodeWithText("Video Diary").performScrollTo().performClick()
        waitFor("Remove app")
        ui.onNodeWithText("Remove app").performScrollTo().performClick()
        waitFor("Choose an app")
        assertEquals(emptyList<AppRule>(), UsageAlerts.rules(app))
    }
}
