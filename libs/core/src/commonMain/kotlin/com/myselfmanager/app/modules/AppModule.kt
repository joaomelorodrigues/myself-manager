package com.myselfmanager.app.modules

import com.myselfmanager.app.notify.ModuleReminder
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.myselfmanager.app.server.ModuleServer
import com.myselfmanager.app.settings.BackupSection
import com.myselfmanager.app.ui.DayRow
import org.jetbrains.compose.resources.DrawableResource

/**
 * A part of the app that can be turned off in Settings → Modules. The app is a skeleton (Home,
 * Settings, the server connection) that knows a module only through this: each one that is on has
 * its card on Home, which opens its page. One that is off (or that a build leaves out) has no card,
 * no page, no reminders, takes no shares and does not touch the server. What it keeps stays on the
 * phone and in the backup either way, so turning it back on finds everything where it was.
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

    /** Takes text and links shared from another app ("Share → Myself Manager"). */
    val takesShares: Boolean

    /** What it makes of [text] written in Home's "+" ("Task"): its button there, when it [takesShares]. */
    fun keepsAs(text: String): String = title

    /** Its field in the backup, or null when it keeps nothing worth a backup. */
    val backup: BackupSection<*>?

    /** The reminders it owns, planned by [com.myselfmanager.app.notify.ReminderScheduler]: none while it is off. */
    val reminders: List<ModuleReminder> get() = emptyList()

    /** What it keeps on the Myself Manager Server and does in a sync, or null for a module that keeps nothing there. */
    val server: ModuleServer? get() = null

    /**
     * It works things out from the person's measurements and goal ([com.myselfmanager.app.settings.UserProfile]):
     * they are asked for when it is chosen or turned on without them, and for no other module.
     */
    val needsAboutYou: Boolean get() = false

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

    /**
     * Words written in Home's "+", kept at once: what to say about it. Null when something has to be
     * asked first (which list); its page then opens with [receiveShared].
     */
    fun keep(text: String): String? = null

    /** Its data changed from outside (a backup was imported): read it again. */
    fun reload() {}

    /** Its [AppModule.note] was dismissed. */
    fun dismissNote() {}
}
