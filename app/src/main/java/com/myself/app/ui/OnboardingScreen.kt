package com.myself.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.settings.NasSettings
import com.myself.app.settings.ProfileStore
import com.myself.app.settings.SettingsRepository
import com.myself.app.settings.UserProfile
import com.myself.app.treino.TennisPrefs
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.TextPrimary
import java.time.DayOfWeek

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf("") }
    var sex by rememberSaveable { mutableStateOf("") }
    var birth by rememberSaveable { mutableStateOf("") }
    var height by rememberSaveable { mutableStateOf("") }
    var weight by rememberSaveable { mutableStateOf("") }
    var goal by rememberSaveable { mutableStateOf("") }
    var tennis by rememberSaveable { mutableStateOf(setOf<Int>()) }
    var nasUrl by rememberSaveable { mutableStateOf("") }
    var nasUser by rememberSaveable { mutableStateOf("") }
    var nasPassword by rememberSaveable { mutableStateOf("") }
    var base by rememberSaveable { mutableStateOf(NasSettings.DEFAULT_BASE_FOLDER) }
    var device by rememberSaveable { mutableStateOf(NasSettings.DEFAULT_DEVICE_NAME) }
    var note by rememberSaveable { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Myself", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
        Text("Os teus dados ficam neste telemóvel até os pores no NAS.", color = Muted)
        OutlinedTextField(name, { name = it }, label = { Text("Nome") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("" to "—", "M" to "M", "F" to "F").forEach { (id, label) ->
                FilterChip(selected = sex == id, onClick = { sex = id }, label = { Text(label) })
            }
        }
        OutlinedTextField(birth, { birth = it }, label = { Text("Data de nascimento") }, placeholder = { Text("1990-01-01") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(height, { height = it }, label = { Text("Altura (cm)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(weight, { weight = it }, label = { Text("Peso (kg)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(goal, { goal = it }, label = { Text("Objetivo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Dias de ténis", color = TextPrimary, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DayOfWeek.entries.forEach { day ->
                val on = day.value in tennis
                FilterChip(
                    selected = on,
                    onClick = { tennis = if (on) tennis - day.value else tennis + day.value },
                    label = { Text(day.name.take(3)) },
                )
            }
        }
        OutlinedTextField(nasUrl, { nasUrl = it }, label = { Text("Endereço do NAS") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(nasUser, { nasUser = it }, label = { Text("Utilizador DSM") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(nasPassword, { nasPassword = it }, label = { Text("Palavra-passe DSM") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(base, { base = it }, label = { Text("Pasta base") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(device, { device = it }, label = { Text("Nome do dispositivo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        note?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        GlowButton(
            onClick = {
                val folder = base.trim().ifBlank { NasSettings.DEFAULT_BASE_FOLDER }
                if (!folder.startsWith("/")) {
                    note = "A pasta base tem de começar por /."
                    return@GlowButton
                }
                ProfileStore(context.filesDir).write(
                    UserProfile(name.trim(), sex, birth.trim(), height.trim(), weight.trim(), goal.trim(), onboarded = true),
                )
                TennisPrefs.save(context, tennis.map { DayOfWeek.of(it) }.toSet())
                if (nasUrl.isNotBlank() && nasUser.isNotBlank() && nasPassword.isNotBlank()) {
                    val normalized = runCatching { normalizeNasBaseUrl(nasUrl.trim()) }.getOrElse {
                        note = it.message
                        return@GlowButton
                    }
                    val error = runCatching {
                        val current = SettingsRepository(context).get()
                        SettingsRepository(context).save(
                            current.copy(
                                baseUrl = normalized,
                                username = nasUser.trim(),
                                password = nasPassword,
                                baseFolder = folder,
                                deviceName = device.ifBlank { NasSettings.DEFAULT_DEVICE_NAME },
                                destinationFolder = folder,
                            ),
                        )
                    }.exceptionOrNull()?.message
                    if (error != null) {
                        note = error
                        return@GlowButton
                    }
                } else {
                    val current = SettingsRepository(context).get()
                    SettingsRepository(context).save(
                        current.copy(
                            baseFolder = folder,
                            deviceName = device.ifBlank { NasSettings.DEFAULT_DEVICE_NAME },
                            destinationFolder = folder,
                        ),
                    )
                }
                onDone()
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) { Text("Continuar") }
    }
}
