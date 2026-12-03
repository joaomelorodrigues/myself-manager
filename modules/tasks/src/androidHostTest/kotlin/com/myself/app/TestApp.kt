package com.myself.app

import android.app.Application
import com.myself.app.modules.Modules
import com.myself.app.tasks.TasksModule

/** The app as Robolectric starts it for Tasks's tests: with only Tasks installed, as `HealthSyncApp` installs every module. */
class TestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Modules.install(listOf(TasksModule))
    }
}
