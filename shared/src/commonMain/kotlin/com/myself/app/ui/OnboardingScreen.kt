package com.myself.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.myself.app.export.LisbonTime
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.PlatformBackHandler
import com.myself.app.platform.filesPath
import com.myself.app.platform.vibrate
import com.myself.app.resources.Res
import com.myself.app.resources.ic_arrow_back
import com.myself.app.settings.NasSettings
import com.myself.app.settings.ProfileStore
import com.myself.app.settings.SettingsRepository
import com.myself.app.settings.UserProfile
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.HeartStart
import com.myself.app.ui.theme.Lime
import com.myself.app.ui.theme.SurfaceHigh
import com.myself.app.ui.theme.SurfaceLow
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import com.myself.app.ui.theme.TextTertiary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource
import kotlin.math.floor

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

/**
 * The profile as onboarding saves it. A value that [profileProblem] would refuse is
 * left blank instead of being stored.
 */
internal fun onboardingProfile(
    name: String,
    sex: String,
    birth: String,
    height: String,
    weight: String,
    goal: String,
): UserProfile {
    val b = birth.trim()
    val h = height.trim().replace(',', '.')
    val w = weight.trim().replace(',', '.')
    return UserProfile(
        name.trim(), sex,
        b.takeIf { profileProblem(it, "", "") == null }.orEmpty(),
        h.takeIf { profileProblem("", it, "") == null }.orEmpty(),
        w.takeIf { profileProblem("", "", it) == null }.orEmpty(),
        goal.trim(),
        onboarded = true,
    )
}

private val AnswersSaver = listSaver<OnboardingAnswers, String>(
    save = { listOf(it.name, it.sex, it.birth, it.weightKg, it.heightCm, it.goal) },
    restore = { OnboardingAnswers(it[0], it[1], it[2], it[3], it[4], it[5]) },
)

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    OnboardingFlow(onDone)
}

/**
 * One question per screen: welcome, name, sex, birth date, weight, height, goal, NAS.
 * "Continuar" keeps the answer, "Saltar" leaves that question blank, the arrow and the
 * system back go one screen back. Only the NAS screen saves, then [onDone] runs.
 */
@Composable
internal fun OnboardingFlow(
    onDone: () -> Unit,
    start: OnboardingStep = OnboardingStep.Welcome,
    today: LocalDate = LisbonTime.today(),
) {
    val context = LocalPlatformContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var stepIndex by rememberSaveable { mutableIntStateOf(start.ordinal) }
    val step = OnboardingStep.entries[stepIndex]
    var answers by rememberSaveable(stateSaver = AnswersSaver) { mutableStateOf(OnboardingAnswers()) }

    // Where each input stands; "Continuar" copies it into the answers. A profile left
    // from before (an older version, a restored copy) only sets where the inputs start.
    val earlier = remember { runCatching { ProfileStore(context.filesPath).read() }.getOrDefault(UserProfile()) }
    var nameDraft by rememberSaveable { mutableStateOf(earlier.name.trim()) }
    var birthDraft by rememberSaveable { mutableStateOf(birthStart(earlier.birthDate, today).toString()) }
    var weightDraft by rememberSaveable { mutableFloatStateOf(weightStart(earlier.weightKg)) }
    var heightDraft by rememberSaveable { mutableIntStateOf(heightStart(earlier.heightCm)) }
    var goalPick by rememberSaveable { mutableStateOf(goalChoice(earlier.goal)) }
    var goalOther by rememberSaveable { mutableStateOf(if (goalChoice(earlier.goal) == GOAL_OTHER) earlier.goal.trim() else "") }

    var nasUrl by rememberSaveable { mutableStateOf("") }
    var nasUser by rememberSaveable { mutableStateOf("") }
    var nasPassword by rememberSaveable { mutableStateOf("") }
    var base by rememberSaveable { mutableStateOf(NasSettings.DEFAULT_BASE_FOLDER) }
    var device by rememberSaveable { mutableStateOf(NasSettings.DEFAULT_DEVICE_NAME) }
    var note by rememberSaveable { mutableStateOf<String?>(null) }

    val tick: () -> Unit = { runCatching { context.vibrate(5) } }

    fun goTo(target: OnboardingStep) {
        focus.clearFocus()
        note = null
        stepIndex = target.ordinal
    }

    fun next() {
        if (step != OnboardingStep.Nas) goTo(OnboardingStep.entries[step.ordinal + 1])
    }

    fun back() {
        if (step != OnboardingStep.Welcome) goTo(OnboardingStep.entries[step.ordinal - 1])
    }

    PlatformBackHandler(enabled = step != OnboardingStep.Welcome) { back() }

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
        ProfileStore(context.filesPath).write(answers.toProfile())
        onDone()
    }

    fun proceed() {
        when (step) {
            OnboardingStep.Welcome -> next()
            // An empty name is the same as skipping it.
            OnboardingStep.Name -> { answers = answers.copy(name = nameDraft.trim()); next() }
            OnboardingStep.Sex -> next()
            OnboardingStep.Birth -> { answers = answers.copy(birth = birthDraft); next() }
            OnboardingStep.Weight -> { answers = answers.copy(weightKg = weightStored(weightDraft)); next() }
            OnboardingStep.Height -> { answers = answers.copy(heightCm = heightDraft.toString()); next() }
            OnboardingStep.Goal -> { answers = answers.copy(goal = goalValue(goalPick, goalOther)); next() }
            OnboardingStep.Nas -> finish(withNas = nasUrl.isNotBlank() && nasUser.isNotBlank() && nasPassword.isNotBlank())
        }
    }

    fun skip() {
        answers = answers.skip(step)
        next()
    }

    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        TopBar(step, onBack = ::back, onSkip = ::skip)
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                val sign = if (forward) 1 else -1
                (
                    slideInHorizontally(tween(340, easing = FastOutSlowInEasing)) { width -> sign * width / 3 } +
                        fadeIn(tween(240, delayMillis = 60))
                    ) togetherWith (
                    slideOutHorizontally(tween(340, easing = FastOutSlowInEasing)) { width -> -sign * width / 3 } +
                        fadeOut(tween(160))
                    ) using SizeTransform(clip = false)
            },
            label = "onboarding",
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { current ->
            when (current) {
                OnboardingStep.Welcome -> WelcomePage()
                OnboardingStep.Name -> NamePage(nameDraft, { nameDraft = it }, onDone = ::proceed)
                OnboardingStep.Sex -> SexPage(
                    sex = answers.sex,
                    greetName = answers.name,
                    onPick = { picked ->
                        answers = answers.copy(sex = picked)
                        // Let the circle fill before the next question slides in.
                        scope.launch {
                            delay(320)
                            if (OnboardingStep.entries[stepIndex] == OnboardingStep.Sex) goTo(OnboardingStep.Birth)
                        }
                    },
                    onPreferNot = {
                        answers = answers.copy(sex = "")
                        goTo(OnboardingStep.Birth)
                    },
                )
                OnboardingStep.Birth -> BirthPage(
                    date = LocalDate.parse(birthDraft),
                    today = today,
                    onDate = { birthDraft = it.toString() },
                    onTick = tick,
                )
                OnboardingStep.Weight -> WeightPage(weightDraft) { kg ->
                    // A light tick each time a whole kilo passes the needle.
                    if (floor(kg) != floor(weightDraft)) tick()
                    weightDraft = kg
                }
                OnboardingStep.Height -> HeightPage(heightDraft, { heightDraft = it }, onTick = tick)
                OnboardingStep.Goal -> GoalPage(
                    choice = goalPick,
                    other = goalOther,
                    onChoice = { goalPick = it },
                    onOther = { goalOther = it },
                    onDone = { if (goalValue(goalPick, goalOther).isNotEmpty()) proceed() },
                )
                OnboardingStep.Nas -> NasPage(
                    nasUrl, { nasUrl = it; note = null },
                    nasUser, { nasUser = it },
                    nasPassword, { nasPassword = it },
                    base, { base = it; note = null },
                    device, { device = it },
                )
            }
        }
        val nasFilled = nasUrl.isNotBlank() && nasUser.isNotBlank() && nasPassword.isNotBlank()
        Column(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            note?.let {
                Text(
                    it,
                    color = HeartStart,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                )
            }
            val enabled = when (step) {
                OnboardingStep.Sex -> answers.sex.isNotEmpty()
                OnboardingStep.Goal -> goalValue(goalPick, goalOther).isNotEmpty()
                else -> true
            }
            GlowButton(onClick = ::proceed, enabled = enabled, modifier = Modifier.fillMaxWidth().height(58.dp)) {
                Text(
                    when {
                        step == OnboardingStep.Welcome -> "Vamos começar"
                        step != OnboardingStep.Nas -> "Continuar"
                        nasFilled -> "Ligar e começar"
                        else -> "Começar"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (step == OnboardingStep.Nas) {
                Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 4.dp), contentAlignment = Alignment.Center) {
                    if (nasFilled) {
                        TextButton(onClick = { note = null; finish(withNas = false) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Agora não", color = TextSecondary)
                        }
                    } else {
                        Text("Podes ligar o NAS depois em Definições.", color = TextTertiary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/** Back arrow, a thin progress bar and "Saltar". Nothing on the welcome screen. */
@Composable
private fun TopBar(step: OnboardingStep, onBack: () -> Unit, onSkip: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.width(76.dp), contentAlignment = Alignment.CenterStart) {
            Fading(step != OnboardingStep.Welcome) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(SurfaceLow), contentAlignment = Alignment.Center) {
                        Icon(painterResource(Res.drawable.ic_arrow_back), contentDescription = "Voltar", tint = TextPrimary, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Fading(step != OnboardingStep.Welcome) {
                StepProgress(step)
            }
        }
        Box(Modifier.width(76.dp), contentAlignment = Alignment.CenterEnd) {
            Fading(step.skippable) {
                TextButton(onClick = onSkip, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Saltar", color = TextSecondary, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun Fading(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(visible, enter = fadeIn(tween(200)), exit = fadeOut(tween(150))) { content() }
}

@Composable
private fun StepProgress(step: OnboardingStep) {
    val total = OnboardingStep.counted
    val shown by animateFloatAsState(step.ordinal / total.toFloat(), tween(380, easing = FastOutSlowInEasing), label = "progress")
    Box(
        Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .background(SurfaceHigh)
            .semantics { contentDescription = "Passo ${step.ordinal} de $total" },
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(shown.coerceIn(0f, 1f))
                .clip(CircleShape)
                .background(Lime),
        )
    }
}
