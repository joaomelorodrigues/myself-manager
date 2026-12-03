package com.myself.app

import android.app.Application
import com.myself.app.modules.Modules
import com.myself.app.network.NetworkModule

/** The app as Robolectric starts it for Network's tests: with only Network installed, as `HealthSyncApp` installs every module. */
class TestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Modules.install(listOf(NetworkModule))
    }
}
