package com.myselfmanager.app.modules

import com.myselfmanager.app.platform.PlatformContext

/** The Apple Watch has no Myself Manager app: nothing to tell. */
actual object WatchModulesLink {
    actual fun publish(context: PlatformContext, on: List<String>, accent: String) {}
}
