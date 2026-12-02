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
            Text("Definições", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
            if (onBack != null) CloseButton(onClick = onBack)
        }
        SyncStatusCard(state, onSync, onTest)
        ProfileCard()
        SettingsCard("Lembretes", detail = "Treino, refeições, jejum, sono e Mente", icon = Res.drawable.ic_bell) {
            NotificationSettings()
        }
        SettingsCard(state.healthStore, detail = "${state.grantedCount} de ${state.requiredCount} permissões", icon = Res.drawable.ic_health) {
            Text(state.healthStatus)
            Text("${state.grantedCount} de ${state.requiredCount} permissões")
            if (!state.healthAvailable) {
                // iOS has nothing to install: Health is part of the system.
                if (!isIos) {
                    Button(onClick = onInstall, modifier = Modifier.fillMaxWidth()) {
                        Text(if (state.healthNeedsUpdate) "Atualizar o Health Connect" else "Instalar o Health Connect")
                    }
                }
            } else {
                Button(onClick = onGrant, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Rever permissões") }
                OutlinedButton(onClick = onHealthSettings, modifier = Modifier.fillMaxWidth()) { Text("Abrir o ${state.healthStore}") }
                if (!state.historyGranted || !state.historyFeatureAvailable) {
                    Text(historyAccessMessage(state.historyFeatureAvailable), color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = onAllowPast, modifier = Modifier.fillMaxWidth()) { Text("Permitir dados antigos") }
                }
            }
        }
        SettingsCard("NAS", detail = if (state.settingsComplete) state.username.ifBlank { "Configurado" } else "Opcional · por configurar", icon = Res.drawable.ic_cloud) {
            Text(
                "A palavra-passe fica no ${if (isIos) "porta-chaves do iPhone" else "cofre do Android"}. " +
                    "Se a conta tiver código de uso único, pedimos uma vez e o telemóvel fica autorizado.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(baseUrl, { baseUrl = it }, label = { Text("Endereço") }, placeholder = { Text("https://nas.example.com:5001") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = NasKeyboards.address())
            OutlinedTextField(username, { username = it }, label = { Text("Utilizador") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = NasKeyboards.user())
            OutlinedTextField(
                password,
                { password = it },
                label = { Text("Palavra-passe") },
                supportingText = { Text(if (state.hasPassword) "Em branco mantém a que já está guardada." else "Fica cifrada neste telemóvel.") },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = NasKeyboards.password(),
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    TextButton(onClick = { showPassword = !showPassword }, modifier = Modifier.height(48.dp)) {
                        Text(if (showPassword) "Ocultar" else "Mostrar")
                    }
                },
            )
            OutlinedTextField(folder, { folder = it }, label = { Text("Pasta base") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = NasKeyboards.folder())
            OutlinedTextField(deviceName, { deviceName = it }, label = { Text("Nome do dispositivo") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = NasKeyboards.device())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Confiar no certificado deste NAS", modifier = Modifier.weight(1f))
                Switch(trust, { trust = it }, modifier = Modifier.semantics { contentDescription = "Confiar no certificado deste NAS" })
            }
            note?.let { Text(simpleMessage(it), color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = {
                    val error = onSave(baseUrl, username, password, folder, trust, deviceName)
                    note = error?.let { simpleMessage(it) }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("Guardar") }
            if (state.settingsComplete) {
                OutlinedButton(onClick = onTest, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Testar ligação") }
            }
            if (state.otpNeeded) {
                OutlinedButton(onClick = onOtp, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Introduzir código") }
            }
            if (state.settingsComplete) {
                Text(
                    if (state.deviceTrusted) "Este telemóvel já está autorizado no NAS." else "Ainda sem autorização guardada.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (state.settingsComplete) {
            SettingsCard(
                "Sincronizar",
                detail = when {
                    state.syncRunning -> "Em curso"
                    rows.isEmpty() -> "Dias para trás e registo"
                    else -> "Dias para trás · ${rows.size} registos"
                },
                icon = Res.drawable.ic_stat_sync,
            ) {
                Text("Enviar dias para trás. Os dias sem dados não são enviados.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7, 30, 90, 365).forEach { days ->
                        FilterChip(selected = false, onClick = { onBackfill(days) }, enabled = !state.syncRunning, label = { Text("$days dias") })
                    }
                    FilterChip(selected = false, onClick = onAllHistory, enabled = !state.syncRunning, label = { Text("Tudo") })
                }
                if (state.history.running || state.history.paused || state.history.finished) {
                    Text(
                        buildString {
                            if (state.history.running) append("Histórico em curso. ")
                            append("${state.history.done} de ${state.history.total}. ${state.history.uploaded} ficheiros.")
                            if (state.history.alreadyOnNas > 0) {
                                append(" ${state.history.alreadyOnNas} já estavam no NAS.")
                            }
                        },
                    )
                }
                if (hasBatteryOptimization && !state.batteryUnrestricted) {
                    OutlinedButton(onClick = onBattery, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Permitir em segundo plano") }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Registo", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    if (rows.isNotEmpty()) {
                        TextButton(onClick = { confirmClear = true }, modifier = Modifier.height(48.dp)) { Text("Limpar") }
                    }
                }
                if (rows.isEmpty()) {
                    Text("Ainda não há tentativas.", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            Text(translateTime(row.timeLabel) + if (row.count > 1) "  ×${row.count}" else "")
                            Text("${statusLabel(row.status)} · ${originLabel(row.trigger)}", style = MaterialTheme.typography.labelLarge)
                            Text(simpleMessage(row.summary))
                            if (open && row.detail != null) {
                                Text("Detalhe técnico", style = MaterialTheme.typography.labelLarge)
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
                title = "Limpar a lista?",
                confirm = {
                    Button(onClick = { confirmClear = false; onClearLog() }) { Text("Limpar") }
                },
                dismiss = { TextButton(onClick = { confirmClear = false }) { Text("Cancelar") } },
            ) { Text("A última vez que correu bem e o último aviso mantêm-se.") }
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
                    .semantics { contentDescription = title + if (open) ", aberto" else ", fechado" },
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
        !state.settingsComplete -> Triple("Só neste telemóvel", "Sem NAS configurado. Tudo fica guardado aqui.", com.myself.app.ui.theme.Lilac)
        error != null -> Triple("O NAS falhou", simpleMessage(error), com.myself.app.ui.theme.HeartStart)
        state.syncRunning -> Triple("A sincronizar", "Os dados vão para o NAS.", com.myself.app.ui.theme.Lilac)
        state.pendingCount > 0 -> Triple("Por enviar", "${state.pendingCount} dias à espera do NAS.", com.myself.app.ui.theme.FoodStart)
        else -> Triple("Tudo em dia", state.lastSuccess?.let { "Última vez: ${formatWhen(it)}" } ?: "Ainda sem envios.", com.myself.app.ui.theme.Lime)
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
                        Text(if (state.syncRunning) "Em curso" else "Sincronizar agora", color = tint, style = MaterialTheme.typography.labelLarge)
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
                            Text("Testar ligação", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

internal fun formatWhen(iso: String): String = runCatching {
    val time = Instant.parse(iso).toLocalDateTime(com.myself.app.export.LisbonTime.zone)
    val months = listOf("jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez")
    "${time.day} ${months[time.month.number - 1]}, ${pad2(time.hour)}:${pad2(time.minute)}"
}.getOrDefault(iso)

private fun statusLabel(status: SyncLogStatus) = when (status) {
    SyncLogStatus.SUCCESS -> "Feito"
    SyncLogStatus.FAILED -> "Falhou"
    SyncLogStatus.PARTIAL -> "Parcial"
}

private fun originLabel(trigger: String) = when (trigger) {
    "Manual" -> "Manual"
    "Scheduled" -> "Agendado"
    "Backfill" -> "Histórico"
    else -> trigger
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
    var goal by rememberSaveable { mutableStateOf(saved.goal) }
    var note by rememberSaveable { mutableStateOf<String?>(null) }
    var problem by rememberSaveable { mutableStateOf(false) }
    SettingsCard("Perfil", detail = shownName.ifBlank { "Nome, medidas e objetivo" }, icon = Res.drawable.ic_person) {
        OutlinedTextField(name, { name = it; note = null }, label = { Text("Nome") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        com.myself.app.ui.theme.SegmentedTabs(
            items = listOf("Prefiro não dizer", "M", "F"),
            selected = listOf("", "M", "F").indexOf(sex).coerceAtLeast(0),
            onSelect = { sex = listOf("", "M", "F")[it]; note = null },
        )
        DateField(
            birth, { birth = it; note = null }, "Data de nascimento", Modifier.fillMaxWidth(),
            shownMonth = LocalDate(1990, 1, 1), latest = LisbonTime.today(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(height, { height = it.filter { ch -> ch.isDigit() }.take(3); note = null }, label = { Text("Altura (cm)") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(weight, { weight = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' }.take(5); note = null }, label = { Text("Peso (kg)") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
        OutlinedTextField(goal, { goal = it; note = null }, label = { Text("Objetivo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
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
                    note = "Perfil guardado."
                }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("Guardar perfil") }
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
            note = "Cópia guardada. Não inclui a palavra-passe do NAS."
        }?.onFailure {
            failed = true
            note = "Não consegui guardar a cópia."
        }
    }
    val import = rememberDocumentOpener(listOf("application/json", "text/*")) { result ->
        if (result == null) return@rememberDocumentOpener
        runCatching {
            val bytes = result.getOrElse { throw BackupRejected("Não consegui ler o ficheiro.") }
            importBackup(context, bytes.decodeToString())
        }.onSuccess { file ->
            failed = false
            val nas = com.myself.app.settings.SettingsRepository(context).get()
            note = importSummary(file, needsPassword = nas.username.isNotBlank() && nas.password.isBlank())
            com.myself.app.notify.ReminderScheduler.reschedule(context)
            onImported()
        }.onFailure {
            failed = true
            note = (it as? BackupRejected)?.message ?: "A cópia está danificada. Nada foi alterado."
        }
    }
    SettingsCard("Cópia", detail = "Exportar ou importar um ficheiro JSON", icon = Res.drawable.ic_layers) {
        Text("Um ficheiro JSON neste telemóvel. Contactos, tarefas, treinos, Mente, nutrição e perfil. Sem a palavra-passe do NAS.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { export.save("myself-backup.json") { exportBackup(context).encodeToByteArray() } },
                modifier = Modifier.weight(1f).height(48.dp),
            ) { Text("Exportar") }
            OutlinedButton(onClick = { confirmImport = true }, modifier = Modifier.weight(1f).height(48.dp)) { Text("Importar") }
        }
        note?.let { Text(it, color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    if (confirmImport) {
        DismissDialog(
            onDismiss = { confirmImport = false },
            title = "Importar cópia?",
            confirm = {
                Button(onClick = {
                    confirmImport = false
                    import.open()
                }) { Text("Escolher ficheiro") }
            },
            dismiss = { TextButton(onClick = { confirmImport = false }) { Text("Cancelar") } },
        ) {
            Text("Os treinos, a Mente, os contactos e o perfil deste telemóvel são substituídos pelos da cópia. Um ficheiro inválido não altera nada.")
        }
    }
}

private fun translateTime(label: String): String {
    val months = mapOf(
        "Jan" to "jan", "Feb" to "fev", "Mar" to "mar", "Apr" to "abr", "May" to "mai", "Jun" to "jun",
        "Jul" to "jul", "Aug" to "ago", "Sep" to "set", "Oct" to "out", "Nov" to "nov", "Dec" to "dez",
    )
    var text = label.replace("Today", "Hoje").replace("Yesterday", "Ontem")
    months.forEach { (en, pt) -> text = text.replace(" $en ", " $pt ") }
    return text
}
