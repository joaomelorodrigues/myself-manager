package com.myself.app

import android.app.Application
import com.myself.app.modules.Modules
import com.myself.app.workout.WorkoutModule

/** The app as Robolectric starts it for Workout's tests: with only Workout installed, as `HealthSyncApp` installs every module. */
class TestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Modules.install(listOf(WorkoutModule))
    }
}
