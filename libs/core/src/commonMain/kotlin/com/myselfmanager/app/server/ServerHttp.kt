package com.myselfmanager.app.server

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
 * The HTTP clients for the Myself Manager Server and its sign-in (Keycloak), one per host, kept and reused.
 * Each talks only to its host, and on HTTPS ([isSecure]): any other request is refused before it is
 * sent, and redirects are not followed.
 */
object ServerHttp {
    private val lock = SynchronizedObject()
    private val clients = mutableMapOf<String, HttpClient>()

    /** The client for the server at [address]: what [ServerClient] sends, and its live events. */
    fun client(address: String): HttpClient = cached("api", address) { host ->
        HttpClient(serverEngine()) { configureServer(host) }
    }

    /** The client for the sign-in's calls to [issuer] (the tokens), which reads their JSON itself. */
    fun signInClient(issuer: String): HttpClient = cached("oidc", issuer) { host ->
        HttpClient(serverEngine()) {
            configureServer(host)
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; explicitNulls = false }) }
        }
    }

    private fun cached(kind: String, address: String, make: (String) -> HttpClient): HttpClient {
        val host = Url(address).host
        val key = "$kind|${host.lowercase()}"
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
            if (!isSecure(request.url.build())) throw IOException("Refusing to contact $host without HTTPS.")
            proceed(request)
        }
    }
}

/**
 * The server's address as typed, made whole: `api.example.com` is `https://api.example.com`, and a
 * trailing `/` goes. A server is on HTTPS, since the account's tokens go to it; plain HTTP only for
 * one on this device ([LOCAL_HOSTS]), as when the platform runs on the computer for development.
 * Throws [IllegalArgumentException] with a plain line when it isn't one.
 */
fun normalizeServerUrl(text: String): String {
    val trimmed = text.trim().trimEnd('/')
    require(trimmed.isNotEmpty()) { "Type the server's address." }
    val whole = if ("://" in trimmed) trimmed else "https://$trimmed"
    val scheme = whole.substringBefore("://").lowercase()
    require(scheme == "http" || scheme == "https") { "The address starts with https://." }
    val rest = whole.substringAfter("://")
    require('?' !in rest && '#' !in rest && rest.none { it.isWhitespace() }) { "That isn't a server address." }
    val url = runCatching { Url("$scheme://$rest") }.getOrNull()
    require(url != null && url.host.isNotEmpty() && rest.substringBefore('/').substringBefore(':').isNotEmpty()) { "That isn't a server address." }
    require(isSecure(url)) {
        "The server must be on HTTPS: its address starts with https://."
    }
    return "$scheme://$rest"
}

/** Tokens may go to [url]: it is on HTTPS, or on this device. */
internal fun isSecure(url: Url): Boolean =
    url.protocol.name == "https" || url.host.lowercase().removePrefix("[").removeSuffix("]") in LOCAL_HOSTS

/**
 * Where plain HTTP is still taken: this device, and the computer as Android's emulator sees it
 * (10.0.2.2), for the platform run there while developing.
 */
private val LOCAL_HOSTS = setOf("localhost", "127.0.0.1", "::1", "10.0.2.2")

/** "api.example.com" from the server's address, for the line that says what a module is on. */
fun serverLabel(address: String): String = address.substringAfter("://").trimEnd('/')
