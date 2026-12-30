package com.myselfmanager.app.server

import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.appsupport.IosCodeAuthFlowFactory

/**
 * An authentication session that keeps no cookies of its own, so iOS doesn't ask first whether
 * Myself Manager may use the site to sign in, and each sign-in starts clean.
 */
private val factory by lazy { IosCodeAuthFlowFactory(ephemeralBrowserSession = true) }

internal actual fun authFlowFactory(): CodeAuthFlowFactory = factory
