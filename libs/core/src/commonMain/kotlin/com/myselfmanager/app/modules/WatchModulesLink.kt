package com.myselfmanager.app.modules

import com.myselfmanager.app.platform.PlatformContext

/**
 * Tells the watch app which modules are on and the accent (`WearShellPaths.MODULES`): its main list
 * shows the ones it has a side for, in this order, and none that is off here, in this accent. The
 * shell says it whenever either changes and as the app opens; the watch can also ask. A phone
 * without a watch (or an iPhone, whose watch has no app) does nothing.
 */
expect object WatchModulesLink {
    /** [on]: the ids of the modules that are on, in Home's order. [accent]: the accent's id. */
    fun publish(context: PlatformContext, on: List<String>, accent: String)
}
