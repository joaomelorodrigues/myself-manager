package com.myself.app.modules

import com.myself.app.lists.ListsModule
import com.myself.app.mind.MindModule
import com.myself.app.network.NetworkModule
import com.myself.app.nutri.NutriModule
import com.myself.app.platform.PlatformContext
import com.myself.app.settings.BackupSection
import com.myself.app.tasks.TasksModule
import com.myself.app.vitals.VitalsModule
import com.myself.app.workout.WorkoutModule

/**
 * The modules this build of the app has, in the order Home, More and Settings → Modules show them.
 * This is the one place that names them; everything else goes through [AppModule]. Leaving one
 * out of [all] takes it out of the app.
 */
object Modules {
    val all: List<AppModule> = listOf(WorkoutModule, NutriModule, TasksModule, ListsModule, NetworkModule, MindModule, VitalsModule)

    /** Every module's field in the backup, whether the module is on or off. */
    val backupSections: List<BackupSection<*>> get() = all.mapNotNull { it.backup }

    /** The reminders of the modules in [off]. */
    fun remindersOf(off: Set<String>): Set<String> = all.filter { it.id in off }.flatMapTo(mutableSetOf()) { it.reminders }
}

/** The reminders that must not fire: those of the modules turned off on this phone. */
fun PlatformContext.remindersOff(): Set<String> = Modules.remindersOf(moduleSwitches().off.value)
