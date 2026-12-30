package com.myselfmanager.app.mind

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.myselfmanager.app.ui.ModuleSettingsPage
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import java.io.File
import org.junit.After
import org.junit.Before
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
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
class MindShots {
    @get:Rule
    val rule = createComposeRule()

    /** The exercises hold still on their first moment. */
    @Before
    fun pace() {
        MindPace.fast = true
        MindPace.reset()
    }

    @After
    fun restore() {
        MindPace.fast = false
    }

    @Test
    fun mindList() = shot("mind-list") {
        MindHub(emptyList(), {}, {}, {}, {}, initialFilter = "essentials")
    }

    @Test
    fun mindMot() = shot("mind-mot") { Playing("mot") }

    @Test
    fun mindReasoning() = shot("mind-reasoning") { Playing("reasoning") }

    @Test
    fun mindFaces() = shot("mind-faces") { Playing("faces") }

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
    fun mindSchulte() = shot("mind-schulte") { Playing("schulte") }

    @Test
    fun mindStroop() = shot("mind-stroop") { Playing("stroop") }

    @Test
    fun mindNback() = shot("mind-nback") { Playing("nback") }

    /** A small phone, its bars taken off: the answers must all show. */
    @Test
    @Config(sdk = [33], qualifiers = "w360dp-h568dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun mindNbackSmall() = shot("mind-nback-small") { Playing("nback") }

    @Test
    @Config(sdk = [33], qualifiers = "w360dp-h568dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun mindFacesSmall() = shot("mind-faces-small") { Playing("faces") }

    @Test
    fun mindChange() = shot("mind-change") { Playing("change-detection") }

    @Test
    fun mindSums() = shot("mind-sums") { Playing("arithmetic") }

    @Test
    fun mindGoNoGo() = shot("mind-gono") { Playing("gono") }

    @Test
    fun mindSwitch() = shot("mind-switch") { Playing("task-switch") }

    @Test
    fun mindDone() = shot("mind-done") {
        MindHub(sampleAttempts(), {}, {}, {}, {}, sessionDone = true)
    }

    @Test
    fun mindHome() = shot("mind-home") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MindHomeCard {}
            MindHomeCard(done = true) {}
        }
    }

    @Test
    fun mindInfoOneResult() = shot("mind-info-one") {
        MindInfo(mindExercise("nback"), sampleAttempts(), {}, initialMore = true)
    }

    @Test
    fun mindInfo() = shot("mind-info") {
        MindInfo(
            mindExercise("schulte"),
            sampleAttempts(),
            {},
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1200dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun settingsMind() = shot("settings-mind") { ModuleSettingsPage(MindModule, onClose = {}) }

    /** Mind with [id] being played, as a tap on its row leaves it. */
    @androidx.compose.runtime.Composable
    private fun Playing(id: String) {
        val model = mindModel()
        LaunchedEffect(Unit) { model.play(id) }
        MindScreen(onClose = {})
    }

    private fun sampleAttempts(): List<MindAttempt> = listOf(
        MindAttempt("schulte", "2026-11-09T10:00:00Z", 48.0, "48 s", 1),
        MindAttempt("schulte", "2026-11-10T10:00:00Z", 41.0, "41 s", 1),
        MindAttempt("nback", "2026-11-10T10:05:00Z", 2.0, "N 2 · 80%", 2),
    )

    /** Sample data only (Alex, Sam, example.com). Images land in modules/mind/build/outputs/roborazzi. */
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
