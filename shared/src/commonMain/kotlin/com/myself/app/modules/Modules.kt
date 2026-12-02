package com.myself.app.modules

import com.myself.app.migration.NasFolderRename
import com.myself.app.platform.PlatformContext
import com.myself.app.settings.BackupSection

/**
 * The modules this build of the app has, in the order Home and Settings → Modules show them until
 * another is chosen there ([ModuleOrder]). The skeleton does not name them: the app installs them
 * ([install]) as it starts, before anything asks for them, and everything else goes through
 * [AppModule]. Leaving one out of the list takes it out of the app.
 */
object Modules {
    private var installed: List<AppModule>? = null

    val all: List<AppModule>
        get() = checkNotNull(installed) { "No modules installed: the app installs them as it starts (installModules)." }

    /** The modules of this build, in their order. Called once, first thing, as the app starts. */
    fun install(modules: List<AppModule>) {
        installed = modules
    }

    /** Every module's field in the backup, whether the module is on or off. */
    val backupSections: List<BackupSection<*>> get() = all.mapNotNull { it.backup }

    /** Every module's older NAS folder names, whether the module is on or off: renamed once per phone. */
    val nasRenames: List<NasFolderRename> get() = all.flatMap { it.nas?.renames.orEmpty() }

    /** The reminders (their actions) of the modules in [off]. */
    fun remindersOf(off: Set<String>): Set<String> =
        all.filter { it.id in off }.flatMapTo(mutableSetOf()) { module -> module.reminders.map { it.kind.action } }
}

/** The reminders that must not fire: those of the modules turned off on this phone. */
fun PlatformContext.remindersOff(): Set<String> = Modules.remindersOf(moduleSwitches().off.value)

/** The modules turned on on this phone, in the order chosen in Settings → Modules ([ModuleOrder]). */
fun PlatformContext.modulesOn(): List<AppModule> {
    val off = moduleSwitches().off.value
    return inOrder(Modules.all, moduleOrder().ids.value).filter { it.id !in off }
}
