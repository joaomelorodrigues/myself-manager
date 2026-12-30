package com.myselfmanager.app.notify

/**
 * Whether the main screen is in front. Set by MainActivity on resume and pause.
 * The rest alarm uses it to stay quiet while the countdown is already on screen.
 * Read and written on the main thread.
 */
object AppVisibility {
    var visible: Boolean = false
}
