package com.myself.app.modules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.nas.simpleMessage
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.appContext
import com.myself.app.platform.isIos
import com.myself.app.settings.NasSettings
import com.myself.app.settings.SettingsRepository
import com.myself.app.settings.moduleNasSettings
import com.myself.app.settings.nasSettings
import com.myself.app.sync.NasSignIn
import com.myself.app.sync.signInToNas
import com.myself.app.ui.NasKeyboards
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
 * [module]'s own NAS, at the top of its NAS group: what it is connected to and a way to change
 * it, or the form while it has none. The form takes the address, user, password, base folder (its
 * folders go below it), device name and the certificate toggle; "Same as …" fills it from
 * another module's NAS. Below it, "Test connection", the box for a one-time code when DSM asks
 * for one, and whether the phone is trusted on that account.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NasConnection(module: AppModule, settings: NasSettings) {
    val context = LocalPlatformContext.current
    val notes by ModuleSignIns.notes.collectAsState()
    val note = notes[module.id]
    var open by rememberSaveable(module.id) { mutableStateOf(false) }
    val formOpen = open || !settings.isComplete
    Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (settings.isComplete) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${settings.username} · ${hostOf(settings.baseUrl)}", color = TextPrimary, modifier = Modifier.testTag("nas-account"))
                    Text("Base folder ${settings.baseFolderPath()}", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { open = !open }, modifier = Modifier.height(48.dp)) { Text(if (open) "Close" else "Change") }
            }
        } else {
            Text(
                "No NAS for ${module.title}: it stays only on this phone. Set one up to keep a copy there.",
                color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (formOpen) {
            NasForm(module, settings, onSaved = {
                open = false
                // A NAS that was just set up (or changed) is tried at once.
                ModuleSignIns.signIn(context.appContext, module, code = null)
            })
        }
        if (settings.isComplete) {
            if (settings.otpNeeded || note?.askCode == true) {
                CodeEntry(module, note?.text?.takeIf { note.askCode })
            } else {
                note?.let { Text(it.text, color = if (it.error) MaterialTheme.colorScheme.error else TextSecondary, style = MaterialTheme.typography.bodySmall) }
            }
            OutlinedButton(
                onClick = { ModuleSignIns.signIn(context.appContext, module, code = null) },
                enabled = note?.text != ModuleSignIns.SIGNING_IN,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(if (note?.text == ModuleSignIns.SIGNING_IN) ModuleSignIns.SIGNING_IN else "Test connection") }
            Text(
                if (settings.deviceId.isNullOrBlank()) "Not trusted on this NAS yet." else "This phone is trusted on this NAS.",
                color = TextSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NasForm(module: AppModule, settings: NasSettings, onSaved: () -> Unit) {
    val context = LocalPlatformContext.current
    var baseUrl by rememberSaveable(module.id) { mutableStateOf(settings.baseUrl) }
    var username by rememberSaveable(module.id) { mutableStateOf(settings.username) }
    var password by rememberSaveable(module.id) { mutableStateOf("") }
    var folder by rememberSaveable(module.id) { mutableStateOf(settings.baseFolder) }
    var deviceName by rememberSaveable(module.id) { mutableStateOf(settings.deviceName) }
    var trust by rememberSaveable(module.id) { mutableStateOf(settings.trustSelfSigned) }
    var showPassword by rememberSaveable(module.id) { mutableStateOf(false) }
    var error by rememberSaveable(module.id) { mutableStateOf<String?>(null) }
    // Another module's NAS to start from: the ones set up, other than what is typed here.
    // (None when a test gives the NAS: there is no password store to read the others from.)
    val given = LocalNasSettings.current
    val tick by SettingsRepository.changes.collectAsState()
    val others = remember(module.id, tick, given) {
        if (given != null) return@remember emptyList()
        runCatching {
            context.moduleNasSettings()
                .filter { (id, other) -> id != module.id && other.isComplete }
                .mapNotNull { (id, other) -> Modules.all.firstOrNull { it.id == id }?.let { it to other } }
        }.getOrDefault(emptyList())
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val copies = others.filter { (_, other) ->
            other.baseUrl != baseUrl || other.username != username || other.baseFolder != folder
        }
        if (copies.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                copies.forEach { (other, nas) ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            baseUrl = nas.baseUrl
                            username = nas.username
                            password = nas.password
                            folder = nas.baseFolder
                            deviceName = nas.deviceName
                            trust = nas.trustSelfSigned
                        },
                        label = { Text("Same as ${other.title}") },
                    )
                }
            }
        }
        Text(
            "The password is kept in the ${if (isIos) "iPhone keychain" else "Android keystore"}. " +
                "If the account uses one-time codes, we ask once and the phone is then trusted for every module on it.",
            color = TextSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
        OutlinedTextField(baseUrl, { baseUrl = it }, label = { Text("Address") }, placeholder = { Text("https://nas.example.com:5001") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = NasKeyboards.address())
        OutlinedTextField(username, { username = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = NasKeyboards.user())
        OutlinedTextField(
            password,
            { password = it },
            label = { Text("Password") },
            supportingText = { Text(if (settings.password.isNotEmpty()) "Leave blank to keep the saved one." else "It's stored encrypted on this phone.") },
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
        OutlinedTextField(
            folder,
            { folder = it },
            label = { Text("Base folder") },
            supportingText = { module.nas?.folder?.let { Text("${module.title} uses ${folder.trim().trimEnd('/')}/$it") } },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = NasKeyboards.folder(),
        )
        OutlinedTextField(deviceName, { deviceName = it }, label = { Text("Device name") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = NasKeyboards.device())
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Trust this NAS's certificate", color = TextPrimary, modifier = Modifier.weight(1f))
            Switch(trust, { trust = it }, modifier = Modifier.semantics { contentDescription = "Trust this NAS's certificate" })
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                error = saveModuleNas(context, module.id, baseUrl, username, password, folder, trust, deviceName)
                if (error == null) {
                    password = ""
                    onSaved()
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) { Text("Save") }
    }
}

/** The box for DSM's one-time code, with what DSM said above it. */
@Composable
private fun CodeEntry(module: AppModule, message: String?) {
    val context = LocalPlatformContext.current
    var code by rememberSaveable(module.id) { mutableStateOf("") }
    Text(
        message ?: "The NAS asks for the code from your authenticator app. Myself then remembers this phone.",
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
    )
    OutlinedTextField(
        value = code,
        onValueChange = { code = it.filter { ch -> !ch.isWhitespace() }.take(12) },
        label = { Text("Code") },
        singleLine = true,
        keyboardOptions = NasKeyboards.code(),
        modifier = Modifier.fillMaxWidth(),
    )
    Button(
        onClick = {
            ModuleSignIns.signIn(context.appContext, module, code)
            code = ""
        },
        enabled = code.length >= 6,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) { Text("Sign in with the code") }
}

/** "nas.example.com:5001" from the address, for the line that says what the module is on. */
private fun hostOf(baseUrl: String): String = baseUrl.trim().substringAfter("://").trimEnd('/')

/**
 * Saves [moduleId]'s NAS as typed. Null when it was saved; otherwise what is wrong, in plain
 * words. A blank password keeps the saved one. A NAS that changed takes the module's old
 * connection problem with it.
 */
fun saveModuleNas(
    context: PlatformContext,
    moduleId: String,
    baseUrl: String,
    username: String,
    password: String,
    folder: String,
    trustSelfSigned: Boolean,
    deviceName: String = NasSettings.DEFAULT_DEVICE_NAME,
): String? {
    val repository = context.nasSettings(moduleId)
    val existing = repository.get()
    val resolvedPassword = password.ifBlank { existing.password }
    val normalized = try {
        normalizeNasBaseUrl(baseUrl.trim())
    } catch (e: IllegalArgumentException) {
        return simpleMessage(e.message)
    }
    val folderTrimmed = folder.trim()
    if (!folderTrimmed.startsWith("/")) return "The folder must start with /."
    if (username.trim().isBlank() || resolvedPassword.isBlank()) return "Username and password are missing."
    repository.save(
        existing.copy(
            baseUrl = normalized,
            username = username.trim(),
            password = resolvedPassword,
            destinationFolder = folderTrimmed,
            trustSelfSigned = trustSelfSigned,
            baseFolder = folderTrimmed,
            deviceName = deviceName.trim().ifBlank { NasSettings.DEFAULT_DEVICE_NAME },
        ),
    )
    context.nasProblems().setConnection(moduleId, null)
    return null
}

/**
 * Each module's "Test connection" and one-time code, run in the app's scope so leaving its
 * settings does not stop them, and what each last said (by module id).
 */
internal object ModuleSignIns {
    const val SIGNING_IN = "Signing in…"

    /** What a sign-in said; [askCode] when DSM wants a one-time code. */
    data class Note(val text: String, val error: Boolean = false, val askCode: Boolean = false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _notes = MutableStateFlow<Map<String, Note>>(emptyMap())
    val notes: StateFlow<Map<String, Note>> = _notes.asStateFlow()

    fun signIn(context: PlatformContext, module: AppModule, code: String?) {
        if (_notes.value[module.id]?.text == SIGNING_IN) return
        _notes.update { it + (module.id to Note(SIGNING_IN)) }
        scope.launch {
            val note = try {
                when (val result = signInToNas(context, module.id, code)) {
                    is NasSignIn.Success -> Note(simpleMessage(result.message))
                    is NasSignIn.OtpRequired -> Note(simpleMessage(result.message), error = true, askCode = true)
                    is NasSignIn.Failed -> Note(simpleMessage(result.message), error = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Note(simpleMessage(e.message), error = true)
            }
            _notes.update { it + (module.id to note) }
        }
    }
}
