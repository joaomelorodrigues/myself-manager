package com.myselfmanager.app

import android.app.Application
import com.myselfmanager.app.mind.MindModule
import com.myselfmanager.app.modules.Modules

/** The app as Robolectric starts it for Mind's tests: with only Mind installed, as `HealthSyncApp` installs every module. */
class TestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Modules.install(listOf(MindModule))
    }
}
