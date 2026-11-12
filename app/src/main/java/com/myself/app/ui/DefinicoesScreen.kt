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
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.myself.app.settings.ProfileStore
import com.myself.app.settings.UserProfile
import com.myself.app.settings.exportBackup
import com.myself.app.settings.importBackup
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.DismissDialog
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.myself.app.store.SyncLogStatus
import com.myself.app.store.presentSyncLog
import com.myself.app.treino.mensagemSimples
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DefinicoesScreen(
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
    val rows = presentSyncLog(state.log, LocalDate.now())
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
        ProfileCard()
        BackupCard()
        NotificationSettings()
        SettingsCard("Health Connect") {
            Text(state.healthStatus)
            Text("${state.grantedCount} de ${state.requiredCount} permissões")
            if (!state.healthAvailable) {
                Button(onClick = onInstall, modifier = Modifier.fillMaxWidth()) {
                    Text(if (state.healthNeedsUpdate) "Atualizar o Health Connect" else "Instalar o Health Connect")
                }
            } else {
                Button(onClick = onGrant, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Rever permissões") }
                OutlinedButton(onClick = onHealthSettings, modifier = Modifier.fillMaxWidth()) { Text("Abrir o Health Connect") }
                if (!state.historyGranted || !state.historyFeatureAvailable) {
                    Text(historyAccessMessage(state.historyFeatureAvailable), color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = onAllowPast, modifier = Modifier.fillMaxWidth()) { Text("Permitir dados antigos") }
                }
            }
        }
        SettingsCard("NAS") {
        Text(
            "A palavra-passe fica no cofre do Android. Se a conta tiver código de uso único, pedimos uma vez e o telemóvel fica autorizado.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(baseUrl, { baseUrl = it }, label = { Text("Endereço") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        OutlinedTextField(username, { username = it }, label = { Text("Nome") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            password,
            { password = it },
            label = { Text("Palavra-passe") },
            supportingText = { Text(if (state.hasPassword) "Em branco mantém a que já está guardada." else "Fica cifrada neste telemóvel.") },
            singleLine = true,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Mostrar palavra-passe")
            Switch(showPassword, { showPassword = it })
        }
        OutlinedTextField(folder, { folder = it }, label = { Text("Pasta base") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(deviceName, { deviceName = it }, label = { Text("Nome do dispositivo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Confiar no certificado deste NAS", modifier = Modifier.weight(1f))
            Switch(trust, { trust = it })
        }
        note?.let { Text(mensagemSimples(it), color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                val error = onSave(baseUrl, username, password, folder, trust, deviceName)
                note = error?.let { mensagemSimples(it) }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("Guardar") }
        OutlinedButton(onClick = onTest, modifier = Modifier.fillMaxWidth()) { Text("Testar ligação") }
        if (state.otpNeeded) {
            OutlinedButton(onClick = onOtp, modifier = Modifier.fillMaxWidth()) { Text("Introduzir código") }
        }
        Text(
            if (state.deviceTrusted) "Este telemóvel já está autorizado no NAS." else "Ainda sem autorização guardada.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        }
        SettingsCard("Sincronizar") {
        Button(onClick = onSync, enabled = !state.syncRunning, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text(if (state.syncRunning) "Em curso" else "Sincronizar agora")
        }
        Text("Dias para trás. Os dias sem dados não são enviados.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7, 30, 90, 365).forEach { days ->
                FilterChip(selected = false, onClick = { onBackfill(days) }, enabled = !state.syncRunning, label = { Text("$days") })
            }
            FilterChip(selected = false, onClick = onAllHistory, enabled = !state.syncRunning, label = { Text("Tudo") })
        }
        if (state.history.running || state.history.paused || state.history.finished) {
            Text(
                buildString {
                    if (state.history.running) append("Histórico em curso. ")
                    append("${state.history.done} de ${state.history.total}. ${state.history.uploaded} ficheiros.")
                },
            )
        }
            if (!state.batteryUnrestricted) {
                OutlinedButton(onClick = onBattery, modifier = Modifier.fillMaxWidth()) { Text("Permitir em segundo plano") }
            }
        }
        SectionTitle("Sincronizações recentes")
        if (rows.isEmpty()) {
            Text("Ainda não há tentativas.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            TextButton(onClick = { confirmClear = true }) { Text("Limpar lista") }
        }
        rows.forEach { row ->
            var open by rememberSaveable(row.key) { mutableStateOf(false) }
            Card(
                onClick = { if (row.detail != null) open = !open },
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(traduzHora(row.timeLabel) + if (row.count > 1) "  ×${row.count}" else "")
                    Text("${estado(row.status)} · ${origem(row.trigger)}", style = MaterialTheme.typography.labelLarge)
                    Text(mensagemSimples(row.summary))
                    if (open && row.detail != null) {
                        Text("Detalhe técnico", style = MaterialTheme.typography.labelLarge)
                        Text(row.detail, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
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
private fun SettingsCard(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(title)
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

private fun estado(status: SyncLogStatus) = when (status) {
    SyncLogStatus.SUCCESS -> "Feito"
    SyncLogStatus.FAILED -> "Falhou"
    SyncLogStatus.PARTIAL -> "Parcial"
}

private fun origem(trigger: String) = when (trigger) {
    "Manual" -> "Manual"
    "Scheduled" -> "Agendado"
    "Backfill" -> "Histórico"
    else -> trigger
}

@Composable
private fun ProfileCard() {
    val context = LocalContext.current
    val saved = ProfileStore(context.filesDir).read()
    var name by rememberSaveable { mutableStateOf(saved.name) }
    var sex by rememberSaveable { mutableStateOf(saved.sex) }
    var birth by rememberSaveable { mutableStateOf(saved.birthDate) }
    var height by rememberSaveable { mutableStateOf(saved.heightCm) }
    var weight by rememberSaveable { mutableStateOf(saved.weightKg) }
    var goal by rememberSaveable { mutableStateOf(saved.goal) }
    SettingsCard("Perfil") {
        OutlinedTextField(name, { name = it }, label = { Text("Nome") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(sex, { sex = it }, label = { Text("Sexo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(birth, { birth = it }, label = { Text("Data de nascimento") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(height, { height = it }, label = { Text("Altura (cm)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(weight, { weight = it }, label = { Text("Peso (kg)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(goal, { goal = it }, label = { Text("Objetivo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = {
                ProfileStore(context.filesDir).write(UserProfile(name, sex, birth, height, weight, goal, onboarded = true))
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Guardar perfil") }
    }
}

@Composable
private fun BackupCard() {
    val context = LocalContext.current
    var note by rememberSaveable { mutableStateOf<String?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(exportBackup(context).toByteArray()) }
        }.onSuccess { note = "Cópia guardada. Não inclui a palavra-passe do NAS." }
            .onFailure { note = it.message }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: return@runCatching
            importBackup(context, text)
        }.onSuccess { note = "Cópia importada. Volta a escrever a palavra-passe do NAS." }
            .onFailure { note = it.message }
    }
    SettingsCard("Cópia") {
        Text("Um ficheiro JSON neste telemóvel. Contactos, treinos, Mente e perfil. Sem a palavra-passe do NAS.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = { export.launch("myself-backup.json") }, modifier = Modifier.fillMaxWidth()) { Text("Exportar") }
        OutlinedButton(onClick = { import.launch(arrayOf("application/json", "text/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Importar") }
        note?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

private fun traduzHora(label: String): String {
    val months = mapOf(
        "Jan" to "jan", "Feb" to "fev", "Mar" to "mar", "Apr" to "abr", "May" to "mai", "Jun" to "jun",
        "Jul" to "jul", "Aug" to "ago", "Sep" to "set", "Oct" to "out", "Nov" to "nov", "Dec" to "dez",
    )
    var text = label.replace("Today", "Hoje").replace("Yesterday", "Ontem")
    months.forEach { (en, pt) -> text = text.replace(" $en ", " $pt ") }
    return text
}
