package com.myself.app.platform

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig

/**
 * An ordinary HTTPS client for public files (the exercise GIFs on GitHub): OkHttp on Android,
 * URLSession on iOS, the platform's normal certificate checks. Not [com.myself.app.nas.NasHttp],
 * which only talks to the NAS host.
 */
expect fun plainHttpClient(config: HttpClientConfig<*>.() -> Unit = {}): HttpClient
