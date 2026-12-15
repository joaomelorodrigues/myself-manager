package com.myself.app.server

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin
import kotlinx.cinterop.convert
import platform.Foundation.NSURLAuthenticationMethodServerTrust
import platform.Foundation.NSURLCredential
import platform.Foundation.NSURLSessionAuthChallengePerformDefaultHandling
import platform.Foundation.NSURLSessionAuthChallengeUseCredential
import platform.Foundation.credentialForTrust
import platform.Foundation.serverTrust

/**
 * URLSession engine for [ServerHttp]. With [trustSelfSigned] on, the server-trust
 * challenge is answered with the server's own certificate, but only when the challenge is
 * for [host]; every other challenge gets the system's default handling. Redirects are
 * left to Ktor, which [ServerHttp] configures not to follow them.
 */
internal actual fun serverEngine(host: String, trustSelfSigned: Boolean): HttpClientEngine = Darwin.create {
    if (trustSelfSigned) {
        handleChallenge { _, _, challenge, completionHandler ->
            val space = challenge.protectionSpace
            val trust = space.serverTrust
            if (
                space.authenticationMethod == NSURLAuthenticationMethodServerTrust &&
                sameHost(space.host, host) &&
                trust != null
            ) {
                completionHandler(NSURLSessionAuthChallengeUseCredential.convert(), NSURLCredential.credentialForTrust(trust))
            } else {
                completionHandler(NSURLSessionAuthChallengePerformDefaultHandling.convert(), null)
            }
        }
    }
}
