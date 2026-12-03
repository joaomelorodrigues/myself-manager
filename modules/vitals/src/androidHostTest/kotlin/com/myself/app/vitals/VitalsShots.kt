package com.myself.app.vitals

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.myself.app.ui.HistoryUi
import com.myself.app.ui.UiState
import com.myself.app.ui.theme.HealthSyncTheme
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
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myself.app.TestApp::class)
class VitalsShots {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun vitals() = shot("vitals") {
        val days = sampleVitals()
        VitalsScreen(days, days.last().date, loading = false, onSelect = {}, onOpen = {})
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

    /** Health's settings with the NAS set up and "All" under way (the model itself needs WorkManager). */
    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1200dp-xhdpi", application = com.myself.app.TestApp::class)
    fun settingsHealth() = shot("settings-health") {
        Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
            HealthSettingsContent(
                state = UiState(
                    healthAvailable = true,
                    healthStatus = "Health Connect is ready.",
                    grantedCount = 17,
                    requiredCount = 18,
                    historyGranted = false,
                    historyFeatureAvailable = true,
                    settingsComplete = true,
                    history = HistoryUi(running = true, done = 120, total = 400, uploaded = 96, alreadyOnNas = 24),
                ),
                onRequestAccess = {},
                onPastDays = {},
                onAllHistory = {},
                nas = shotNas,
            )
        }
    }

    private val shotNas = com.myself.app.settings.NasSettings(
        baseUrl = "https://nas.example:5001",
        username = "alex",
        password = "secret",
        destinationFolder = "/MyHealth/Samsung Health",
        trustSelfSigned = true,
    )

    /** Sample data only (Alex, Sam, example.com). Images land in modules/vitals/build/outputs/roborazzi. */
    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent {
            // No password store here: the modules' NAS groups show a NAS that is not set up.
            androidx.compose.runtime.CompositionLocalProvider(
                com.myself.app.modules.LocalNasSettings provides com.myself.app.settings.NasSettings.defaults(),
            ) { HealthSyncTheme(content) }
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
