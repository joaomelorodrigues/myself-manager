package com.myselfmanager.app.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.modules.AppModule
import com.myselfmanager.app.modules.Modules
import com.myselfmanager.app.modules.moduleSwitches
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.sharelink.InvitePreview
import com.myselfmanager.app.sharelink.JoinLink
import com.myselfmanager.app.ui.AppEvents
import com.myselfmanager.app.ui.theme.DismissDialog
import com.myselfmanager.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * An invite opened from its link: who invites the person to what, and Join. Someone not signed in
 * on that server signs in first (or makes an account there). Joining takes the module's server
 * when it had none, turns the module on if it was off, syncs it and opens it on what was joined.
 */
@Composable
fun JoinDialog(link: JoinLink, onClose: () -> Unit) {
    val context = LocalPlatformContext.current
    val scope = rememberCoroutineScope()
    val settings = remember(link.server) { ServerSettings(link.server) }
    // A link can name any server: one without HTTPS (a mistake, or a trap) gets no account sent to it.
    val unsafe = remember(link.server) { runCatching { normalizeServerUrl(link.server) }.isFailure }
    val tick by ServerAccounts.changes.collectAsState()
    val signedIn = remember(tick, link.server) { context.serverAccounts().account(link.server)?.signedIn == true }
    val signIns by ServerSignIns.notes.collectAsState()
    var preview by remember { mutableStateOf<InvitePreview?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val client = remember(signedIn, link.server) { if (signedIn) clientFor(settings, context.serverAccounts()) else null }
    LaunchedEffect(client, link.code) {
        val c = client ?: return@LaunchedEffect
        busy = true
        try {
            preview = c.previewInvite(link.code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ServerException) {
            error = e.message
        } finally {
            busy = false
        }
    }
    val found = preview
    val module = found?.let { p -> Modules.all.firstOrNull { it.id == p.module && it.server?.sharing != null } }
    val moduleServer = module?.let { context.serverSettings().get(it.id) }
    val elsewhere = moduleServer?.isSet == true && moduleServer.address != link.server
    // The module may keep one at a time (Meal Planner's household): why this one can't be joined now.
    val blocked = remember(module, found) { if (found == null || found.member) null else module?.server?.sharing?.cantJoin(context) }
    DismissDialog(
        onDismiss = onClose,
        title = "An invite",
        confirm = when {
            unsafe -> null
            !signedIn -> ({
                Button(
                    onClick = { ServerSignIns.signIn(context, settings) },
                    enabled = signIns[link.server]?.text != ServerSignIns.SIGNING_IN,
                ) { Text("Sign in") }
            })
            found != null && module != null && found.member -> ({
                Button(onClick = {
                    AppEvents.openModule.value = module.id
                    module.server?.sharing?.open(found.spaceId)
                    onClose()
                }) { Text("Open") }
            })
            found != null && module != null && !elsewhere && blocked == null -> ({
                Button(
                    onClick = {
                        scope.launch {
                            busy = true
                            try {
                                join(context, module, settings, client!!, link)
                                onClose()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: ServerException) {
                                error = e.message
                            } finally {
                                busy = false
                            }
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.testTag("join-accept"),
                ) { Text("Join") }
            })
            else -> null
        },
        dismiss = { TextButton(onClick = onClose) { Text(if (found == null && error != null) "Close" else "Not now") } },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                unsafe -> Text(
                    "This invite is for ${serverLabel(link.server)}, which isn't on HTTPS. Myself Manager only signs in on a server that is.",
                    modifier = Modifier.testTag("join-unsafe"),
                )
                !signedIn -> {
                    Text("Someone invites you to something they share on ${serverLabel(link.server)}.")
                    Text(
                        "Sign in there to see what it is, or make an account if you have none.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    signIns[link.server]?.takeIf { it.error }?.let { Text(it.text, color = MaterialTheme.colorScheme.error) }
                }
                found == null -> if (error == null) Text(if (busy) "Looking at the invite…" else "")
                module == null -> Text("This version of Myself Manager can't open it. Update the app, then open the link again.")
                found.member -> Text("You're in ‘${found.title}’ already.")
                else -> {
                    Text("${found.invitedBy} invites you to ${module.server?.sharing?.noun ?: "share"} ‘${found.title}’ in ${module.title}, as ${found.role.label}.")
                    Text(
                        if (found.role.canEdit) "You'll see it and change it with them." else "You'll see it as they change it.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (blocked != null) {
                        Text(blocked, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("join-blocked"))
                    } else if (elsewhere) {
                        Text(
                            "${module.title} keeps its data on ${serverLabel(moduleServer.address)}. To join, change its server to " +
                                "${serverLabel(link.server)} in its settings first.",
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else if (!context.moduleSwitches().isOn(module.id)) {
                        Text("${module.title} is off: joining turns it on.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("join-error")) }
        }
    }
}

/** Joins: the module takes the server when it had none and is turned on, syncs, and opens on what was joined. */
private suspend fun join(context: PlatformContext, module: AppModule, settings: ServerSettings, client: ServerClient, link: JoinLink) {
    val space = client.acceptInvite(link.code)
    if (!context.serverSettings().get(module.id).isSet) context.serverSettings().save(module.id, settings)
    context.moduleSwitches().set(module.id, true)
    ServerSyncs.sync(context, module)
    module.server?.sharing?.open(space.id)
    AppEvents.openModule.value = module.id
}
