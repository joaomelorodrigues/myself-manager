package com.myself.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.myself.app.treino.canResume
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import com.myself.app.health.HealthPermissions
import com.myself.app.notify.Notifier
import com.myself.app.ui.theme.HealthSyncTheme
import com.myself.app.treino.TreinoViewModel
import com.myself.app.settings.ProfileStore
import com.myself.app.ui.OnboardingScreen
import com.myself.app.ui.AppShell
import com.myself.app.ui.HealthViewModel
import com.myself.app.ui.openBatteryOptimizationSettings
import com.myself.app.ui.openHealthConnectInstall
import com.myself.app.ui.openHealthConnectSettings

class MainActivity : ComponentActivity() {
    private val model: HealthViewModel by viewModels()
    private val treino: TreinoViewModel by viewModels()

    private val notificationsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { model.refresh() }

    private val backgroundLauncher = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { model.refresh() }

    private val dataLauncher = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        model.refresh()
        val recordPermissions = HealthPermissions.dataPermissions() -
            androidx.health.connect.client.permission.HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY
        if (granted.any { it in recordPermissions }) {
            backgroundLauncher.launch(setOf(HealthPermissions.backgroundPermission()))
        }
    }

    override fun onResume() {
        super.onResume()
        com.myself.app.notify.AppVisibility.visible = true
    }

    override fun onPause() {
        com.myself.app.notify.AppVisibility.visible = false
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openWorkoutFrom(intent)
    }

    /** A notification tap opens the workout once; the extra is consumed so a later recreate does not restart it. */
    private fun openWorkoutFrom(intent: Intent?) {
        if (intent?.getBooleanExtra(Notifier.EXTRA_OPEN_WORKOUT, false) != true) return
        intent.removeExtra(Notifier.EXTRA_OPEN_WORKOUT)
        if (canResume(treino.ui.value.session)) treino.retomar() else treino.comecar()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                model.refresh()
            }
        }
        if (savedInstanceState == null) openWorkoutFrom(intent)
        setContent {
            val state by model.ui.collectAsState()
            val treinoState by treino.ui.collectAsState()
            HealthSyncTheme {
                var ready by rememberSaveable { mutableStateOf(ProfileStore(filesDir).read().onboarded) }
                if (!ready) {
                    OnboardingScreen {
                        ready = true
                        model.refresh()
                        treino.reload()
                    }
                    return@HealthSyncTheme
                }
                AppShell(
                    health = state,
                    treino = treinoState,
                    onStartWorkout = { treino.comecar() },
                    onGrant = { dataLauncher.launch(HealthPermissions.dataPermissions()) },
                    onHealthSettings = { openHealthConnectSettings(this) },
                    onInstall = { openHealthConnectInstall(this) },
                    onSync = { model.syncNow() },
                    onBackfill = { model.backfill(it) },
                    onAllHistory = { model.backfillAll() },
                    onAllowPast = { openHealthConnectSettings(this) },
                    onTest = { model.testNas() },
                    onBattery = { openBatteryOptimizationSettings(this) },
                    onOtp = { model.requestOtpPrompt() },
                    onDismissOtp = { model.dismissOtp() },
                    onSubmitOtp = { model.submitOtp(it) },
                    onClearLog = { model.clearLog() },
                    onSave = { url, user, password, folder, trust, device ->
                        model.saveSettings(url, user, password, folder, trust, device)
                    },
                    onFocus = { treino.focar(it) },
                    onToggle = treino::toggleSet,
                    onBumpKg = treino::bumpKg,
                    onBumpReps = treino::bumpReps,
                    onSwap = treino::swap,
                    onLight = treino::setLight,
                    onStopRest = treino::stopRest,
                    onPauseRest = treino::pauseRest,
                    onFinish = treino::finish,
                    onBackToList = { treino.voltarLista() },
                    onOpenPlans = { treino.mostrarPlanos() },
                    onOpenDetail = { treino.abrirPlano(it) },
                    onStartPlan = { id, date -> treino.comecarPlano(id, date) },
                    onTennis = { treino.setTennis(it) },
                    onCancelWorkout = { treino.cancelar() },
                    onResumeWorkout = { treino.retomar() },
                    onAddSet = treino::adicionarSerie,
                    onSkip = treino::saltar,
                    onAddRest = treino::addRest,
                    onNotes = treino::setNotes,
                    onClearBanner = model::clearBanner,
                    onClearTreinoBanner = treino::clearBanner,
                    onImported = {
                        model.refresh()
                        treino.reload()
                    },
                )
            }
        }
    }
}
