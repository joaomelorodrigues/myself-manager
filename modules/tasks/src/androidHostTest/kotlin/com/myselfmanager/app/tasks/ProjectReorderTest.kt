package com.myselfmanager.app.tasks

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A project's tasks put in order with a finger, in the list and on the board: held and dragged,
 * a task takes its new place; held and let go where it was, its menu opens (and the task does not).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
class ProjectReorderTest {
    @get:Rule
    val rule = createComposeRule()

    private var ui by mutableStateOf(sampleUi().copy(stack = listOf(TasksPage.OpenProject("home"))))
    private val opened = mutableListOf<String>()

    private fun edit(block: (TasksFile) -> TasksFile) {
        val file = block(ui.file)
        ui = ui.copy(projects = file.projects, tasks = file.tasks)
    }

    private val on = object : TasksActions {
        override fun moveTo(id: String, targetId: String) = edit { TaskEdits.moveTo(it, id, targetId) }
        override fun section(id: String, sectionId: String) = edit { TaskEdits.setSection(it, id, sectionId) }
        override fun openTask(id: String) {
            opened += id
        }
        override fun projectView(index: Int) {
            ui = ui.copy(projectView = index)
        }
    }

    private fun section(index: Int) = projectSections(ui.tasks, ui.projects.first { it.id == "home" })[index].open.map { it.id }

    private fun settle() {
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
    }

    private fun hold(tag: String, by: Float) {
        rule.onNodeWithTag(tag).performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(5) { moveBy(Offset(0f, (by / 5).dp.toPx())) }
            up()
        }
        settle()
    }

    @Test
    fun heldTasksAreDraggedIntoPlaceOrOpenTheirMenu() {
        rule.setContent { HealthSyncTheme { TasksScreen(state = ui, on = on, onBack = {}, onClose = {}, today = TASKS_TODAY) } }
        settle()
        assertEquals(listOf("t2", "t5", "t8"), section(0))

        // The list: "Call the plumber" held and dragged up past the two above it.
        rule.onNodeWithTag("task-t8").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(5) { moveBy(Offset(0f, -20.dp.toPx())) }
        }
        rule.onRoot().captureRoboImage(File("build/outputs/roborazzi/tasks-project-dragging.png"))
        rule.onNodeWithTag("task-t8").performTouchInput { up() }
        settle()
        assertEquals(listOf("t8", "t2", "t5"), section(0))
        assertTrue(opened.isEmpty())

        // Held and let go where it is: the menu, to another section or delete. The task stays shut.
        hold("task-t2", 0f)
        assertTrue(opened.isEmpty())
        rule.onNodeWithTag("task-menu").assertExists()
        rule.onNodeWithText("Move up").assertDoesNotExist()
        rule.onNodeWithText("Move to In progress").performSemanticsAction(SemanticsActions.OnClick)
        settle()
        assertEquals(listOf("t8", "t5"), section(0))
        assertEquals(listOf("t1", "t2"), section(1))

        // TalkBack and VoiceOver: a place at a time.
        rule.onNode(hasCustomAction("Move Call the plumber up")).assertDoesNotExist()
        rule.onNode(hasCustomAction("Move Call the plumber down")).customAction("Move Call the plumber down")
        settle()
        assertEquals(listOf("t5", "t8"), section(0))

        // The board: the same, card by card.
        on.projectView(1)
        settle()
        rule.onNodeWithTag("project-board").assertExists()
        hold("task-t8", -60f)
        assertEquals(listOf("t8", "t5"), section(0))
        hold("task-t5", 0f)
        assertTrue(opened.isEmpty())
        rule.onNodeWithText("Move to Done").assertExists()

        // A tap still opens a task.
        rule.onNodeWithText("Move to Done").performSemanticsAction(SemanticsActions.OnClick)
        settle()
        rule.onNodeWithTag("task-t8").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("t8"), opened)
        assertEquals(listOf("t8"), section(0))
    }

    private fun hasCustomAction(label: String) = SemanticsMatcher("has the action \"$label\"") { node ->
        node.config.getOrNull(SemanticsActions.CustomActions)?.any { it.label == label } == true
    }

    private fun SemanticsNodeInteraction.customAction(label: String) {
        val action = fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == label }
        rule.runOnIdle { action.action() }
    }
}
