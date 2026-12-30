package com.myselfmanager.app.ui

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.myselfmanager.app.modules.Modules
import com.myselfmanager.app.server.CLOUD_ADDRESS
import com.myselfmanager.app.server.ServerAccounts
import com.myselfmanager.app.server.ServerSettings
import com.myselfmanager.app.server.ServerWiring
import com.myselfmanager.app.server.SignInCancelled
import com.myselfmanager.app.server.SignInProvider
import com.myselfmanager.app.server.Tokens
import com.myselfmanager.app.server.serverSettings
import com.myselfmanager.app.settings.ProfileStore
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.sharelink.AuthConfig
import com.myselfmanager.app.testing.FakeServer
import com.myselfmanager.app.platform.MemoryPrefs
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The onboarding's first step: an account is offered, never needed, and one in use skips the questions. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class, qualifiers = "w390dp-h844dp")
class OnboardingAccountTest {
    @get:Rule
    val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val server = FakeServer()
    private val asked = mutableListOf<Boolean>()
    private var closed = false
    private var done = false
    private val accounts = ServerAccounts(MemoryPrefs(), object : SignInProvider {
        override suspend fun signIn(config: AuthConfig, create: Boolean): Tokens {
            asked += create
            if (closed) throw SignInCancelled()
            return Tokens("alex", "refresh", null, 300)
        }
        override suspend fun refresh(config: AuthConfig, refreshToken: String) = Tokens("alex", "refresh", null, 300)
        override suspend fun signOut(config: AuthConfig, refreshToken: String) {}
    }, http = { _ -> server.http() })

    @Before
    fun setUp() {
        server.user("alex", "Alex")
        ServerWiring.http = { _ -> server.http() }
        ServerWiring.accounts = { accounts }
        rule.setContent { HealthSyncTheme { OnboardingFlow({ done = true }, OnboardingStep.Account, LocalDate(2026, 11, 12)) } }
    }

    @After
    fun tearDown() {
        ServerWiring.reset()
        Modules.all.forEach { app.serverSettings().save(it.id, ServerSettings()) }
    }

    private fun waitFor(text: String) = rule.waitUntil(5_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun servers() = Modules.all.filter { it.server != null }.map { app.serverSettings().get(it.id).address }.toSet()

    /** The questions after the account, all skipped. */
    private fun skipTheQuestions() = repeat(7) {
        rule.onNodeWithText("Skip").performClick()
        rule.waitForIdle()
    }

    private fun tap(text: String) {
        rule.onNodeWithText(text).performClick()
        rule.waitForIdle()
    }

    @Test
    fun skippedNothingHasAServer() {
        tap("Skip")
        assertFalse(done)
        skipTheQuestions()
        assertTrue(done)
        assertEquals(setOf(""), servers())
        assertTrue(asked.isEmpty())
    }

    @Test
    fun aNewAccountGoesOnToTheQuestionsThenEveryModuleIsOnTheCloud() {
        tap("Create account")
        waitFor("Signed in as Alex")
        assertEquals(listOf(true), asked)
        // The account is there a moment before the button wakes up.
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Continue") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        tap("Continue")
        assertFalse(done)
        skipTheQuestions()
        assertTrue(done)
        assertEquals(setOf(CLOUD_ADDRESS), servers())
    }

    @Test
    fun anAccountInUseGoesStraightIntoTheApp() {
        server.personal("alex", "tasks")
        tap("Use another server")
        rule.onNodeWithTag("onboarding-server").performTextInput("home.test")
        tap("I have an account")
        waitFor("Welcome back, Alex")
        tap("Start")
        assertTrue(done)
        assertEquals(listOf(false), asked)
        assertEquals(setOf("https://home.test"), servers())
        assertEquals("Alex", ProfileStore(app.filesPath).read().name)
    }

    @Test
    fun closingTheBrowserLeavesTheChoiceOpen() {
        closed = true
        tap("Create account")
        waitFor("Created your account already?")
        tap("Skip")
        skipTheQuestions()
        assertTrue(done)
        assertEquals(setOf(""), servers())
    }
}
