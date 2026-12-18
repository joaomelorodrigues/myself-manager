package com.myself.app.modules

import com.myself.app.platform.PlatformContext

/** The Apple Watch has no Myself app: nothing to tell. */
actual object WatchModulesLink {
    actual fun publish(context: PlatformContext, on: List<String>, accent: String) {}
}
