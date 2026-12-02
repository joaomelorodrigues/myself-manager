package com.myself.app.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.myself.app.platform.filesPath
import com.myself.app.settings.NasSettings
import com.myself.app.settings.ProfileStore
import com.myself.app.settings.UserProfile
import com.myself.app.sync.NasSignIn
import com.myself.app.ui.theme.HealthSyncTheme
import com.myself.app.workout.simpleMessage
import kotlinx.coroutines.CompletableDeferred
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

/** Settings kept in memory and DSM answers scripted per call: nothing reaches a real NAS. */
internal class FakeNas(private val reply: suspend (code: String?) -> NasSignIn) : OnboardingNas {
    var saved: NasSettings = NasSettings.defaults()
    val codes = mutableListOf<String?>()

    override fun save(change: (NasSettings) -> NasSettings) {
        saved = change(saved)
    }

    override suspend fun signIn(code: String?): NasSignIn {
        codes += code
        return reply(code)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class, qualifiers = "w390dp-h844dp")
class OnboardingTypingAndNasTest {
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
        rule.setContent { HealthSyncTheme { OnboardingFlow({ done = true }, OnboardingStep.Weight, today, FakeNas { NasSignIn.Success("") }) } }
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
        rule.onNodeWithContentDescription("Step 4 of 8").assertExists()

        type("Weight in kilograms", "81.5")
        assertEquals("81.5 kg", state("Weight"))
        tap("OK")
        rule.onNodeWithContentDescription("Weight in kilograms").assertDoesNotExist()
        rule.onNodeWithText("81.5").assertExists()
        tap("Continue")

        rule.onNodeWithContentDescription("Step 5 of 8").assertExists()
        tap("type your height")
        assertEquals("170", fieldText("Height in centimetres"))
        type("Height in centimetres", "1")
        assertEquals("170 cm", state("Height"))
        type("Height in centimetres", "183")
        assertEquals("183 cm", state("Height")) // the wheel turns to it
        tap("Continue") // straight from the field

        rule.onNodeWithContentDescription("Step 6 of 8").assertExists()
        tap("Skip")
        tap("Continue") // modules
        tap("Start")
        assertTrue(done)
        val saved = ProfileStore(app.filesPath).read()
        assertEquals("81.5", saved.weightKg)
        assertEquals("183", saved.heightCm)
    }

    @Test
    fun movingTheRulerOrTheWheelByHandClosesTheField() {
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Weight, today, FakeNas { NasSignIn.Success("") }) } }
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

    @Test
    fun nasStepAsksForTheCodeRightAwayAndFinishesOnceDsmTrustsThePhone() {
        var done = false
        val nas = FakeNas { code ->
            when (code) {
                null -> NasSignIn.OtpRequired("Synology needs a one-time code.", revoked = false)
                "123456" -> NasSignIn.Success("Connected to https://nas.example.com:5001 as alex.")
                else -> NasSignIn.OtpRequired("Synology rejected that one-time code.", revoked = false)
            }
        }
        rule.setContent { HealthSyncTheme { OnboardingFlow({ done = true }, OnboardingStep.Nas, today, nas) } }
        // The keyboard capitalised the first letter: still accepted, stored in lowercase.
        rule.onNodeWithText("NAS address").performTextInput("Https://nas.example.com:5001")
        rule.onNodeWithText("DSM username").performTextInput("alex")
        rule.onNodeWithText("DSM password").performTextInput("secret")
        tap("Connect and start")

        assertEquals("https://nas.example.com:5001", nas.saved.baseUrl)
        assertEquals("alex", nas.saved.username)
        assertEquals("secret", nas.saved.password)
        assertEquals("/MyHealth", nas.saved.baseFolder)
        rule.onNodeWithText("Type the code from your authenticator app", substring = true).assertExists()
        rule.onNodeWithText("Confirm code").assertIsNotEnabled()
        assertFalse(done)

        code("111111")
        rule.onNodeWithText("Confirm code").assertIsEnabled()
        tap("Confirm code")
        rule.onNodeWithText("That code wasn't accepted", substring = true).assertExists()
        assertEquals("", fieldText("6-digit code"))
        assertFalse(done)

        code("123456")
        tap("Confirm code")
        rule.onNodeWithText("Connected to the NAS").assertExists()
        rule.mainClock.advanceTimeBy(1500)
        rule.waitForIdle()
        assertTrue(done)
        assertEquals(listOf(null, "111111", "123456"), nas.codes)
        assertTrue(ProfileStore(app.filesPath).read().onboarded)
    }

    @Test
    fun nasErrorsAreInPlainWordsWithTryAgainAndNotNow() {
        var done = false
        val gate = CompletableDeferred<NasSignIn>()
        var calls = 0
        val nas = FakeNas {
            calls += 1
            if (calls == 1) gate.await() else NasSignIn.Failed("Synology login failed: wrong username or password.")
        }
        rule.setContent { HealthSyncTheme { OnboardingFlow({ done = true }, OnboardingStep.Nas, today, nas) } }
        rule.onNodeWithText("NAS address").performTextInput("https://nas.example.com:5001")
        rule.onNodeWithText("DSM username").performTextInput("alex")
        rule.onNodeWithText("DSM password").performTextInput("wrong")
        tap("Connect and start")

        rule.onNodeWithText("Connecting to the NAS…").assertExists()
        rule.onNodeWithText("Connecting to the NAS…").assertIsNotEnabled()
        gate.complete(
            NasSignIn.Failed("Could not reach the NAS. It is only available on home Wi-Fi or while OpenVPN is connected.", unreachable = true),
        )
        rule.waitForIdle()
        // The plain wording is simpleMessage's (Workout's); the screen shows it in place of DSM's.
        rule.onNodeWithText(simpleMessage("Could not reach the NAS. It is only available on home Wi-Fi or while OpenVPN is connected.")).assertExists()

        tap("Try again")
        rule.onNodeWithText(simpleMessage("Synology login failed: wrong username or password.")).assertExists()
        assertFalse(done)

        tap("Not now")
        assertTrue(done)
        assertEquals(listOf<String?>(null, null), nas.codes)
        // What was typed stays saved, for Settings to finish the connection later.
        assertEquals("https://nas.example.com:5001", nas.saved.baseUrl)
    }

    @Test
    fun backFromTheCodeShowsTheFormAgain() {
        val nas = FakeNas { NasSignIn.OtpRequired("Synology needs a one-time code.", revoked = false) }
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Nas, today, nas) } }
        rule.onNodeWithText("NAS address").performTextInput("https://nas.example.com:5001")
        rule.onNodeWithText("DSM username").performTextInput("alex")
        rule.onNodeWithText("DSM password").performTextInput("secret")
        tap("Connect and start")
        rule.onNodeWithContentDescription("6-digit code").assertExists()

        tap("Change the NAS details")
        rule.onNodeWithContentDescription("6-digit code").assertDoesNotExist()
        rule.onNodeWithText("Connect and start").assertIsEnabled()
        rule.onNodeWithContentDescription("Step 8 of 8").assertExists()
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

    private fun code(digits: String) {
        rule.onNodeWithContentDescription("6-digit code").performTextInput(digits)
        rule.waitForIdle()
    }

    private fun setProgress(label: String, value: Float) {
        rule.onNodeWithContentDescription(label).performSemanticsAction(SemanticsActions.SetProgress) { it(value) }
        rule.waitForIdle()
    }
}
