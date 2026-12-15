package com.myself.app.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.myself.app.modules.AppModule
import com.myself.app.modules.Modules
import com.myself.app.modules.SyncHistory
import com.myself.app.modules.ModuleProblems
import com.myself.app.modules.moduleProblems
import com.myself.app.notify.ReminderPrefs
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.appContext
import com.myself.app.platform.batteryUnrestricted
import com.myself.app.platform.hasBatteryOptimization
import com.myself.app.platform.openBatteryOptimizationSettings
import com.myself.app.sync.NOTHING_NEW
import com.myself.app.sync.SyncRunner
import com.myself.app.ui.NoticeGroup
import com.myself.app.ui.NoticeRow
import com.myself.app.ui.formatWhen
import com.myself.app.ui.rememberReminderAccess
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * The address field's keyboard: no capital letters and no autocorrect, as a phone that turns
 * "http://" into "Http://" breaks the address.
 */
internal val AddressKeyboard = KeyboardOptions(
    capitalization = KeyboardCapitalization.None,
    autoCorrectEnabled = false,
    keyboardType = KeyboardType.Uri,
    imeAction = ImeAction.Next,
)

/**
 * A module's Server group on its settings page: its Myself Server (the address, "Same as …", the
 * certificate), who is signed in there (Sign in in the browser, Sign out), when it last synced or
 * what is wrong, "Sync now", its alerts and its history. [more] goes above the alerts, while it
 * is signed in.
 */
@Composable
fun ModuleServerSettings(module: AppModule, more: @Composable ColumnScope.() -> Unit = {}) {
    val server = module.server ?: return
    val context = LocalPlatformContext.current
    val settings = rememberServerSettings(module)
    val accountsTick by ServerAccounts.changes.collectAsState()
    val account = remember(settings.address, accountsTick) { settings.address.takeIf { settings.isSet }?.let { context.serverAccounts().account(it) } }
    val tick by ModuleProblems.changes.collectAsState()
    val problems = remember(context) { context.moduleProblems() }
    val problem = remember(tick, module.id) { problems.of(module.id) }
    val synced = remember(tick, module.id) { problems.syncedAt(module.id) }
    val sends by ModuleSends.notes.collectAsState()
    val sending = sends[module.id] == ModuleSends.SENDING
    val access = rememberReminderAccess()
    var alerts by remember(module.id) { mutableStateOf(ReminderPrefs.serverAlertsOn(context, module.id)) }
    var background by remember(context) { mutableStateOf(context.batteryUnrestricted()) }
    LifecycleResumeEffect(context) {
        // Back from the system's battery screen.
        background = context.batteryUnrestricted()
        onPauseOrDispose { }
    }
    NoticeGroup("Server") {
        ServerConnection(module, settings)
        if (!settings.isSet) return@NoticeGroup
        ServerAccountRow(module, settings, account)
        if (account?.signedIn != true) return@NoticeGroup
        Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (problem != null) {
                Text(problem, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("module-server-problem"))
            } else {
                Text(synced?.let { "Last synced: ${formatWhen(it)}" } ?: "Not synced yet.", color = TextPrimary)
            }
            OutlinedButton(
                onClick = { ModuleSends.send(context.appContext, module) },
                enabled = !sending,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(if (sending) "Syncing…" else "Sync now") }
            sends[module.id]?.takeIf { !sending }?.let {
                Text(ModuleSends.asSync(it), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                "What changes here goes up a moment later, and what others change shows while the app is open. " +
                    "Off the VPN, it waits on the phone.",
                color = TextSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
            // Its syncs every 6 hours and around 06:00 run in the background.
            if (hasBatteryOptimization && !background) {
                OutlinedButton(
                    onClick = { openBatteryOptimizationSettings(context) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("Allow in the background") }
            }
            more()
        }
        NoticeRow("Server alerts", server.alerts, alerts, { on ->
            alerts = on
            access.arm(on) { ReminderPrefs.setServerAlerts(context, module.id, it) }
        })
        Column(Modifier.padding(vertical = 12.dp)) { SyncHistory(module) }
    }
}

/** [module]'s server as saved, read again whenever a module's server changes. */
@Composable
fun rememberServerSettings(module: AppModule): ServerSettings {
    val context = LocalPlatformContext.current
    val tick by ServerSettingsStore.changes.collectAsState()
    return remember(context, module.id, tick) { context.serverSettings().get(module.id) }
}

/**
 * What [module] is on, and a way to change it; the form while it has none. "Same as …" takes
 * another module's server, so they share the sign-in.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerConnection(module: AppModule, settings: ServerSettings) {
    val context = LocalPlatformContext.current
    var open by rememberSaveable(module.id) { mutableStateOf(false) }
    Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (settings.isSet) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(serverLabel(settings.address), color = TextPrimary, modifier = Modifier.weight(1f).testTag("server-address"))
                TextButton(onClick = { open = !open }, modifier = Modifier.height(48.dp)) { Text(if (open) "Close" else "Change") }
            }
        } else {
            Text(
                "No server for ${module.title}: it stays only on this phone. Set one up to keep it there" +
                    (if (module.server?.sharing != null) " and share it." else "."),
                color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (open || !settings.isSet) ServerForm(module, settings, onSaved = { open = false })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerForm(module: AppModule, settings: ServerSettings, onSaved: () -> Unit) {
    val context = LocalPlatformContext.current
    var address by rememberSaveable(module.id) { mutableStateOf(settings.address) }
    var trust by rememberSaveable(module.id) { mutableStateOf(settings.trustSelfSigned) }
    var error by rememberSaveable(module.id) { mutableStateOf<String?>(null) }
    val tick by ServerSettingsStore.changes.collectAsState()
    // Another module's server to start from: the ones set up, other than what is typed here.
    val others = remember(module.id, tick) {
        val all = context.serverSettings().of(Modules.all.map { it.id } - module.id)
        Modules.all.mapNotNull { other -> all[other.id]?.let { other to it } }
            .distinctBy { it.second.address }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val copies = others.filter { (_, other) -> other.address != address }
        if (copies.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                copies.forEach { (other, server) ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            address = server.address
                            trust = server.trustSelfSigned
                        },
                        label = { Text("Same as ${other.title}") },
                    )
                }
            }
        }
        OutlinedTextField(
            address,
            { address = it },
            label = { Text("Address") },
            placeholder = { Text("http://192.168.1.10:4010") },
            supportingText = { Text("The Myself Server, through the VPN when away from home.") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = AddressKeyboard,
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Trust this server's certificate", color = TextPrimary, modifier = Modifier.weight(1f))
            Switch(trust, { trust = it }, modifier = Modifier.semantics { contentDescription = "Trust this server's certificate" })
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                error = saveModuleServer(context, module.id, address, trust)
                if (error == null) onSaved()
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) { Text("Save") }
    }
}

/** Who is signed in on the server, with Sign in (the browser) or Sign out. */
@Composable
private fun ServerAccountRow(module: AppModule, settings: ServerSettings, account: ServerAccount?) {
    val context = LocalPlatformContext.current
    val notes by ServerSignIns.notes.collectAsState()
    val note = notes[settings.address]
    val busy = note?.text == ServerSignIns.SIGNING_IN || note?.text == ServerSignIns.SIGNING_OUT
    Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            account?.signedIn == true -> Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Signed in as ${account.label}", color = TextPrimary, modifier = Modifier.testTag("server-account"))
                    Text(account.username, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(
                    onClick = { ServerSignIns.signOut(context.appContext, settings) },
                    enabled = !busy,
                    modifier = Modifier.height(48.dp),
                ) { Text("Sign out") }
            }
            else -> {
                Text(
                    if (account != null) "${account.label} was signed out. Sign in again to keep ${module.title} in sync."
                    else "Sign in, or create an account, in the browser. One sign-in serves every module on this server.",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(
                    onClick = { ServerSignIns.signIn(context.appContext, settings) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("server-sign-in"),
                ) { Text(if (note?.text == ServerSignIns.SIGNING_IN) ServerSignIns.SIGNING_IN else "Sign in") }
            }
        }
        note?.takeIf { !busy }?.let {
            Text(it.text, color = if (it.error) MaterialTheme.colorScheme.error else TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/**
 * Saves [moduleId]'s server as typed. Null when it was saved; otherwise what is wrong, in plain
 * words. A server that changed takes the module's old problems with it.
 */
fun saveModuleServer(context: PlatformContext, moduleId: String, address: String, trustSelfSigned: Boolean): String? {
    val normalized = try {
        normalizeServerUrl(address)
    } catch (e: IllegalArgumentException) {
        return e.message
    }
    context.serverSettings().save(moduleId, ServerSettings(normalized, trustSelfSigned))
    context.moduleProblems().clear(moduleId)
    ServerSyncs.listenAgain(context)
    return null
}

/**
 * The sign-ins and sign-outs, run in the app's scope so leaving the settings doesn't stop them,
 * and what each last said (by server address). A sign-in that works syncs every module on that
 * server and clears what they showed about the connection.
 */
internal object ServerSignIns {
    const val SIGNING_IN = "Signing in…"
    const val SIGNING_OUT = "Signing out…"

    data class Note(val text: String, val error: Boolean = false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _notes = MutableStateFlow<Map<String, Note>>(emptyMap())
    val notes: StateFlow<Map<String, Note>> = _notes.asStateFlow()

    fun signIn(context: PlatformContext, settings: ServerSettings) {
        val address = settings.address
        if (_notes.value[address]?.text == SIGNING_IN) return
        _notes.update { it + (address to Note(SIGNING_IN)) }
        scope.launch {
            val note = try {
                val account = context.serverAccounts().signIn(address, settings.trustSelfSigned)
                val modules = onServer(context, address)
                context.moduleProblems().connectionWorks(modules.map { it.id })
                modules.forEach { ServerSyncs.sync(context, it) }
                ServerSyncs.listenAgain(context)
                Note("Signed in as ${account.label}.")
            } catch (e: CancellationException) {
                throw e
            } catch (_: SignInCancelled) {
                null
            } catch (e: Exception) {
                Note(e.message ?: "The sign-in didn't work.", error = true)
            }
            _notes.update { if (note == null) it - address else it + (address to note) }
        }
    }

    fun signOut(context: PlatformContext, settings: ServerSettings) {
        val address = settings.address
        _notes.update { it + (address to Note(SIGNING_OUT)) }
        scope.launch {
            runCatching { context.serverAccounts().signOut(address, settings.trustSelfSigned) }
            ServerSyncs.listenAgain(context)
            _notes.update { it - address }
        }
    }

    private fun onServer(context: PlatformContext, address: String): List<AppModule> {
        val servers = context.serverSettings()
        return Modules.all.filter { it.server != null && servers.get(it.id).address == address }
    }
}

/**
 * Each module's "Send now", run in the app's scope so leaving its settings does not stop it, and
 * what it last said (by module id): "Sending…" while it runs. Why it did not send is the module's
 * problem, shown above it.
 */
internal object ModuleSends {
    const val SENDING = "Sending…"

    /** What "Send now" said, for a file synced both ways. */
    fun asSync(line: String): String = when (line) {
        "Not sent." -> "Not synced."
        "Nothing new to send." -> "Already the same on both sides."
        "Sent." -> "Synced."
        else -> line
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _notes = MutableStateFlow<Map<String, String>>(emptyMap())
    val notes: StateFlow<Map<String, String>> = _notes.asStateFlow()

    fun send(context: PlatformContext, module: AppModule) {
        if (_notes.value[module.id] == SENDING) return
        _notes.update { it + (module.id to SENDING) }
        scope.launch {
            val line = try {
                val outcome = SyncRunner(context, only = module.id).run("manual", null)
                when {
                    !outcome.success -> "Not sent."
                    outcome.message == NOTHING_NEW -> "Nothing new to send."
                    else -> "Sent."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                "Not sent."
            }
            _notes.update { it + (module.id to line) }
        }
    }
}
