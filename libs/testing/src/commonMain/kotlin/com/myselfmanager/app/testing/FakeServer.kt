package com.myselfmanager.app.testing

import com.myselfmanager.app.server.ServerClient
import com.myselfmanager.app.server.ServerHttp
import com.myselfmanager.app.sharelink.AddMember
import com.myselfmanager.app.sharelink.ApiError
import com.myselfmanager.app.sharelink.Applied
import com.myselfmanager.app.sharelink.AuthConfig
import com.myselfmanager.app.sharelink.Entry
import com.myselfmanager.app.sharelink.EntryChange
import com.myselfmanager.app.sharelink.Invite
import com.myselfmanager.app.sharelink.InvitePreview
import com.myselfmanager.app.sharelink.KIND_PERSONAL
import com.myselfmanager.app.sharelink.MAX_BATCH
import com.myselfmanager.app.sharelink.Me
import com.myselfmanager.app.sharelink.MediaRef
import com.myselfmanager.app.sharelink.NO_ENTRY
import com.myselfmanager.app.sharelink.Member
import com.myselfmanager.app.sharelink.NewInvite
import com.myselfmanager.app.sharelink.NewSpace
import com.myselfmanager.app.sharelink.Person
import com.myselfmanager.app.sharelink.PullResult
import com.myselfmanager.app.sharelink.PushRequest
import com.myselfmanager.app.sharelink.PushResult
import com.myselfmanager.app.sharelink.Role
import com.myselfmanager.app.sharelink.RoleChange
import com.myselfmanager.app.sharelink.Space
import com.myselfmanager.app.sharelink.SpaceUpdate
import com.myselfmanager.app.sharelink.joinAppLink
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.Parameters
import io.ktor.http.HttpStatusCode
import io.ktor.http.decodeURLPart
import io.ktor.http.headersOf
import kotlinx.io.IOException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

const val FAKE_SERVER_URL = "https://server.test"

/**
 * The Myself Manager Server in memory, behind Ktor's MockEngine: spaces, members and roles, invites,
 * and each space's feed of entries, with the server's rules (a viewer can't send, an owner manages,
 * someone not in a space doesn't see it). A request's bearer token is the user's id. A test drives
 * other people through [client] (their own) or [put] (straight into a space).
 */
class FakeServer(
    /** How many entries a pull gives at most, to try the paging. */
    var pageSize: Int = MAX_BATCH,
) {
    data class User(val id: String, val username: String, val name: String)

    class FakeSpace(val id: String, val module: String, val kind: String, var title: String) {
        var seq = 0L
        val members = linkedMapOf<String, Role>()
        val entries = linkedMapOf<Pair<String, String>, Entry>()
    }

    private class FakeInvite(val id: String, val code: String, val spaceId: String, val role: Role, var used: Boolean = false)

    val users = linkedMapOf<String, User>()
    val spaces = linkedMapOf<String, FakeSpace>()
    private val invites = linkedMapOf<String, FakeInvite>()
    private var ids = 0

    /** Off: every request fails as it does offline. */
    var offline = false

    /** Tokens the server no longer takes (ran out): a 401 for them. */
    val expired = mutableSetOf<String>()

    /** Each request, as `GET /spaces`. */
    val requests = mutableListOf<String>()

    /** What each entry looks like as the server keeps it: Postgres turns an object's fields around. */
    var reorderFields = true

    fun user(id: String, name: String = id.replaceFirstChar { it.uppercase() }): User =
        users.getOrPut(id) { User(id, id, name) }

    /** [userId]'s client, whose token is their id. */
    fun client(userId: String, token: suspend (Boolean) -> String = { userId }): ServerClient {
        user(userId)
        return ServerClient(FAKE_SERVER_URL, http(), token)
    }

    fun http(): HttpClient = HttpClient(MockEngine { request -> handle(this, request) }) {
        with(ServerHttp) { configureServer(null) }
    }

    /** A space [owner] made, with [members] in it. */
    fun space(owner: String, module: String = "lists", kind: String = "list", title: String = "Shopping", members: List<Pair<String, Role>> = emptyList()): FakeSpace {
        user(owner)
        val space = FakeSpace(nextId("s"), module, kind, title)
        space.members[owner] = Role.OWNER
        members.forEach { (id, role) ->
            user(id)
            space.members[id] = role
        }
        spaces[space.id] = space
        return space
    }

    /** [userId] changes [space] from another phone. */
    fun put(space: FakeSpace, userId: String, vararg changes: EntryChange) {
        apply(space, userId, changes.toList())
    }

    /** What [space] has now, by `collection/id` (the deleted ones left out). */
    fun content(space: FakeSpace): Map<String, JsonElement> =
        space.entries.values.filter { !it.deleted }.associate { "${it.collection}/${it.id}" to it.data!! }

    fun personal(userId: String, module: String): FakeSpace =
        spaces.values.firstOrNull { it.module == module && it.kind == KIND_PERSONAL && userId in it.members }
            ?: FakeSpace(nextId("p"), module, KIND_PERSONAL, "").also {
                it.members[userId] = Role.OWNER
                spaces[it.id] = it
            }

    private fun nextId(prefix: String) = "$prefix${++ids}"

    private fun apply(space: FakeSpace, userId: String, changes: List<EntryChange>): PushResult {
        val applied = changes.map { change ->
            space.seq += 1
            val data = if (change.deleted) null else change.data?.let { if (reorderFields) reversed(it) else it }
            space.entries[change.collection to change.id] =
                Entry(change.collection, change.id, data, change.deleted, space.seq, userId, "2026-12-14T10:00:00Z")
            Applied(change.collection, change.id, space.seq)
        }
        return PushResult(space.seq, applied)
    }

    private fun reversed(value: JsonElement): JsonElement =
        if (value is JsonObject) JsonObject(value.entries.reversed().associate { it.key to reversed(it.value) }) else value

    private suspend fun handle(scope: MockRequestHandleScope, request: HttpRequestData): HttpResponseData {
        if (offline) throw IOException("Network is unreachable")
        val path = request.url.encodedPath
        val query = request.url.parameters
        requests += "${request.method.value} $path"
        val body = request.body.toByteArray().decodeToString()
        if (path == "/auth/config") return scope.ok(AuthConfig.serializer(), AuthConfig("http://auth.test/realms/myself-manager", "myself-manager-app", listOf("openid", "offline_access")))
        val token = request.headers[HttpHeaders.Authorization]?.removePrefix("Bearer ")
        val me = token?.takeIf { it !in expired }?.let { users[it] }
            ?: return scope.error(HttpStatusCode.Unauthorized, "unauthorized", "Sign in again.")
        val parts = path.trim('/').split('/').map { it.decodeURLPart() }
        val method = request.method
        return try {
            route(scope, me, method, parts, query, body)
        } catch (e: Refused) {
            scope.error(e.status, e.code, e.message.orEmpty())
        }
    }

    private class Refused(val status: HttpStatusCode, val code: String, message: String) : Exception(message)

    private fun refuse(status: HttpStatusCode, code: String, message: String): Nothing = throw Refused(status, code, message)

    private fun member(space: FakeSpace?, me: User): Pair<FakeSpace, Role> {
        val role = space?.members?.get(me.id) ?: refuse(HttpStatusCode.NotFound, "not_found", "No such space.")
        return space to role
    }

    private fun view(space: FakeSpace, role: Role) = Space(space.id, space.module, space.kind, space.title, role, space.seq, space.members.size, "2026-12-14T10:00:00Z")

    private fun members(space: FakeSpace, me: User) = space.members.map { (id, role) ->
        val user = users.getValue(id)
        Member(id, user.username, user.name, role, you = id == me.id)
    }

    private fun route(
        scope: MockRequestHandleScope,
        me: User,
        method: HttpMethod,
        parts: List<String>,
        query: Parameters,
        body: String,
    ): HttpResponseData {
        val wire = ServerClient.wire
        fun <T> read(serializer: KSerializer<T>): T = wire.decodeFromString(serializer, body)
        return when {
            parts == listOf("me") && method == HttpMethod.Delete -> {
                spaces.values.removeAll { it.members.keys == setOf(me.id) }
                spaces.values.forEach { it.members.remove(me.id) }
                expired += me.id
                scope.respond("", HttpStatusCode.NoContent)
            }
            parts == listOf("me") -> scope.ok(Me.serializer(), Me(me.id, me.username, me.name))
            parts == listOf("people") -> {
                val mine = spaces.values.filter { me.id in it.members && it.kind != KIND_PERSONAL }
                val people = mine.flatMap { it.members.keys }.toSet() - me.id
                scope.ok(ListSerializer(Person.serializer()), people.map { users.getValue(it) }.map { Person(it.id, it.username, it.name) })
            }
            parts == listOf("spaces") && method == HttpMethod.Get -> {
                val module = query["module"]
                val mine = spaces.values.filter { me.id in it.members && (module == null || it.module == module) }
                scope.ok(ListSerializer(Space.serializer()), mine.map { view(it, it.members.getValue(me.id)) })
            }
            parts == listOf("spaces") && method == HttpMethod.Post -> {
                val new = read(NewSpace.serializer())
                // As the server: a shared space needs a title, the person's own doesn't.
                if (new.kind != KIND_PERSONAL) title(new.title)
                val space = if (new.kind == KIND_PERSONAL) personal(me.id, new.module) else space(me.id, new.module, new.kind, new.title)
                scope.ok(Space.serializer(), view(space, Role.OWNER), HttpStatusCode.Created)
            }
            parts.size >= 2 && parts[0] == "spaces" -> spaceRoute(scope, me, method, parts.drop(1), query, body)
            parts.size >= 2 && parts[0] == "invites" -> {
                val invite = invites[parts[1]] ?: refuse(HttpStatusCode.NotFound, "not_found", "This invite doesn't exist.")
                val space = spaces[invite.spaceId] ?: refuse(HttpStatusCode.Gone, "gone", "It isn't shared any more.")
                if (parts.size == 3 && parts[2] == "accept" && method == HttpMethod.Post) {
                    if (me.id !in space.members) {
                        if (invite.used) refuse(HttpStatusCode.Gone, "gone", "This invite was used already.")
                        invite.used = true
                        space.members[me.id] = invite.role
                    }
                    scope.ok(Space.serializer(), view(space, space.members.getValue(me.id)))
                } else {
                    if (invite.used && me.id !in space.members) refuse(HttpStatusCode.Gone, "gone", "This invite was used already.")
                    val owner = users.getValue(space.members.entries.first { it.value == Role.OWNER }.key)
                    scope.ok(
                        InvitePreview.serializer(),
                        InvitePreview(space.id, space.module, space.kind, space.title, invite.role, owner.name, "2026-12-21T10:00:00Z", me.id in space.members),
                    )
                }
            }
            else -> refuse(HttpStatusCode.NotFound, "not_found", "No such thing.")
        }
    }

    private fun spaceRoute(
        scope: MockRequestHandleScope,
        me: User,
        method: HttpMethod,
        parts: List<String>,
        query: Parameters,
        body: String,
    ): HttpResponseData {
        val wire = ServerClient.wire
        fun <T> read(serializer: KSerializer<T>): T = wire.decodeFromString(serializer, body)
        val (space, role) = member(spaces[parts[0]], me)
        val rest = parts.drop(1)
        fun owner() {
            if (!role.canManage) refuse(HttpStatusCode.Forbidden, "forbidden", "Only an owner can do that.")
        }
        return when {
            rest.isEmpty() && method == HttpMethod.Get -> scope.ok(Space.serializer(), view(space, role))
            rest.isEmpty() && method == HttpMethod.Patch -> {
                owner()
                space.title = title(read(SpaceUpdate.serializer()).title)
                scope.ok(Space.serializer(), view(space, role))
            }
            rest.isEmpty() && method == HttpMethod.Delete -> {
                owner()
                spaces.remove(space.id)
                scope.respond("", HttpStatusCode.NoContent)
            }
            rest == listOf("members") && method == HttpMethod.Get -> scope.ok(ListSerializer(Member.serializer()), members(space, me))
            rest == listOf("members") && method == HttpMethod.Post -> {
                owner()
                val add = read(AddMember.serializer())
                space.members[add.userId] = add.role
                scope.ok(ListSerializer(Member.serializer()), members(space, me))
            }
            rest.size == 2 && rest[0] == "members" && method == HttpMethod.Patch -> {
                owner()
                space.members[rest[1]] = read(RoleChange.serializer()).role
                scope.ok(ListSerializer(Member.serializer()), members(space, me))
            }
            rest.size == 2 && rest[0] == "members" && method == HttpMethod.Delete -> {
                if (rest[1] != me.id) owner()
                space.members.remove(rest[1])
                scope.respond("", HttpStatusCode.NoContent)
            }
            rest == listOf("invites") && method == HttpMethod.Post -> {
                owner()
                val new = read(NewInvite.serializer())
                val invite = FakeInvite(nextId("i"), "code${ids}", space.id, new.role)
                invites[invite.code] = invite
                scope.ok(
                    Invite.serializer(),
                    Invite(invite.id, invite.code, invite.role, "$FAKE_SERVER_URL/join/${invite.code}", joinAppLink(FAKE_SERVER_URL, invite.code), "2026-12-21T10:00:00Z"),
                    HttpStatusCode.Created,
                )
            }
            rest == listOf("entries") && method == HttpMethod.Get -> {
                val since = query["since"]?.toLongOrNull() ?: 0
                val limit = minOf(query["limit"]?.toIntOrNull() ?: MAX_BATCH, pageSize)
                val from = if (since > space.seq) 0 else since
                val only = query.getAll("collection")?.toSet()
                val after = space.entries.values.filter { it.seq > from && (only == null || it.collection in only) }.sortedBy { it.seq }
                val page = after.take(limit)
                val more = after.size > limit
                scope.ok(PullResult.serializer(), PullResult(if (more) page.last().seq else space.seq, page, more))
            }
            rest.size == 3 && rest[0] == "entries" && method == HttpMethod.Get -> {
                val entry = space.entries[rest[1] to rest[2]] ?: refuse(HttpStatusCode.NotFound, NO_ENTRY, "No such entry.")
                scope.ok(Entry.serializer(), entry)
            }
            rest == listOf("entries") && method == HttpMethod.Post -> {
                if (!role.canEdit) refuse(HttpStatusCode.Forbidden, "forbidden", "You can only view this.")
                scope.ok(PushResult.serializer(), apply(space, me.id, read(PushRequest.serializer()).changes))
            }
            rest == listOf("media") && method == HttpMethod.Post -> {
                if (!role.canEdit) refuse(HttpStatusCode.Forbidden, "forbidden", "You can only view this.")
                scope.ok(MediaRef.serializer(), MediaRef(nextId("m"), "image/jpeg", body.length.toLong(), "sha"), HttpStatusCode.Created)
            }
            else -> refuse(HttpStatusCode.NotFound, "not_found", "No such thing.")
        }
    }

    private fun title(value: String): String =
        value.trim().takeIf { it.isNotEmpty() && it.length <= 200 } ?: refuse(HttpStatusCode.BadRequest, "bad_request", "A title must have 1 to 200 characters.")

    private fun <T> MockRequestHandleScope.ok(serializer: KSerializer<T>, value: T, status: HttpStatusCode = HttpStatusCode.OK): HttpResponseData =
        respond(ServerClient.wire.encodeToString(serializer, value), status, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun MockRequestHandleScope.error(status: HttpStatusCode, code: String, message: String): HttpResponseData =
        respond(ServerClient.wire.encodeToString(ApiError.serializer(), ApiError(code, message)), status, headersOf(HttpHeaders.ContentType, "application/json"))
}
