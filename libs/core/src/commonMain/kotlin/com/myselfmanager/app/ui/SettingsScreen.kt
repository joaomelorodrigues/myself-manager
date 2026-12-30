package com.myselfmanager.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.pad2
import com.myselfmanager.app.platform.rememberDocumentOpener
import com.myselfmanager.app.platform.rememberDocumentSaver
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_cloud
import com.myselfmanager.app.server.AccountSettings
import com.myselfmanager.app.server.rememberAppAccount
import com.myselfmanager.app.resources.ic_check
import com.myselfmanager.app.resources.ic_palette
import com.myselfmanager.app.resources.ic_layers
import com.myselfmanager.app.resources.ic_person
import com.myselfmanager.app.settings.AccentChoice
import com.myselfmanager.app.settings.ProfileStore
import com.myselfmanager.app.settings.UserProfile
import com.myselfmanager.app.settings.exportBackup
import com.myselfmanager.app.settings.importBackup
import com.myselfmanager.app.settings.importSummary
import com.myselfmanager.app.settings.BackupRejected
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import com.myselfmanager.app.ui.theme.CloseButton
import com.myselfmanager.app.ui.theme.ReorderableColumn
import com.myselfmanager.app.ui.theme.SettingsButton
import com.myselfmanager.app.ui.theme.DismissDialog
import com.myselfmanager.app.ui.theme.AccentPalette
import com.myselfmanager.app.ui.theme.AppAccent
import com.myselfmanager.app.ui.theme.Ink
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.ui.theme.DateField
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.modules.Modules
import com.myselfmanager.app.resources.ic_tune
import com.myselfmanager.app.modules.AppModule
import com.myselfmanager.app.resources.ic_drag_handle
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.DrawableResource
import kotlin.time.Instant

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: (() -> Unit)? = null,
    onImported: () -> Unit = {},
    /** Every module, in the order Home shows them. */
    modules: List<AppModule> = Modules.all,
    /** Ids of the modules that are off. */
    modulesOff: Set<String> = emptySet(),
    onModule: (String, Boolean) -> Unit = { _, _ -> },
    /** Moves a module (its id) up (−1) or down (1) on Home. */
    onMoveModule: (String, Int) -> Unit = { _, _ -> },
    /** Opens a module's own settings page (its id). */
    onModuleSettings: (String) -> Unit = {},
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
            if (onBack != null) CloseButton(onClick = onBack)
        }
        // Only when the system holds the reminders back: each module's own are on its settings page.
        ReminderNotices(rememberReminderAccess(), late = "reminders and the end of rest")
        AccountCard()
        ProfileCard()
        ModulesCard(modules, modulesOff, onModule, onMoveModule, onModuleSettings)
        ColourCard()
        BackupCard(onImported)
        androidx.compose.foundation.layout.Spacer(Modifier.height(24.dp))
    }
}

/**
 * One card of Settings, opened and closed by its title row. It stays open as it was left, back from
 * another screen or the system's settings, unless [closesOnLeave]: then it is closed each time Settings opens.
 */
@Composable
private fun SettingsCard(
    title: String,
    detail: String? = null,
    icon: DrawableResource? = null,
    startOpen: Boolean = false,
    closesOnLeave: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    var open by if (closesOnLeave) remember { mutableStateOf(startOpen) } else rememberSaveable(title) { mutableStateOf(startOpen) }
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { open = !open }
                    .heightIn(min = 64.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .semantics { contentDescription = title + if (open) ", open" else ", closed" },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (icon != null) com.myselfmanager.app.ui.theme.IconPill(icon, com.myselfmanager.app.ui.theme.Accent)
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                Text(if (open) "−" else "+", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            androidx.compose.animation.AnimatedVisibility(open) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
            }
        }
    }
}

internal fun formatWhen(iso: String): String = runCatching {
    val time = Instant.parse(iso).toLocalDateTime(com.myselfmanager.app.export.LisbonTime.zone)
    val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    "${time.day} ${months[time.month.number - 1]}, ${pad2(time.hour)}:${pad2(time.minute)}"
}.getOrDefault(iso)

/** The one account the whole app syncs with. */
@Composable
private fun AccountCard() {
    val account = rememberAppAccount()
    SettingsCard("Account", detail = account?.takeIf { it.signedIn }?.label ?: "Keep your phones in step", icon = Res.drawable.ic_cloud) {
        AccountSettings()
    }
}

@Composable
private fun ProfileCard() {
    val context = LocalPlatformContext.current
    val store = androidx.compose.runtime.remember { ProfileStore(context.filesPath) }
    val saved = androidx.compose.runtime.remember { store.read() }
    var shownName by rememberSaveable { mutableStateOf(saved.name) }
    var name by rememberSaveable { mutableStateOf(saved.name) }
    var sex by rememberSaveable { mutableStateOf(saved.sex) }
    var birth by rememberSaveable { mutableStateOf(saved.birthDate) }
    var height by rememberSaveable { mutableStateOf(saved.heightCm) }
    var weight by rememberSaveable { mutableStateOf(saved.weightKg) }
    var goal by rememberSaveable { mutableStateOf(currentGoal(saved.goal)) }
    var note by rememberSaveable { mutableStateOf<String?>(null) }
    var problem by rememberSaveable { mutableStateOf(false) }
    SettingsCard("Profile", detail = shownName.ifBlank { "Name, measurements and goal" }, icon = Res.drawable.ic_person) {
        OutlinedTextField(name, { name = it; note = null }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        com.myselfmanager.app.ui.theme.SegmentedTabs(
            items = listOf("Prefer not to say", "M", "F"),
            selected = listOf("", "M", "F").indexOf(sex).coerceAtLeast(0),
            onSelect = { sex = listOf("", "M", "F")[it]; note = null },
        )
        DateField(
            birth, { birth = it; note = null }, "Date of birth", Modifier.fillMaxWidth(),
            shownMonth = LocalDate(1990, 1, 1), latest = LisbonTime.today(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(height, { height = it.filter { ch -> ch.isDigit() }.take(3); note = null }, label = { Text("Height (cm)") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(weight, { weight = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' }.take(5); note = null }, label = { Text("Weight (kg)") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
        OutlinedTextField(goal, { goal = it; note = null }, label = { Text("Goal") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        note?.let { Text(it, color = if (problem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
        Button(
            onClick = {
                val wrong = profileProblem(birth, height, weight)
                problem = wrong != null
                if (wrong != null) {
                    note = wrong
                } else {
                    store.write(
                        UserProfile(
                            name.trim(), sex, birth.trim(),
                            height.trim().replace(',', '.'), weight.trim().replace(',', '.'), goal.trim(),
                            onboarded = true,
                        ),
                    )
                    shownName = name.trim()
                    note = "Profile saved."
                }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("Save profile") }
    }
}

/**
 * A switch per module ([modules], in Home's order). Off, a module leaves the app; what it keeps
 * stays on the phone and in the backup. One that is on and has settings has its ⚙ beside the
 * switch, to its settings page. "Change order" swaps the switches for rows to drag up or down
 * (held, or by their handle): Home shows the modules in that order.
 */
@Composable
private fun ModulesCard(
    modules: List<AppModule>,
    off: Set<String>,
    onModule: (String, Boolean) -> Unit,
    onMove: (String, Int) -> Unit,
    onModuleSettings: (String) -> Unit,
) {
    if (modules.isEmpty()) return
    var ordering by rememberSaveable { mutableStateOf(false) }
    val offTitles = modules.filter { it.id in off }.map { it.title }
    SettingsCard(
        "Modules",
        detail = if (offTitles.isEmpty()) "All on" else "Off: ${offTitles.joinToString(", ")}",
        icon = Res.drawable.ic_tune,
    ) {
        Text(
            if (ordering) {
                "Hold a module and drag it up or down. Home shows them in this order."
            } else {
                "A module turned off leaves the app. What it keeps stays on this phone and in the backup, and is there again when you turn it back on."
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (ordering) {
            ReorderableColumn(
                items = modules,
                key = { it.id },
                label = { it.title },
                onMove = { from, to -> onMove(modules[from].id, to - from) },
            ) { module, lifted, handle ->
                ModuleOrderRow(module, on = module.id !in off, lifted = lifted, handle = handle)
            }
        } else {
            Column {
                modules.forEach { module ->
                    val on = module.id !in off
                    NoticeRow(
                        title = module.title,
                        subtitle = module.summary,
                        checked = on,
                        onChecked = { onModule(module.id, it) },
                        trailing = if (on && module.hasSettings) {
                            { SettingsButton(onClick = { onModuleSettings(module.id) }, contentDescription = "${module.title} settings") }
                        } else {
                            null
                        },
                    )
                }
            }
        }
        OutlinedButton(onClick = { ordering = !ordering }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text(if (ordering) "Done" else "Change order")
        }
    }
}

/** A module in "Change order": its name, whether it is off, and the handle to drag it by. */
@Composable
private fun ModuleOrderRow(module: AppModule, on: Boolean, lifted: Boolean, handle: Modifier) {
    Column(Modifier.testTag("order-${module.id}")) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(module.title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
                if (!on) Text("Off", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Box(handle.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    org.jetbrains.compose.resources.painterResource(Res.drawable.ic_drag_handle),
                    contentDescription = null,
                    tint = if (lifted) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!lifted) androidx.compose.material3.HorizontalDivider(color = com.myselfmanager.app.ui.theme.Hairline)
    }
}

/**
 * The accent: five that suit the app's dark ground. A tap recolours the app at once and keeps the
 * pick on this phone; the watch follows.
 */
@Composable
private fun ColourCard() {
    val context = LocalPlatformContext.current
    val picked = AppAccent.palette
    SettingsCard("Colour", detail = picked.label, icon = Res.drawable.ic_palette, closesOnLeave = true) {
        Text("Buttons, tabs, ticks and progress are in it. The watch follows.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween) {
            AccentPalette.entries.forEach { palette ->
                AccentSwatch(palette, selected = palette == picked) { AccentChoice.pick(context, palette) }
            }
        }
    }
}

/** One accent to pick: its colour in a circle, ringed and ticked when it is the one in use, and its name. */
@Composable
private fun AccentSwatch(palette: AccentPalette, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .testTag("accent-${palette.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(48.dp)
                .border(2.dp, if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                .padding(5.dp)
                .clip(CircleShape)
                .background(palette.main),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(org.jetbrains.compose.resources.painterResource(Res.drawable.ic_check), contentDescription = null, tint = Ink, modifier = Modifier.size(20.dp))
            }
        }
        Text(
            palette.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BackupCard(onImported: () -> Unit) {
    val context = LocalPlatformContext.current
    var note by rememberSaveable { mutableStateOf<String?>(null) }
    var failed by rememberSaveable { mutableStateOf(false) }
    var confirmImport by rememberSaveable { mutableStateOf(false) }
    val export = rememberDocumentSaver("application/json") { result ->
        // null: the person closed the picker.
        result?.onSuccess {
            failed = false
            note = "Backup saved."
        }?.onFailure {
            failed = true
            note = "Couldn't save the backup."
        }
    }
    val import = rememberDocumentOpener(listOf("application/json", "text/*")) { result ->
        if (result == null) return@rememberDocumentOpener
        runCatching {
            val bytes = result.getOrElse { throw BackupRejected("Couldn't read the file.") }
            importBackup(context, bytes.decodeToString())
        }.onSuccess { file ->
            failed = false
            note = importSummary(file)
            com.myselfmanager.app.notify.ReminderScheduler.reschedule(context)
            onImported()
        }.onFailure {
            failed = true
            note = (it as? BackupRejected)?.message ?: "The backup is damaged. Nothing was changed."
        }
    }
    SettingsCard("Backup", detail = "Export or import a JSON file", icon = Res.drawable.ic_layers) {
        Text("A JSON file on this phone. Contacts, tasks, workouts, Mind, Meal Planner and profile. Without passwords.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { export.save("myself-manager-backup.json") { exportBackup(context).encodeToByteArray() } },
                modifier = Modifier.weight(1f).height(48.dp),
            ) { Text("Export") }
            OutlinedButton(onClick = { confirmImport = true }, modifier = Modifier.weight(1f).height(48.dp)) { Text("Import") }
        }
        note?.let { Text(it, color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    if (confirmImport) {
        DismissDialog(
            onDismiss = { confirmImport = false },
            title = "Import backup?",
            confirm = {
                Button(onClick = {
                    confirmImport = false
                    import.open()
                }) { Text("Choose file") }
            },
            dismiss = { TextButton(onClick = { confirmImport = false }) { Text("Cancel") } },
        ) {
            Text("The workouts, Mind, contacts and profile on this phone are replaced by the backup's. An invalid file changes nothing.")
        }
    }
}
