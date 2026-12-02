package com.myself.app.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myself.app.export.LisbonTime
import com.myself.app.modules.Modules
import com.myself.app.modules.moduleSwitches
import com.myself.app.notify.ReminderScheduler
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.PlatformBackHandler
import com.myself.app.platform.filesPath
import com.myself.app.settings.ProfileStore
import com.myself.app.ui.theme.DismissDialog
import com.myself.app.ui.theme.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/**
 * The skeleton the modules are installed in: Home (the greeting, "Your day" and a card for each
 * module that is on, in the order of [Modules.all]), the page of the module a card opened, and
 * Settings. There is no bottom bar: a module's page has its X, and back, to return Home.
 */
@Composable
fun AppShell(
    health: UiState,
    onGrant: () -> Unit,
    onHealthSettings: () -> Unit,
    onInstall: () -> Unit,
    onSync: () -> Unit,
    onBackfill: (Int) -> Unit,
    onAllHistory: () -> Unit,
    onAllowPast: () -> Unit,
    onTest: () -> Unit,
    onBattery: () -> Unit,
    onOtp: () -> Unit,
    onDismissOtp: () -> Unit,
    onSubmitOtp: (String) -> Unit,
    onClearLog: () -> Unit,
    onSave: (String, String, String, String, Boolean, String) -> String?,
    onClearBanner: () -> Unit = {},
    onImported: () -> Unit = {},
) {
    var settings by rememberSaveable { mutableStateOf(false) }
    /** The module whose page is open (its id), or null for Home. */
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val ctx = LocalPlatformContext.current
    // Re-read after Settings closes, where the name can change (or a backup be imported).
    var profileName by remember { mutableStateOf("") }
    LaunchedEffect(settings) {
        if (!settings) {
            profileName = withContext(Dispatchers.IO) { ProfileStore(ctx.filesPath).read().name }
        }
    }
    // Modules: each one's live side whether it is on or off, so an import reaches them all.
    val switches = remember(ctx) { ctx.moduleSwitches() }
    val modulesOff by switches.off.collectAsStateWithLifecycle()
    val controllers = Modules.all.associate { it.id to it.controller() }
    val modules = Modules.all.filter { it.id !in modulesOff }
    // A module turned off while its page was open is gone with it: back Home.
    val openModule = modules.firstOrNull { it.id == open }
    var shellNote by remember { mutableStateOf<String?>(null) }
    val clearShellNote = { shellNote = null }
    val openPage = { id: String ->
        settings = false
        open = id
    }
    val goHome = { open = null }
    // "Share → Myself" from another app: the module that takes shares opens and asks where it goes.
    val shared by AppEvents.shared.collectAsStateWithLifecycle()
    LaunchedEffect(shared) {
        val text = shared ?: return@LaunchedEffect
        AppEvents.shared.value = null
        val taker = modules.firstOrNull { it.takesShares }
        if (taker == null) {
            shellNote = Modules.all.firstOrNull { it.takesShares }?.let { "Turn on ${it.title} in Settings → Modules to keep what you share." }
            return@LaunchedEffect
        }
        controllers[taker.id]?.receiveShared(text)
        openPage(taker.id)
    }
    // A module's page asked for from outside (a workout reminder tapped): opened if the module is on.
    val asked by AppEvents.openModule.collectAsStateWithLifecycle()
    LaunchedEffect(asked) {
        val id = asked ?: return@LaunchedEffect
        AppEvents.openModule.value = null
        if (modules.any { it.id == id }) openPage(id)
    }
    PlatformBackHandler(enabled = settings || openModule != null) {
        if (settings) settings = false else goHome()
    }
    Scaffold(
        containerColor = Color.Transparent,
        // No bar below: every page ends above the system bars and the keyboard.
        contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.ime),
    ) { padding ->
        androidx.compose.foundation.layout.Box(Modifier.padding(padding)) {
            when {
                settings -> SettingsScreen(
                    state = health,
                    onSave = onSave,
                    onGrant = onGrant,
                    onHealthSettings = onHealthSettings,
                    onInstall = onInstall,
                    onSync = onSync,
                    onBackfill = onBackfill,
                    onAllHistory = onAllHistory,
                    onAllowPast = onAllowPast,
                    onTest = onTest,
                    onBattery = onBattery,
                    onOtp = onOtp,
                    onClearLog = onClearLog,
                    onBack = { settings = false },
                    onImported = {
                        onImported()
                        controllers.values.forEach { it.reload() }
                    },
                    modulesOff = modulesOff,
                    onModule = { id, on ->
                        switches.set(id, on)
                        ReminderScheduler.reschedule(ctx)
                    },
                )
                openModule != null -> key(openModule.id) { openModule.Screen(onClose = goHome) }
                else -> {
                    // "Your day" holds the lines of the modules that have a part in it; none, and it is left out.
                    val parts = modules.map { module -> key(module.id) { module.todayRows() } }
                    HomeScreen(
                        greeting = greetingFor(profileName),
                        dateLabel = longDate(LisbonTime.today()),
                        onSettings = { settings = true },
                        nasAlert = health.nasAlert,
                        dayRows = parts.filterNotNull().takeIf { it.isNotEmpty() }?.flatten(),
                        cards = {
                            modules.forEach { module ->
                                key(module.id) { module.HomeCard(open = { openPage(module.id) }) }
                            }
                        },
                    )
                }
            }
            // A module's note (the workout's "plan changed") shows on Home and on its own page.
            val noteFrom = when {
                settings -> emptyList()
                openModule != null -> listOf(openModule)
                else -> modules
            }
            val moduleNote = noteFrom.firstNotNullOfOrNull { module -> key(module.id) { module.note() }?.let { module.id to it } }
            val dismissModuleNote: () -> Unit = { moduleNote?.first?.let { controllers[it]?.dismissNote() } }
            val healthNote = health.banner
            Toast(
                message = healthNote ?: shellNote ?: moduleNote?.second,
                onDismiss = when {
                    healthNote != null -> onClearBanner
                    shellNote != null -> clearShellNote
                    else -> dismissModuleNote
                },
                error = healthNote != null && (health.bannerError || health.banner == health.lastError),
                modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter),
            )
        }
    }
    health.otpPrompt?.let { prompt ->
        var code by rememberSaveable { mutableStateOf("") }
        DismissDialog(
            onDismiss = onDismissOtp,
            title = "NAS code",
            confirm = {
                Button(onClick = { onSubmitOtp(code) }, enabled = code.length >= 6) { Text("Sign in") }
            },
            dismiss = { TextButton(onClick = onDismissOtp) { Text("Cancel") } },
        ) { ColumnDialog(prompt.message, code) { code = it } }
    }
}

@Composable
private fun ColumnDialog(message: String, code: String, onCode: (String) -> Unit) {
    androidx.compose.foundation.layout.Column {
        Text(message)
        OutlinedTextField(
            value = code,
            onValueChange = { onCode(it.filter { ch -> !ch.isWhitespace() }.take(12)) },
            label = { Text("Code") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        )
    }
}
