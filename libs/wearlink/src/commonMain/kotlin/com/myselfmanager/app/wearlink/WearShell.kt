package com.myselfmanager.app.wearlink

import kotlinx.serialization.Serializable

/*
 * The skeleton's part of the phone ↔ watch link: which modules are on, and the accent. The watch's
 * main list shows the modules it has a side for that are on on the phone, in the phone's order, in
 * the phone's accent. Each module's own data goes at its own paths (Workout's: [WearPaths]).
 */
object WearShellPaths {
    /** The modules turned on on the phone and its accent ([WearModules]), published by the phone. */
    const val MODULES = "/myself-manager/modules"

    /** Message from the watch: "tell me the modules again". */
    const val MODULES_REQUEST = "/myself-manager/modules/request"
}

/**
 * The modules turned on on the phone: their ids in the order Home shows them. [accent]: the id of
 * the accent picked on the phone (Settings → Colour); empty from a phone before there was a pick,
 * and the watch keeps its orange.
 */
@Serializable
data class WearModules(val on: List<String> = emptyList(), val accent: String = "")
