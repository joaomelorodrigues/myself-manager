package com.myself.app.network

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.myself.app.ui.theme.HealthSyncTheme
import java.io.File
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
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myself.app.TestApp::class)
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
    fun networkPersonPage() = shot("network-person") {
        val people = samplePeople()
        network(NetworkUi(people = people, page = "person", personId = people.first().id))
    }

    @Test
    fun networkMapPage() = shot("network-map") {
        network(NetworkUi(people = samplePeople(), mode = "map"))
    }

    @androidx.compose.runtime.Composable
    private fun network(state: NetworkUi) {
        NetworkScreen(
            state, {}, {}, {}, {}, { _ -> }, {}, {}, {}, {}, {}, {},
        )
    }

    private fun samplePeople() = listOf(
        Person("1", "Alex Rivera", "Product at Northwind", "+1 555 010 1001", "alex@example.com", "Northwind", listOf("work"), "2026-11-02", "Talked about the training plan."),
        Person("2", "Sam Ortiz", "Engineering at Northwind", "", "sam@example.com", "Northwind", listOf("work"), "2026-10-20", ""),
        Person("3", "Riley Chen", "", "+1 555 010 1003", "", "Workshop", listOf("event"), "2026-09-14", ""),
        Person("4", "Jordan Lee", "", "", "", "Friend", emptyList(), null, "Met at a class."),
    )

    /** Sample data only (Alex, Sam, example.com). Images land in modules/network/build/outputs/roborazzi. */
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
