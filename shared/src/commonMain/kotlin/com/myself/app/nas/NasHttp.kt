package com.myself.app.nas

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.io.IOException

/**
 * HTTP client that only talks to the configured NAS host.
 *
 * When [trustSelfSigned] is on, certificate checks are relaxed for that host alone
 * (Android: a trust manager and hostname verifier bound to this client; iOS: the
 * URLSession server-trust challenge for that host). The platform trust store is left
 * unchanged, redirects are not followed, and requests to any other host are refused
 * before they are sent.
 *
 * The client for the current NAS host and certificate setting is kept and reused, so
 * repeated syncs share its connections (and, on iOS, its URLSession) instead of opening
 * a new one each time. A client for an earlier setting is left open: a run that started
 * before the settings changed may still be using it.
 */
object NasHttp {
    private val lock = SynchronizedObject()
    private var cached: Pair<String, HttpClient>? = null

    fun client(baseUrl: String, trustSelfSigned: Boolean): HttpClient {
        val host = nasHost(baseUrl)
        val key = "${host.lowercase()}|$trustSelfSigned"
        return synchronized(lock) {
            cached?.takeIf { it.first == key }?.second
                ?: HttpClient(nasEngine(host, trustSelfSigned)) { configureNas(host) }
                    .also { cached = key to it }
        }
    }

    /** Settings shared by every NAS client, also used by the tests with a mock engine. */
    internal fun HttpClientConfig<*>.configureNas(host: String) {
        expectSuccess = false
        followRedirects = false
        install(HttpTimeout) {
            connectTimeoutMillis = 12_000
            socketTimeoutMillis = 45_000
            requestTimeoutMillis = 120_000
        }
        install(hostLock(host))
    }

    private fun hostLock(expectedHost: String) = createClientPlugin("NasHostLock") {
        on(Send) { request ->
            val requestHost = request.url.host
            if (!sameNasHost(requestHost, expectedHost)) {
                throw IOException(
                    "Refusing to contact $requestHost. This client only talks to the configured NAS host $expectedHost.",
                )
            }
            proceed(request)
        }
    }
}

/**
 * Android: OkHttp with a trust manager and hostname verifier bound to [host] when
 * [trustSelfSigned]. iOS: Darwin (URLSession) accepting the server trust for [host]
 * only when [trustSelfSigned].
 */
internal expect fun nasEngine(host: String, trustSelfSigned: Boolean): HttpClientEngine
