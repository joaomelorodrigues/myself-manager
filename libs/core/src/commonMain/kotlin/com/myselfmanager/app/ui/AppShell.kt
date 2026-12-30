package com.myselfmanager.app.ui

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
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.modules.AppModule
import com.myselfmanager.app.migration.clearRemovedModules
import com.myselfmanager.app.modules.Modules
import com.myselfmanager.app.modules.WatchModulesLink
import com.myselfmanager.app.modules.inOrder
import com.myselfmanager.app.modules.moduleOrder
import com.myselfmanager.app.modules.moduleSwitches
import com.myselfmanager.app.notify.ReminderScheduler
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.PlatformBackHandler
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.server.JoinDialog
import com.myselfmanager.app.server.ServerSyncs
import com.myselfmanager.app.settings.ProfileStore
import com.myselfmanager.app.ui.theme.AppAccent
import com.myselfmanager.app.ui.theme.CloseButton
import com.myselfmanager.app.ui.theme.DismissDialog
import com.myselfmanager.app.ui.theme.ListRow
import com.myselfmanager.app.ui.theme.TextTertiary
import com.myselfmanager.app.ui.theme.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.consumeWindowInsets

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
    // What a module no longer in the app left on the phone, cleared once.
    LaunchedEffect(ctx) { withContext(Dispatchers.IO) { runCatching { clearRemovedModules(ctx) } } }
    // The modules' data on the Myself Manager Server: what changed there comes in as the app comes to the
    // front (and live while it stays there), and what changed here goes up as it leaves.
    LifecycleResumeEffect(ctx) {
        ServerSyncs.front(ctx)
        onPauseOrDispose { ServerSyncs.back(ctx) }
    }
    // Modules: each one's live side whether it is on or off, so an import reaches them all.
    val switches = remember(ctx) { ctx.moduleSwitches() }
    val modulesOff by switches.off.collectAsStateWithLifecycle()
    val order = remember(ctx) { ctx.moduleOrder() }
    val placed by order.ids.collectAsStateWithLifecycle()
    val controllers = Modules.all.associate { it.id to it.controller() }
    val ordered = inOrder(Modules.all, placed)
    val modules = ordered.filter { it.id !in modulesOff }
    // The watch's main list: the modules that are on, in this order, in the accent picked here.
    val onIds = modules.map { it.id }
    val accent = AppAccent.palette.id
    LaunchedEffect(onIds, accent) { WatchModulesLink.publish(ctx, onIds, accent) }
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
        val asks = on && Modules.all.any { it.id == id && it.needsAboutYou }
        if (asks && !ProfileStore(ctx.filesPath).read().knowsYou) AppEvents.aboutYou.value = true
    }
    // "Share → Myself Manager" from another app: the module that takes shares opens and asks where it goes.
    // With more than one on (Lists, Meal Planner), the person picks which one keeps it first.
    val shared by AppEvents.shared.collectAsStateWithLifecycle()
    var sharing by rememberSaveable { mutableStateOf<String?>(null) }
    /** Home's "+" is open. */
    var writing by rememberSaveable { mutableStateOf(false) }
    val takers = modules.filter { it.takesShares }
    val shareTo = { module: AppModule, text: String ->
        sharing = null
        controllers[module.id]?.receiveShared(text)
        openPage(module.id)
    }
    LaunchedEffect(shared) {
        val text = shared ?: return@LaunchedEffect
        AppEvents.shared.value = null
        // An invite's link shared to Myself Manager (from the message it came in) is an invite, not a thing to keep.
        if (AppEvents.open(text)) return@LaunchedEffect
        when (takers.size) {
            0 -> shellNote = Modules.all.filter { it.takesShares }.takeIf { it.isNotEmpty() }
                ?.let { all -> "Turn on ${all.map { it.title }.reduceRight { a, b -> if (b == all.last().title) "$a or $b" else "$a, $b" }} in Settings → Modules to keep what you share." }
            1 -> shareTo(takers.single(), text)
            else -> sharing = text
        }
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
    val askingAboutYou by AppEvents.aboutYou.collectAsStateWithLifecycle()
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
                // A module that needs them was turned on, or its page asks: then back where the person was.
                askingAboutYou -> androidx.compose.foundation.layout.Box(Modifier.consumeWindowInsets(padding)) {
                    OnboardingFlow(onDone = { AppEvents.aboutYou.value = false }, aboutYou = true)
                }
                // Over the page that opened it (the module's, or Settings), which is there again when it closes.
                settingsOf != null -> pages.SaveableStateProvider("settings:${settingsOf.id}") {
                    ModuleSettingsPage(settingsOf, onClose = { moduleSettings = null })
                }
                settings -> pages.SaveableStateProvider("settings") {
                    SettingsScreen(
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
                        dayRows = parts.filterNotNull().flatten(),
                        onAdd = if (takers.isEmpty()) null else ({ writing = true }),
                        cards = {
                            modules.forEach { module ->
                                key(module.id) { module.HomeCard(open = { openPage(module.id) }) }
                            }
                            if (offModules.isNotEmpty()) AddModuleItem(offModules, onClick = { adding = true })
                        },
                    )
                }
            }
            val onHome = !askingAboutYou && settingsOf == null && !settings && openModule == null && !addingOpen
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
                // Not over the questions' button: it waits for them.
                message = if (askingAboutYou) null else healthNote ?: shellNote ?: moduleNote?.second,
                onDismiss = when {
                    healthNote != null -> onClearBanner
                    shellNote != null -> clearShellNote
                    else -> dismissModuleNote
                },
                error = healthNote != null && health.bannerError,
                // On Home it goes above the "+".
                modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(bottom = if (onHome && takers.isNotEmpty()) 72.dp else 0.dp),
            )
            if (writing && onHome) {
                AddSheet(
                    takers,
                    onKeep = { module, text ->
                        writing = false
                        val kept = controllers[module.id]?.keep(text)
                        if (kept != null) shellNote = kept else shareTo(module, text)
                    },
                    onDismiss = { writing = false },
                )
            }
        }
    }
    sharing?.let { text ->
        if (takers.isNotEmpty()) ShareChooser(text, takers, onPick = { shareTo(it, text) }, onDismiss = { sharing = null })
    }
    // An invite opened from its link: what it is for, and Join.
    val joining by AppEvents.join.collectAsStateWithLifecycle()
    joining?.let { link -> JoinDialog(link, onClose = { AppEvents.join.value = null }) }
}

/** "Keep it in": which of the modules that take shares gets what another app shared. */
@Composable
private fun ShareChooser(text: String, takers: List<AppModule>, onPick: (AppModule) -> Unit, onDismiss: () -> Unit) {
    DismissDialog(
        onDismiss = onDismiss,
        title = "Keep it in",
        dismiss = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text,
                color = TextTertiary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            takers.forEach { module ->
                ListRow(
                    title = module.title,
                    detail = module.summary,
                    icon = module.icon,
                    tint = module.tint,
                    onClick = { onPick(module) },
                    modifier = Modifier.testTag("share-to-${module.id}"),
                )
            }
        }
    }
}

/**
 * A module's own settings: its title and X, then what [AppModule.Settings] holds. The X and back
 * go to the page underneath (the module's page, or Settings).
 */
@Composable
fun ModuleSettingsPage(module: AppModule, onClose: () -> Unit) {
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
