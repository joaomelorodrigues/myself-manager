package com.myself.app.server

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.core.app.ApplicationProvider
import com.myself.app.modules.Modules
import com.myself.app.modules.moduleSwitches
import com.myself.app.modules.nasProblems
import com.myself.app.platform.MemoryPrefs
import com.myself.app.platform.PlatformContext
import com.myself.app.sharelink.AuthConfig
import com.myself.app.sharelink.JoinLink
import com.myself.app.sharelink.Role
import com.myself.app.sharelink.Space
import com.myself.app.testing.FAKE_SERVER_URL
import com.myself.app.testing.FakeModule
import com.myself.app.testing.FakeServer
import com.myself.app.ui.AppEvents
import com.myself.app.ui.theme.HealthSyncTheme
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A module's Server group (its server, who is signed in there, "Sync now") and an invite opened
 * from its link, with the app's own parts on a fake server.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi")
class ServerUiTest {
    @get:Rule
    val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val server = FakeServer()
    private val opened = mutableListOf<String>()

    /** A copy that keeps nothing: what is synced doesn't matter here. */
    private val nothing = object : EntrySource {
        override val collections = setOf("item")
        override fun read() = emptyMap<EntryKey, JsonElement>()
        override fun write(changes: Map<EntryKey, JsonElement?>) {}
    }

    private val sharing = object : ModuleSharing {
        override val kind = "list"
        override val noun = "list"
        override fun kept(context: PlatformContext) = emptySet<String>()
        override fun source(context: PlatformContext, space: Space) = nothing
        override fun gone(context: PlatformContext, spaceId: String) {}
        override fun open(spaceId: String) {
            opened += spaceId
        }
        override fun cantJoin(context: PlatformContext) = blocked
    }

    /** Why the module can't take another space now, as Meal Planner says it in a household. */
    private var blocked: String? = null

    private lateinit var module: FakeModule
    private val accounts = ServerAccounts(MemoryPrefs(), object : SignInProvider {
        override suspend fun signIn(config: AuthConfig, trustSelfSigned: Boolean) = Tokens("alex", "refresh", null, 300)
        override suspend fun refresh(config: AuthConfig, refreshToken: String, trustSelfSigned: Boolean) = Tokens("alex", "refresh", null, 300)
        override suspend fun signOut(config: AuthConfig, refreshToken: String, trustSelfSigned: Boolean) {}
    }, http = { _, _ -> server.http() })

    @Before
    fun setUp() {
        server.user("alex", "Alex")
        module = FakeModule("lists", server = DocumentServer({ module }, { nothing }, sharing))
        Modules.install(listOf(module))
        ServerWiring.http = { _, _ -> server.http() }
        ServerWiring.accounts = { accounts }
    }

    @After
    fun tearDown() {
        ServerWiring.reset()
        app.serverSettings().save(module.id, ServerSettings())
        app.nasProblems().clear(module.id)
        AppEvents.join.value = null
        AppEvents.openModule.value = null
    }

    private fun settle() {
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
    }

    @Test
    fun aModuleWithNoServerTakesOneThenAsksToSignIn() {
        rule.setContent { HealthSyncTheme { ModuleServerSettings(module) } }
        rule.onNodeWithText("No server for Lists", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Address").performTextInput("server.test:4010")
        rule.onNodeWithText("Save").performClick()
        settle()
        assertEquals("http://server.test:4010", app.serverSettings().get(module.id).address)
        rule.onNodeWithTag("server-address").assertIsDisplayed()
        rule.onNodeWithTag("server-sign-in").assertIsDisplayed()
    }

    @Test
    fun signedInItSaysWhoAndOffersSyncNow() {
        app.serverSettings().save(module.id, ServerSettings(FAKE_SERVER_URL))
        runBlocking { accounts.signIn(FAKE_SERVER_URL, false) }
        rule.setContent { HealthSyncTheme { ModuleServerSettings(module) } }
        rule.onNodeWithText("Signed in as Alex").assertIsDisplayed()
        rule.onNodeWithText("Sync now").assertIsDisplayed()
    }

    @Test
    fun anInviteSaysWhoInvitesToWhatAndJoinTakesTheServer() {
        runBlocking { accounts.signIn(FAKE_SERVER_URL, false) }
        val shopping = server.space("sam", title = "Shopping")
        server.user("sam", "Sam")
        val invite = runBlocking { server.client("sam").createInvite(shopping.id, Role.EDITOR) }
        app.moduleSwitches().set(module.id, true)
        rule.setContent { HealthSyncTheme { JoinDialog(JoinLink(FAKE_SERVER_URL, invite.code), onClose = {}) } }
        rule.waitUntil(5_000) { rule.onAllNodes(androidx.compose.ui.test.hasText("Sam invites you", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Sam invites you to list ‘Shopping’ in Lists, as Editor.").assertIsDisplayed()
        rule.onNodeWithTag("join-accept").performClick()
        rule.waitUntil(5_000) { AppEvents.openModule.value == module.id }
        assertTrue("alex" in shopping.members)
        assertEquals(FAKE_SERVER_URL, app.serverSettings().get(module.id).address)
        assertEquals(listOf(shopping.id), opened)
    }

    @Test
    fun aModuleThatCantTakeAnotherSaysWhyInPlaceOfJoin() {
        runBlocking { accounts.signIn(FAKE_SERVER_URL, false) }
        val shopping = server.space("sam", title = "Shopping")
        server.user("sam", "Sam")
        val invite = runBlocking { server.client("sam").createInvite(shopping.id, Role.EDITOR) }
        app.moduleSwitches().set(module.id, true)
        blocked = "Lists is in another one. Leave it first."
        rule.setContent { HealthSyncTheme { JoinDialog(JoinLink(FAKE_SERVER_URL, invite.code), onClose = {}) } }
        rule.waitUntil(5_000) { rule.onAllNodes(androidx.compose.ui.test.hasTestTag("join-blocked")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Lists is in another one. Leave it first.").assertIsDisplayed()
        rule.onNodeWithTag("join-accept").assertDoesNotExist()
        assertTrue("alex" !in shopping.members)
    }
}
