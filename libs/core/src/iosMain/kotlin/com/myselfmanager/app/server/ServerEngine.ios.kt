package com.myselfmanager.app.server

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin

/**
 * URLSession engine for [ServerHttp]. Redirects are left to Ktor, which [ServerHttp] configures not
 * to follow them.
 */
internal actual fun serverEngine(): HttpClientEngine = Darwin.create()
