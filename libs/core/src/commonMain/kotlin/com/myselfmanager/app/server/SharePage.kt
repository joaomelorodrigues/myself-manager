package com.myselfmanager.app.server

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.modules.AppModule
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.shareText
import com.myselfmanager.app.sharelink.Invite
import com.myselfmanager.app.sharelink.JoinLink
import com.myselfmanager.app.sharelink.Member
import com.myselfmanager.app.sharelink.PendingInvite
import com.myselfmanager.app.sharelink.Person
import com.myselfmanager.app.sharelink.Role
import com.myselfmanager.app.sharelink.Space
import com.myselfmanager.app.sharelink.parseJoinLink
import com.myselfmanager.app.ui.AppEvents
import com.myselfmanager.app.ui.NoticeGroup
import com.myselfmanager.app.ui.theme.CloseButton
import com.myselfmanager.app.ui.theme.DismissDialog
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary
import io.github.alexzhirkevich.qrose.rememberQrCodePainter
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * Who shares a part of [module] (a list, the household's Meal Planner: the space [spaceId]) and
 * how: each person and their role, an invite (a link to send and its QR code), the people the
 * person already shares something with, and the way out: Leave, or Stop sharing for an owner.
 * An owner taps someone to change their role or remove them. [onLeft] runs once the person is out
 * of it ([stopped]: it is gone for everyone), for the module to keep or drop its copy; with
 * [copyLabel] ("Keep a copy of the list"), leaving asks whether to keep one ([keepCopy]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SharePage(
    module: AppModule,
    spaceId: String,
    onClose: () -> Unit,
    onLeft: (stopped: Boolean, keepCopy: Boolean) -> Unit,
    copyLabel: String? = null,
) {
    val context = LocalPlatformContext.current
    val client = remember(module.id) { context.serverClient(module) }
    val noun = module.server?.sharing?.noun ?: "space"
    val scope = rememberCoroutineScope()
    var space by remember { mutableStateOf<Space?>(null) }
    var members by remember { mutableStateOf(emptyList<Member>()) }
    var pending by remember { mutableStateOf(emptyList<PendingInvite>()) }
    var people by remember { mutableStateOf(emptyList<Person>()) }
    var invite by remember { mutableStateOf<Invite?>(null) }
    var role by rememberSaveable { mutableStateOf(Role.EDITOR) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Member?>(null) }
    var leaving by remember { mutableStateOf(false) }
    var keepCopy by rememberSaveable { mutableStateOf(true) }
    var stopping by remember { mutableStateOf(false) }

    /** Runs [block] against the server, showing what went wrong in plain words. */
    fun act(block: suspend () -> Unit) {
        if (client == null || busy) return
        scope.launch {
            busy = true
            error = null
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ServerException) {
                error = e.message
            } finally {
                busy = false
            }
        }
    }

    suspend fun reload() {
        val c = client ?: return
        val now = c.space(spaceId)
        space = now
        members = c.members(spaceId)
        if (now.role.canManage) {
            pending = c.invites(spaceId)
            people = c.people()
        }
    }
    LaunchedEffect(spaceId, client) { act { reload() } }

    val mine = space?.role
    val owners = members.count { it.role == Role.OWNER }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).testTag("share-page"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Share ‘${space?.title ?: ""}’",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            CloseButton(onClick = onClose)
        }
        if (client == null) {
            Text("Sign in to the server in ${module.title}'s settings to share.", color = TextSecondary)
            return@Column
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("share-error")) }

        NoticeGroup("People") {
            members.forEach { member ->
                MemberRow(member, onClick = if (mine?.canManage == true && !member.you) ({ editing = member }) else null)
            }
            if (members.isEmpty()) Text(if (busy) "Loading…" else "No one yet.", color = TextSecondary, modifier = Modifier.padding(vertical = 12.dp))
        }

        if (mine?.canManage == true) {
            NoticeGroup("Invite") {
                Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("They join as", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(Role.EDITOR, Role.VIEWER).forEach { option ->
                            FilterChip(selected = role == option, onClick = { role = option }, label = { Text(roleLine(option)) })
                        }
                    }
                    val made = invite
                    if (made == null || made.role != role) {
                        Button(
                            onClick = { act { invite = client.createInvite(spaceId, role); pending = client.invites(spaceId) } },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("share-invite"),
                        ) { Text("Make an invite link") }
                    } else {
                        InviteCard(made, onShare = {
                            shareText(context, "Join my $noun ‘${space?.title ?: ""}’ in Myself Manager: ${made.link}", space?.title)
                        })
                    }
                    Text(
                        "An invite works once, for 7 days. Whoever opens it signs in on this server, or makes an account there.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            val others = people.filter { person -> members.none { it.userId == person.id } }
            if (others.isNotEmpty()) {
                NoticeGroup("Add someone you share with") {
                    others.forEach { person ->
                        PersonRow(person, role, onAdd = { act { members = client.addMember(spaceId, person.id, role) } })
                    }
                }
            }
            if (pending.isNotEmpty()) {
                NoticeGroup("Invites not used yet") {
                    pending.forEach { waiting ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${waiting.role.label} · until ${waiting.expiresAt.take(10)}", color = TextPrimary, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                act {
                                    client.revokeInvite(spaceId, waiting.id)
                                    if (invite?.id == waiting.id) invite = null
                                    pending = client.invites(spaceId)
                                }
                            }) { Text("Withdraw") }
                        }
                    }
                }
            }
        }

        if (mine != null) {
            val canLeave = mine != Role.OWNER || owners > 1
            if (canLeave) {
                OutlinedButton(onClick = { leaving = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("share-leave")) {
                    Text("Leave this $noun")
                }
            }
            if (mine.canManage) {
                OutlinedButton(onClick = { stopping = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("share-stop")) {
                    Text("Stop sharing", color = MaterialTheme.colorScheme.error)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    editing?.let { member ->
        MemberDialog(
            member,
            canDemote = member.role != Role.OWNER || owners > 1,
            onRole = { newRole ->
                editing = null
                act { members = client!!.setRole(spaceId, member.userId, newRole) }
            },
            onRemove = {
                editing = null
                act { client!!.removeMember(spaceId, member.userId); members = client.members(spaceId) }
            },
            onDismiss = { editing = null },
        )
    }
    if (leaving) {
        Confirm(
            title = "Leave ‘${space?.title ?: ""}’?",
            body = if (copyLabel != null && keepCopy) {
                "A copy of your own stays on this phone. Someone has to invite you again to come back."
            } else {
                "It goes from this phone. Someone has to invite you again to come back."
            },
            action = "Leave",
            onConfirm = {
                leaving = false
                act {
                    val me = members.first { it.you }
                    client!!.removeMember(spaceId, me.userId)
                    context.forgetSpace(module, spaceId)
                    onLeft(false, copyLabel != null && keepCopy)
                }
            },
            onDismiss = { leaving = false },
        ) {
            if (copyLabel != null) {
                Row(
                    Modifier.fillMaxWidth().clickable { keepCopy = !keepCopy }.testTag("share-keep-copy"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = keepCopy, onCheckedChange = { keepCopy = it })
                    Text(copyLabel)
                }
            }
        }
    }
    if (stopping) {
        Confirm(
            title = "Stop sharing ‘${space?.title ?: ""}’?",
            body = "It goes for everyone in it, on every phone. Yours keeps a copy of its own.",
            action = "Stop sharing",
            onConfirm = {
                stopping = false
                act {
                    client!!.deleteSpace(spaceId)
                    context.forgetSpace(module, spaceId)
                    onLeft(true, true)
                }
            },
            onDismiss = { stopping = false },
        )
    }
}

/** "Editor: can change it", for the choice of what an invite gives. */
private fun roleLine(role: Role): String = when (role) {
    Role.OWNER -> "Owner: can also invite and remove"
    Role.EDITOR -> "Editor: can change it"
    Role.VIEWER -> "Viewer: can only see it"
}

@Composable
private fun MemberRow(member: Member, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(vertical = 8.dp)
            .testTag("member-${member.username}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(member.name.ifBlank { member.username } + if (member.you) " (you)" else "", color = TextPrimary)
            Text(member.username, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
        RoleChip(member.role)
    }
}

@Composable
private fun PersonRow(person: Person, role: Role, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(person.name.ifBlank { person.username }, color = TextPrimary)
            Text(person.username, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = onAdd) { Text("Add as ${role.label}") }
    }
}

/** The invite just made: its QR code (for someone beside you), its link, and the share sheet to send it. */
@Composable
private fun InviteCard(invite: Invite, onShare: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.background(Color.White, RoundedCornerShape(16.dp)).padding(12.dp)) {
            Image(rememberQrCodePainter(invite.link), contentDescription = "QR code of the invite", modifier = Modifier.size(200.dp))
        }
        Text(invite.link, color = TextSecondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("invite-link"))
        Button(onClick = onShare, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Send the link…") }
    }
}

/** A role, small, beside a person's name. */
@Composable
fun RoleChip(role: Role, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier) {
        Text(role.label, color = TextSecondary, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

/** "Shared", on a list or a card that others share: [role] beside it when the person can't change it. */
@Composable
fun SharedBadge(role: Role? = null, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier.testTag("shared-badge")) {
        Text(
            if (role == Role.VIEWER) "Shared · view only" else "Shared",
            color = TextSecondary,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun MemberDialog(member: Member, canDemote: Boolean, onRole: (Role) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    DismissDialog(
        onDismiss = onDismiss,
        title = member.name.ifBlank { member.username },
        dismiss = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Role.entries.forEach { option ->
                val enabled = option == member.role || option == Role.OWNER || canDemote
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = enabled && option != member.role) { onRole(option) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = option == member.role, onClick = null, enabled = enabled)
                    Text(roleLine(option), color = if (enabled) TextPrimary else TextSecondary, modifier = Modifier.padding(start = 8.dp))
                }
            }
            if (!canDemote) Text("Make someone else an owner first.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            if (canDemote) {
                TextButton(onClick = onRemove, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Remove from it", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun Confirm(
    title: String,
    body: String,
    action: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    more: @Composable () -> Unit = {},
) {
    DismissDialog(
        onDismiss = onDismiss,
        title = title,
        confirm = { Button(onClick = onConfirm, modifier = Modifier.testTag("share-confirm")) { Text(action) } },
        dismiss = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(body)
            more()
        }
    }
}

/**
 * "Join with a code": the link or the code someone sent, pasted. A code alone is for [module]'s
 * own server. What it is for is shown next ([AppEvents.join]).
 */
@Composable
fun JoinCodeDialog(module: AppModule, onDismiss: () -> Unit) {
    val context = LocalPlatformContext.current
    var text by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    DismissDialog(
        onDismiss = onDismiss,
        title = "Join with a code",
        confirm = {
            Button(onClick = {
                val server = context.serverSettings().get(module.id)
                val link = parseJoinLink(text) ?: text.trim().takeIf { it.isNotEmpty() && server.isSet }?.let { JoinLink(server.address, it) }
                if (link == null) {
                    error = if (server.isSet) "Paste the link or the code you were sent." else "Paste the whole link: ${module.title} has no server yet."
                } else {
                    AppEvents.join.value = link
                    onDismiss()
                }
            }, enabled = text.isNotBlank()) { Text("Continue") }
        },
        dismiss = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(text, { text = it; error = null }, label = { Text("Link or code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
