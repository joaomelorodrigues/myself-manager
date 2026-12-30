package com.myselfmanager.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.lifecycle.lifecycleScope
import com.myselfmanager.app.health.HealthPermissions
import com.myselfmanager.app.notify.AppVisibility
import com.myselfmanager.app.notify.Notifier
import com.myselfmanager.app.ui.AppEvents
import com.myselfmanager.app.ui.MyselfManagerApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.myselfmanager.app.server.registerServerSignIn

class MainActivity : ComponentActivity() {
    private val notificationsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { AppEvents.refresh.tryEmit(Unit) }

    private val backgroundLauncher = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { AppEvents.refresh.tryEmit(Unit) }

    private val dataLauncher = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        AppEvents.refresh.tryEmit(Unit)
        val recordPermissions = HealthPermissions.dataPermissions() -
            HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY
        if (granted.any { it in recordPermissions }) {
            backgroundLauncher.launch(setOf(HealthPermissions.backgroundPermission()))
        }
    }

    override fun onResume() {
        super.onResume()
        AppVisibility.visible = true
    }

    override fun onPause() {
        AppVisibility.visible = false
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openWorkoutFrom(intent)
        takeShare(intent)
        takeJoin(intent)
    }

    /** An invite's link (`myselfmanager://join?…`) waits in [AppEvents.join]; consumed so a recreate does not ask again. */
    private fun takeJoin(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val url = intent.dataString ?: return
        if (AppEvents.open(url)) intent.data = null
    }

    /**
     * "Share → Myself Manager": the shared text (a link, often with a title before it) waits in
     * [AppEvents.shared] until Lists takes it. The extra is consumed so a recreate does not ask again.
     */
    private fun takeShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND || intent.type?.startsWith("text/") != true) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)?.takeIf { it.isNotBlank() }
            ?: return
        intent.removeExtra(Intent.EXTRA_TEXT)
        intent.removeExtra(Intent.EXTRA_SUBJECT)
        AppEvents.shared.value = text
    }

    /** A notification tap opens the workout once; the extra is consumed so a later recreate does not restart it. */
    private fun openWorkoutFrom(intent: Intent?) {
        if (intent?.getBooleanExtra(Notifier.EXTRA_OPEN_WORKOUT, false) != true) return
        intent.removeExtra(Notifier.EXTRA_OPEN_WORKOUT)
        // AppEvents does not replay: on a cold start, wait until MyselfManagerApp is listening.
        lifecycleScope.launch {
            AppEvents.openWorkout.subscriptionCount.first { it > 0 }
            AppEvents.openWorkout.tryEmit(Unit)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The Myself Manager Server's sign-in opens the browser from here and hears back through it.
        registerServerSignIn(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (savedInstanceState == null) {
            openWorkoutFrom(intent)
            takeShare(intent)
            takeJoin(intent)
        }
        setContent {
            MyselfManagerApp(onRequestHealthAccess = { dataLauncher.launch(HealthPermissions.dataPermissions()) })
        }
    }
}
