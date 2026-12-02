package com.myself.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.myself.app.lists.ListsModule
import com.myself.app.modules.moduleSwitches
import com.myself.app.ui.theme.HealthSyncTheme
import com.myself.app.workout.WorkoutUi
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Settings → Modules turns Lists off and on in the real AppShell: off, it leaves More and a share
 * from another app says where to turn it on; on again, More and shares find it as before.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class ModulesFlowTest {
    @get:Rule
    val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @After
    fun tearDown() {
        AppEvents.shared.value = null
    }

    @Composable
    private fun Shell() {
        HealthSyncTheme {
            AppShell(
                health = UiState(),
                workout = WorkoutUi(),
                onStartWorkout = {},
                onGrant = {},
                onHealthSettings = {},
                onInstall = {},
                onSync = {},
                onBackfill = {},
                onAllHistory = {},
                onAllowPast = {},
                onTest = {},
                onBattery = {},
                onOtp = {},
                onDismissOtp = {},
                onSubmitOtp = {},
                onClearLog = {},
                onSave = { _, _, _, _, _, _ -> null },
                onFocus = {},
                onToggle = { _, _ -> },
                onBumpKg = { _, _, _ -> },
                onBumpReps = { _, _, _ -> },
                onLight = {},
                onStopRest = {},
                onPauseRest = {},
                onFinish = {},
                onBackToList = {},
            )
        }
    }

    private fun settle() {
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
    }

    private fun SemanticsNodeInteraction.tap() {
        performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    private fun shot(name: String) {
        settle()
        rule.onRoot().captureRoboImage(File(dir, "$name.png"))
    }

    private fun switchLists() {
        rule.onNodeWithText("Settings").tap()
        rule.onNodeWithContentDescription("Modules, closed").tap()
        rule.onNodeWithContentDescription(ListsModule.title).tap()
    }

    @Test
    fun listsTurnedOffLeaveMoreAndSharesSayWhereToTurnThemOn() {
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithContentDescription("More").tap()
        rule.onNodeWithText("Lists").assertExists()

        switchLists()
        assertFalse(app.moduleSwitches().isOn(ListsModule.id))
        rule.onNodeWithText("Off: Lists").assertExists()
        shot("settings-modules-lists-off")
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithText("Lists").assertDoesNotExist()
        shot("more-lists-off")

        AppEvents.shared.value = "https://letterboxd.com/film/dune-part-two/"
        settle()
        assertNull(AppEvents.shared.value)
        rule.onNodeWithText("Turn on Lists in Settings → Modules to keep what you share.").assertExists()
        rule.onNodeWithTag("lists").assertDoesNotExist()
    }

    @Test
    fun listsTurnedBackOnTakeSharesAgain() {
        app.moduleSwitches().set(ListsModule.id, on = false)
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithContentDescription("More").tap()
        rule.onNodeWithText("Lists").assertDoesNotExist()

        switchLists()
        assertTrue(app.moduleSwitches().isOn(ListsModule.id))
        rule.onNodeWithText("All on").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithText("Lists").assertExists()

        AppEvents.shared.value = "Milk"
        settle()
        rule.onNodeWithTag("lists").assertExists()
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
