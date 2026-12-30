package com.myselfmanager.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.myselfmanager.wear.core.WatchModules
import com.myselfmanager.wear.core.WatchShell
import com.myselfmanager.wear.core.ui.WatchAccent
import com.myselfmanager.wear.core.ui.WatchTheme
import com.myselfmanager.wear.workout.WorkoutWatch

/**
 * The app's one screen: the skeleton's main list with the modules this build has. No ambient mode:
 * while a workout is under way Workout keeps the screen on; otherwise, when the watch dims, it shows
 * the watch face, and a workout left running goes on in its module's service, whose icon on the watch
 * face (or raising the wrist) brings the app back.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WatchModules.install(this, MODULES)
        WatchAccent.load(this)
        setContent {
            WatchTheme { WatchShell() }
        }
    }

    private companion object {
        /** The modules with a side on the watch. */
        val MODULES = listOf(WorkoutWatch)
    }
}
