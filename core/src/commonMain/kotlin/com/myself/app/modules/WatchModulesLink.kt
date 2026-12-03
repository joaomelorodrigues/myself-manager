package com.myself.app.modules

import com.myself.app.platform.PlatformContext

/**
 * Tells the watch app which modules are on (`WearShellPaths.MODULES`): its main list shows the
 * ones it has a side for, in this order, and none that is off here. The shell says it whenever the
 * modules on change and as the app opens; the watch can also ask. A phone without a watch (or an
 * iPhone, whose watch has no app) does nothing.
 */
expect object WatchModulesLink {
    /** [on]: the ids of the modules that are on, in Home's order. */
    fun publish(context: PlatformContext, on: List<String>)
}
