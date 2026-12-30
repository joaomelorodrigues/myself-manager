package com.myselfmanager.app.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.myselfmanager.app.modules.ModuleProblems
import com.myselfmanager.app.modules.Modules
import com.myselfmanager.app.modules.moduleProblems
import com.myselfmanager.app.modules.modulesOn
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.appContext
import com.myselfmanager.app.platform.batteryUnrestricted
import com.myselfmanager.app.platform.hasBatteryOptimization
import com.myselfmanager.app.platform.openBatteryOptimizationSettings
import com.myselfmanager.app.ui.formatWhen
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary

/** The server the app is on: the one most modules use, or the cloud while none has one. */
internal fun PlatformContext.appServer(): String =
    serverSettings().of(Modules.all.map { it.id }).values.groupingBy { it.address }.eachCount().maxByOrNull { it.value }?.key ?: CLOUD_ADDRESS

internal fun serverName(address: String): String = if (address == CLOUD_ADDRESS) CLOUD_NAME else serverLabel(address)

/** Who has an account on [address] on this phone (signed in or out), as it is now. */
@Composable
internal fun rememberServerAccount(address: String): ServerAccount? {
    val context = LocalPlatformContext.current
    val tick by ServerAccounts.changes.collectAsState()
    // The encrypted store can fail to open (a keystore that was reset): then there is no account.
    return remember(address, tick) { address.takeIf { it.isNotEmpty() }?.let { runCatching { context.serverAccounts().account(it) }.getOrNull() } }
}

@Composable
private fun rememberAppServer(): String {
    val context = LocalPlatformContext.current
    val tick by ServerSettingsStore.changes.collectAsState()
    return remember(context, tick) { context.appServer() }
}

/** The app's account, on [appServer]. */
@Composable
internal fun rememberAppAccount(): ServerAccount? = rememberServerAccount(rememberAppServer())

/**
 * Settings → Account: one sign-in for the whole app. Signed out, it creates the account or signs
 * in, on the cloud or on another server, and puts every module there. Signed in, it says who, when
 * the app last synced, and signs out or deletes the account. A module can still have a server of
 * its own ([ModuleServerSettings], "More").
 */
@Composable
internal fun AccountSettings() {
    val context = LocalPlatformContext.current
    val address = rememberAppServer()
    val account = rememberServerAccount(address)
    if (account?.signedIn == true) SignedIn(address, account) else SignedOut(address, account)
    ServerSignIns.notes.collectAsState().value[address]?.takeIf { it.text !in ServerSignIns.BUSY && it.error == (account?.signedIn == true) }?.let {
        Text(it.text, color = if (it.error) MaterialTheme.colorScheme.error else TextSecondary, style = MaterialTheme.typography.bodySmall)
    }
    var background by remember(context) { mutableStateOf(context.batteryUnrestricted()) }
    LifecycleResumeEffect(context) {
        // Back from the system's battery screen.
        background = context.batteryUnrestricted()
        onPauseOrDispose { }
    }
    // The syncs every 6 hours and around 06:00 run in the background.
    if (account?.signedIn == true && hasBatteryOptimization && !background) {
        OutlinedButton(
            onClick = { openBatteryOptimizationSettings(context) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text("Let it sync in the background") }
    }
}

@Composable
private fun SignedIn(address: String, account: ServerAccount) {
    val context = LocalPlatformContext.current
    val note = ServerSignIns.notes.collectAsState().value[address]
    val busy = note?.text in ServerSignIns.BUSY
    val servers by ServerSettingsStore.changes.collectAsState()
    val tick by ModuleProblems.changes.collectAsState()
    val sends by ModuleSends.notes.collectAsState()
    val synced = remember(servers, tick) { context.modulesOn().filter { it.server != null && context.serverSettings().get(it.id).address == address } }
    val apart = remember(servers) { context.modulesOn().filter { it.server != null && !context.serverSettings().get(it.id).isSet } }
    val sending = synced.any { sends[it.id] == ModuleSends.SENDING }
    var deleting by rememberSaveable(address) { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Signed in as ${account.label}", color = TextPrimary, modifier = Modifier.testTag("server-account"))
            val last = remember(synced, tick) { synced.mapNotNull { context.moduleProblems().syncedAt(it.id) }.maxOrNull() }
            Text(
                listOfNotNull(serverName(address), last?.let { "synced ${formatWhen(it)}" }).joinToString(" · "),
                color = TextSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        TextButton(onClick = { synced.forEach { ModuleSends.send(context.appContext, it) } }, enabled = !sending && !busy, modifier = Modifier.height(48.dp)) {
            Text(if (sending) "Syncing…" else "Sync now")
        }
    }
    if (apart.isNotEmpty()) {
        Text("Only on this phone: ${apart.joinToString(", ") { it.title }}.", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = { useServerEverywhere(context.appContext, address) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("Sync them too")
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = { ServerSignIns.signOut(context.appContext, ServerSettings(address)) }, enabled = !busy, modifier = Modifier.height(48.dp)) {
            Text(if (note?.text == ServerSignIns.SIGNING_OUT) ServerSignIns.SIGNING_OUT else "Sign out")
        }
        TextButton(onClick = { deleting = true }, enabled = !busy, modifier = Modifier.height(48.dp).testTag("server-delete-account")) {
            Text(if (note?.text == ServerSignIns.DELETING) ServerSignIns.DELETING else "Delete account", color = MaterialTheme.colorScheme.error)
        }
    }
    if (deleting) {
        DeleteAccountDialog(
            address,
            onDismiss = { deleting = false },
            onDelete = {
                deleting = false
                ServerSignIns.deleteAccount(context.appContext, ServerSettings(address))
            },
        )
    }
}

@Composable
private fun SignedOut(address: String, account: ServerAccount?) {
    var other by rememberSaveable { mutableStateOf(false) }
    var typed by rememberSaveable { mutableStateOf("") }
    Text(
        if (account != null) {
            "${account.label} was signed out. Sign in again to keep your phones in step."
        } else {
            "Everything is only on this phone. With an account your phones stay in step, and you can share lists and meals. " +
                "Health data isn't sent unless you turn it on in Health's settings."
        },
        color = TextSecondary,
        style = MaterialTheme.typography.bodyMedium,
    )
    if (other) {
        OutlinedTextField(
            typed,
            { typed = it },
            label = { Text("Server address") },
            placeholder = { Text("https://api.example.com") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = AddressKeyboard,
        )
    }
    SignInButtons(if (other) typed else address, again = account != null && !other)
    TextButton(onClick = { other = !other }, modifier = Modifier.height(48.dp)) {
        Text(if (other) "Use ${serverName(address)}" else "Use another server")
    }
}

/** Create the account or sign in on [address], in the browser; both put every module without a server there. */
@Composable
internal fun SignInButtons(address: String, again: Boolean) {
    val context = LocalPlatformContext.current
    var error by remember(address) { mutableStateOf<String?>(null) }
    val url = runCatching { normalizeServerUrl(address) }.getOrNull()
    val note = url?.let { ServerSignIns.notes.collectAsState().value[it] }
    val busy = note?.text in ServerSignIns.BUSY
    val go = { create: Boolean ->
        try {
            ServerSignIns.signIn(context.appContext, ServerSettings(normalizeServerUrl(address)), create, everywhere = true)
        } catch (e: IllegalArgumentException) {
            error = e.message
        }
    }
    (error ?: note?.takeIf { it.error }?.text)?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!again) {
            OutlinedButton(onClick = { go(true) }, enabled = !busy, contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text("Create account", maxLines = 1) }
        }
        Button(onClick = { go(false) }, enabled = !busy, modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("server-sign-in")) {
            Text(if (note?.text == ServerSignIns.SIGNING_IN) ServerSignIns.SIGNING_IN else "Sign in")
        }
    }
}
