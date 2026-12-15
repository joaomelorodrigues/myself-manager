package com.myself.app.server

import io.ktor.client.engine.HttpClientEngine

/**
 * The engine of [ServerHttp]'s clients. Android: OkHttp, with a trust manager and hostname
 * verifier bound to [host] when [trustSelfSigned]. iOS: URLSession, accepting the server trust for
 * [host] alone when [trustSelfSigned]. The platform's trust store is left as it is, and redirects
 * are not followed.
 */
internal expect fun serverEngine(host: String, trustSelfSigned: Boolean): HttpClientEngine

/** Case-insensitive host match that ignores IPv6 brackets. */
internal fun sameHost(left: String, right: String): Boolean =
    left.removePrefix("[").removeSuffix("]").equals(right.removePrefix("[").removeSuffix("]"), ignoreCase = true)
