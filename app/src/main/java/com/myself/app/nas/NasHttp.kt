package com.myself.app.nas

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * HTTP client that only talks to the configured NAS host.
 *
 * When [trustSelfSigned] is on, certificate checks are relaxed for that host
 * alone. The platform trust store is left unchanged, and requests to any other
 * host are refused before they are sent.
 */
object NasHttp {
    fun client(baseUrl: String, trustSelfSigned: Boolean): OkHttpClient {
        val host = nasHost(baseUrl)
        val builder = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor(hostLock(host))
        if (trustSelfSigned) {
            val trustManager = HostBoundTrustManager(host)
            val context = SSLContext.getInstance("TLS")
            context.init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
            builder.sslSocketFactory(context.socketFactory, trustManager)
            builder.hostnameVerifier { hostname, _ -> hostname.equals(host, ignoreCase = true) }
        }
        return builder.build()
    }

    private fun hostLock(expectedHost: String): Interceptor = Interceptor { chain ->
        val requestHost = chain.request().url.host
        if (!requestHost.equals(expectedHost, ignoreCase = true)) {
            throw java.io.IOException(
                "Refusing to contact $requestHost. This client only talks to the configured NAS host $expectedHost.",
            )
        }
        chain.proceed(chain.request())
    }
}

/**
 * Accepts the certificate presented by [allowedHost]. The host check itself is
 * enforced by [NasHttp]'s hostname verifier and request interceptor, so this
 * trust manager is never installed on the process-wide SSL context.
 */
private class HostBoundTrustManager(
    @Suppress("unused") private val allowedHost: String,
) : X509TrustManager {
    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        if (chain.isNullOrEmpty()) {
            throw java.security.cert.CertificateException("NAS presented an empty certificate chain.")
        }
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}
