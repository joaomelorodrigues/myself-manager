package com.myself.app.wearlink

import kotlinx.serialization.Serializable

/*
 * The skeleton's part of the phone ↔ watch link: which modules are on. The watch's main list shows
 * the modules it has a side for that are on on the phone, in the phone's order. Each module's own
 * data goes at its own paths (Workout's: [WearPaths]).
 */
object WearShellPaths {
    /** The modules turned on on the phone ([WearModules]), published by the phone. */
    const val MODULES = "/myself/modules"

    /** Message from the watch: "tell me the modules again". */
    const val MODULES_REQUEST = "/myself/modules/request"
}

/** The modules turned on on the phone: their ids in the order Home shows them. */
@Serializable
data class WearModules(val on: List<String> = emptyList())
