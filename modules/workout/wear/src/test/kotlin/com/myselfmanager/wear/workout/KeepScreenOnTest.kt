package com.myselfmanager.wear.workout

import android.app.Application
import android.content.ComponentName
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The screen stays on while a workout is under way, and not after. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class KeepScreenOnTest {
    @get:Rule(order = 0)
    val hostActivity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createComposeRule()

    @Test
    fun onWhileAWorkoutRunsAndOffOnceItEnds() {
        var running by mutableStateOf(true)
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            KeepScreenOnWhile(running)
        }
        compose.runOnIdle { assertTrue(view.keepScreenOn) }
        running = false
        compose.runOnIdle { assertFalse(view.keepScreenOn) }
        running = true
        compose.runOnIdle { assertTrue(view.keepScreenOn) }
    }
}
