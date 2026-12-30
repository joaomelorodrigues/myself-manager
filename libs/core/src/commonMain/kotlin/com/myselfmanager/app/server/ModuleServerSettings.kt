package com.myselfmanager.app.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.modules.AppModule
import com.myselfmanager.app.modules.Modules
import com.myselfmanager.app.modules.SyncHistory
import com.myselfmanager.app.modules.ModuleProblems
import com.myselfmanager.app.modules.moduleProblems
import com.myselfmanager.app.modules.modulesOn
import com.myselfmanager.app.notify.ReminderPrefs
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.appContext
import com.myselfmanager.app.sync.NOTHING_NEW
import com.myselfmanager.app.sync.SyncRunner
import com.myselfmanager.app.ui.NoticeGroup
import com.myselfmanager.app.ui.NoticeRow
import com.myselfmanager.app.ui.theme.FoldRow
import com.myselfmanager.app.ui.formatWhen
import com.myselfmanager.app.ui.rememberReminderAccess
import com.myselfmanager.app.ui.theme.DismissDialog
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary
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
 * A module's Sync group on its settings page: when it last synced, or what is wrong, and "Sync now".
 * Without the app's account ([AccountSettings]) it offers it. [more] goes under that, while it is
 * signed in. Its server, its alerts and its history are behind "More".
 */
@Composable
fun ModuleServerSettings(module: AppModule, more: @Composable ColumnScope.() -> Unit = {}) {
    val server = module.server ?: return
    val context = LocalPlatformContext.current
    val settings = rememberServerSettings(module)
    val account = rememberServerAccount(settings.address)
    val tick by ModuleProblems.changes.collectAsState()
    val problems = remember(context) { context.moduleProblems() }
    val problem = remember(tick, module.id) { problems.of(module.id) }
    val synced = remember(tick, module.id) { problems.syncedAt(module.id) }
    val sends by ModuleSends.notes.collectAsState()
    val sending = sends[module.id] == ModuleSends.SENDING
    val access = rememberReminderAccess()
    var alerts by remember(module.id) { mutableStateOf(ReminderPrefs.serverAlertsOn(context, module.id)) }
    var open by rememberSaveable(module.id) { mutableStateOf(false) }
    val signedIn = settings.isSet && account?.signedIn == true
    NoticeGroup("Sync") {
        Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (signedIn) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if (problem != null) {
                            Text(problem, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("module-server-problem"))
                        } else {
                            Text(synced?.let { "Synced ${formatWhen(it)}" } ?: "Not synced yet", color = TextPrimary)
                        }
                        sends[module.id]?.takeIf { !sending }?.let {
                            Text(ModuleSends.asSync(it), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    TextButton(
                        onClick = { ModuleSends.send(context.appContext, module) },
                        enabled = !sending,
                        modifier = Modifier.height(48.dp),
                    ) { Text(if (sending) "Syncing…" else "Sync now") }
                }
                more()
            } else {
                Text(
                    when {
                        account != null -> "${account.label} was signed out. Sign in again to keep ${module.title} in sync."
                        module.server?.sharing != null -> "${module.title} is only on this phone. With an account it is on your other phones too, and you can share it."
                        else -> "${module.title} is only on this phone. With an account it is on your other phones too."
                    },
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                SignInButtons(settings.address.ifEmpty { context.appServer() }, again = account != null)
            }
        }
        FoldRow("More", open, onToggle = { open = !open }, tag = "module-server-more")
        if (!open) return@NoticeGroup
        ServerConnection(module, settings)
        if (!signedIn) return@NoticeGroup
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

/** The server [module] is on, for who keeps one apart from the others. */
@Composable
private fun ServerConnection(module: AppModule, settings: ServerSettings) {
    var open by rememberSaveable(module.id) { mutableStateOf(false) }
    Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Server", color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                Text(
                    if (settings.isSet) serverName(settings.address) else "None",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("server-address"),
                )
            }
            TextButton(onClick = { open = !open }, modifier = Modifier.height(48.dp)) { Text(if (open) "Close" else "Change") }
        }
        if (open) ServerForm(module, settings, onSaved = { open = false })
    }
}

@Composable
private fun ServerForm(module: AppModule, settings: ServerSettings, onSaved: () -> Unit) {
    val context = LocalPlatformContext.current
    var address by rememberSaveable(module.id) { mutableStateOf(settings.address) }
    var error by rememberSaveable(module.id) { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            address,
            { address = it },
            label = { Text("Address") },
            placeholder = { Text("https://api.example.com") },
            supportingText = { Text("A Myself Manager Server: your own, or the one you were invited to.") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = AddressKeyboard,
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                error = saveModuleServer(context, module.id, address)
                if (error == null) onSaved()
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) { Text("Save") }
    }
}

/** What goes and what stays, before the account on [address] is deleted. */
@Composable
internal fun DeleteAccountDialog(address: String, onDismiss: () -> Unit, onDelete: () -> Unit) {
    DismissDialog(
        onDismiss = onDismiss,
        title = "Delete your account?",
        confirm = {
            Button(
                onClick = onDelete,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                modifier = Modifier.testTag("server-delete-confirm"),
            ) { Text("Delete") }
        },
        dismiss = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        Text(
            "Your sign-in on ${serverLabel(address)} and everything every module keeps there for you are deleted. This can't be undone. " +
                "What you share stays with the people you share it with. What is on this phone stays on it.",
        )
    }
}

/**
 * Saves [moduleId]'s server as typed. Null when it was saved; otherwise what is wrong, in plain
 * words. A server that changed takes the module's old problems with it.
 */
fun saveModuleServer(context: PlatformContext, moduleId: String, address: String): String? {
    val normalized = try {
        normalizeServerUrl(address)
    } catch (e: IllegalArgumentException) {
        return e.message
    }
    context.serverSettings().save(moduleId, ServerSettings(normalized))
    context.moduleProblems().clear(moduleId)
    ServerSyncs.listenAgain(context)
    return null
}

/**
 * Puts every module that keeps data on [address], but those that have a server already, and syncs
 * the ones that are on: the end of an onboarding that signed in, and of a sign-in in Settings.
 */
internal fun useServerEverywhere(context: PlatformContext, address: String) {
    val servers = context.serverSettings()
    Modules.all.filter { it.server != null && !servers.get(it.id).isSet }.forEach { servers.save(it.id, ServerSettings(address)) }
    context.modulesOn().filter { it.server != null }.forEach { ServerSyncs.sync(context, it) }
}

/**
 * The sign-ins and sign-outs, run in the app's scope so leaving the settings doesn't stop them,
 * and what each last said (by server address). A sign-in that works syncs every module on that
 * server and clears what they showed about the connection.
 */
internal object ServerSignIns {
    const val SIGNING_IN = "Signing in…"
    const val SIGNING_OUT = "Signing out…"
    const val DELETING = "Deleting…"

    /** What it says while something runs. */
    val BUSY = setOf(SIGNING_IN, SIGNING_OUT, DELETING)

    data class Note(val text: String, val error: Boolean = false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _notes = MutableStateFlow<Map<String, Note>>(emptyMap())
    val notes: StateFlow<Map<String, Note>> = _notes.asStateFlow()

    /** [everywhere]: once signed in, every module that has no server goes on this one. */
    fun signIn(context: PlatformContext, settings: ServerSettings, create: Boolean = false, everywhere: Boolean = false) {
        val address = settings.address
        if (_notes.value[address]?.text == SIGNING_IN) return
        _notes.update { it + (address to Note(SIGNING_IN)) }
        scope.launch {
            val note = try {
                context.serverAccounts().signIn(address, create)
                if (everywhere) useServerEverywhere(context, address)
                val modules = onServer(context, address)
                context.moduleProblems().connectionWorks(modules.map { it.id })
                modules.forEach { ServerSyncs.sync(context, it) }
                ServerSyncs.listenAgain(context)
                // Nothing to say: the settings show who is signed in.
                null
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
            runCatching { context.serverAccounts().signOut(address) }
            ServerSyncs.listenAgain(context)
            _notes.update { it - address }
        }
    }

    fun deleteAccount(context: PlatformContext, settings: ServerSettings) {
        val address = settings.address
        _notes.update { it + (address to Note(DELETING)) }
        scope.launch {
            val note = try {
                context.serverAccounts().deleteAccount(address)
                ServerSyncs.listenAgain(context)
                Note("Your account was deleted.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Note("Your account wasn't deleted. ${e.message ?: "Try again."}", error = true)
            }
            _notes.update { it + (address to note) }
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
