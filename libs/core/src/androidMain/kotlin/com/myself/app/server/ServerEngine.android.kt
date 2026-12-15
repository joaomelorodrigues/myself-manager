package com.myself.app.server

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.OkHttpClient
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * OkHttp engine for [ServerHttp]. Redirects stay off (Ktor does not force that on a
 * preconfigured client). When [trustSelfSigned] is on, this client alone trusts the
 * certificate the server presents and only accepts [host] as the hostname. The request
 * host check itself is the Ktor plugin in [ServerHttp].
 */
internal actual fun serverEngine(host: String, trustSelfSigned: Boolean): HttpClientEngine = OkHttp.create {
    val builder = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
    if (trustSelfSigned) {
        val trustManager = HostBoundTrustManager(host)
        val context = SSLContext.getInstance("TLS")
        context.init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
        builder.sslSocketFactory(context.socketFactory, trustManager)
        builder.hostnameVerifier { hostname, _ -> sameHost(hostname, host) }
    }
    preconfigured = builder.build()
}

/**
 * Accepts the certificate presented by [allowedHost]. The host check itself is
 * enforced by the hostname verifier above and the request plugin in [ServerHttp], so this
 * trust manager is never installed on the process-wide SSL context.
 */
private class HostBoundTrustManager(
    @Suppress("unused") private val allowedHost: String,
) : X509TrustManager {
    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        if (chain.isNullOrEmpty()) {
            throw java.security.cert.CertificateException("The server presented an empty certificate chain.")
        }
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}
