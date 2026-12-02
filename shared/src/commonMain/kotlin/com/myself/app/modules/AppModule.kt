package com.myself.app.modules

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.myself.app.settings.BackupSection
import org.jetbrains.compose.resources.DrawableResource

/**
 * A part of the app that can be turned off in Settings → Modules. The app shell knows a module
 * only through this: one that is off (or that a build leaves out) has no row in More, no page and
 * takes no shares. What it keeps stays on the phone and in the backup either way, so turning it
 * back on finds everything where it was.
 *
 * [Modules] lists the modules this build has.
 */
interface AppModule {
    /** Stable id: the key of its switch and the name of its page in More. Never change it. */
    val id: String
    val title: String

    /** The line under its title in More (until [moreNote] has something) and in Settings → Modules. */
    val summary: String
    val icon: DrawableResource
    val tint: Color

    /** Typed into all the time: the bottom bar hides on its page, so the page ends at the keyboard. */
    val hidesNavBar: Boolean

    /** Takes text and links shared from another app ("Share → Myself"). */
    val takesShares: Boolean

    /** Its field in the backup, or null when it keeps nothing worth a backup. */
    val backup: BackupSection<*>?

    /** Its live side, one for the whole app. Asked for whether the module is on or off. */
    @Composable
    fun controller(): ModuleController

    /** Replaces [summary] in More once there is something to count ("3 lists"); null until then. */
    @Composable
    fun moreNote(): String?

    /** Its page, opened from More. [onClose] goes back to More. */
    @Composable
    fun Screen(onClose: () -> Unit)
}

/** What the app shell asks of a module while the app runs. */
interface ModuleController {
    /** Coming in from More: its start page, nothing left open from last time. */
    fun openStart() {}

    /** Text or a link shared from another app. Only called on a module that [AppModule.takesShares]. */
    fun receiveShared(text: String) {}

    /** Its data changed from outside (a backup was imported): read it again. */
    fun reload() {}
}
