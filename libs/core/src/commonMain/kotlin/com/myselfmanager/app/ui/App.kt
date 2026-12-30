package com.myselfmanager.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myselfmanager.app.notify.AppVisibility
import com.myselfmanager.app.notify.ReminderScheduler
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.appContext
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.isIos
import com.myselfmanager.app.settings.ProfileStore
import com.myselfmanager.app.sharelink.JoinLink
import com.myselfmanager.app.sharelink.parseJoinLink
import com.myselfmanager.app.health.LocalRequestHealthAccess
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

/**
 * Events from outside Compose (activity, notification tap, iOS app delegate).
 *
 * There is no replay: an event sent before [MyselfManagerApp] is on screen is dropped, so a
 * cold start waits for `subscriptionCount > 0` before sending.
 */
object AppEvents {
    /** A reminder was tapped: start or resume the workout. */
    val openWorkout = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Something outside the app changed (health permissions answered): reload the status. */
    val refresh = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** A workout done on the watch was saved on the phone: its Lisbon date and workout id. */
    val workoutFromWatch = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 4)

    /**
     * A module's page to open (its id), asked for from outside it: a workout reminder tapped. Kept
     * until the app takes it, like [shared].
     */
    val openModule = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /**
     * Text or a link shared from another app ("Share → Myself Manager"), waiting for Lists. Unlike the
     * events above it is kept until the app takes it, so a share that starts the app is not lost.
     */
    val shared = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /**
     * An invite opened from its link (`myselfmanager://join?server=…&code=…`, from a message or a QR
     * code), waiting for the app to show what it is for. Kept until the app takes it, like [shared].
     */
    val join = kotlinx.coroutines.flow.MutableStateFlow<JoinLink?>(null)

    /** The questions about the person ([OnboardingStep.ABOUT_YOU]) are asked for: a module that needs them was turned on, or its page offers them. */
    val aboutYou = kotlinx.coroutines.flow.MutableStateFlow(false)

    /** An opened link that may be an invite: [join] when it is one. */
    fun open(url: String): Boolean {
        val link = parseJoinLink(url) ?: return false
        join.value = link
        return true
    }
}

/**
 * The whole app: onboarding the first time, then [AppShell].
 *
 * [onRequestHealthAccess] asks the platform for health read access (Health Connect's
 * permission screens on Android, the HealthKit sheet on iOS) and then sends
 * [AppEvents.refresh].
 */
@Composable
fun MyselfManagerApp(onRequestHealthAccess: () -> Unit) {
    val context = LocalPlatformContext.current
    val model: HealthViewModel = viewModel { HealthViewModel(context.appContext) }
    val state by model.ui.collectAsState()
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

    HealthSyncTheme {
        var ready by rememberSaveable { mutableStateOf(ProfileStore(context.filesPath).read().onboarded) }
        if (!ready) {
            // The modules' models are made in the shell, after it, so they read what it saved.
            OnboardingScreen {
                ready = true
                model.refresh()
            }
            return@HealthSyncTheme
        }
        // Health's settings page asks for health access through it.
        CompositionLocalProvider(LocalRequestHealthAccess provides onRequestHealthAccess) {
            AppShell(
                health = state,
                onClearBanner = model::clearBanner,
                // The modules (Workout among them) read their own data again in the shell.
                onImported = { model.refresh() },
            )
        }
    }
}
