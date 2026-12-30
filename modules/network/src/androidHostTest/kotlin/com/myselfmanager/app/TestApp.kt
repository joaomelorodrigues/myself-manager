package com.myselfmanager.app

import android.app.Application
import com.myselfmanager.app.modules.Modules
import com.myselfmanager.app.network.NetworkModule

/** The app as Robolectric starts it for Network's tests: with only Network installed, as `HealthSyncApp` installs every module. */
class TestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Modules.install(listOf(NetworkModule))
    }
}
