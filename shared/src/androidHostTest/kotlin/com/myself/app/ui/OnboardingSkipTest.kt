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
    fun continuarKeepsEachAnswerAndSaltarLeavesItBlank() {
        var done = false
        rule.setContent { HealthSyncTheme { OnboardingFlow({ done = true }, today = today) } }
        rule.onNodeWithText("Olá!").assertExists()
        rule.onNodeWithContentDescription("Voltar").assertDoesNotExist()
        rule.onNodeWithText("Saltar").assertDoesNotExist()
        tap("Vamos começar")

        rule.onNodeWithContentDescription("Passo 1 de 7").assertExists()
        rule.onNodeWithContentDescription("Nome").performTextInput("Ana Lima")
        tap("Continuar")

        rule.onNodeWithContentDescription("Passo 2 de 7").assertExists()
        rule.onNodeWithText("Prazer, Ana!", substring = true).assertExists()
        rule.onNodeWithText("Continuar").assertIsNotEnabled()
        tap("Feminino") // selects and moves on by itself
        rule.mainClock.advanceTimeBy(600)
        rule.waitForIdle()

        rule.onNodeWithContentDescription("Passo 3 de 7").assertExists()
        rule.onNodeWithText("36 anos").assertExists() // 1 Jan 1990 until the wheels move
        setWheel("Ano", 59f) // 1926 + 59
        setWheel("Mês", 2f) // março
        setWheel("Dia", 14f) // dia 15
        rule.onNodeWithText("41 anos").assertExists()
        tap("Continuar")

        rule.onNodeWithContentDescription("Passo 4 de 7").assertExists()
        setWheel("Peso", 81.5f)
        rule.onNodeWithText("81,5").assertExists()
        tap("Continuar")

        rule.onNodeWithContentDescription("Passo 5 de 7").assertExists()
        setWheel("Altura", 58f) // 178 cm, then skipped anyway
        tap("Saltar")

        rule.onNodeWithContentDescription("Passo 6 de 7").assertExists()
        rule.onNodeWithText("Continuar").assertIsNotEnabled()
        tap("Ganhar força")
        rule.onNodeWithText("Continuar").assertIsEnabled()
        tap("Continuar")

        rule.onNodeWithContentDescription("Passo 7 de 7").assertExists()
        rule.onNodeWithText("Endereço do NAS").assertExists()
        rule.onNodeWithText("Saltar").assertDoesNotExist()
        tap("Começar")

        assertTrue(done)
        val saved = ProfileStore(app.filesPath).read()
        assertEquals("Ana Lima", saved.name)
        assertEquals("F", saved.sex)
        assertEquals("1985-03-15", saved.birthDate)
        assertEquals("81.5", saved.weightKg)
        assertEquals("", saved.heightCm)
        assertEquals("Ganhar força", saved.goal)
        assertTrue(saved.onboarded)
    }

    @Test
    fun voltarGoesBackAndSaltarForgetsAnEarlierAnswer() {
        var done = false
        rule.setContent { HealthSyncTheme { OnboardingFlow({ done = true }, today = today) } }
        tap("Vamos começar")
        rule.onNodeWithContentDescription("Nome").performTextInput("Rui")
        tap("Continuar")
        rule.onNodeWithContentDescription("Passo 2 de 7").assertExists()

        tapIcon("Voltar")
        rule.onNodeWithContentDescription("Passo 1 de 7").assertExists()
        rule.onNodeWithContentDescription("Nome").assertTextEquals("Rui")
        tap("Saltar") // the name was answered, but skipping it now leaves it out

        tap("Prefiro não dizer")
        rule.onNodeWithContentDescription("Passo 3 de 7").assertExists()
        tap("Saltar") // birth date
        tap("Saltar") // weight
        tap("Continuar") // height: the wheel's 170 cm
        tapIcon("Voltar")
        rule.onNodeWithContentDescription("Passo 5 de 7").assertExists()
        tap("Continuar")
        tap("Saltar") // goal
        tap("Começar")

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
        tap("Vamos começar")
        tapIcon("Voltar")
        rule.onNodeWithText("Olá!").assertExists()
        rule.onNodeWithContentDescription("Voltar").assertDoesNotExist()
    }

    @Test
    fun emptyNameContinuesLikeSaltarAndAgoraNaoFinishesWithoutTheNas() {
        var done = false
        rule.setContent { HealthSyncTheme { OnboardingFlow({ done = true }, today = today) } }
        tap("Vamos começar")
        tap("Continuar") // nothing typed: same as skipping the name
        rule.onNodeWithContentDescription("Passo 2 de 7").assertExists()
        repeat(5) { tap("Saltar") }

        rule.onNodeWithText("Endereço do NAS").performTextInput("ftp://nas.example.com")
        rule.onNodeWithText("Utilizador DSM").performTextInput("alex")
        rule.onNodeWithText("Palavra-passe DSM").performTextInput("segredo")
        tap("Ligar e começar")
        rule.onNodeWithText("O endereço do NAS tem de começar por http:// ou https://.").assertExists()
        assertFalse(done)

        tap("Agora não")
        assertTrue(done)
        val saved = ProfileStore(app.filesPath).read()
        assertEquals("", saved.name)
        assertTrue(saved.onboarded)
    }

    @Test
    fun theWheelsClampTheDateAndDraggedPickersSaveWhatTheyShow() {
        var done = false
        rule.setContent { HealthSyncTheme { OnboardingFlow({ done = true }, OnboardingStep.Birth, today) } }
        setWheel("Dia", 30f) // 31 jan 1990
        setWheel("Mês", 1f) // fevereiro has no 31st
        assertEquals("28", state("Dia"))
        setWheel("Ano", 100f) // 2026
        setWheel("Mês", 11f) // dezembro 2026 has not come yet
        assertEquals("nov", state("Mês"))
        assertEquals("12", state("Dia"))
        rule.onNodeWithText("0 anos").assertExists()
        setWheel("Ano", 64f) // 1990
        rule.onNodeWithText("36 anos").assertExists()
        tap("Continuar")

        rule.onNodeWithContentDescription("Peso").performTouchInput {
            swipeLeft(startX = right - 10f, endX = centerX, durationMillis = 400)
        }
        rule.waitForIdle()
        val weight = state("Peso").removeSuffix(" kg")
        assertTrue(weight != "70")
        rule.onNodeWithText(weight).assertExists() // the big number follows the ruler
        tap("Continuar")

        rule.onNodeWithContentDescription("Altura").performTouchInput {
            swipeUp(startY = bottom - 10f, endY = centerY, durationMillis = 300)
        }
        rule.waitForIdle()
        val height = state("Altura").removeSuffix(" cm")
        assertTrue(height != "170")
        tap("Continuar")
        tap("Saltar")
        tap("Começar")

        assertTrue(done)
        val saved = ProfileStore(app.filesPath).read()
        assertEquals("1990-11-12", saved.birthDate)
        assertEquals(weight.replace(',', '.'), saved.weightKg)
        assertEquals(0.0, (saved.weightKg.toDouble() * 2) % 1.0, 1e-9)
        assertEquals(height, saved.heightCm)
    }

    @Test
    fun anEarlierProfileOnlySetsWhereTheInputsStart() {
        ProfileStore(app.filesPath).write(
            com.myself.app.settings.UserProfile("Sam", "M", "1985-03-15", "182", "81.5", "correr", onboarded = false),
        )
        var done = false
        rule.setContent { HealthSyncTheme { OnboardingFlow({ done = true }, today = today) } }
        tap("Vamos começar")
        rule.onNodeWithContentDescription("Nome").assertTextEquals("Sam")
        tap("Saltar")
        tap("Saltar")
        assertEquals("1985", state("Ano"))
        rule.onNodeWithText("41 anos").assertExists()
        tap("Continuar")
        assertEquals("81,5 kg", state("Peso"))
        tap("Saltar")
        assertEquals("182 cm", state("Altura"))
        tap("Continuar")
        rule.onNodeWithContentDescription("O teu objetivo").assertTextEquals("correr")
        tap("Continuar")
        tap("Começar")

        assertTrue(done)
        val saved = ProfileStore(app.filesPath).read()
        assertEquals("", saved.name)
        assertEquals("", saved.sex)
        assertEquals("1985-03-15", saved.birthDate)
        assertEquals("", saved.weightKg)
        assertEquals("182", saved.heightCm)
        assertEquals("correr", saved.goal)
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
