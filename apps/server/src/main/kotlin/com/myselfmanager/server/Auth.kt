package com.myselfmanager.server

import com.auth0.jwk.JwkProvider
import com.auth0.jwk.JwkProviderBuilder
import com.myselfmanager.app.sharelink.ApiError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.AuthenticationConfig
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.auth.principal
import io.ktor.server.response.header
import io.ktor.server.response.respond
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** The person behind a request: the token's subject, and their names at the identity provider. */
data class Caller(val id: String, val username: String, val name: String)

/** Anyone signed in, whatever they came through: the app or an assistant. */
const val AUTH = "oidc"

/** Signed in through the app itself. An assistant's token only opens `/mcp`: not the api, where an account is deleted. */
const val APP = "app"

/**
 * Requests carry an access token from the identity provider (Keycloak, or any OpenID Connect
 * issuer). It must be signed by one of the issuer's keys, come from [Config.oidcIssuer], be for
 * [Config.oidcAudience] and be in date. The person is recorded the first time they are seen, and
 * their names kept up to date.
 */
fun AuthenticationConfig.oidc(config: Config, keys: JwkProvider, store: Store) {
    val seen = SeenUsers(store)
    listOf(AUTH, APP).forEach { oidc(it, config, keys, store, seen) }
}

private fun AuthenticationConfig.oidc(provider: String, config: Config, keys: JwkProvider, store: Store, seen: SeenUsers) {
    jwt(provider) {
        realm = "myself-manager"
        verifier(keys, config.oidcIssuer) {
            acceptLeeway(30)
            withAudience(config.oidcAudience)
        }
        validate { credential ->
            val id = credential.payload.subject?.takeIf { it.isNotBlank() } ?: return@validate null
            if (provider == APP && credential.payload.getClaim("azp").asString() != config.oidcClientId) return@validate null
            // Deleted a moment ago: a token lasts a few minutes more, and must not make them again.
            if (store.isDeleted(id)) return@validate null
            val username = credential.payload.getClaim("preferred_username").asString()?.takeIf { it.isNotBlank() } ?: id
            val name = credential.payload.getClaim("name").asString()?.takeIf { it.isNotBlank() } ?: username
            withContext(Dispatchers.IO) { seen.saw(id, username, name) }
            Caller(id, username, name)
        }
        challenge { _, _ ->
            // Where to sign in, for an MCP client (RFC 9728); the app knows already.
            call.response.header(HttpHeaders.WWWAuthenticate, Mcp.challenge(config))
            call.respond(HttpStatusCode.Unauthorized, ApiError("unauthorized", "Sign in again."))
        }
    }
}

/** The issuer's keys, fetched from [Config.oidcJwksUrl] and kept for a while. */
fun issuerKeys(config: Config): JwkProvider = JwkProviderBuilder(URI(config.oidcJwksUrl).toURL())
    .cached(10, 24, TimeUnit.HOURS)
    .rateLimited(10, 1, TimeUnit.MINUTES)
    .build()

val ApplicationCall.caller: Caller
    get() = principal<Caller>() ?: throw ApiException(HttpStatusCode.Unauthorized, "unauthorized", "Sign in again.")

/** Writes a person to the database when first seen, when their names change, and every ten minutes. */
private class SeenUsers(private val store: Store) {
    private val last = ConcurrentHashMap<String, Pair<String, Long>>()

    fun saw(id: String, username: String, name: String) {
        val now = System.currentTimeMillis()
        val key = "$username\u0000$name"
        val before = last[id]
        if (before != null && before.first == key && now - before.second < TEN_MINUTES) return
        store.upsertUser(id, username, name)
        last[id] = key to now
    }

    private companion object {
        const val TEN_MINUTES = 10 * 60 * 1000L
    }
}
