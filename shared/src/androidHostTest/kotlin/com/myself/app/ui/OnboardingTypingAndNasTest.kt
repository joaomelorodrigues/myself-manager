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
        rule.onNodeWithContentDescription("Peso em quilos").assertDoesNotExist()

        // Tapping the big number turns it into a field holding the same value.
        tap("70")
        assertEquals("70", fieldText("Peso em quilos"))
        rule.onNodeWithText("Entre 30 e 200 kg").assertExists()

        type("Peso em quilos", "74,3")
        assertEquals("74,5 kg", state("Peso")) // the ruler moves to the nearest half kilo
        type("Peso em quilos", "250")
        rule.onNodeWithText("O peso vai de 30 a 200 kg.").assertExists()
        assertEquals("74,5 kg", state("Peso")) // a number out of range does not move it
        type("Peso em quilos", "25")
        rule.onNodeWithText("Entre 30 e 200 kg").assertExists() // could still be on its way
        tap("Continuar")
        rule.onNodeWithText("O peso vai de 30 a 200 kg.").assertExists() // so "Continuar" says why
        rule.onNodeWithContentDescription("Passo 4 de 7").assertExists()

        type("Peso em quilos", "81.5")
        assertEquals("81,5 kg", state("Peso"))
        tap("OK")
        rule.onNodeWithContentDescription("Peso em quilos").assertDoesNotExist()
        rule.onNodeWithText("81,5").assertExists()
        tap("Continuar")

        rule.onNodeWithContentDescription("Passo 5 de 7").assertExists()
        tap("escreve a altura")
        assertEquals("170", fieldText("Altura em centímetros"))
        type("Altura em centímetros", "1")
        assertEquals("170 cm", state("Altura"))
        type("Altura em centímetros", "183")
        assertEquals("183 cm", state("Altura")) // the wheel turns to it
        tap("Continuar") // straight from the field

        rule.onNodeWithContentDescription("Passo 6 de 7").assertExists()
        tap("Saltar")
        tap("Começar")
        assertTrue(done)
        val saved = ProfileStore(app.filesPath).read()
        assertEquals("81.5", saved.weightKg)
        assertEquals("183", saved.heightCm)
    }

    @Test
    fun movingTheRulerOrTheWheelByHandClosesTheField() {
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Weight, today, FakeNas { NasSignIn.Success("") }) } }
        tap("escreve o peso")
        type("Peso em quilos", "90")
        setProgress("Peso", 92.5f)
        rule.onNodeWithContentDescription("Peso em quilos").assertDoesNotExist()
        rule.onNodeWithText("92,5").assertExists()
        tap("Continuar")

        tap("escreve a altura")
        type("Altura em centímetros", "190")
        setProgress("Altura", 40f) // 160 cm
        rule.onNodeWithContentDescription("Altura em centímetros").assertDoesNotExist()
        assertEquals("160 cm", state("Altura"))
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
        rule.onNodeWithText("Endereço do NAS").performTextInput("Https://nas.example.com:5001")
        rule.onNodeWithText("Utilizador DSM").performTextInput("alex")
        rule.onNodeWithText("Palavra-passe DSM").performTextInput("segredo")
        tap("Ligar e começar")

        assertEquals("https://nas.example.com:5001", nas.saved.baseUrl)
        assertEquals("alex", nas.saved.username)
        assertEquals("segredo", nas.saved.password)
        assertEquals("/MyHealth", nas.saved.baseFolder)
        rule.onNodeWithText("Escreve o código da app de autenticação", substring = true).assertExists()
        rule.onNodeWithText("Confirmar código").assertIsNotEnabled()
        assertFalse(done)

        code("111111")
        rule.onNodeWithText("Confirmar código").assertIsEnabled()
        tap("Confirmar código")
        rule.onNodeWithText("Esse código não foi aceite", substring = true).assertExists()
        assertEquals("", fieldText("Código de 6 dígitos"))
        assertFalse(done)

        code("123456")
        tap("Confirmar código")
        rule.onNodeWithText("Ligado ao NAS").assertExists()
        rule.mainClock.advanceTimeBy(1500)
        rule.waitForIdle()
        assertTrue(done)
        assertEquals(listOf(null, "111111", "123456"), nas.codes)
        assertTrue(ProfileStore(app.filesPath).read().onboarded)
    }

    @Test
    fun nasErrorsAreInPlainPortugueseWithTryAgainAndAgoraNao() {
        var done = false
        val gate = CompletableDeferred<NasSignIn>()
        var calls = 0
        val nas = FakeNas {
            calls += 1
            if (calls == 1) gate.await() else NasSignIn.Failed("Synology login failed: wrong username or password.")
        }
        rule.setContent { HealthSyncTheme { OnboardingFlow({ done = true }, OnboardingStep.Nas, today, nas) } }
        rule.onNodeWithText("Endereço do NAS").performTextInput("https://nas.example.com:5001")
        rule.onNodeWithText("Utilizador DSM").performTextInput("alex")
        rule.onNodeWithText("Palavra-passe DSM").performTextInput("errada")
        tap("Ligar e começar")

        rule.onNodeWithText("A ligar ao NAS…").assertExists()
        rule.onNodeWithText("A ligar ao NAS…").assertIsNotEnabled()
        gate.complete(
            NasSignIn.Failed("Could not reach the NAS. It is only available on home Wi-Fi or while OpenVPN is connected.", unreachable = true),
        )
        rule.waitForIdle()
        rule.onNodeWithText("O NAS não está acessível. Os dados ficam no telemóvel.").assertExists()

        tap("Tentar outra vez")
        rule.onNodeWithText("O NAS não aceitou o nome ou a palavra-passe.").assertExists()
        assertFalse(done)

        tap("Agora não")
        assertTrue(done)
        assertEquals(listOf<String?>(null, null), nas.codes)
        // What was typed stays saved, for Definições to finish the connection later.
        assertEquals("https://nas.example.com:5001", nas.saved.baseUrl)
    }

    @Test
    fun backFromTheCodeShowsTheFormAgain() {
        val nas = FakeNas { NasSignIn.OtpRequired("Synology needs a one-time code.", revoked = false) }
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Nas, today, nas) } }
        rule.onNodeWithText("Endereço do NAS").performTextInput("https://nas.example.com:5001")
        rule.onNodeWithText("Utilizador DSM").performTextInput("alex")
        rule.onNodeWithText("Palavra-passe DSM").performTextInput("segredo")
        tap("Ligar e começar")
        rule.onNodeWithContentDescription("Código de 6 dígitos").assertExists()

        tap("Alterar os dados do NAS")
        rule.onNodeWithContentDescription("Código de 6 dígitos").assertDoesNotExist()
        rule.onNodeWithText("Ligar e começar").assertIsEnabled()
        rule.onNodeWithContentDescription("Passo 7 de 7").assertExists()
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
        rule.onNodeWithContentDescription("Código de 6 dígitos").performTextInput(digits)
        rule.waitForIdle()
    }

    private fun setProgress(label: String, value: Float) {
        rule.onNodeWithContentDescription(label).performSemanticsAction(SemanticsActions.SetProgress) { it(value) }
        rule.waitForIdle()
    }
}
