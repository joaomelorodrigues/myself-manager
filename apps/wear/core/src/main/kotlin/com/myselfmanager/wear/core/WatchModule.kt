package com.myselfmanager.wear.core

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController

/**
 * A module's side on the watch. The watch app is a skeleton (the main list, the theme, the link
 * that says which modules are on) that knows a module only through this, as the phone app knows
 * its modules through `AppModule`. Its row is on the main list while the phone's module with the
 * same [id] is on, and opens [route]. Its data comes from the phone at its own paths.
 *
 * [WatchModules] lists the modules this build has.
 */
interface WatchModule {
    /** The phone module's id: the watch shows this one while that one is on. */
    val id: String
    val title: String

    @get:DrawableRes
    val icon: Int

    /** Its first screen, opened from its row on the main list. Its other routes start with "$route/". */
    val route: String

    /** Starts what it keeps running, once, as the app opens. */
    fun init(context: Context) {}

    /** Its line under its title on the main list (the workout under way, the next one); null for none. */
    @Composable
    fun status(): WatchStatus? = null

    /** Its screens, in the app's navigation. [nav] moves between them. */
    fun NavGraphBuilder.screens(nav: NavHostController)

    /** What it does while the app is open: Workout goes back into a workout left running. */
    @Composable
    fun AppEffects(nav: NavHostController) {}
}

/** A module's line on the main list. [now]: something under way, shown in orange. */
data class WatchStatus(val line: String, val now: Boolean = false)

/** The modules this build of the watch app has, in no particular order (the phone's order wins). */
object WatchModules {
    private var installed: List<WatchModule>? = null

    val all: List<WatchModule>
        get() = checkNotNull(installed) { "No modules installed: the app installs them as it starts." }

    /** Called once, first thing, as the app starts: keeps [modules] and starts each one. */
    fun install(context: Context, modules: List<WatchModule>) {
        if (installed == null) installed = modules
        modules.forEach { it.init(context.applicationContext) }
    }
}

/**
 * The modules the main list shows: those of [all] that are on on the phone ([on], in the phone's
 * order). Every one of them, in [all]'s order, while the phone has not said yet (null): an older
 * phone app never says.
 */
fun shownModules(all: List<WatchModule>, on: List<String>?): List<WatchModule> {
    if (on == null) return all
    return on.mapNotNull { id -> all.firstOrNull { it.id == id } }
}
