package com.myselfmanager.app

import android.app.Application
import com.myselfmanager.app.modules.Modules
import com.myselfmanager.app.tasks.TasksModule

/** The app as Robolectric starts it for Tasks's tests: with only Tasks installed, as `HealthSyncApp` installs every module. */
class TestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Modules.install(listOf(TasksModule))
    }
}
