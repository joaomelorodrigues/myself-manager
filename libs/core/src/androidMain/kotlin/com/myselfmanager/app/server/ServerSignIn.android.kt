package com.myselfmanager.app.server

import androidx.activity.ComponentActivity
import org.publicvalue.multiplatform.oidc.appsupport.AndroidCodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlowFactory

/** The browser sign-in of the app's activity, registered as it starts. */
private var factory: AndroidCodeAuthFlowFactory? = null

/**
 * Lets the Myself Manager Server's sign-in open a Custom Tab from [activity] and hear its answer. Called
 * in the activity's `onCreate`, before it starts: the browser's answer comes back through it.
 */
fun registerServerSignIn(activity: ComponentActivity) {
    factory = AndroidCodeAuthFlowFactory(useWebView = false, ephemeralSession = true).also { it.registerActivity(activity) }
}

internal actual fun authFlowFactory(): CodeAuthFlowFactory =
    factory ?: throw SignInNeeded("Open Myself Manager to sign in to the server.")
