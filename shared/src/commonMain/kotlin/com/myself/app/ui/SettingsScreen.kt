package com.myself.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.hasBatteryOptimization
import com.myself.app.platform.isIos
import com.myself.app.platform.localDateNow
import com.myself.app.platform.pad2
import com.myself.app.platform.rememberDocumentOpener
import com.myself.app.platform.rememberDocumentSaver
import com.myself.app.resources.Res
import com.myself.app.resources.ic_bell
import com.myself.app.resources.ic_cloud
import com.myself.app.resources.ic_health
import com.myself.app.resources.ic_layers
import com.myself.app.resources.ic_person
import com.myself.app.resources.ic_stat_sync
import com.myself.app.settings.ProfileStore
import com.myself.app.settings.UserProfile
import com.myself.app.settings.exportBackup
import com.myself.app.settings.importBackup
import com.myself.app.settings.importSummary
import com.myself.app.settings.BackupRejected
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.DismissDialog
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.myself.app.store.SyncLogStatus
import com.myself.app.store.presentSyncLog
import com.myself.app.workout.simpleMessage
import com.myself.app.ui.theme.DateField
import com.myself.app.export.LisbonTime
import com.myself.app.modules.Modules
import com.myself.app.resources.ic_tune
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.DrawableResource
import kotlin.time.Instant

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: UiState,
    onSave: (String, String, String, String, Boolean, String) -> String?,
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
    onClearLog: () -> Unit,
    onBack: (() -> Unit)? = null,
    onImported: () -> Unit = {},
    /** Ids of the modules that are off. */
    modulesOff: Set<String> = emptySet(),
    onModule: (String, Boolean) -> Unit = { _, _ -> },
) {
    var baseUrl by rememberSaveable { mutableStateOf(state.baseUrl) }
    var username by rememberSaveable { mutableStateOf(state.username) }
    var password by rememberSaveable { mutableStateOf("") }
    var folder by rememberSaveable { mutableStateOf(state.folder) }
    var deviceName by rememberSaveable { mutableStateOf(state.deviceName) }
    var trust by rememberSaveable { mutableStateOf(state.trustSelfSigned) }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    val rows = presentSyncLog(state.log, localDateNow())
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
        SyncStatusCard(state, onSync, onTest)
        ProfileCard()
        ModulesCard(modulesOff, onModule)
        SettingsCard("Reminders", detail = "Workout, meals, fasting, sleep and Mind", icon = Res.drawable.ic_bell) {
            NotificationSettings(off = Modules.remindersOf(modulesOff))
        }
        SettingsCard(state.healthStore, detail = permissionsLabel(state.grantedCount, state.requiredCount), icon = Res.drawable.ic_health) {
            Text(state.healthStatus)
            Text(permissionsLabel(state.grantedCount, state.requiredCount))
            if (!state.healthAvailable) {
                // iOS has nothing to install: Health is part of the system.
                if (!isIos) {
                    Button(onClick = onInstall, modifier = Modifier.fillMaxWidth()) {
                        Text(if (state.healthNeedsUpdate) "Update Health Connect" else "Install Health Connect")
                    }
                }
            } else {
                Button(onClick = onGrant, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Review permissions") }
                OutlinedButton(onClick = onHealthSettings, modifier = Modifier.fillMaxWidth()) { Text("Open ${state.healthStore}") }
                if (!state.historyGranted || !state.historyFeatureAvailable) {
                    Text(historyAccessMessage(state.historyFeatureAvailable), color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = onAllowPast, modifier = Modifier.fillMaxWidth()) { Text("Allow past data") }
                }
            }
        }
        SettingsCard("NAS", detail = if (state.settingsComplete) state.username.ifBlank { "Set up" } else "Optional · not set up", icon = Res.drawable.ic_cloud) {
            Text(
                "The password is kept in the ${if (isIos) "iPhone keychain" else "Android keystore"}. " +
                    "If the account uses one-time codes, we ask once and the phone is then trusted.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(baseUrl, { baseUrl = it }, label = { Text("Address") }, placeholder = { Text("https://nas.example.com:5001") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = NasKeyboards.address())
            OutlinedTextField(username, { username = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = NasKeyboards.user())
            OutlinedTextField(
                password,
                { password = it },
                label = { Text("Password") },
                supportingText = { Text(if (state.hasPassword) "Leave blank to keep the saved one." else "It's stored encrypted on this phone.") },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = NasKeyboards.password(),
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    TextButton(onClick = { showPassword = !showPassword }, modifier = Modifier.height(48.dp)) {
                        Text(if (showPassword) "Hide" else "Show")
                    }
                },
            )
            OutlinedTextField(folder, { folder = it }, label = { Text("Base folder") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = NasKeyboards.folder())
            OutlinedTextField(deviceName, { deviceName = it }, label = { Text("Device name") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = NasKeyboards.device())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Trust this NAS's certificate", modifier = Modifier.weight(1f))
                Switch(trust, { trust = it }, modifier = Modifier.semantics { contentDescription = "Trust this NAS's certificate" })
            }
            // onSave's answer is ready to show (a NAS error was already put in plain words).
            note?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = {
                    note = onSave(baseUrl, username, password, folder, trust, deviceName)
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("Save") }
            if (state.settingsComplete) {
                OutlinedButton(onClick = onTest, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Test connection") }
            }
            if (state.otpNeeded) {
                OutlinedButton(onClick = onOtp, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Enter code") }
            }
            if (state.settingsComplete) {
                Text(
                    if (state.deviceTrusted) "This phone is already trusted on the NAS." else "Not trusted on the NAS yet.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (state.settingsComplete) {
            // Past days are a module's (Health's): offered while one that sends them is on.
            val pastDays = Modules.all.any { it.id !in modulesOff && it.nas?.sendsPastDays == true }
            val what = if (pastDays) "Past days" else "Log"
            SettingsCard(
                "Sync",
                detail = when {
                    state.syncRunning -> "In progress"
                    rows.isEmpty() -> if (pastDays) "Past days and log" else "Log"
                    rows.size == 1 -> "$what · 1 entry"
                    else -> "$what · ${rows.size} entries"
                },
                icon = Res.drawable.ic_stat_sync,
            ) {
                if (pastDays) {
                    Text("Send past days. Days without data aren't sent.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(7, 30, 90, 365).forEach { days ->
                            FilterChip(selected = false, onClick = { onBackfill(days) }, enabled = !state.syncRunning, label = { Text("$days days") })
                        }
                        FilterChip(selected = false, onClick = onAllHistory, enabled = !state.syncRunning, label = { Text("All") })
                    }
                }
                if (pastDays && (state.history.running || state.history.paused || state.history.finished)) {
                    Text(
                        buildString {
                            if (state.history.running) append("History in progress. ")
                            append("${state.history.done} of ${state.history.total}. ${state.history.uploaded} ${if (state.history.uploaded == 1) "file" else "files"}.")
                            if (state.history.alreadyOnNas > 0) {
                                append(" ${state.history.alreadyOnNas} ${if (state.history.alreadyOnNas == 1) "was" else "were"} already on the NAS.")
                            }
                        },
                    )
                }
                if (hasBatteryOptimization && !state.batteryUnrestricted) {
                    OutlinedButton(onClick = onBattery, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Allow in the background") }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Log", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    if (rows.isNotEmpty()) {
                        TextButton(onClick = { confirmClear = true }, modifier = Modifier.height(48.dp)) { Text("Clear") }
                    }
                }
                if (rows.isEmpty()) {
                    Text("No attempts yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                rows.forEach { row ->
                    var open by rememberSaveable(row.key) { mutableStateOf(false) }
                    Card(
                        onClick = { if (row.detail != null) open = !open },
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(row.timeLabel + if (row.count > 1) "  ×${row.count}" else "")
                            Text("${statusLabel(row.status)} · ${originLabel(row.trigger)}", style = MaterialTheme.typography.labelLarge)
                            Text(simpleMessage(row.summary))
                            if (open && row.detail != null) {
                                Text("Technical detail", style = MaterialTheme.typography.labelLarge)
                                Text(row.detail, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }
        BackupCard(onImported)
        androidx.compose.foundation.layout.Spacer(Modifier.height(24.dp))
        if (confirmClear) {
            DismissDialog(
                onDismiss = { confirmClear = false },
                title = "Clear the log?",
                confirm = {
                    Button(onClick = { confirmClear = false; onClearLog() }) { Text("Clear") }
                },
                dismiss = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
            ) { Text("The last success and the last warning are kept.") }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { contentDescription = text })
}

@Composable
private fun SettingsCard(
    title: String,
    detail: String? = null,
    icon: DrawableResource? = null,
    startOpen: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    var open by rememberSaveable(title) { mutableStateOf(startOpen) }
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
                if (icon != null) com.myself.app.ui.theme.IconPill(icon, com.myself.app.ui.theme.Lime)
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

/** Top of Settings: whether the NAS is up to date, the last error in plain words, and the main action. */
@Composable
private fun SyncStatusCard(state: UiState, onSync: () -> Unit, onTest: () -> Unit) {
    val error = state.lastError
    val (title, body, tint) = when {
        !state.settingsComplete -> Triple("Only on this phone", "No NAS set up. Everything is saved here.", com.myself.app.ui.theme.Lilac)
        error != null -> Triple("The NAS failed", simpleMessage(error), com.myself.app.ui.theme.HeartStart)
        state.syncRunning -> Triple("Syncing", "Your data is going to the NAS.", com.myself.app.ui.theme.Lilac)
        state.pendingCount > 0 -> Triple("To send", "${state.pendingCount} ${if (state.pendingCount == 1) "day" else "days"} waiting for the NAS.", com.myself.app.ui.theme.FoodStart)
        else -> Triple("All up to date", state.lastSuccess?.let { "Last time: ${formatWhen(it)}" } ?: "Nothing sent yet.", com.myself.app.ui.theme.Lime)
    }
    com.myself.app.ui.theme.AccentCard(color = tint, modifier = Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(body, style = MaterialTheme.typography.bodyMedium)
        if (state.settingsComplete) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = onSync,
                    enabled = !state.syncRunning,
                    shape = RoundedCornerShape(50),
                    color = com.myself.app.ui.theme.Ink,
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                        Text(if (state.syncRunning) "In progress" else "Sync now", color = tint, style = MaterialTheme.typography.labelLarge)
                    }
                }
                if (error != null) {
                    Surface(
                        onClick = onTest,
                        shape = RoundedCornerShape(50),
                        color = com.myself.app.ui.theme.Ink.copy(alpha = 0.12f),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                            Text("Test connection", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

internal fun formatWhen(iso: String): String = runCatching {
    val time = Instant.parse(iso).toLocalDateTime(com.myself.app.export.LisbonTime.zone)
    val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    "${time.day} ${months[time.month.number - 1]}, ${pad2(time.hour)}:${pad2(time.minute)}"
}.getOrDefault(iso)

private fun statusLabel(status: SyncLogStatus) = when (status) {
    SyncLogStatus.SUCCESS -> "Done"
    SyncLogStatus.FAILED -> "Failed"
    SyncLogStatus.PARTIAL -> "Partial"
}

private fun originLabel(trigger: String) = if (trigger == "Backfill") "History" else trigger

/** "3 of 7 permissions". */
private fun permissionsLabel(granted: Int, required: Int) =
    "$granted of $required ${if (required == 1) "permission" else "permissions"}"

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
        com.myself.app.ui.theme.SegmentedTabs(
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

/** A switch per module. Off, a module leaves the app; what it keeps stays on the phone and in the backup. */
@Composable
private fun ModulesCard(off: Set<String>, onModule: (String, Boolean) -> Unit) {
    if (Modules.all.isEmpty()) return
    val offTitles = Modules.all.filter { it.id in off }.map { it.title }
    SettingsCard(
        "Modules",
        detail = if (offTitles.isEmpty()) "All on" else "Off: ${offTitles.joinToString(", ")}",
        icon = Res.drawable.ic_tune,
    ) {
        Text(
            "A module turned off leaves the app. What it keeps stays on this phone and in the backup, and is there again when you turn it back on.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column {
            Modules.all.forEach { module ->
                NoticeRow(
                    title = module.title,
                    subtitle = module.summary,
                    checked = module.id !in off,
                    onChecked = { onModule(module.id, it) },
                )
            }
        }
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
            note = "Backup saved. It doesn't include the NAS password."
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
            val nas = com.myself.app.settings.SettingsRepository(context).get()
            note = importSummary(file, needsPassword = nas.username.isNotBlank() && nas.password.isBlank())
            com.myself.app.notify.ReminderScheduler.reschedule(context)
            onImported()
        }.onFailure {
            failed = true
            note = (it as? BackupRejected)?.message ?: "The backup is damaged. Nothing was changed."
        }
    }
    SettingsCard("Backup", detail = "Export or import a JSON file", icon = Res.drawable.ic_layers) {
        Text("A JSON file on this phone. Contacts, tasks, workouts, Mind, nutrition and profile. Without the NAS password.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { export.save("myself-backup.json") { exportBackup(context).encodeToByteArray() } },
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
