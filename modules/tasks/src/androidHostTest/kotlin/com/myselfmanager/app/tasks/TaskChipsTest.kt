package com.myselfmanager.app.tasks

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The chips of a task: the day read from its name, tapped off, and what is not set yet, tapped to set it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
class TaskChipsTest {
    @get:Rule
    val rule = createComposeRule()

    private var ui by mutableStateOf(sampleUi())

    private val on = object : TasksActions {
        override fun editAdd(draft: QuickAdd) {
            ui = ui.copy(quickAdd = draft)
        }
        override fun priority(id: String, priority: String?) {
            ui = ui.copy(tasks = TaskEdits.update(ui.file, id) { it.copy(priority = priority) }.tasks)
        }
    }

    private fun show() = rule.setContent { HealthSyncTheme { TasksScreen(state = ui, on = on, onBack = {}, onClose = {}, today = TASKS_TODAY) } }

    private fun SemanticsNodeInteraction.tap() {
        performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
    }

    @Test
    fun theDayReadFromTheNameIsTappedOff() {
        ui = ui.copy(quickAdd = QuickAdd(name = "Buy paint tomorrow"))
        show()
        rule.onNodeWithTag("quick-add-due").assertDoesNotExist()
        rule.onNodeWithTag("quick-add-said").tap()
        assertEquals("tomorrow", ui.quickAdd?.keptWords)
        rule.onNodeWithTag("quick-add-said").assertDoesNotExist()
        rule.onNodeWithTag("quick-add-due").assertExists()
    }

    @Test
    fun aChipSetsWhatIsMissingAndBecomesARow() {
        ui = ui.copy(stack = listOf(TasksPage.OpenTask("t9")))
        show()
        rule.onNodeWithTag("field-priority").assertDoesNotExist()
        rule.onNodeWithTag("add-repeat").assertDoesNotExist()
        rule.onNodeWithTag("add-priority").tap()
        rule.onNodeWithText("High").tap()
        assertEquals("high", ui.tasks.first { it.id == "t9" }.priority)
        rule.onNodeWithTag("field-priority").assertExists()
        rule.onNodeWithTag("add-priority").assertDoesNotExist()
    }
}
