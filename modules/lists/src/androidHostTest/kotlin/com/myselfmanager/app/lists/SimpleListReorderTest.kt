package com.myselfmanager.app.lists

import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import com.myselfmanager.app.web.LocalWebImages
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
 * A simple list put in order with a finger: an item held and dragged takes its new place; held and
 * let go where it was, nothing opens. A tap still opens it, and a tick still sends it to "Done".
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
class SimpleListReorderTest {
    @get:Rule
    val rule = createComposeRule()

    private var ui by mutableStateOf(sampleListsUi().copy(stack = listOf(ListsPage.OpenList("shopping"))))
    private val opened = mutableListOf<String>()

    private fun edit(block: (ListsFile) -> ListsFile) {
        val file = block(ui.file)
        ui = ui.copy(lists = file.lists, items = file.items)
    }

    private val on = object : ListsActions {
        override fun reorder(id: String, targetId: String) = edit { it.reorder(id, targetId) }
        override fun toggle(id: String) = edit { file -> file.updateItem(id) { it.toggled("2026-12-14") } }
        override fun openItem(id: String) {
            opened += id
        }
    }

    private fun open() = simpleList(ui.items, "shopping").first.map { it.id }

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
    fun heldItemsAreDraggedIntoPlace() {
        rule.setContent {
            HealthSyncTheme {
                CompositionLocalProvider(LocalWebImages provides FakeCovers) {
                    ListsScreen(state = ui, on = on, onBack = {}, onClose = {})
                }
            }
        }
        settle()
        assertEquals(listOf("c1", "c2", "c3", "c4"), open())

        // Coffee beans, held and dragged to the top, past the bread and the milk.
        rule.onNodeWithTag("item-c3").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(5) { moveBy(Offset(0f, -20.dp.toPx())) }
        }
        rule.onRoot().captureRoboImage(File("build/outputs/roborazzi/lists-simple-dragging.png"))
        rule.onNodeWithTag("item-c3").performTouchInput { up() }
        settle()
        assertEquals(listOf("c3", "c1", "c2", "c4"), open())

        // The milk, down below the bread.
        hold("item-c1", 60f)
        assertEquals(listOf("c3", "c2", "c1", "c4"), open())

        // Held and let go where it is: back in its place, and the item stays shut.
        hold("item-c2", 0f)
        assertEquals(listOf("c3", "c2", "c1", "c4"), open())
        assertTrue(opened.isEmpty())

        // TalkBack and VoiceOver: a place at a time.
        rule.onNode(hasCustomAction("Move Coffee beans up")).assertDoesNotExist()
        rule.onNode(hasCustomAction("Move Cast iron pot down")).assertDoesNotExist()
        rule.onNode(hasCustomAction("Move Coffee beans down")).customAction("Move Coffee beans down")
        settle()
        assertEquals(listOf("c2", "c3", "c1", "c4"), open())

        // A tap opens; a tick still sends it to "Done" after its moment.
        rule.onNodeWithTag("item-c4").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("c4"), opened)
        rule.onNodeWithContentDescription("Tick Sliced bread").performSemanticsAction(SemanticsActions.OnClick)
        settle()
        assertEquals(listOf("c3", "c1", "c4"), open())
        rule.mainClock.advanceTimeBy(5_000)
        settle()
        rule.onNodeWithTag("item-c2").assertExists()
        rule.onRoot().captureRoboImage(File("build/outputs/roborazzi/lists-simple-reordered.png"))
    }

    private fun hasCustomAction(label: String) = SemanticsMatcher("has the action \"$label\"") { node ->
        node.config.getOrNull(SemanticsActions.CustomActions)?.any { it.label == label } == true
    }

    private fun SemanticsNodeInteraction.customAction(label: String) {
        val action = fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == label }
        rule.runOnIdle { action.action() }
    }
}
