package com.myself.app.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.myself.app.platform.filesPath
import com.myself.app.settings.ProfileStore
import com.myself.app.ui.theme.HealthSyncTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test
    fun saltarSkipsTheChecksAndVoltarGoesBack() {
        var done = false
        rule.setContent { HealthSyncTheme { OnboardingScreen { done = true } } }
        rule.onNodeWithContentDescription("Passo 1 de 2").assertExists()
        rule.onNodeWithText("Nome").performTextInput("Ana")
        rule.onNodeWithText("Altura (cm)").performTextInput("1.78")
        tap("Continuar")
        rule.onNodeWithText("A altura vai de 100 a 250 cm.").assertExists()

        tap("Saltar")
        rule.onNodeWithContentDescription("Passo 2 de 2").assertExists()
        rule.onNodeWithText("Endereço do NAS").assertExists()
        rule.onNodeWithText("Saltar").assertDoesNotExist()
        rule.onNodeWithText("A altura vai de 100 a 250 cm.").assertDoesNotExist()

        tap("Voltar")
        rule.onNodeWithContentDescription("Passo 1 de 2").assertExists()
        rule.onNodeWithText("Voltar").assertDoesNotExist()

        tap("Saltar")
        tap("Começar")
        assertTrue(done)
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val saved = ProfileStore(app.filesPath).read()
        assertEquals("Ana", saved.name)
        assertEquals("", saved.heightCm)
        assertTrue(saved.onboarded)
    }

    @Test
    fun agoraNaoFinishesWithoutTheNasEvenWhenItIsFilledIn() {
        var done = false
        rule.setContent { HealthSyncTheme { OnboardingScreen { done = true } } }
        tap("Saltar")
        rule.onNodeWithText("Endereço do NAS").performTextInput("ftp://nas.example.com")
        rule.onNodeWithText("Utilizador DSM").performTextInput("alex")
        rule.onNodeWithText("Palavra-passe DSM").performTextInput("segredo")
        tap("Ligar e começar")
        rule.onNodeWithText("O endereço do NAS tem de começar por http:// ou https://.").assertExists()
        assertTrue(!done)

        tap("Agora não")
        assertTrue(done)
    }

    private fun tap(text: String) {
        rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }
}
