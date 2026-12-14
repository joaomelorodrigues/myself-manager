package com.myself.app.server

import com.myself.app.nas.nasEngine
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.sse.SSE
import io.ktor.http.Url
import io.ktor.serialization.kotlinx.json.json
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.io.IOException
import kotlinx.serialization.json.Json

/**
 * The HTTP clients for the Myself Server and its sign-in (Keycloak), one per host and certificate
 * setting, kept and reused. Each talks only to its host: a request anywhere else is refused before
 * it is sent, and redirects are not followed. "Trust this server's certificate" relaxes the check
 * for that host alone, as for the NAS.
 */
object ServerHttp {
    private val lock = SynchronizedObject()
    private val clients = mutableMapOf<String, HttpClient>()

    /** The client for the server at [address]: what [ServerClient] sends, and its live events. */
    fun client(address: String, trustSelfSigned: Boolean): HttpClient = cached("api", address, trustSelfSigned) { host ->
        HttpClient(nasEngine(host, trustSelfSigned)) { configureServer(host) }
    }

    /** The client for the sign-in's calls to [issuer] (the tokens), which reads their JSON itself. */
    fun signInClient(issuer: String, trustSelfSigned: Boolean): HttpClient = cached("oidc", issuer, trustSelfSigned) { host ->
        HttpClient(nasEngine(host, trustSelfSigned)) {
            configureServer(host)
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; explicitNulls = false }) }
        }
    }

    private fun cached(kind: String, address: String, trustSelfSigned: Boolean, make: (String) -> HttpClient): HttpClient {
        val host = Url(address).host
        val key = "$kind|${host.lowercase()}|$trustSelfSigned"
        return synchronized(lock) { clients.getOrPut(key) { make(host) } }
    }

    /** What every server client has, also used by the tests with a mock engine ([host] null: any host). */
    fun HttpClientConfig<*>.configureServer(host: String?) {
        expectSuccess = false
        followRedirects = false
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000
            socketTimeoutMillis = 40_000
            requestTimeoutMillis = 90_000
        }
        install(SSE)
        if (host != null) install(hostLock(host))
    }

    private fun hostLock(expected: String) = createClientPlugin("ServerHostLock") {
        on(Send) { request ->
            val host = request.url.host
            if (!host.equals(expected, ignoreCase = true)) {
                throw IOException("Refusing to contact $host. This client only talks to $expected.")
            }
            proceed(request)
        }
    }
}

/**
 * The server's address as typed, made whole: `192.168.1.10:4010` is `http://192.168.1.10:4010`,
 * and a trailing `/` goes. Throws [IllegalArgumentException] with a plain line when it isn't one.
 */
fun normalizeServerUrl(text: String): String {
    val trimmed = text.trim().trimEnd('/')
    require(trimmed.isNotEmpty()) { "Type the server's address." }
    val whole = if ("://" in trimmed) trimmed else "http://$trimmed"
    val scheme = whole.substringBefore("://").lowercase()
    require(scheme == "http" || scheme == "https") { "The address starts with http:// or https://." }
    val rest = whole.substringAfter("://")
    require('?' !in rest && '#' !in rest && rest.none { it.isWhitespace() }) { "That isn't a server address." }
    val host = runCatching { Url("$scheme://$rest").host }.getOrDefault("")
    require(host.isNotEmpty() && rest.substringBefore('/').substringBefore(':').isNotEmpty()) { "That isn't a server address." }
    return "$scheme://$rest"
}

/** "192.168.1.10:4010" from the server's address, for the line that says what a module is on. */
fun serverLabel(address: String): String = address.substringAfter("://").trimEnd('/')
