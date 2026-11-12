package com.myself.app.mente

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.myself.app.ui.theme.Background
import com.myself.app.ui.theme.HealthSyncTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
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
    fun cheio() = shot("mente-respirar-cheio", 13f, 0.92f)

    @Test
    fun vazio() = shot("mente-respirar-vazio", 21f, 0.08f)
}
