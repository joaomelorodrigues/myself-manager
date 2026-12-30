package com.myselfmanager.app.watch

import com.myselfmanager.app.platform.PlatformContext

/** The Galaxy Watch pairs with Android phones only: nothing to send from an iPhone. */
actual object WatchLink {
    actual fun planChanged(context: PlatformContext) {}
}
