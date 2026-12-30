package com.myselfmanager.app.server

import io.ktor.client.engine.HttpClientEngine

/**
 * The engine of [ServerHttp]'s clients: OkHttp on Android, URLSession on the iPhone. Certificates are
 * checked the platform's way, against its own authorities, and redirects are not followed.
 */
internal expect fun serverEngine(): HttpClientEngine
