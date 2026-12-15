package com.myself.app.mind

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.myself.app.ui.ModuleSettingsPage
import com.myself.app.ui.theme.HealthSyncTheme
import java.io.File
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshots of Mind: the hub, the exercises, an exercise's info and its settings. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myself.app.TestApp::class)
class MindShots {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun mindList() = shot("mind-list") {
        MindHub(emptyList(), {}, {}, {}, {}, initialFilter = "essentials")
    }

    @Test
    fun mindMot() = shot("mind-mot") { MotPreview() }

    @Test
    fun mindReasoning() = shot("mind-reasoning") { ReasoningPreview() }

    @Test
    fun mindFaces() = shot("mind-faces") { FacesPreview() }

    @Test
    fun mindWellbeing() = shot("mind-wellbeing") {
        MindHub(emptyList(), {}, {}, {}, {}, initialFilter = "wellbeing")
    }

    @Test
    fun mindStart() = shot("mind-start") {
        MindHub(
            attempts = sampleAttempts(),
            onClose = {},
            onSession = {},
            onPlay = {},
            onInfo = {},
        )
    }

    @Test
    fun mindSchulte() = shot("mind-schulte") { SchultePreview() }

    @Test
    fun mindStroop() = shot("mind-stroop") { StroopPreview() }

    @Test
    fun mindNback() = shot("mind-nback") { NBackPreview() }

    @Test
    fun mindInfo() = shot("mind-info") {
        MindInfo(
            mindExercise("nback"),
            sampleAttempts(),
            {},
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1200dp-xhdpi", application = com.myself.app.TestApp::class)
    fun settingsMind() = shot("settings-mind") { ModuleSettingsPage(MindModule, onClose = {}) }

    private fun sampleAttempts(): List<MindAttempt> = listOf(
        MindAttempt("schulte", "2026-11-09T10:00:00Z", 48.0, "48 s", 1),
        MindAttempt("schulte", "2026-11-10T10:00:00Z", 41.0, "41 s", 1),
        MindAttempt("nback", "2026-11-10T10:05:00Z", 2.0, "N 2 · 80%", 2),
    )

    /** Sample data only (Alex, Sam, example.com). Images land in modules/mind/build/outputs/roborazzi. */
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
