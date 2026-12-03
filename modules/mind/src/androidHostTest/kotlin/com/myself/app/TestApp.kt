package com.myself.app

import android.app.Application
import com.myself.app.mind.MindModule
import com.myself.app.modules.Modules

/** The app as Robolectric starts it for Mind's tests: with only Mind installed, as `HealthSyncApp` installs every module. */
class TestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Modules.install(listOf(MindModule))
    }
}
