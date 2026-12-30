package com.myselfmanager.app.server

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * OkHttp engine for [ServerHttp]. Redirects stay off (Ktor does not force that on a
 * preconfigured client). The host check itself is the Ktor plugin in [ServerHttp].
 */
internal actual fun serverEngine(): HttpClientEngine = OkHttp.create {
    preconfigured = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
}
