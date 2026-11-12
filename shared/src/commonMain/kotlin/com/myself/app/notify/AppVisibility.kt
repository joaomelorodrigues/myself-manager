package com.myself.app.notify

/**
 * Whether the main screen is in front. Set by MainActivity on resume and pause.
 * The rest alarm uses it to stay quiet while the countdown is already on screen.
 */
object AppVisibility {
    @Volatile
    var visible: Boolean = false
}
