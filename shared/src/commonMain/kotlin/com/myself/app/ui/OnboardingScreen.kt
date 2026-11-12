package com.myself.app.ui

import com.myself.app.platform.PlatformBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.dayOfWeekOf
import com.myself.app.platform.filesPath
import com.myself.app.platform.value
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.settings.NasSettings
import com.myself.app.settings.ProfileStore
import com.myself.app.settings.SettingsRepository
import com.myself.app.settings.UserProfile
import com.myself.app.treino.TennisPrefs
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.HeartStart
import com.myself.app.ui.theme.Lime
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.SegmentedTabs
import com.myself.app.ui.theme.SurfaceHigh
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import com.myself.app.ui.theme.DateField
import com.myself.app.export.LisbonTime
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

private val STEP_TITLES = listOf("Sobre ti", "Ténis", "NAS")
private val DAY_LABELS = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")

/** Returns the first problem with the profile fields, or null when they can be saved. */
internal fun profileProblem(birth: String, height: String, weight: String): String? {
    val b = birth.trim()
    if (b.isNotEmpty() && runCatching { LocalDate.parse(b) }.isFailure) return "Escolhe a data de nascimento no calendário."
    val h = height.trim().replace(',', '.')
    if (h.isNotEmpty() && h.toDoubleOrNull()?.let { it in 100.0..250.0 } != true) return "A altura vai de 100 a 250 cm."
    val w = weight.trim().replace(',', '.')
    if (w.isNotEmpty() && w.toDoubleOrNull()?.let { it in 30.0..300.0 } != true) return "O peso vai de 30 a 300 kg."
    return null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val context = LocalPlatformContext.current
    var step by rememberSaveable { mutableIntStateOf(0) }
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
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var base by rememberSaveable { mutableStateOf(NasSettings.DEFAULT_BASE_FOLDER) }
    var device by rememberSaveable { mutableStateOf(NasSettings.DEFAULT_DEVICE_NAME) }
    var note by rememberSaveable { mutableStateOf<String?>(null) }

    PlatformBackHandler(enabled = step > 0) {
        note = null
        step -= 1
    }

    fun finish(withNas: Boolean) {
        val folder = base.trim().ifBlank { NasSettings.DEFAULT_BASE_FOLDER }
        if (withNas && !folder.startsWith("/")) {
            note = "A pasta base tem de começar por /."
            return
        }
        val normalized = if (withNas) {
            runCatching { normalizeNasBaseUrl(nasUrl.trim()) }.getOrElse {
                note = if (it.message.orEmpty().contains("http")) {
                    "O endereço do NAS tem de começar por http:// ou https://."
                } else {
                    "O endereço do NAS não é válido."
                }
                return
            }
        } else {
            null
        }
        val error = runCatching {
            val repo = SettingsRepository(context)
            val current = repo.get()
            repo.save(
                if (normalized != null) {
                    current.copy(
                        baseUrl = normalized,
                        username = nasUser.trim(),
                        password = nasPassword,
                        baseFolder = folder,
                        deviceName = device.ifBlank { NasSettings.DEFAULT_DEVICE_NAME },
                        destinationFolder = folder,
                    )
                } else {
                    current
                },
            )
        }.exceptionOrNull()
        if (error != null && normalized != null) {
            note = "Não foi possível guardar o NAS. Tenta outra vez."
            return
        }
        ProfileStore(context.filesPath).write(
            UserProfile(
                name.trim(), sex, birth.trim(),
                height.trim().replace(',', '.'), weight.trim().replace(',', '.'), goal.trim(),
                onboarded = true,
            ),
        )
        TennisPrefs.save(context, tennis.map { dayOfWeekOf(it) }.toSet())
        onDone()
    }

    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Myself", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
        StepDots(step)
        AnimatedContent(targetState = step, label = "onboarding") { current ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(STEP_TITLES[current], style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                when (current) {
                    0 -> {
                        Text("Usado para metas de proteína, calorias e cargas.", color = TextSecondary)
                        OutlinedTextField(name, { name = it }, label = { Text("Nome") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        SegmentedTabs(
                            items = listOf("Prefiro não dizer", "M", "F"),
                            selected = listOf("", "M", "F").indexOf(sex).coerceAtLeast(0),
                            onSelect = { sex = listOf("", "M", "F")[it] },
                        )
                        DateField(
                            birth, { birth = it; note = null }, "Data de nascimento", Modifier.fillMaxWidth(),
                            shownMonth = LocalDate(1990, 1, 1), latest = LisbonTime.today(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                height, { height = it; note = null }, label = { Text("Altura (cm)") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                weight, { weight = it; note = null }, label = { Text("Peso (kg)") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f),
                            )
                        }
                        OutlinedTextField(goal, { goal = it }, label = { Text("Objetivo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    1 -> {
                        Text("Nos dias de ténis o treino e a Mente ficam mais leves.", color = TextSecondary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DayOfWeek.entries.forEach { day ->
                                val on = day.value in tennis
                                DayPill(DAY_LABELS[day.value - 1], on) {
                                    tennis = if (on) tennis - day.value else tennis + day.value
                                }
                            }
                        }
                        Text(
                            if (tennis.isEmpty()) "Sem ténis. Podes mudar depois em Treino." else "${tennis.size} dia(s) por semana.",
                            color = Muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    else -> {
                        Text("Opcional. Sem NAS, tudo fica só neste telemóvel.", color = TextSecondary)
                        OutlinedTextField(nasUrl, { nasUrl = it; note = null }, label = { Text("Endereço do NAS") }, placeholder = { Text("https://nas.example.com:5001") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(nasUser, { nasUser = it }, label = { Text("Utilizador DSM") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(
                            nasPassword, { nasPassword = it },
                            label = { Text("Palavra-passe DSM") },
                            singleLine = true,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                TextButton(onClick = { showPassword = !showPassword }) { Text(if (showPassword) "Ocultar" else "Mostrar") }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(base, { base = it; note = null }, label = { Text("Pasta base") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(device, { device = it }, label = { Text("Nome do dispositivo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        note?.let { Text(it, color = HeartStart, style = MaterialTheme.typography.bodyMedium) }
        Spacer(Modifier.height(4.dp))
        val nasFilled = nasUrl.isNotBlank() && nasUser.isNotBlank() && nasPassword.isNotBlank()
        GlowButton(
            onClick = {
                when (step) {
                    0 -> {
                        note = profileProblem(birth, height, weight)
                        if (note == null) step = 1
                    }
                    1 -> step = 2
                    else -> finish(withNas = nasFilled)
                }
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) { Text(if (step < 2) "Continuar" else if (nasFilled) "Ligar e começar" else "Começar") }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (step > 0) {
                TextButton(onClick = { note = null; step -= 1 }, modifier = Modifier.height(48.dp)) { Text("Voltar") }
            } else {
                Spacer(Modifier.width(1.dp))
            }
            if (step == 2 && !nasFilled) {
                Text("Podes ligar o NAS depois em Definições.", color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.CenterVertically))
            }
        }
    }
}

@Composable
private fun StepDots(step: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.semantics { contentDescription = "Passo ${step + 1} de ${STEP_TITLES.size}" },
    ) {
        STEP_TITLES.indices.forEach { i ->
            Box(
                Modifier
                    .height(6.dp)
                    .width(if (i == step) 28.dp else 12.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (i <= step) Lime else SurfaceHigh),
            )
        }
    }
}

@Composable
private fun DayPill(label: String, on: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = if (on) Lime else SurfaceHigh,
        modifier = Modifier.size(width = 64.dp, height = 48.dp).semantics {
            contentDescription = (if (on) "$label, ténis" else "$label, sem ténis")
        },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, color = if (on) com.myself.app.ui.theme.Ink else TextPrimary, style = MaterialTheme.typography.labelLarge)
        }
    }
}
