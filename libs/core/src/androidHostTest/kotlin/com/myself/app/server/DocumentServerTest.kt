package com.myself.app.server

import androidx.test.core.app.ApplicationProvider
import com.myself.app.modules.moduleProblems
import com.myself.app.platform.MemoryPrefs
import com.myself.app.platform.PlatformContext
import com.myself.app.sharelink.AuthConfig
import com.myself.app.sharelink.EntryChange
import com.myself.app.sharelink.Role
import com.myself.app.sharelink.Space
import com.myself.app.testing.FAKE_SERVER_URL
import com.myself.app.testing.FakeModule
import com.myself.app.testing.FakeServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertFailsWith

/**
 * A module that keeps a document on the Myself Server, through the app's own parts: its server in
 * its settings, the account, its own space and the ones shared with the person, and what its card
 * shows when the server is out of reach or no one is signed in.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DocumentServerTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val server = FakeServer()

    /** The phone's copy of one space. */
    private class Copy : EntrySource {
        override val collections = setOf("item")
        val data = linkedMapOf<EntryKey, JsonElement>()
        override fun read() = data.toMap()
        override fun write(changes: Map<EntryKey, JsonElement?>) {
            changes.forEach { (key, value) -> if (value == null) data.remove(key) else data[key] = value }
        }
    }

    /** The lists the phone keeps that others share with it. */
    private inner class Shares : ModuleSharing {
        override val kind = "list"
        override val noun = "list"
        val kept = linkedMapOf<String, Copy>()
        val gone = mutableListOf<String>()
        override fun kept(context: PlatformContext) = kept.keys.toSet()
        override fun source(context: PlatformContext, space: Space) = kept.getOrPut(space.id) { Copy() }
        override fun gone(context: PlatformContext, spaceId: String) {
            kept.remove(spaceId)
            gone += spaceId
        }
    }

    private val own = Copy()
    private val shares = Shares()
    private lateinit var module: FakeModule
    private val accounts = ServerAccounts(MemoryPrefs(), object : SignInProvider {
        override suspend fun signIn(config: AuthConfig, trustSelfSigned: Boolean) = Tokens("alex", "refresh", null, 300)
        override suspend fun refresh(config: AuthConfig, refreshToken: String, trustSelfSigned: Boolean) = Tokens("alex", "refresh", null, 300)
        override suspend fun signOut(config: AuthConfig, refreshToken: String, trustSelfSigned: Boolean) {}
    }, http = { _, _ -> server.http() })

    private val documents get() = module.server as DocumentServer

    @Before
    fun setUp() {
        server.user("alex", "Alex")
        module = FakeModule("lists", server = DocumentServer({ module }, { own }, shares))
        ServerWiring.http = { _, _ -> server.http() }
        ServerWiring.accounts = { accounts }
        app.serverSettings().save(module.id, ServerSettings(FAKE_SERVER_URL))
    }

    @After
    fun tearDown() {
        ServerWiring.reset()
        app.serverSettings().save(module.id, ServerSettings())
        app.moduleProblems().clear(module.id)
    }

    @Test
    fun withNoOneSignedInItSaysToSignInAndTouchesNothing() = runBlocking {
        own.data[EntryKey("item", "1")] = JsonPrimitive("milk")
        assertNull(documents.syncNow(app))
        assertTrue(server.requests.isEmpty())
        assertEquals("Sign in to the server in Lists's settings to keep it there.", app.moduleProblems().of(module.id))
    }

    @Test
    fun itsOwnSpaceAndTheSharedOnesSyncAndTheCardSaysWhen() = runBlocking {
        accounts.signIn(FAKE_SERVER_URL, false)
        own.data[EntryKey("item", "1")] = JsonPrimitive("milk")
        val shopping = server.space("sam", title = "Shopping", members = listOf("alex" to Role.EDITOR))
        server.put(shopping, "sam", EntryChange("item", "a", JsonPrimitive("bread")))

        val outcome = documents.syncNow(app)!!
        assertTrue(outcome.success)
        assertEquals("Lists: 1 change sent, 1 taken from the server.", outcome.message)
        assertEquals(setOf("item/1"), server.content(server.personal("alex", "lists")).keys)
        assertEquals(mapOf(EntryKey("item", "a") to JsonPrimitive("bread")), shares.kept.getValue(shopping.id).data)
        assertNull(app.moduleProblems().of(module.id))
        assertTrue(app.moduleProblems().syncedAt(module.id) != null)
        // What it follows live: its own space and the shared one.
        assertEquals(setOf(server.personal("alex", "lists").id, shopping.id), documents.follows(app))
        // Nothing new: nothing to say.
        assertNull(documents.syncNow(app))
    }

    @Test
    fun aSharedListTheServerNoLongerHasForThePersonGoes() = runBlocking {
        accounts.signIn(FAKE_SERVER_URL, false)
        val shopping = server.space("sam", title = "Shopping", members = listOf("alex" to Role.EDITOR))
        documents.syncNow(app)
        assertTrue(shopping.id in shares.kept)
        shopping.members.remove("alex")
        documents.syncNow(app)
        assertEquals(listOf(shopping.id), shares.gone)
        assertFalse(shopping.id in shares.kept)
    }

    @Test
    fun outOfReachItWaitsAndTheCardSaysSo() = runBlocking {
        accounts.signIn(FAKE_SERVER_URL, false)
        server.offline = true
        assertFailsWith<ServerUnreachable> { documents.syncNow(app) }
        assertEquals(OUT_OF_REACH, app.moduleProblems().of(module.id))
        server.offline = false
        documents.syncNow(app)
        assertNull(app.moduleProblems().of(module.id))
    }

    @Test
    fun aSignInThatRanOutAsksToSignInAgain() = runBlocking {
        accounts.signIn(FAKE_SERVER_URL, false)
        server.expired += "alex"
        assertFailsWith<SignInNeeded> { documents.syncNow(app) }
        assertEquals("Signed out of the server. Sign in again in Lists's settings.", app.moduleProblems().of(module.id))
    }
}
