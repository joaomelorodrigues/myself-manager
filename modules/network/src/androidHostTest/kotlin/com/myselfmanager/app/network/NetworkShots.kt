package com.myselfmanager.app.network

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureRoboImage
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import java.io.File
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshots of Network: empty, the list, a new contact, a person's page and the map. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
class NetworkShots {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun networkEmpty() = shot("network-empty") { network(NetworkUi()) }

    @Test
    fun networkList() = shot("network-list") {
        network(NetworkUi(people = samplePeople()))
    }

    @Test
    fun networkNew() = shot("network-new") {
        network(NetworkUi(page = "edit"))
    }

    @Test
    fun networkEdit() = shot("network-edit") {
        network(NetworkUi(page = "edit", draft = samplePeople().first().toDraft()))
    }

    @Test
    fun networkPersonTalked() = shot("network-person-talked") {
        network(NetworkUi(people = listOf(Person("1", "Jordan Lee", lastContact = today.toString())), page = "person", personId = "1"))
    }

    @Test
    fun talkedTodayMarksThePerson() {
        var marked: String? = null
        rule.setContent {
            HealthSyncTheme { network(NetworkUi(people = samplePeople(), page = "person", personId = "2")) { marked = it } }
        }
        rule.onNodeWithText("Call").assertDoesNotExist()
        rule.onNodeWithText("Talked today").performClick()
        assertEquals("2", marked)
    }

    @Test
    fun aTapOnTheMapOpensThePerson() {
        var opened: String? = null
        rule.setContent {
            HealthSyncTheme { NetworkMap(samplePeople().take(1), { opened = it }) }
        }
        // One person alone sits straight above "Me".
        rule.onNodeWithTag("network-map").performTouchInput { click(center - Offset(0f, minOf(width, height) * 0.42f * 0.78f)) }
        assertEquals("1", opened)
    }

    @Test
    fun networkPersonPage() = shot("network-person") {
        val people = samplePeople()
        network(NetworkUi(people = people, page = "person", personId = people.first().id))
    }

    @Test
    fun networkMapPage() = shot("network-map") {
        network(NetworkUi(people = samplePeople(), mode = "map"))
    }

    @androidx.compose.runtime.Composable
    private fun network(state: NetworkUi, onContacted: (String) -> Unit = {}) {
        NetworkScreen(
            state, {}, {}, {}, {}, { _ -> }, {}, {}, {}, {}, {}, {}, onClose = {}, onContacted = onContacted, today = today,
        )
    }

    private val today = LocalDate(2026, 11, 12)

    private fun samplePeople() = listOf(
        Person("1", "Alex Rivera", "Product at Northwind", "+1 555 010 1001", "alex@example.com", "Northwind", listOf("work"), "2026-11-02", "Talked about the training plan."),
        Person("2", "Sam Ortiz", "Engineering at Northwind", "", "sam@example.com", "Northwind", listOf("work"), "2026-10-20", ""),
        Person("3", "Riley Chen", "", "+1 555 010 1003", "", "Workshop", listOf("event"), "2026-09-14", ""),
        Person("4", "Jordan Lee", "", "", "", "Friend", emptyList(), null, "Met at a class."),
    )

    /** Sample data only (Alex, Sam, example.com). Images land in modules/network/build/outputs/roborazzi. */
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
