package com.myselfmanager.server

import com.myselfmanager.app.sharelink.ApiError
import com.myselfmanager.app.sharelink.InvitePreview
import com.myselfmanager.app.sharelink.NewInvite
import com.myselfmanager.app.sharelink.PendingInvite
import com.myselfmanager.app.sharelink.Role
import com.myselfmanager.app.sharelink.Space
import com.myselfmanager.app.sharelink.parseJoinLink
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InvitesTest {
    @Test
    fun anInviteShowsWhatItIsAndJoinsWithItsRole() = serverTest {
        val space = newSpace("ana", module = "meals", kind = "household", title = "Home")
        val invite = invite("ana", space.id, Role.VIEWER)
        assertEquals("${TestServer.PUBLIC_URL}/join/${invite.code}", invite.link)
        assertEquals(invite.code, parseJoinLink(invite.appLink)?.code)
        assertEquals(TestServer.PUBLIC_URL, parseJoinLink(invite.link)?.server)

        val preview = client.get("/invites/${invite.code}") { signedInAs("rui") }.body<InvitePreview>()
        assertEquals(InvitePreview(space.id, "meals", "household", "Home", Role.VIEWER, "Ana", invite.expiresAt, member = false), preview)

        val joined = accept("rui", invite.code).body<Space>()
        assertEquals(Role.VIEWER, joined.role)
        assertEquals(2, joined.members)
        assertTrue(client.get("/invites/${invite.code}") { signedInAs("rui") }.body<InvitePreview>().member)
    }

    @Test
    fun anInviteWorksOnce() = serverTest {
        val space = newSpace("ana")
        val invite = invite("ana", space.id)
        assertEquals(HttpStatusCode.OK, accept("rui", invite.code).status)
        // Again by the same person: nothing changes.
        assertEquals(HttpStatusCode.OK, accept("rui", invite.code).status)
        val late = accept("eva", invite.code)
        assertEquals(HttpStatusCode.Gone, late.status)
        assertEquals("This invite was used already.", late.body<ApiError>().message)
    }

    @Test
    fun aWithdrawnInviteIsGone() = serverTest {
        val space = newSpace("ana")
        val invite = invite("ana", space.id)
        assertEquals(listOf(invite.id), client.get("/spaces/${space.id}/invites") { signedInAs("ana") }.body<List<PendingInvite>>().map { it.id })
        assertEquals(HttpStatusCode.NoContent, client.delete("/spaces/${space.id}/invites/${invite.id}") { signedInAs("ana") }.status)
        assertEquals(HttpStatusCode.Gone, client.get("/invites/${invite.code}") { signedInAs("rui") }.status)
        assertEquals(HttpStatusCode.Gone, accept("rui", invite.code).status)
        assertTrue(client.get("/spaces/${space.id}/invites") { signedInAs("ana") }.body<List<PendingInvite>>().isEmpty())
    }

    @Test
    fun anInviteLastsAWeek() {
        var now = Instant.parse("2026-12-14T10:00:00Z")
        serverTest(clock = { now }) {
            val space = newSpace("ana")
            val invite = invite("ana", space.id)
            assertEquals("2026-12-21T10:00:00Z", invite.expiresAt)
            now = now.plus(Duration.ofDays(7))
            val late = accept("rui", invite.code)
            assertEquals(HttpStatusCode.Gone, late.status)
            assertEquals("This invite has expired: ask for a new one.", late.body<ApiError>().message)
        }
    }

    @Test
    fun aMadeUpCodeIsNotFound() = serverTest {
        assertEquals(HttpStatusCode.NotFound, client.get("/invites/nothing-here") { signedInAs("rui") }.status)
        assertEquals(HttpStatusCode.NotFound, accept("rui", "nothing-here").status)
    }

    @Test
    fun nobodyIsInvitedAsAnOwner() = serverTest {
        val space = newSpace("ana")
        val response = client.post("/spaces/${space.id}/invites") {
            signedInAs("ana")
            contentType(ContentType.Application.Json)
            setBody(NewInvite(Role.OWNER))
        }
        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertFalse(client.get("/spaces/${space.id}/invites") { signedInAs("ana") }.body<List<PendingInvite>>().any())
    }
}
