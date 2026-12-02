package com.myself.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myself.app.notify.AppVisibility
import com.myself.app.notify.ReminderScheduler
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.appContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.isIos
import com.myself.app.platform.openBatteryOptimizationSettings
import com.myself.app.platform.openHealthInstall
import com.myself.app.platform.openHealthSettings
import com.myself.app.settings.ProfileStore
import com.myself.app.treino.TreinoViewModel
import com.myself.app.treino.canResume
import com.myself.app.ui.theme.HealthSyncTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

/**
 * Events from outside Compose (activity, notification tap, iOS app delegate).
 *
 * There is no replay: an event sent before [MyselfApp] is on screen is dropped, so a
 * cold start waits for `subscriptionCount > 0` before sending.
 */
object AppEvents {
    /** A reminder was tapped: start or resume the workout. */
    val openWorkout = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Something outside the app changed (health permissions answered): reload the status. */
    val refresh = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** A workout done on the watch was saved on the phone: its Lisbon date and workout id. */
    val treinoFromWatch = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 4)

    /**
     * Text or a link shared from another app ("Partilhar → Myself"), waiting for Listas. Unlike the
     * events above it is kept until the app takes it, so a share that starts the app is not lost.
     */
    val shared = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
}

/**
 * The whole app: onboarding the first time, then [AppShell].
 *
 * [onRequestHealthAccess] asks the platform for health read access (Health Connect's
 * permission screens on Android, the HealthKit sheet on iOS) and then sends
 * [AppEvents.refresh].
 */
@Composable
fun MyselfApp(onRequestHealthAccess: () -> Unit) {
    val context = LocalPlatformContext.current
    val model: HealthViewModel = viewModel { HealthViewModel(context.appContext) }
    val treino: TreinoViewModel = viewModel { TreinoViewModel(context.appContext) }
    val state by model.ui.collectAsState()
    val treinoState by treino.ui.collectAsState()
    val scope = rememberCoroutineScope()

    LifecycleResumeEffect(model) {
        model.refresh()
        if (isIos) {
            // Android sets this from MainActivity. iOS shows reminders without running app
            // code, so they are planned again each time the app comes back.
            AppVisibility.visible = true
            val app = context.appContext
            scope.launch(Dispatchers.Default) { runCatching { ReminderScheduler.reschedule(app) } }
        }
        onPauseOrDispose {
            if (isIos) AppVisibility.visible = false
        }
    }
    LaunchedEffect(model) {
        AppEvents.refresh.collect { model.refresh() }
    }
    LaunchedEffect(treino) {
        AppEvents.treinoFromWatch.collect { (date, day) -> treino.fromWatch(date, day) }
    }
    LaunchedEffect(treino) {
        AppEvents.openWorkout.collect {
            if (canResume(treino.ui.value.session)) treino.retomar() else treino.comecar()
        }
    }

    HealthSyncTheme {
        var ready by rememberSaveable { mutableStateOf(ProfileStore(context.filesPath).read().onboarded) }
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
            onGrant = onRequestHealthAccess,
            onHealthSettings = { openHealthSettings(context) },
            onInstall = { openHealthInstall(context) },
            onSync = { model.syncNow() },
            onBackfill = { model.backfill(it) },
            onAllHistory = { model.backfillAll() },
            onAllowPast = { openHealthSettings(context) },
            onTest = { model.testNas() },
            onBattery = { openBatteryOptimizationSettings(context) },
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
            onLight = treino::setLight,
            onStopRest = treino::stopRest,
            onPauseRest = treino::pauseRest,
            onFinish = treino::finish,
            onBackToList = { treino.voltarLista() },
            onPickWorkout = treino::escolherTreino,
            onCancelWorkout = { treino.cancelar() },
            onResumeWorkout = { treino.retomar() },
            onAddSet = treino::adicionarSerie,
            onSkip = treino::saltar,
            onAddRest = treino::addRest,
            onNotes = treino::setNotes,
            onStartWork = treino::startWork,
            onPauseWork = treino::pauseWork,
            onStopWork = treino::stopWork,
            onClearBanner = model::clearBanner,
            onClearTreinoBanner = treino::clearBanner,
            onImported = {
                model.refresh()
                treino.reload()
            },
            onOpenEditor = { treino.abrirEditor() },
            onPlansChanged = { treino.refreshPlan() },
        )
    }
}
