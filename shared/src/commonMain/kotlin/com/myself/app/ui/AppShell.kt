package com.myself.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myself.app.export.LisbonTime
import com.myself.app.modules.AppModule
import com.myself.app.modules.Modules
import com.myself.app.modules.inOrder
import com.myself.app.modules.moduleOrder
import com.myself.app.modules.moduleSwitches
import com.myself.app.notify.ReminderScheduler
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.PlatformBackHandler
import com.myself.app.platform.filesPath
import com.myself.app.settings.ProfileStore
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.DismissDialog
import com.myself.app.ui.theme.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/**
 * The skeleton the modules are installed in: Home (the greeting, "Your day", a card for each
 * module that is on, in the order chosen in Settings → Modules, and "Add module" while some are
 * off), the page of the module a card opened, the modules to add, and Settings. There is no bottom
 * bar: a page has its X, and back, to return Home. A module with settings has its own page for
 * them, over its page (its ⚙) or over Settings (Modules).
 */
@Composable
fun AppShell(
    health: UiState,
    onSync: () -> Unit,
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
    /** The module whose settings page is open, over its page or over Settings; null when none is. */
    var moduleSettings by rememberSaveable { mutableStateOf<String?>(null) }
    /** "Add module" is open, over Home. */
    var adding by rememberSaveable { mutableStateOf(false) }
    // Each page keeps what was typed or opened on it while another one is over it.
    val pages = rememberSaveableStateHolder()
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
    val order = remember(ctx) { ctx.moduleOrder() }
    val placed by order.ids.collectAsStateWithLifecycle()
    val controllers = Modules.all.associate { it.id to it.controller() }
    val ordered = inOrder(Modules.all, placed)
    val modules = ordered.filter { it.id !in modulesOff }
    val offModules = ordered.filter { it.id in modulesOff }
    // Nothing left to add: back Home.
    val addingOpen = adding && offModules.isNotEmpty()
    // A module turned off while its page was open is gone with it: back Home.
    val openModule = modules.firstOrNull { it.id == open }
    val settingsOf = modules.firstOrNull { it.id == moduleSettings && it.hasSettings }
    var shellNote by remember { mutableStateOf<String?>(null) }
    val clearShellNote = { shellNote = null }
    val openPage = { id: String ->
        moduleSettings = null
        settings = false
        adding = false
        open = id
    }
    val goHome = { open = null }
    val setModule = { id: String, on: Boolean ->
        switches.set(id, on)
        ReminderScheduler.reschedule(ctx)
    }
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
    // What each module does while the app is open, on or off (it checks its own switch).
    Modules.all.forEach { module -> key(module.id) { module.AppEffects(open = { AppEvents.openModule.value = module.id }) } }
    PlatformBackHandler(enabled = settingsOf != null || settings || openModule != null || addingOpen) {
        when {
            settingsOf != null -> moduleSettings = null
            settings -> settings = false
            addingOpen -> adding = false
            else -> goHome()
        }
    }
    Scaffold(
        containerColor = Color.Transparent,
        // No bar below: every page ends above the system bars and the keyboard.
        contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.ime),
    ) { padding ->
        androidx.compose.foundation.layout.Box(Modifier.padding(padding)) {
            when {
                // Over the page that opened it (the module's, or Settings), which is there again when it closes.
                settingsOf != null -> pages.SaveableStateProvider("settings:${settingsOf.id}") {
                    ModuleSettingsPage(settingsOf, onClose = { moduleSettings = null })
                }
                settings -> pages.SaveableStateProvider("settings") {
                    SettingsScreen(
                        state = health,
                        onSave = onSave,
                        onSync = onSync,
                        onTest = onTest,
                        onBattery = onBattery,
                        onOtp = onOtp,
                        onClearLog = onClearLog,
                        onBack = { settings = false },
                        onImported = {
                            onImported()
                            controllers.values.forEach { it.reload() }
                        },
                        modules = ordered,
                        modulesOff = modulesOff,
                        onModule = setModule,
                        onMoveModule = { id, by -> order.move(id, by) },
                        onModuleSettings = { moduleSettings = it },
                    )
                }
                openModule != null -> pages.SaveableStateProvider("module:${openModule.id}") {
                    key(openModule.id) { openModule.Screen(onClose = goHome, onSettings = { moduleSettings = openModule.id }) }
                }
                addingOpen -> AddModulePage(
                    off = offModules,
                    onAdd = { module ->
                        setModule(module.id, true)
                        shellNote = "${module.title} is on Home."
                        if (offModules.size == 1) adding = false
                    },
                    onClose = { adding = false },
                )
                else -> {
                    // "Your day" holds the lines of the modules that have a part in it; none, and it is left out.
                    val parts = modules.map { module -> key(module.id) { module.todayRows() } }
                    HomeScreen(
                        greeting = greetingFor(profileName),
                        dateLabel = longDate(LisbonTime.today()),
                        onSettings = { settings = true },
                        dayRows = parts.filterNotNull().takeIf { it.isNotEmpty() }?.flatten(),
                        cards = {
                            modules.forEach { module ->
                                key(module.id) { module.HomeCard(open = { openPage(module.id) }) }
                            }
                            if (offModules.isNotEmpty()) AddModuleItem(offModules, onClick = { adding = true })
                        },
                    )
                }
            }
            // A module's note (the workout's "plan changed") shows on Home and on its own page.
            val noteFrom = when {
                settingsOf != null || settings || addingOpen -> emptyList()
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

/**
 * A module's own settings: its title and X, then what [AppModule.Settings] holds. The X and back
 * go to the page underneath (the module's page, or Settings).
 */
@Composable
internal fun ModuleSettingsPage(module: AppModule, onClose: () -> Unit) {
    androidx.compose.foundation.layout.Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("module-settings-${module.id}"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${module.title} settings",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            CloseButton(onClick = onClose)
        }
        module.Settings()
        Spacer(Modifier.height(24.dp))
    }
}
