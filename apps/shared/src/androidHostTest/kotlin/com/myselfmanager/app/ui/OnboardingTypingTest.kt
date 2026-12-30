package com.myselfmanager.app.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.settings.ProfileStore
import com.myselfmanager.app.settings.UserProfile
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class, qualifiers = "w390dp-h844dp")
class OnboardingTypingTest {
    @get:Rule
    val rule = createComposeRule()

    private val today = LocalDate(2026, 11, 12)
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Before
    fun clean() {
        ProfileStore(app.filesPath).write(UserProfile())
    }

    @Test
    fun weightAndHeightCanBeTypedAndThePickersFollow() {
        var done = false
        rule.setContent { HealthSyncTheme { OnboardingFlow({ done = true }, OnboardingStep.Weight, today) } }
        rule.onNodeWithContentDescription("Weight in kilograms").assertDoesNotExist()

        // Tapping the big number turns it into a field holding the same value.
        tap("70")
        assertEquals("70", fieldText("Weight in kilograms"))
        rule.onNodeWithText("Between 30 and 200 kg").assertExists()

        type("Weight in kilograms", "74.3")
        assertEquals("74.5 kg", state("Weight")) // the ruler moves to the nearest half kilo
        type("Weight in kilograms", "250")
        rule.onNodeWithText("Weight must be 30 to 200 kg.").assertExists()
        assertEquals("74.5 kg", state("Weight")) // a number out of range does not move it
        type("Weight in kilograms", "25")
        rule.onNodeWithText("Between 30 and 200 kg").assertExists() // could still be on its way
        tap("Continue")
        rule.onNodeWithText("Weight must be 30 to 200 kg.").assertExists() // so "Continue" says why
        rule.onNodeWithContentDescription("Step 4 of 7").assertExists()

        type("Weight in kilograms", "81.5")
        assertEquals("81.5 kg", state("Weight"))
        tap("OK")
        rule.onNodeWithContentDescription("Weight in kilograms").assertDoesNotExist()
        rule.onNodeWithText("81.5").assertExists()
        tap("Continue")

        rule.onNodeWithContentDescription("Step 5 of 7").assertExists()
        tap("type your height")
        assertEquals("170", fieldText("Height in centimetres"))
        type("Height in centimetres", "1")
        assertEquals("170 cm", state("Height"))
        type("Height in centimetres", "183")
        assertEquals("183 cm", state("Height")) // the wheel turns to it
        tap("Continue") // straight from the field

        rule.onNodeWithContentDescription("Step 6 of 7").assertExists()
        tap("Skip")
        tap("Start") // modules
        assertTrue(done)
        val saved = ProfileStore(app.filesPath).read()
        assertEquals("81.5", saved.weightKg)
        assertEquals("183", saved.heightCm)
    }

    @Test
    fun movingTheRulerOrTheWheelByHandClosesTheField() {
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Weight, today) } }
        tap("type your weight")
        type("Weight in kilograms", "90")
        setProgress("Weight", 92.5f)
        rule.onNodeWithContentDescription("Weight in kilograms").assertDoesNotExist()
        rule.onNodeWithText("92.5").assertExists()
        tap("Continue")

        tap("type your height")
        type("Height in centimetres", "190")
        setProgress("Height", 40f) // 160 cm
        rule.onNodeWithContentDescription("Height in centimetres").assertDoesNotExist()
        assertEquals("160 cm", state("Height"))
    }

    private fun state(label: String): String =
        rule.onNodeWithContentDescription(label).fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    private fun tap(text: String) {
        rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private fun type(field: String, text: String) {
        rule.onNodeWithContentDescription(field).performTextReplacement(text)
        rule.waitForIdle()
    }

    private fun fieldText(label: String): String =
        rule.onNodeWithContentDescription(label).fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    private fun setProgress(label: String, value: Float) {
        rule.onNodeWithContentDescription(label).performSemanticsAction(SemanticsActions.SetProgress) { it(value) }
        rule.waitForIdle()
    }
}
