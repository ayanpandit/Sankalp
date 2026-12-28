package app.sankalp

import android.Manifest
import android.app.AlarmManager
import android.app.AppOpsManager
import android.os.Process
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.sankalp.data.Store
import app.sankalp.data.Task
import android.location.LocationManager
import app.sankalp.weather.Sky
import app.sankalp.weather.Weather
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import app.sankalp.data.DAY_MS
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlannerUiTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @After fun resetProfile() {
        ui.activity.application.getSharedPreferences("profile", 0).edit().clear().commit()
        Store(ui.activity.application).clear()
    }

    private fun waitFor(label: String) {
        try {
            ui.waitUntil(5_000) { ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
        } catch (timeout: ComposeTimeoutException) {
            throw AssertionError("Missing $label in " + ui.onRoot().printToString(), timeout)
        }
        ui.waitForIdle()
    }

    private fun tap(label: String) {
        waitFor(label)
        ui.onNodeWithText(label).performScrollTo().performClick()
    }

    private fun shot(name: String) {
        ui.waitForIdle()
        val view = ui.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        ui.runOnIdle { view.draw(Canvas(bitmap)) }
        val file = File("build/screenshots/$name.png")
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun start() {
        waitFor("Start")
        shot(if (ui.activity.resources.configuration.screenWidthDp <= 320) "welcome-small" else "welcome")
        tap("Start")
        tap("Use offline for now")
        waitFor("My tasks")
    }

    private fun profile() {
        ui.onNodeWithContentDescription("Open profile").performScrollTo().performClick()
        waitFor("Profile")
    }

    private fun back() {
        ui.onNodeWithContentDescription("Back").performScrollTo().performClick()
        ui.waitForIdle()
    }

    private fun showWeather(place: String, degrees: Int, sky: Sky, night: Boolean = false) {
        val app = ui.activity.application
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        shadowOf(app.getSystemService(LocationManager::class.java)).setLocationEnabled(true)
        val reading = Weather(place, degrees, sky, night, System.currentTimeMillis())
        app.getSharedPreferences("weather", 0).edit().putString("local", Json.encodeToString(reading)).apply()
        ui.activityRule.scenario.recreate()
        waitFor(place)
        ui.onNodeWithText("$degrees°C · ${sky.label}").assertIsDisplayed()
        // Decode is asynchronous. Check that the landscape has actually painted below the task list.
        val view = ui.activity.window.decorView
        val sample = Bitmap.createBitmap(128, 8, Bitmap.Config.ARGB_8888)
        ui.waitUntil(4_000) {
            ui.runOnIdle {
                val canvas = Canvas(sample)
                canvas.translate(-view.width / 2f, -view.height * .78f)
                view.draw(canvas)
            }
            val pixels = (0 until sample.width).map { sample.getPixel(it, 2) }
            val blue = pixels.count { android.graphics.Color.blue(it) > android.graphics.Color.green(it) }
            pixels.distinct().size > 35 && if (sky == Sky.Sun) blue < 64 else blue > 64
        }
        ui.mainClock.advanceTimeBy(650)
        shot(sky.name.lowercase())
    }

    @Test fun dayAndNightScenesKeepTheCalendarAndTabsUsable() {
        start()
        showWeather("Kochi", 31, Sky.Sun)
        ui.onNodeWithText(java.time.LocalDate.now().dayOfMonth.toString()).performClick()
        waitFor("Today")
        ui.onNodeWithText("Plan").performClick()
        waitFor("My tasks")
        showWeather("Manali", -3, Sky.Snow, night = true)
        ui.onNodeWithText("Notes").performClick()
        waitFor("New note")
        ui.onNodeWithContentDescription("Play with panda").assertHasClickAction()
        ui.onNodeWithText("Plan").performClick()
        waitFor("Manali")
    }

    @Test
    @Config(qualifiers = "w360dp-h760dp-xhdpi")
    fun longPlanRestoresScrollAndReselectingPlanReturnsToTop() {
        start()
        val now = System.currentTimeMillis()
        val tasks = listOf(
            Task("Return the library books", "Check the renewal dates", now - DAY_MS, now - 3_600_000),
            Task("Book train tickets", createdAt = now - 3_600_000, dueAt = now + 3_600_000),
            Task("Make dinner", createdAt = now, dueAt = now + 7_200_000),
            Task("Water the balcony plants", done = true, completedAt = now)
        ) + List(10) { Task("Prepare for meeting ${it + 1}", createdAt = now) }
        Store(ui.activity.application).update { it.copy(tasks = tasks) }
        ui.activityRule.scenario.recreate()
        waitFor("Return the library books")
        waitFor("13 left  ·  1 overdue")
        shot("deadlines")
        ui.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Water the balcony plants"))
        ui.onNodeWithText("Notes").performClick()
        waitFor("New note")
        ui.onNodeWithText("Plan").performClick()
        waitFor("Water the balcony plants")
        ui.onNodeWithText("Plan").performClick()
        waitFor("My tasks")
        tap("New task")
        tap("Set date & time")
        ui.waitForIdle()
        shot("custom-deadline")
        ui.onNodeWithText("In 24 hours").performClick()
        waitFor("Your 24 hours start when you save.")
    }

    @Test
    fun weatherPermissionsAndOfflineAccountDeletion() {
        start()
        val app = ui.activity.application
        val cache = app.getSharedPreferences("weather", 0)
        tap("Enable weather")
        waitFor("Approximate location")
        back()
        waitFor("My tasks")
        assertEquals(android.content.pm.PackageManager.PERMISSION_DENIED,
            app.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION))
        showWeather("Kolkata", 23, Sky.Rain)
        ui.onNodeWithContentDescription("Play with panda").performClick()
        profile()
        tap("Permissions")
        waitFor("Usage Access")
        shot("permissions")
        back()
        tap("Delete account")
        ui.onNodeWithText("Cancel").performClick()
        tap("Delete account")
        ui.onNodeWithText("Delete forever").performClick()
        waitFor("Start")
        assertEquals(true, cache.all.isEmpty())
        assertEquals(true, app.getSharedPreferences("profile", 0).all.isEmpty())
    }

    @Test
    fun planAndComplete() {
        start()
        tap("Add your first task")
        waitFor("Task title")
        ui.onAllNodes(hasSetTextAction())[0].performTextInput("Read a chapter")
        tap("Save task")
        waitFor("Read a chapter")
        shot("planner")
        ui.onNodeWithContentDescription("Complete task").performScrollTo().performClick()
        waitFor("All done!")
        val saved = Store(ui.activity.application).read()
        val task = saved.tasks.single()
        assertEquals(true, task.done)
        assertEquals(DAY_MS, task.dueAt - requireNotNull(task.createdAt))
        profile()
        tap("Reports")
        waitFor("task finished")
        tap("Completed tasks (1)")
        waitFor("Read a chapter")
        back()
        tap("Alarms")
        waitFor("Ring at the end")
        shot("alarm-settings")
        ui.onNode(isToggleable()).performScrollTo().performClick()
        ui.onNodeWithContentDescription("Back").performScrollTo().performClick()
        waitFor("Profile")
        back()
        ui.onNodeWithText("Quiet").performClick()
        waitFor("Quiet time")
        shot("quiet")
        tap("Riding")
        ui.onAllNodes(isToggleable()).assertCountEquals(0)
        tap("Start quiet time")
        tap("End quiet time")
        ui.waitUntil(5_000) { Store(ui.activity.application).read().quiet == null }
    }

    @Test
    fun reminderPreferencesAndLocalReset() {
        start()
        profile()
        tap("Notifications")
        tap("10m")
        shot("notifications")
        tap("Save settings")
        val store = Store(ui.activity.application)
        ui.waitUntil(5_000) { store.read().intervalMinutes == 10 }
        ui.onNodeWithText("Developer").assertDoesNotExist()
        repeat(2) { tap("About app") }
        waitFor("2 out of 6 to unlock developer mode")
        repeat(3) { tap("About app") }
        ui.onNodeWithText("Developer").assertDoesNotExist()
        tap("About app")
        waitFor("Developer mode unlocked")
        tap("Developer")
        waitFor("Gemini quotes")
        shot("developer")
        waitFor("DB URL")
        ui.onAllNodesWithText("Reset DB").onLast().performScrollTo().performClick()
        ui.onNodeWithText("Cancel").performClick()
        assertEquals(10, store.read().intervalMinutes)
        ui.onAllNodesWithText("Reset DB").onLast().performScrollTo().performClick()
        ui.onNodeWithText("Erase planner").performClick()
        ui.waitUntil(5_000) { store.read().intervalMinutes == 60 }
        assertEquals(60, store.read().intervalMinutes)
    }

    @Test
    fun reportsAndAppControlsAreSeparate() {
        start()
        val app = ui.activity.application
        shadowOf(app.getSystemService(AppOpsManager::class.java)).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, AppOpsManager.MODE_IGNORED
        )
        profile()
        tap("Reports")
        waitFor("Daily report")
        tap("Week")
        waitFor("Weekly report")
        ui.onNodeWithContentDescription("Previous period").performClick()
        tap("Back to today")
        tap("Month")
        waitFor("Monthly report")
        ui.onNodeWithText("Allow usage access").assertDoesNotExist()
        shot("reports")
        tap("Save or share report")
        waitFor("Report preview")
        ui.waitUntil(5_000) {
            ui.onAllNodes(hasText("Download") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNode(hasContentDescription("Play with panda") and hasAnyAncestor(isDialog())).assertHasClickAction()
        ui.onNodeWithText("Download").assertIsEnabled()
        ui.onNodeWithText("Share").assertExists()
        tap("Done")
        back()
        waitFor("App controls")
        shot("settings")
        tap("App controls")
        waitFor("Choose an app")
        shot("app-controls")
    }

    @Test
    fun sleepSchedulesSevenHoursAndEndCancels() {
        start()
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        shadowOf(ui.activity.application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ui.activityRule.scenario.recreate()
        waitFor("My tasks")
        ui.onNodeWithText("Quiet").performClick()
        waitFor("Quiet time")
        val manager = ui.activity.application.getSystemService(AlarmManager::class.java)
        val expected = System.currentTimeMillis() + 7 * 3_600_000L
        tap("Start quiet time")
        waitFor("End quiet time")
        assertEquals(true, Store(ui.activity.application).read().quiet?.ring)
        assertEquals(expected.toDouble(), requireNotNull(manager.nextAlarmClock).triggerTime.toDouble(), 5_000.0)
        tap("End quiet time")
        waitFor("How long?")
        assertEquals(null, manager.nextAlarmClock)
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun compactDeadlineAndIndependentNotes() {
        start()
        tap("New task")
        waitFor("Task title")
        ui.onAllNodes(hasSetTextAction())[0].performTextInput("Plan the week")
        ui.onAllNodes(hasSetTextAction())[1].performTextInput("Start with Monday")
        shot("editor")
        ui.onNodeWithText("6h").assertDoesNotExist()
        tap("Save task")
        waitFor("Plan the week")
        shot("compact")
        ui.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Plan the week"))
        val store = Store(ui.activity.application)
        assertEquals(1440, store.read().tasks.single().remindBeforeMinutes)
        assertEquals("Start with Monday", store.read().tasks.single().description)
        profile()
        tap("Notifications")
        tap("Choose a task")
        tap("Plan the week")
        ui.onNodeWithText("6h").performClick()
        ui.onNodeWithText("Save window").performClick()
        ui.waitUntil(5_000) { store.read().tasks.single().remindBeforeMinutes == 360 }
        tap("Save settings")
        waitFor("Profile")
        back()
        ui.onNodeWithText("Notes").performClick()
        waitFor("New note")
        ui.onNodeWithText("New note").performClick()
        waitFor("Title")
        ui.onAllNodes(hasSetTextAction())[1].performTextInput("Pack a water bottle")
        tap("Save note")
        waitFor("Pack a water bottle")
        ui.onNodeWithText("New note").performClick()
        waitFor("Title")
        ui.onAllNodes(hasSetTextAction())[0].performTextInput("Second note")
        tap("Save note")
        waitFor("Second note")
        shot("notes")
        ui.activityRule.scenario.recreate()
        waitFor("Pack a water bottle")
        assertEquals(2, store.read().notes.size)
        ui.onAllNodesWithContentDescription("Delete note").onFirst().performClick()
        ui.onNodeWithText("Delete").performClick()
        ui.waitUntil(5_000) { store.read().notes.size == 1 }
        assertEquals("Pack a water bottle", Store(ui.activity.application).read().notes.single().body)
    }
}
