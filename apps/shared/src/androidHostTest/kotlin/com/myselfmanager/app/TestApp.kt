package com.myselfmanager.app

import android.app.Application

/** The app as Robolectric starts it for a test: with its modules installed, as `HealthSyncApp` does. */
class TestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        installModules()
    }
}
