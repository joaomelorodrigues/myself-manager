package com.myselfmanager.app.mind

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.test.core.app.ApplicationProvider
import com.myselfmanager.app.settings.AccentChoice
import com.myselfmanager.app.ui.theme.AccentPalette
import com.myselfmanager.app.ui.theme.Background
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
class BreathShots {
    @get:Rule
    val rule = createComposeRule()

    private fun shot(name: String, seconds: Float, level: Float) {
        rule.setContent {
            HealthSyncTheme {
                Box(Modifier.background(Background).padding(16.dp)) { BreathScenePreview(seconds, level) }
            }
        }
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test
    fun full() = shot("mind-breathe-full", 13f, 0.92f)

    @Test
    fun empty() = shot("mind-breathe-empty", 21f, 0.08f)

    /** The scene is in the accent: violet here. */
    @Test
    fun violet() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        AccentChoice.pick(context, AccentPalette.VIOLET)
        try {
            shot("mind-breathe-violet", 13f, 0.92f)
        } finally {
            AccentChoice.pick(context, AccentPalette.ORANGE)
        }
    }
}
