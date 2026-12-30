package com.myselfmanager.app.server

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.core.app.ApplicationProvider
import com.myselfmanager.app.modules.Modules
import com.myselfmanager.app.modules.moduleSwitches
import com.myselfmanager.app.modules.moduleProblems
import com.myselfmanager.app.platform.MemoryPrefs
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.sharelink.AuthConfig
import com.myselfmanager.app.sharelink.JoinLink
import com.myselfmanager.app.sharelink.Role
import com.myselfmanager.app.sharelink.Space
import com.myselfmanager.app.testing.FAKE_SERVER_URL
import com.myselfmanager.app.testing.FakeModule
import com.myselfmanager.app.testing.FakeServer
import com.myselfmanager.app.ui.AppEvents
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A module's Sync group (its server, who is signed in there, "Sync now") and an invite opened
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
        override suspend fun signIn(config: AuthConfig, create: Boolean) = Tokens("alex", "refresh", null, 300)
        override suspend fun refresh(config: AuthConfig, refreshToken: String) = Tokens("alex", "refresh", null, 300)
        override suspend fun signOut(config: AuthConfig, refreshToken: String) {}
    }, http = { _ -> server.http() })

    @Before
    fun setUp() {
        server.user("alex", "Alex")
        module = FakeModule("lists", server = DocumentServer({ module }, { nothing }, sharing))
        Modules.install(listOf(module))
        ServerWiring.http = { _ -> server.http() }
        ServerWiring.accounts = { accounts }
    }

    @After
    fun tearDown() {
        ServerWiring.reset()
        app.serverSettings().save(module.id, ServerSettings())
        app.moduleProblems().clear(module.id)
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
        rule.onNodeWithText("Lists is only on this phone.", substring = true).assertIsDisplayed()
        changeServer()
        rule.onNodeWithText("Address").performTextInput("server.test")
        rule.onNodeWithText("Save").performClick()
        settle()
        assertEquals("https://server.test", app.serverSettings().get(module.id).address)
        rule.onNodeWithTag("server-address").assertIsDisplayed()
        rule.onNodeWithTag("server-sign-in").assertIsDisplayed()
    }

    /** A module's own server is behind "More". */
    private fun changeServer() {
        rule.onNodeWithTag("module-server-more").performClick()
        rule.onNodeWithText("Change").performClick()
    }

    @Test
    fun signingInOnceInSettingsPutsEveryModuleOnTheServer() {
        val other = FakeModule("tasks", server = DocumentServer({ module }, { nothing }))
        Modules.install(listOf(module, other))
        rule.setContent { HealthSyncTheme { Column { AccountSettings() } } }
        rule.onNodeWithText("Use another server").performClick()
        rule.onNodeWithText("Server address").performTextInput(FAKE_SERVER_URL)
        rule.onNodeWithTag("server-sign-in").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Signed in as Alex").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(FAKE_SERVER_URL, app.serverSettings().get(module.id).address)
        assertEquals(FAKE_SERVER_URL, app.serverSettings().get(other.id).address)
        app.serverSettings().save(other.id, ServerSettings())
    }

    @Test
    fun aServerWithoutHttpsIsNotTaken() {
        rule.setContent { HealthSyncTheme { ModuleServerSettings(module) } }
        changeServer()
        rule.onNodeWithText("Address").performTextInput("http://192.168.1.10:4010")
        rule.onNodeWithText("Save").performClick()
        settle()
        rule.onNodeWithText("The server must be on HTTPS: its address starts with https://.").assertIsDisplayed()
        assertFalse(app.serverSettings().get(module.id).isSet)
    }

    @Test
    fun anInviteToAServerWithoutHttpsOffersNoSignIn() {
        rule.setContent { HealthSyncTheme { JoinDialog(JoinLink("http://192.168.1.10:4010", "abc"), onClose = {}) } }
        rule.onNodeWithTag("join-unsafe").assertIsDisplayed()
        rule.onNodeWithText("Sign in").assertDoesNotExist()
    }

    @Test
    fun signedInItSaysWhoAndOffersSyncNow() {
        app.serverSettings().save(module.id, ServerSettings(FAKE_SERVER_URL))
        runBlocking { accounts.signIn(FAKE_SERVER_URL) }
        rule.setContent { HealthSyncTheme { Column { AccountSettings() } } }
        rule.onNodeWithText("Signed in as Alex").assertIsDisplayed()
        rule.onNodeWithText("Sync now").assertIsDisplayed()
    }

    @Test
    fun deletingTheAccountAsksFirstThenDeletesItAndSignsOut() {
        app.serverSettings().save(module.id, ServerSettings(FAKE_SERVER_URL))
        runBlocking { accounts.signIn(FAKE_SERVER_URL) }
        server.personal("alex", module.id)
        rule.setContent { HealthSyncTheme { Column { AccountSettings() } } }
        rule.onNodeWithTag("server-delete-account").performClick()
        assertTrue(server.requests.none { it.startsWith("DELETE") })
        rule.onNodeWithTag("server-delete-confirm").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Your account was deleted.").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(server.spaces.isEmpty())
        assertEquals(null, accounts.account(FAKE_SERVER_URL))
    }

    @Test
    fun anAccountThatCouldntBeDeletedStaysSignedIn() {
        app.serverSettings().save(module.id, ServerSettings(FAKE_SERVER_URL))
        runBlocking { accounts.signIn(FAKE_SERVER_URL) }
        server.offline = true
        rule.setContent { HealthSyncTheme { Column { AccountSettings() } } }
        rule.onNodeWithTag("server-delete-account").performClick()
        rule.onNodeWithTag("server-delete-confirm").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Your account wasn't deleted.", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(accounts.account(FAKE_SERVER_URL)!!.signedIn)
    }

    @Test
    fun anInviteSaysWhoInvitesToWhatAndJoinTakesTheServer() {
        runBlocking { accounts.signIn(FAKE_SERVER_URL) }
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
        runBlocking { accounts.signIn(FAKE_SERVER_URL) }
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

    /**
     * A module's history in its Sync group: only its own lines (not another module's), a
     * failure's technical detail behind a tap, and **Clear** dropping only its lines.
     */
    @Test
    fun aModulesHistoryHasOnlyItsOwnLines() {
        val store = com.myselfmanager.app.store.LocalHealthStore(app.filesPath)
        val today = com.myselfmanager.app.platform.localDateNow()
        store.appendLog(com.myselfmanager.app.store.SyncLogEntry("${today}T09:00:00Z", "periodic", true, "Uploaded 2 days.", uploaded = listOf("a", "b"), module = "Health"))
        store.appendLog(com.myselfmanager.app.store.SyncLogEntry("${today}T09:00:00Z", "periodic", true, "Workout: 2 sent.", module = "Workout"))
        store.appendLog(com.myselfmanager.app.store.SyncLogEntry("${today}T10:00:00Z", "manual", false, "Could not reach the NAS. DSM response: {\"error\":{\"code\":119}}", module = "Workout"))
        rule.setContent { HealthSyncTheme { com.myselfmanager.app.modules.SyncHistory(FakeModule("workout")) } }
        rule.onNodeWithContentDescription("History, closed").performClick()
        // The lines are read off the main thread.
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Failed · Manual").fetchSemanticsNodes().isNotEmpty() }
        // Health's line, at the same time and as scheduled, is not Workout's.
        rule.onAllNodesWithText("Done · Scheduled").assertCountEquals(1)
        rule.onNodeWithText("Failed · Manual").performClick()
        rule.onNodeWithText("Technical detail").assertExists()
        rule.onNodeWithText("Clear").performClick()
        // The dialog's button, after the one that opened it.
        rule.onAllNodesWithText("Clear").onLast().performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("No attempts yet.").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(listOf("Health"), store.log().map { it.module })
        store.clearLog("Health")
    }
}
