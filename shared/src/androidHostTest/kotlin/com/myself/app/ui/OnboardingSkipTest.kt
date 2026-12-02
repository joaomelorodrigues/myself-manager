package com.myself.app.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.myself.app.platform.filesPath
import com.myself.app.settings.ProfileStore
import com.myself.app.ui.theme.HealthSyncTheme
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class, qualifiers = "w390dp-h844dp")
class OnboardingSkipTest {
    @get:Rule
    val rule = createComposeRule()

    private val today = LocalDate(2026, 11, 12)
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Before
    fun clean() {
        ProfileStore(app.filesPath).write(com.myself.app.settings.UserProfile())
    }

    @Test
    fun continueKeepsEachAnswerAndSkipLeavesItBlank() {
        var done = false
        rule.setContent { HealthSyncTheme { OnboardingFlow({ done = true }, today = today) } }
        rule.onNodeWithText("Hello!").assertExists()
        rule.onNodeWithContentDescription("Back").assertDoesNotExist()
        rule.onNodeWithText("Skip").assertDoesNotExist()
        tap("Let's start")

        rule.onNodeWithContentDescription("Step 1 of 8").assertExists()
        rule.onNodeWithContentDescription("Name").performTextInput("Ana Lima")
        tap("Continue")

        rule.onNodeWithContentDescription("Step 2 of 8").assertExists()
        rule.onNodeWithText("Nice to meet you, Ana!", substring = true).assertExists()
        rule.onNodeWithText("Continue").assertIsNotEnabled()
        tap("Female") // selects and moves on by itself
        rule.mainClock.advanceTimeBy(600)
        rule.waitForIdle()

        rule.onNodeWithContentDescription("Step 3 of 8").assertExists()
        rule.onNodeWithText("36 years").assertExists() // 1 Jan 1990 until the wheels move
        setWheel("Year", 59f) // 1926 + 59
        setWheel("Month", 2f) // March
        setWheel("Day", 14f) // the 15th
        rule.onNodeWithText("41 years").assertExists()
        tap("Continue")

        rule.onNodeWithContentDescription("Step 4 of 8").assertExists()
        setWheel("Weight", 81.5f)
        rule.onNodeWithText("81.5").assertExists()
        tap("Continue")

        rule.onNodeWithContentDescription("Step 5 of 8").assertExists()
        setWheel("Height", 58f) // 178 cm, then skipped anyway
        tap("Skip")

        rule.onNodeWithContentDescription("Step 6 of 8").assertExists()
        rule.onNodeWithText("Continue").assertIsNotEnabled()
        tap("Get stronger")
        rule.onNodeWithText("Continue").assertIsEnabled()
        tap("Continue")

        rule.onNodeWithContentDescription("Step 7 of 8").assertExists()
        rule.onNodeWithText("What will you ", substring = true).assertExists()
        tap("Continue")

        rule.onNodeWithContentDescription("Step 8 of 8").assertExists()
        rule.onNodeWithText("NAS address").assertExists()
        rule.onNodeWithText("Skip").assertDoesNotExist()
        tap("Start")

        assertTrue(done)
        val saved = ProfileStore(app.filesPath).read()
        assertEquals("Ana Lima", saved.name)
        assertEquals("F", saved.sex)
        assertEquals("1985-03-15", saved.birthDate)
        assertEquals("81.5", saved.weightKg)
        assertEquals("", saved.heightCm)
        assertEquals("Get stronger", saved.goal)
        assertTrue(saved.onboarded)
    }

    @Test
    fun backGoesBackAndSkipForgetsAnEarlierAnswer() {
        var done = false
        rule.setContent { HealthSyncTheme { OnboardingFlow({ done = true }, today = today) } }
        tap("Let's start")
        rule.onNodeWithContentDescription("Name").performTextInput("Rui")
        tap("Continue")
        rule.onNodeWithContentDescription("Step 2 of 8").assertExists()

        tapIcon("Back")
        rule.onNodeWithContentDescription("Step 1 of 8").assertExists()
        rule.onNodeWithContentDescription("Name").assertTextEquals("Rui")
        tap("Skip") // the name was answered, but skipping it now leaves it out

        tap("Prefer not to say")
        rule.onNodeWithContentDescription("Step 3 of 8").assertExists()
        tap("Skip") // birth date
        tap("Skip") // weight
        tap("Continue") // height: the wheel's 170 cm
        tapIcon("Back")
        rule.onNodeWithContentDescription("Step 5 of 8").assertExists()
        tap("Continue")
        tap("Skip") // goal
        tap("Continue") // modules: all of them
        tap("Start")

        assertTrue(done)
        val saved = ProfileStore(app.filesPath).read()
        assertEquals("", saved.name)
        assertEquals("", saved.sex)
        assertEquals("", saved.birthDate)
        assertEquals("", saved.weightKg)
        assertEquals("170", saved.heightCm)
        assertEquals("", saved.goal)
        assertTrue(saved.onboarded)
    }

    @Test
    fun backFromTheFirstQuestionShowsTheWelcomeAgain() {
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, today = today) } }
        tap("Let's start")
        tapIcon("Back")
        rule.onNodeWithText("Hello!").assertExists()
        rule.onNodeWithContentDescription("Back").assertDoesNotExist()
    }

    @Test
    fun emptyNameContinuesLikeSkipAndNotNowFinishesWithoutTheNas() {
        var done = false
        rule.setContent { HealthSyncTheme { OnboardingFlow({ done = true }, today = today) } }
        tap("Let's start")
        tap("Continue") // nothing typed: same as skipping the name
        rule.onNodeWithContentDescription("Step 2 of 8").assertExists()
        repeat(6) { tap("Skip") } // the questions, then the modules (all of them)

        rule.onNodeWithText("NAS address").performTextInput("ftp://nas.example.com")
        rule.onNodeWithText("DSM username").performTextInput("alex")
        rule.onNodeWithText("DSM password").performTextInput("secret")
        tap("Connect and start")
        rule.onNodeWithText("The NAS address must start with http:// or https://.").assertExists()
        assertFalse(done)

        tap("Not now")
        assertTrue(done)
        val saved = ProfileStore(app.filesPath).read()
        assertEquals("", saved.name)
        assertTrue(saved.onboarded)
    }

    @Test
    fun theWheelsClampTheDateAndDraggedPickersSaveWhatTheyShow() {
        var done = false
        rule.setContent { HealthSyncTheme { OnboardingFlow({ done = true }, OnboardingStep.Birth, today) } }
        setWheel("Day", 30f) // 31 Jan 1990
        setWheel("Month", 1f) // February has no 31st
        assertEquals("28", state("Day"))
        setWheel("Year", 100f) // 2026
        setWheel("Month", 11f) // December 2026 has not come yet
        assertEquals("Nov", state("Month"))
        assertEquals("12", state("Day"))
        rule.onNodeWithText("0 years").assertExists()
        setWheel("Year", 64f) // 1990
        rule.onNodeWithText("36 years").assertExists()
        tap("Continue")

        rule.onNodeWithContentDescription("Weight").performTouchInput {
            swipeLeft(startX = right - 10f, endX = centerX, durationMillis = 400)
        }
        rule.waitForIdle()
        val weight = state("Weight").removeSuffix(" kg")
        assertTrue(weight != "70")
        rule.onNodeWithText(weight).assertExists() // the big number follows the ruler
        tap("Continue")

        rule.onNodeWithContentDescription("Height").performTouchInput {
            swipeUp(startY = bottom - 10f, endY = centerY, durationMillis = 300)
        }
        rule.waitForIdle()
        val height = state("Height").removeSuffix(" cm")
        assertTrue(height != "170")
        tap("Continue")
        tap("Skip")
        tap("Continue") // modules
        tap("Start")

        assertTrue(done)
        val saved = ProfileStore(app.filesPath).read()
        assertEquals("1990-11-12", saved.birthDate)
        assertEquals(weight, saved.weightKg)
        assertEquals(0.0, (saved.weightKg.toDouble() * 2) % 1.0, 1e-9)
        assertEquals(height, saved.heightCm)
    }

    @Test
    fun anEarlierProfileOnlySetsWhereTheInputsStart() {
        ProfileStore(app.filesPath).write(
            com.myself.app.settings.UserProfile("Sam", "M", "1985-03-15", "182", "81.5", "running", onboarded = false),
        )
        var done = false
        rule.setContent { HealthSyncTheme { OnboardingFlow({ done = true }, today = today) } }
        tap("Let's start")
        rule.onNodeWithContentDescription("Name").assertTextEquals("Sam")
        tap("Skip")
        tap("Skip")
        assertEquals("1985", state("Year"))
        rule.onNodeWithText("41 years").assertExists()
        tap("Continue")
        assertEquals("81.5 kg", state("Weight"))
        tap("Skip")
        assertEquals("182 cm", state("Height"))
        tap("Continue")
        rule.onNodeWithContentDescription("Your goal").assertTextEquals("running")
        tap("Continue")
        tap("Continue") // modules
        tap("Start")

        assertTrue(done)
        val saved = ProfileStore(app.filesPath).read()
        assertEquals("", saved.name)
        assertEquals("", saved.sex)
        assertEquals("1985-03-15", saved.birthDate)
        assertEquals("", saved.weightKg)
        assertEquals("182", saved.heightCm)
        assertEquals("running", saved.goal)
        assertTrue(saved.onboarded)
    }

    private fun state(label: String): String =
        rule.onNodeWithContentDescription(label).fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    private fun tap(text: String) {
        rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private fun tapIcon(description: String) {
        rule.onNodeWithContentDescription(description).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private fun setWheel(label: String, value: Float) {
        rule.onNodeWithContentDescription(label).performSemanticsAction(SemanticsActions.SetProgress) { it(value) }
        rule.waitForIdle()
    }
}
