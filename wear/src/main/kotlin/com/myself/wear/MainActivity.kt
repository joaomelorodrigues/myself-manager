package com.myself.wear

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.myself.wear.ui.WatchApp
import com.myself.wear.ui.WatchTheme

/**
 * The app's one screen. No ambient mode: when the watch dims it shows the watch face, the workout
 * goes on in [WorkoutService], and its icon on the watch face (or raising the wrist) brings it back.
 */
class MainActivity : ComponentActivity() {
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        WorkoutService.refresh(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WorkoutEngine.init(this)
        // The workout's icon on the watch face is a notification: ask once.
        if (savedInstanceState == null && Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            WatchTheme { WatchApp() }
        }
    }
}
