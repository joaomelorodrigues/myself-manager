package com.myself.server

import com.myself.app.sharelink.AddMember
import com.myself.app.sharelink.ApiError
import com.myself.app.sharelink.KIND_PERSONAL
import com.myself.app.sharelink.Me
import com.myself.app.sharelink.Member
import com.myself.app.sharelink.NewInvite
import com.myself.app.sharelink.Person
import com.myself.app.sharelink.Role
import com.myself.app.sharelink.RoleChange
import com.myself.app.sharelink.Space
import com.myself.app.sharelink.SpaceUpdate
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpacesTest {
    @Test
    fun aTokenMustBeTheIssuersForThisServerAndInDate() = serverTest {
        assertEquals(HttpStatusCode.Unauthorized, client.get("/me").status)
        val wrong = listOf(
            TestServer.token("ana", issuer = "http://elsewhere/realms/myself"),
            TestServer.token("ana", audience = "another-app"),
            TestServer.token("ana", expires = Instant.now().minusSeconds(120)),
            "not-a-token",
        )
        wrong.forEach { token ->
            val response = client.get("/me") { bearerAuth(token) }
            assertEquals(HttpStatusCode.Unauthorized, response.status, token)
            assertEquals("unauthorized", response.body<ApiError>().error)
        }
        val me = client.get("/me") { bearerAuth(TestServer.token("ana", name = "Ana Silva", username = "ana.silva")) }.body<Me>()
        assertEquals(Me("ana", "ana.silva", "Ana Silva"), me)
    }

    @Test
    fun theOpenPagesNeedNoToken() = serverTest {
        assertEquals(HttpStatusCode.OK, client.get("/health").status)
        val config = client.get("/auth/config").body<com.myself.app.sharelink.AuthConfig>()
        assertEquals(TestServer.ISSUER, config.issuer)
        assertEquals("myself-app", config.clientId)
        val page = client.get("/join/abc_123")
        assertEquals(HttpStatusCode.OK, page.status)
        assertTrue(page.body<String>().contains("myself://join?server=http%3A%2F%2Fnas.test%3A4010&amp;code=abc_123"))
    }

    @Test
    fun theServersCertificateIsThereForPhonesToInstall() {
        val ca = java.nio.file.Files.createTempFile("ca", ".crt").also { it.toFile().writeText("-----BEGIN CERTIFICATE-----\nMII\n-----END CERTIFICATE-----\n") }
        serverTest(caCert = ca) {
            val served = client.get("/ca.crt")
            assertEquals(HttpStatusCode.OK, served.status)
            assertEquals("application/x-x509-ca-cert", served.headers[HttpHeaders.ContentType])
            assertTrue(served.headers[HttpHeaders.ContentDisposition].orEmpty().contains("myself-ca.crt"))
            assertEquals(ca.toFile().readText(), served.body<String>())
            assertTrue(client.get("/join/abc_123").body<String>().contains("<a href=\"/ca.crt\">"))
        }
        // A server without one (its Keycloak has a certificate from elsewhere) says nothing of it.
        serverTest {
            assertEquals(HttpStatusCode.NotFound, client.get("/ca.crt").status)
            assertFalse(client.get("/join/abc_123").body<String>().contains("/ca.crt"))
        }
    }

    @Test
    fun thePersonalSpaceIsMadeOnceAndNeverShared() = serverTest {
        val first = newSpace("ana", module = "tasks", kind = KIND_PERSONAL, title = "Personal")
        val again = newSpace("ana", module = "tasks", kind = KIND_PERSONAL, title = "Personal")
        assertEquals(first.id, again.id)
        assertEquals(Role.OWNER, first.role)
        assertEquals(1, client.get("/spaces?module=tasks") { signedInAs("ana") }.body<List<Space>>().size)
        // Someone else's is their own. The app gives it no title.
        val untitled = newSpace("rui", module = "tasks", kind = KIND_PERSONAL, title = "")
        assertTrue(untitled.id != first.id)
        assertEquals("Personal", untitled.title)

        val invite = client.post("/spaces/${first.id}/invites") {
            signedInAs("ana")
            contentType(ContentType.Application.Json)
            setBody(NewInvite(Role.EDITOR))
        }
        assertEquals(HttpStatusCode.Conflict, invite.status)
        assertEquals(HttpStatusCode.Conflict, client.delete("/spaces/${first.id}/members/ana") { signedInAs("ana") }.status)
        assertEquals(HttpStatusCode.Conflict, client.delete("/spaces/${first.id}") { signedInAs("ana") }.status)
    }

    @Test
    fun aSpaceSomeoneIsNotInIsNotThereForThem() = serverTest {
        val space = newSpace("ana")
        assertEquals(HttpStatusCode.NotFound, client.get("/spaces/${space.id}") { signedInAs("rui") }.status)
        assertEquals(HttpStatusCode.NotFound, client.get("/spaces/${space.id}/entries") { signedInAs("rui") }.status)
        assertEquals(HttpStatusCode.NotFound, pushRaw("rui", space.id, item("1", "Milk")).status)
        assertTrue(client.get("/spaces") { signedInAs("rui") }.body<List<Space>>().isEmpty())
    }

    @Test
    fun onlyOwnersManageTheSpace() = serverTest {
        val space = sharedSpace("ana", "rui" to Role.EDITOR, "eva" to Role.VIEWER)
        val members = client.get("/spaces/${space.id}/members") { signedInAs("rui") }.body<List<Member>>()
        assertEquals(listOf("ana" to Role.OWNER, "rui" to Role.EDITOR, "eva" to Role.VIEWER), members.map { it.userId to it.role })
        assertEquals(listOf(false, true, false), members.map { it.you })

        // Editors and viewers can't invite, rename, change roles, remove or stop sharing.
        for (user in listOf("rui", "eva")) {
            val invite = client.post("/spaces/${space.id}/invites") {
                signedInAs(user)
                contentType(ContentType.Application.Json)
                setBody(NewInvite(Role.VIEWER))
            }
            assertEquals(HttpStatusCode.Forbidden, invite.status)
            val rename = client.patch("/spaces/${space.id}") {
                signedInAs(user)
                contentType(ContentType.Application.Json)
                setBody(SpaceUpdate("Mine now"))
            }
            assertEquals(HttpStatusCode.Forbidden, rename.status)
            val role = client.patch("/spaces/${space.id}/members/ana") {
                signedInAs(user)
                contentType(ContentType.Application.Json)
                setBody(RoleChange(Role.VIEWER))
            }
            assertEquals(HttpStatusCode.Forbidden, role.status)
            assertEquals(HttpStatusCode.Forbidden, client.delete("/spaces/${space.id}") { signedInAs(user) }.status)
        }
        assertEquals(HttpStatusCode.Forbidden, client.delete("/spaces/${space.id}/members/eva") { signedInAs("rui") }.status)

        // The owner can.
        val promoted = client.patch("/spaces/${space.id}/members/eva") {
            signedInAs("ana")
            contentType(ContentType.Application.Json)
            setBody(RoleChange(Role.EDITOR))
        }.body<List<Member>>()
        assertEquals(Role.EDITOR, promoted.first { it.userId == "eva" }.role)
        val renamed = client.patch("/spaces/${space.id}") {
            signedInAs("ana")
            contentType(ContentType.Application.Json)
            setBody(SpaceUpdate("  Home groceries "))
        }.body<Space>()
        assertEquals("Home groceries", renamed.title)
        assertEquals(HttpStatusCode.NoContent, client.delete("/spaces/${space.id}/members/eva") { signedInAs("ana") }.status)
        assertEquals(HttpStatusCode.NotFound, client.get("/spaces/${space.id}") { signedInAs("eva") }.status)
    }

    @Test
    fun aSpaceAlwaysKeepsAnOwner() = serverTest {
        val space = sharedSpace("ana", "rui" to Role.EDITOR)
        val leave = client.delete("/spaces/${space.id}/members/ana") { signedInAs("ana") }
        assertEquals(HttpStatusCode.Conflict, leave.status)
        assertEquals("last_owner", leave.body<ApiError>().error)
        val demote = client.patch("/spaces/${space.id}/members/ana") {
            signedInAs("ana")
            contentType(ContentType.Application.Json)
            setBody(RoleChange(Role.EDITOR))
        }
        assertEquals(HttpStatusCode.Conflict, demote.status)

        // With a second owner, the first may go.
        client.patch("/spaces/${space.id}/members/rui") {
            signedInAs("ana")
            contentType(ContentType.Application.Json)
            setBody(RoleChange(Role.OWNER))
        }
        assertEquals(HttpStatusCode.NoContent, client.delete("/spaces/${space.id}/members/ana") { signedInAs("ana") }.status)
        assertEquals(Role.OWNER, client.get("/spaces/${space.id}") { signedInAs("rui") }.body<Space>().role)
    }

    @Test
    fun anyoneCanLeave() = serverTest {
        val space = sharedSpace("ana", "rui" to Role.EDITOR, "eva" to Role.VIEWER)
        assertEquals(HttpStatusCode.NoContent, client.delete("/spaces/${space.id}/members/eva") { signedInAs("eva") }.status)
        assertEquals(HttpStatusCode.NoContent, client.delete("/spaces/${space.id}/members/rui") { signedInAs("rui") }.status)
        assertEquals(1, client.get("/spaces/${space.id}") { signedInAs("ana") }.body<Space>().members)
    }

    @Test
    fun stoppingSharingDeletesTheSpaceForEveryone() = serverTest {
        val space = sharedSpace("ana", "rui" to Role.EDITOR)
        push("rui", space.id, item("1", "Milk"))
        assertEquals(HttpStatusCode.NoContent, client.delete("/spaces/${space.id}") { signedInAs("ana") }.status)
        assertEquals(HttpStatusCode.NotFound, client.get("/spaces/${space.id}/entries") { signedInAs("rui") }.status)
        assertTrue(client.get("/spaces") { signedInAs("ana") }.body<List<Space>>().isEmpty())
    }

    @Test
    fun anOwnerAddsSomeoneTheyAlreadyShareWith() = serverTest {
        sharedSpace("ana", "rui" to Role.EDITOR)
        val other = newSpace("ana", title = "Films")
        // A stranger can't be added: they need an invite.
        val stranger = client.post("/spaces/${other.id}/members") {
            signedInAs("ana")
            contentType(ContentType.Application.Json)
            setBody(AddMember("eva", Role.EDITOR))
        }
        assertEquals(HttpStatusCode.NotFound, stranger.status)

        val people = client.get("/people") { signedInAs("ana") }.body<List<Person>>()
        assertEquals(listOf("rui"), people.map { it.id })
        val added = client.post("/spaces/${other.id}/members") {
            signedInAs("ana")
            contentType(ContentType.Application.Json)
            setBody(AddMember("rui", Role.VIEWER))
        }
        assertEquals(HttpStatusCode.OK, added.status)
        assertEquals(Role.VIEWER, client.get("/spaces/${other.id}") { signedInAs("rui") }.body<Space>().role)
        val twice = client.post("/spaces/${other.id}/members") {
            signedInAs("ana")
            contentType(ContentType.Application.Json)
            setBody(AddMember("rui", Role.EDITOR))
        }
        assertEquals(HttpStatusCode.Conflict, twice.status)
    }
}
