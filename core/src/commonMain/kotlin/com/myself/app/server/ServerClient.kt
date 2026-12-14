package com.myself.app.server

import com.myself.app.sharelink.AddMember
import com.myself.app.sharelink.ApiError
import com.myself.app.sharelink.AuthConfig
import com.myself.app.sharelink.EntryChange
import com.myself.app.sharelink.Invite
import com.myself.app.sharelink.InvitePreview
import com.myself.app.sharelink.KIND_PERSONAL
import com.myself.app.sharelink.MAX_BATCH
import com.myself.app.sharelink.Me
import com.myself.app.sharelink.MediaRef
import com.myself.app.sharelink.NO_ENTRY
import com.myself.app.sharelink.Entry
import com.myself.app.sharelink.Member
import com.myself.app.sharelink.NewInvite
import com.myself.app.sharelink.NewSpace
import com.myself.app.sharelink.PendingInvite
import com.myself.app.sharelink.Person
import com.myself.app.sharelink.PullResult
import com.myself.app.sharelink.PushRequest
import com.myself.app.sharelink.PushResult
import com.myself.app.sharelink.Role
import com.myself.app.sharelink.RoleChange
import com.myself.app.sharelink.ServerEvent
import com.myself.app.sharelink.Space
import com.myself.app.sharelink.SpaceUpdate
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.sse.SSEClientException
import io.ktor.client.plugins.sse.sse
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.content.TextContent
import io.ktor.http.encodeURLParameter
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException

/**
 * The Myself Server's API at [address], as the person signed in there ([token] gives their access
 * token; `renew` when the server just refused the last one). Every failure is a [ServerException]:
 * out of reach, sign in again, or what the server refused and why.
 */
class ServerClient(
    val address: String,
    private val http: HttpClient,
    private val token: suspend (renew: Boolean) -> String,
) {
    /** Where the server's sign-in is; asked before anyone is signed in. */
    suspend fun authConfig(): AuthConfig = call(HttpMethod.Get, "/auth/config", AuthConfig.serializer(), auth = false)

    suspend fun me(): Me = call(HttpMethod.Get, "/me", Me.serializer())

    /** Who already shares something with the person: the ones "Add someone you share with" offers. */
    suspend fun people(): List<Person> = call(HttpMethod.Get, "/people", ListSerializer(Person.serializer()))

    /** The spaces the person is in, of [module] only when given. */
    suspend fun spaces(module: String? = null): List<Space> =
        call(HttpMethod.Get, "/spaces" + (module?.let { "?module=${it.encodeURLPathPart()}" } ?: ""), ListSerializer(Space.serializer()))

    suspend fun createSpace(new: NewSpace): Space = call(HttpMethod.Post, "/spaces", Space.serializer(), body = encode(NewSpace.serializer(), new))

    /** The person's own space for [module], made the first time it is asked for. */
    suspend fun personalSpace(module: String): Space = createSpace(NewSpace(module, KIND_PERSONAL, ""))

    suspend fun space(id: String): Space = call(HttpMethod.Get, spacePath(id), Space.serializer())

    suspend fun renameSpace(id: String, title: String): Space =
        call(HttpMethod.Patch, spacePath(id), Space.serializer(), body = encode(SpaceUpdate.serializer(), SpaceUpdate(title)))

    /** Stops sharing it (an owner): the space goes for everyone in it. */
    suspend fun deleteSpace(id: String) = send(HttpMethod.Delete, spacePath(id))

    suspend fun members(id: String): List<Member> = call(HttpMethod.Get, spacePath(id) + "/members", MEMBERS)

    suspend fun addMember(id: String, userId: String, role: Role): List<Member> =
        call(HttpMethod.Post, spacePath(id) + "/members", MEMBERS, body = encode(AddMember.serializer(), AddMember(userId, role)))

    suspend fun setRole(id: String, userId: String, role: Role): List<Member> =
        call(HttpMethod.Patch, memberPath(id, userId), MEMBERS, body = encode(RoleChange.serializer(), RoleChange(role)))

    /** Removes [userId] from it (an owner), or leaves it (the person's own id). */
    suspend fun removeMember(id: String, userId: String) = send(HttpMethod.Delete, memberPath(id, userId))

    suspend fun invites(id: String): List<PendingInvite> =
        call(HttpMethod.Get, spacePath(id) + "/invites", ListSerializer(PendingInvite.serializer()))

    suspend fun createInvite(id: String, role: Role): Invite =
        call(HttpMethod.Post, spacePath(id) + "/invites", Invite.serializer(), body = encode(NewInvite.serializer(), NewInvite(role)))

    suspend fun revokeInvite(id: String, inviteId: String) =
        send(HttpMethod.Delete, spacePath(id) + "/invites/" + inviteId.encodeURLPathPart())

    /** What an invite is for, before it is accepted. */
    suspend fun previewInvite(code: String): InvitePreview =
        call(HttpMethod.Get, "/invites/" + code.encodeURLPathPart(), InvitePreview.serializer())

    /** Accepts an invite: the space it is for, now with the person in it. */
    suspend fun acceptInvite(code: String): Space =
        call(HttpMethod.Post, "/invites/" + code.encodeURLPathPart() + "/accept", Space.serializer())

    /** What changed in the space after [since], oldest first, [limit] at most. */
    suspend fun pull(id: String, since: Long, limit: Int = MAX_BATCH, collections: Set<String>? = null): PullResult =
        call(
            HttpMethod.Get,
            spacePath(id) + "/entries?since=$since&limit=$limit" + collections.orEmpty().joinToString("") { "&collection=${it.encodeURLParameter()}" },
            PullResult.serializer(),
        )

    /** One entry of the space as it is now; null when it never was there. */
    suspend fun entry(id: String, collection: String, entryId: String): Entry? = try {
        call(HttpMethod.Get, spacePath(id) + "/entries/${collection.encodeURLPathPart()}/${entryId.encodeURLPathPart()}", Entry.serializer())
    } catch (e: ServerRefused) {
        if (e.code == NO_ENTRY) null else throw e
    }

    /** Sends the phone's changes (at most [MAX_BATCH]); each one's place in the space's feed comes back. */
    suspend fun push(id: String, changes: List<EntryChange>): PushResult =
        call(HttpMethod.Post, spacePath(id) + "/entries", PushResult.serializer(), body = encode(PushRequest.serializer(), PushRequest(changes)))

    /** Keeps a photo or a document in the space; the same file twice is kept once. */
    suspend fun uploadMedia(id: String, bytes: ByteArray, contentType: String): MediaRef =
        call(HttpMethod.Post, spacePath(id) + "/media", MediaRef.serializer()) {
            setBody(ByteArrayContent(bytes, ContentType.parse(contentType)))
        }

    /**
     * What changes for the person on the server, live, while it is collected: a space whose
     * content changed, or their spaces themselves (invited, removed, a space gone). Ends with a
     * [ServerException] when the connection drops; the caller connects again.
     */
    fun events(): Flow<ServerEvent> = channelFlow {
        val bearer = token(false)
        try {
            http.sse(
                urlString = address + "/events",
                request = {
                    header(HttpHeaders.Authorization, "Bearer $bearer")
                    timeout { requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS }
                },
            ) {
                incoming.collect { event ->
                    val data = event.data ?: return@collect
                    runCatching { wire.decodeFromString(ServerEvent.serializer(), data) }.getOrNull()?.let { send(it) }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SSEClientException) {
            if (e.response?.status == HttpStatusCode.Unauthorized) {
                // A token that ran out: the next connection has a new one.
                token(true)
            }
            throw ServerUnreachable(cause = e)
        } catch (e: ServerException) {
            throw e
        } catch (e: Exception) {
            throw ServerUnreachable(cause = e)
        }
        throw ServerUnreachable()
    }

    private suspend fun <T> call(
        method: HttpMethod,
        path: String,
        serializer: KSerializer<T>,
        auth: Boolean = true,
        body: String? = null,
        configure: HttpRequestBuilder.() -> Unit = {},
    ): T {
        // Named so: inside the request's builder, `build` and `body` would be its own.
        val json = body
        val text = exchange(method, path, auth) {
            if (json != null) setBody(TextContent(json, ContentType.Application.Json))
            configure()
        }
        return try {
            wire.decodeFromString(serializer, text)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            throw ServerRefused(200, "unreadable", "The server's answer couldn't be read. Update Myself and the server to the same version.")
        }
    }

    private suspend fun send(method: HttpMethod, path: String) {
        exchange(method, path, auth = true) {}
    }

    /** One request, again with a new token when the server refused the last one; the answer's text. */
    private suspend fun exchange(method: HttpMethod, path: String, auth: Boolean, configure: HttpRequestBuilder.() -> Unit): String {
        var renewed = false
        while (true) {
            val bearer = if (auth) token(renewed) else null
            val response = try {
                http.request(address + path) {
                    this.method = method
                    if (bearer != null) header(HttpHeaders.Authorization, "Bearer $bearer")
                    configure()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ServerException) {
                throw e
            } catch (e: Exception) {
                throw ServerUnreachable(cause = e)
            }
            val text = try {
                response.bodyAsText()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw ServerUnreachable(cause = e)
            }
            val status = response.status
            if (status.isSuccess()) return text
            if (status == HttpStatusCode.Unauthorized && auth) {
                if (!renewed) {
                    renewed = true
                    continue
                }
                throw SignInNeeded()
            }
            val error = runCatching { wire.decodeFromString(ApiError.serializer(), text) }.getOrNull()
            if (error == null && status.value in 502..504) throw ServerUnreachable()
            throw ServerRefused(
                status.value,
                error?.error ?: "http_${status.value}",
                error?.message?.takeIf { it.isNotBlank() } ?: "The server said ${status.value} ${status.description}.",
            )
        }
    }

    private fun spacePath(id: String) = "/spaces/" + id.encodeURLPathPart()

    private fun memberPath(id: String, userId: String) = spacePath(id) + "/members/" + userId.encodeURLPathPart()

    private fun <T> encode(serializer: KSerializer<T>, value: T): String = wire.encodeToString(serializer, value)

    companion object {
        /** The server's JSON: what the app doesn't know yet is skipped, not an error. */
        val wire = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            explicitNulls = false
        }

        private val MEMBERS = ListSerializer(Member.serializer())
    }
}
