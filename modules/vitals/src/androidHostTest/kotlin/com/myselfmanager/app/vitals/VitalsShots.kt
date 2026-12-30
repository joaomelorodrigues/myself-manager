package com.myselfmanager.app.vitals

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.myselfmanager.app.ui.HistoryUi
import com.myselfmanager.app.ui.NoticeGroup
import com.myselfmanager.app.ui.UiState
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import java.io.File
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshots of Health: the overview, each topic's detail and its settings. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
class VitalsShots {
    @get:Rule
    val rule = createComposeRule()

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1266dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun vitals() = shot("vitals") {
        val days = sampleVitals()
        VitalsScreen(days, days.last().date, loading = false, onSelect = {}, onOpen = {})
    }

    @Test
    fun vitalsNoAccess() = shot("vitals-no-access") {
        val days = sampleVitals().map { VitalsDay.empty(it.date) }
        VitalsScreen(days, days.last().date, onSelect = {}, onOpen = {}, onClose = {}, onSettings = {}, step = HealthStep.ACCESS)
    }

    /** A day without a weight or steps. */
    @Test
    fun vitalsGaps() = shot("vitals-gaps") {
        val days = sampleVitals().map { if (it.date.day == 9) it.copy(body = BodyView(), activity = ActivityView()) else it }
        VitalsScreen(days, days.last().date, onSelect = {}, onOpen = {})
    }

    @Test
    fun vitalsStepsMonth() = shot("vitals-steps-month") {
        val days = sampleVitals()
        VitalsDetail(VitalsTopic.ACTIVITY, days, days.last().date, range = 30, onRange = {}, onBack = {})
    }

    @Test
    fun aTappedBarSaysItsDay() {
        val days = sampleVitals()
        rule.setContent { HealthSyncTheme { VitalsDetail(VitalsTopic.SLEEP, days, days.last().date, range = 7, onRange = {}, onBack = {}) } }
        rule.onNodeWithText("Sat 7:", substring = true).assertDoesNotExist()
        // The bars are just above their day.
        rule.onNodeWithText("Sat").performTouchInput { click(Offset(centerX, -60f)) }
        rule.onNodeWithText("Sat 7: ${formatHours(days.first { it.date.day == 7 && it.date.month == days.last().date.month }.sleep.hours)}").assertExists()
        rule.onRoot().captureRoboImage(File(dir, "vitals-sleep-tapped.png"))
    }

    @Test
    fun vitalsSleep() = detail(VitalsTopic.SLEEP, "vitals-sleep")

    @Test
    fun vitalsActivity() = detail(VitalsTopic.ACTIVITY, "vitals-activity")

    @Test
    fun vitalsHeart() = detail(VitalsTopic.HEART, "vitals-heart")

    @Test
    fun vitalsBody() = detail(VitalsTopic.BODY, "vitals-body")

    @Test
    fun vitalsFood() = detail(VitalsTopic.FOOD, "vitals-food")

    @Test
    fun vitalsFoodEmpty() = shot("vitals-food-empty") {
        val days = sampleVitals()
        val empty = days.first { !it.food.logged }
        VitalsDetail(VitalsTopic.FOOD, days, empty.date, range = 7, onRange = {}, onBack = {})
    }

    private fun detail(topic: VitalsTopic, name: String) = shot(name) {
        val days = sampleVitals()
        VitalsDetail(topic, days, days.last().date, range = 7, onRange = {}, onBack = {})
    }

    /** Health's settings with "All" under way (the model itself needs WorkManager). */
    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1200dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun settingsHealth() = shot("settings-health") {
        Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
            HealthSettingsContent(
                state = UiState(
                    healthAvailable = true,
                    healthStatus = "Health Connect is ready.",
                    dataGranted = true,
                    grantedCount = 17,
                    requiredCount = 18,
                    historyGranted = false,
                    historyFeatureAvailable = true,
                    serverReady = true,
                    history = HistoryUi(running = true, done = 120, total = 400, uploaded = 96, alreadySent = 24),
                ),
                onRequestAccess = {},
                onPastDays = {},
                onAllHistory = {},
            )
        }
    }

    /** Everything allowed, and the health data on its way: its rows as they are signed in. */
    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1200dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun settingsHealthReady() {
        val state = UiState(
            healthAvailable = true,
            dataGranted = true,
            grantedCount = 20,
            requiredCount = 20,
            historyGranted = true,
            historyFeatureAvailable = true,
            history = HistoryUi(running = true, done = 120, total = 400, uploaded = 96, alreadySent = 24),
        )
        shot("settings-health-ready") {
            Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
                HealthSettingsContent(state = state, onRequestAccess = {}, onPastDays = {}, onAllHistory = {})
                NoticeGroup("Sync") { SendHealthData(state, consent = true, onConsent = {}, onPastDays = {}, onAllHistory = {}) }
            }
        }
        rule.onNodeWithText("Permissions and past data").performClick()
        rule.onNodeWithText("Send past days").performClick()
        rule.onNodeWithText("365 days").assertExists()
        rule.onRoot().captureRoboImage(File(dir, "settings-health-open.png"))
    }

    /** Sample data only (Alex, Sam, example.com). Images land in modules/vitals/build/outputs/roborazzi. */
    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent {
            HealthSyncTheme(content)
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "$name.png"))
    }

    companion object {
        private val dir = File("build/outputs/roborazzi")

        @JvmStatic
        @BeforeClass
        fun prepare() {
            dir.mkdirs()
        }
    }
}
