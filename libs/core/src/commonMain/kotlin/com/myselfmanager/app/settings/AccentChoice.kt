package com.myselfmanager.app.settings

import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.preferences
import com.myselfmanager.app.ui.theme.AccentPalette
import com.myselfmanager.app.ui.theme.AppAccent

/**
 * The accent picked in Settings → Colour, kept on this phone. The theme [load]s it as the app
 * starts; [pick] puts a new one on screen and saves it. The shell tells the watch, which follows.
 */
object AccentChoice {
    private const val FILE = "appearance"
    private const val KEY = "accent"
    private var loaded = false

    /** What was saved; orange before anything was. */
    fun read(context: PlatformContext): AccentPalette =
        AccentPalette.of(context.preferences(FILE).getString(KEY, null))

    /** Puts the saved accent on screen, the first time only: after that, what is on screen is the pick. */
    fun load(context: PlatformContext) {
        if (loaded) return
        loaded = true
        AppAccent.palette = read(context)
    }

    fun pick(context: PlatformContext, palette: AccentPalette) {
        AppAccent.palette = palette
        context.preferences(FILE).edit().putString(KEY, palette.id).apply()
    }
}
