package com.myself.app.modules

import com.myself.app.notify.ModuleReminder
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.myself.app.server.ModuleServer
import com.myself.app.settings.BackupSection
import com.myself.app.ui.DayRow
import org.jetbrains.compose.resources.DrawableResource

/**
 * A part of the app that can be turned off in Settings → Modules. The app is a skeleton (Home,
 * Settings, the NAS and server connections) that knows a module only through this: each one that is on has its
 * card on Home, which opens its page. One that is off (or that a build leaves out) has no card, no
 * page, no reminders, takes no shares and does not touch the NAS or the server. What it keeps stays on the phone and in the backup either way,
 * so turning it back on finds everything where it was.
 *
 * [Modules] lists the modules this build has.
 */
interface AppModule {
    /** Stable id: the key of its switch and the name of its page. Never change it. */
    val id: String
    val title: String

    /** The line under its title in Settings → Modules, and on its card when it has nothing to say. */
    val summary: String
    val icon: DrawableResource
    val tint: Color

    /** Takes text and links shared from another app ("Share → Myself"). */
    val takesShares: Boolean

    /** Its field in the backup, or null when it keeps nothing worth a backup. */
    val backup: BackupSection<*>?

    /** The reminders it owns, planned by [com.myself.app.notify.ReminderScheduler]: none while it is off. */
    val reminders: List<ModuleReminder> get() = emptyList()

    /** What it keeps on the NAS and does in a sync, or null for a module that keeps nothing there. */
    val nas: ModuleNas? get() = null

    /**
     * What it keeps on the Myself Server and does in a sync, or null for a module that keeps
     * nothing there. A module is on the NAS or on the server, not both.
     */
    val server: ModuleServer? get() = null

    /** Its live side, one for the whole app. Asked for whether the module is on or off. */
    @Composable
    fun controller(): ModuleController

    /**
     * It has a settings page ([Settings]): a ⚙ on its page and in Settings → Modules opens it. A
     * module with nothing to set (no reminders, no store of its own) has none.
     */
    val hasSettings: Boolean get() = false

    /**
     * Its page, opened from its card on Home (or by a share or a reminder). [onClose] goes back
     * Home; [onSettings] opens its settings page, from the ⚙ beside its X (when [hasSettings]).
     */
    @Composable
    fun Screen(onClose: () -> Unit, onSettings: () -> Unit)

    /**
     * What its settings page holds below the page's title (its reminders, its store's access),
     * in groups; only asked for when [hasSettings]. Its reminders are there and nowhere else.
     */
    @Composable
    fun Settings() {}

    /**
     * Its card on Home, always there while it is on: the way into its page. [open] shows the page;
     * a card that opens somewhere inside it (a task, a person, a recipe) tells its own model first.
     */
    @Composable
    fun HomeCard(open: () -> Unit)

    /**
     * Its lines in "Your day" on Home (the workout, the meals), each ticked once done: empty on a
     * day with nothing, null for a module that has no part in the day. Home leaves "Your day" out
     * when no module that is on has a part in it.
     */
    @Composable
    fun todayRows(): List<DayRow>? = null

    /**
     * A short note for the toast (the workout's "plan changed"), shown on Home and on its own page;
     * null when there is none. Dismissing it calls [ModuleController.dismissNote].
     */
    @Composable
    fun note(): String? = null

    /**
     * What it does while the app is open, on or off (the app's events it listens to: a workout
     * reminder tapped, a workout done on the watch). [open] shows its page. Most have nothing.
     */
    @Composable
    fun AppEffects(open: () -> Unit) {}
}

/** What the app shell asks of a module while the app runs. */
interface ModuleController {
    /** Text or a link shared from another app. Only called on a module that [AppModule.takesShares]. */
    fun receiveShared(text: String) {}

    /** Its data changed from outside (a backup was imported): read it again. */
    fun reload() {}

    /** Its [AppModule.note] was dismissed. */
    fun dismissNote() {}
}
