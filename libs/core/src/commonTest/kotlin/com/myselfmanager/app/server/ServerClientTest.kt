package com.myselfmanager.app.server

import com.myselfmanager.app.sharelink.EntryChange
import com.myselfmanager.app.sharelink.Role
import com.myselfmanager.app.testing.FAKE_SERVER_URL
import com.myselfmanager.app.testing.FakeServer
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The server's API as the app meets it: a token renewed once, and each failure in plain words. */
class ServerClientTest {
    private val server = FakeServer()

    @Test
    fun aRefusedTokenIsRenewedOnceThenItIsSignInAgain() = runTest {
        server.user("alex")
        val asked = mutableListOf<Boolean>()
        server.expired += "old"
        val client = server.client("alex") { renew -> asked += renew; if (renew) "alex" else "old" }
        assertEquals("alex", client.me().id)
        assertEquals(listOf(false, true), asked)

        server.expired += "alex"
        assertFailsWith<SignInNeeded> { client.me() }
    }

    @Test
    fun offlineItIsOutOfReach() = runTest {
        server.offline = true
        val e = assertFailsWith<ServerUnreachable> { server.client("alex").spaces() }
        assertEquals(OUT_OF_REACH, e.message)
    }

    @Test
    fun whatTheServerRefusesKeepsItsOwnWords() = runTest {
        val space = server.space("alex", members = listOf("kim" to Role.VIEWER))
        val refused = assertFailsWith<ServerRefused> { server.client("kim").createInvite(space.id, Role.EDITOR) }
        assertTrue(refused.notAllowed)
        assertEquals("Only an owner can do that.", refused.message)
        val gone = assertFailsWith<ServerRefused> { server.client("sam").space(space.id) }
        assertTrue(gone.spaceGone)
    }

    @Test
    fun aProxyWithTheServerDownIsOutOfReach() = runTest {
        val client = ServerClient(FAKE_SERVER_URL, HttpClient(MockEngine { respond("<html>Bad gateway</html>", HttpStatusCode.BadGateway) })) { "alex" }
        assertFailsWith<ServerUnreachable> { client.me() }
    }

    @Test
    fun anInviteTakesSomeoneIntoTheSpaceOnce() = runTest {
        val space = server.space("alex", title = "Shopping")
        val invite = server.client("alex").createInvite(space.id, Role.EDITOR)
        assertTrue(invite.appLink.startsWith("myselfmanager://join?server="))
        val sam = server.client("sam")
        val preview = sam.previewInvite(invite.code)
        assertEquals("Shopping", preview.title)
        assertFalse(preview.member)
        assertEquals(Role.EDITOR, sam.acceptInvite(invite.code).role)
        assertEquals(listOf("alex", "sam"), sam.members(space.id).map { it.userId })
        val refused = assertFailsWith<ServerRefused> { server.client("kim").acceptInvite(invite.code) }
        assertEquals(410, refused.status)
    }

    @Test
    fun oneEntryOrOneCollectionIsReadWithoutTheRest() = runTest {
        val space = server.space("alex", members = listOf("kim" to Role.VIEWER))
        val alex = server.client("alex")
        alex.push(space.id, listOf(
            EntryChange("day", "2026-12-13", JsonPrimitive("steps")),
            EntryChange("food", "2026-12-13", JsonPrimitive("soup")),
            EntryChange("food", "2026/12 14", JsonPrimitive("bread")),
        ))
        val kim = server.client("kim")
        assertEquals(listOf("2026-12-13", "2026/12 14"), kim.pull(space.id, 0, collections = setOf("food")).entries.map { it.id })
        assertEquals(JsonPrimitive("bread"), kim.entry(space.id, "food", "2026/12 14")?.data)
        // An entry that isn't there is no error, and doesn't read as the space being gone.
        assertNull(kim.entry(space.id, "day", "2026-12-14"))
        assertTrue(assertFailsWith<ServerRefused> { server.client("sam").entry(space.id, "day", "2026-12-13") }.spaceGone)
    }

    @Test
    fun theAddressIsMadeWhole() {
        assertEquals("https://api.example.com", normalizeServerUrl(" api.example.com/ "))
        assertEquals("https://myself.example.com/api", normalizeServerUrl("https://myself.example.com/api/"))
        // Plain HTTP only on the device itself, or the computer as the emulator sees it.
        assertEquals("http://localhost:4010", normalizeServerUrl("http://localhost:4010"))
        assertEquals("http://10.0.2.2:4010", normalizeServerUrl("http://10.0.2.2:4010"))
        assertFailsWith<IllegalArgumentException> { normalizeServerUrl("http://192.168.1.10:4010") }
        assertFailsWith<IllegalArgumentException> { normalizeServerUrl("http://api.example.com") }
        assertFailsWith<IllegalArgumentException> { normalizeServerUrl("") }
        assertFailsWith<IllegalArgumentException> { normalizeServerUrl("ftp://example.com") }
        assertFailsWith<IllegalArgumentException> { normalizeServerUrl("https://example.com/?x=1") }
        assertEquals("api.example.com", serverLabel("https://api.example.com"))
    }

    @Test
    fun aSyncSaysWhatItDidInPlainWords() {
        assertEquals("3 changes sent, 1 taken from the server", syncLine(EntrySyncResult(3, 1)))
        assertEquals("1 change sent", syncLine(EntrySyncResult(1, 0)))
        assertEquals("2 taken from the server", syncLine(EntrySyncResult(0, 2)))
    }
}
