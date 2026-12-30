package com.myselfmanager.app.vitals

import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.preferences
import com.myselfmanager.app.server.serverAccounts
import com.myselfmanager.app.server.serverSettings

/**
 * The person's yes to their health data going to the server: asked for on its own, off until they
 * turn it on, and only for the server and the account it was given for.
 */
object HealthConsent {
    private const val FILE = "health_consent"
    private const val FOR = "for"

    const val NEEDED = "Health isn't sent to the server until you say so in its settings."

    fun given(context: PlatformContext): Boolean = who(context).let { it != null && it == prefs(context).getString(FOR, null) }

    fun set(context: PlatformContext, given: Boolean) {
        prefs(context).edit().putString(FOR, if (given) who(context) else null).commit()
    }

    /** The server and the account Health is on now; null while no one is signed in. */
    private fun who(context: PlatformContext): String? {
        val address = context.serverSettings().get(VitalsModule.id).takeIf { it.isSet }?.address ?: return null
        return context.serverAccounts().account(address)?.takeIf { it.signedIn }?.let { "$address ${it.userId}" }
    }

    private fun prefs(context: PlatformContext) = context.preferences(FILE)
}
