package com.myselfmanager.app.network

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.myselfmanager.app.platform.localDateNow
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
class NetworkDatePickTest {
    @get:Rule
    val rule = createComposeRule()

    private fun run(initial: String?): String? {
        var last: String? = "unset"
        rule.setContent {
            var draft by remember { mutableStateOf(PersonDraft(name = "A", lastContact = initial)) }
            HealthSyncTheme {
                NetworkScreen(NetworkUi(page = "edit", draft = draft), {}, {}, {}, {}, { draft = it; last = it.lastContact }, {}, {}, {}, {}, {}, {})
            }
        }
        if (initial == null) rule.onNodeWithText("More details").performClick()
        rule.onNodeWithText("Last contact", substring = true).performClick()
        rule.waitForIdle()
        rule.onNodeWithText("OK").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("OK").assertDoesNotExist()
        return last
    }

    @Test
    fun okWithoutChangingPicksToday() {
        assertEquals(localDateNow().toString(), run(null))
    }

    @Test
    fun aSavedDateComesBackUnchanged() {
        assertEquals("2026-03-29", run("2026-03-29"))
    }

    @Test
    fun cancelKeepsTheDraft() {
        var last: String? = "unset"
        rule.setContent {
            HealthSyncTheme {
                NetworkScreen(NetworkUi(page = "edit"), {}, {}, {}, {}, { last = it.lastContact }, {}, {}, {}, {}, {}, {})
            }
        }
        rule.onNodeWithText("More details").performClick()
        rule.onNodeWithText("Last contact").performClick()
        rule.onNodeWithText("Cancel").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Cancel").assertDoesNotExist()
        assertEquals("unset", last)
    }
}
