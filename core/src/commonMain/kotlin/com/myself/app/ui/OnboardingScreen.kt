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
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.myself.app.export.LisbonTime
import com.myself.app.modules.Modules
import com.myself.app.modules.moduleSwitches
import com.myself.app.notify.ReminderScheduler
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.PlatformBackHandler
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.vibrate
import com.myself.app.resources.Res
import com.myself.app.resources.ic_arrow_back
import com.myself.app.settings.NasSettings
import com.myself.app.settings.ProfileStore
import com.myself.app.settings.SettingsRepository
import com.myself.app.settings.UserProfile
import com.myself.app.sync.NasSignIn
import com.myself.app.sync.signInToNas
import com.myself.app.nas.simpleMessage
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.HeartStart
import com.myself.app.ui.theme.Lime
import com.myself.app.ui.theme.SurfaceHigh
import com.myself.app.ui.theme.SurfaceLow
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import com.myself.app.ui.theme.TextTertiary
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.floor

/** Returns the first problem with the profile fields, or null when they can be saved. */
internal fun profileProblem(birth: String, height: String, weight: String): String? {
    val b = birth.trim()
    if (b.isNotEmpty() && runCatching { LocalDate.parse(b) }.isFailure) return "Pick your date of birth on the calendar."
    val h = height.trim().replace(',', '.')
    if (h.isNotEmpty() && h.toDoubleOrNull()?.let { it in 100.0..250.0 } != true) return "Height must be 100 to 250 cm."
    val w = weight.trim().replace(',', '.')
    if (w.isNotEmpty() && w.toDoubleOrNull()?.let { it in 30.0..300.0 } != true) return "Weight must be 30 to 300 kg."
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

/** Where the NAS screen saves the settings and signs in. Tests pass a fake, so nothing reaches a real NAS. */
interface OnboardingNas {
    /** Saves what [change] makes of the NAS settings stored now. */
    fun save(change: (NasSettings) -> NasSettings)

    /** Logs in to DSM. With [code], the one-time code, DSM is asked to trust this phone from then on. */
    suspend fun signIn(code: String?): NasSignIn
}

/**
 * The phone's NAS: the one typed here goes to every module with a side on the NAS (each can change
 * its own later, in its settings), through the same [SettingsRepository] and [signInToNas] as
 * there. They are all on the same account, so one sign-in (and one code) is theirs.
 */
private class PhoneNas(private val context: PlatformContext) : OnboardingNas {
    private val modules get() = Modules.all.filter { it.nas != null }.map { it.id }

    override fun save(change: (NasSettings) -> NasSettings) {
        modules.forEach { id ->
            val repo = SettingsRepository(context, id)
            repo.save(change(repo.get()))
        }
    }

    override suspend fun signIn(code: String?): NasSignIn {
        val first = modules.firstOrNull() ?: return NasSignIn.Failed("No module keeps anything on the NAS.")
        return signInToNas(context, first, code)
    }
}

/** What the NAS screen shows: the form, the boxes for the one-time code, or the tick once DSM said yes. */
internal enum class NasStage { Form, Code, Connected }

/** How long "Connected to the NAS" stays before the app opens. */
private const val CONNECTED_PAUSE_MS = 1200L

/**
 * One question per screen: welcome, name, sex, birth date, weight, height, goal, modules, NAS.
 * "Continue" keeps the answer, "Skip" leaves that question blank, the arrow and the
 * system back go one screen back. The modules chosen are switched on and off as the person
 * leaves their screen ("Skip" keeps them all); when none of them keeps anything on the NAS,
 * the app opens from there. Otherwise the NAS screen saves; with a NAS it signs in right
 * away (asking for the one-time code when DSM wants one), then [onDone] runs.
 */
@Composable
fun OnboardingFlow(
    onDone: () -> Unit,
    start: OnboardingStep = OnboardingStep.Welcome,
    today: LocalDate = LisbonTime.today(),
    nas: OnboardingNas? = null,
) {
    val context = LocalPlatformContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val nasLink = nas ?: remember(context) { PhoneNas(context) }
    var stepIndex by rememberSaveable { mutableIntStateOf(start.ordinal) }
    val step = OnboardingStep.entries[stepIndex]
    var answers by rememberSaveable(stateSaver = AnswersSaver) { mutableStateOf(OnboardingAnswers()) }
    // The modules turned off on the Modules screen (as a list, so it survives a rotation).
    var modulesOff by rememberSaveable { mutableStateOf(context.moduleSwitches().off.value.sorted()) }
    val chosen = Modules.all.filter { it.id !in modulesOff }
    val needsNas = chosen.any { it.nas != null }

    // Where each input stands; "Continue" copies it into the answers. A profile left
    // from before (an older version, a restored copy) only sets where the inputs start.
    val earlier = remember { runCatching { ProfileStore(context.filesPath).read() }.getOrDefault(UserProfile()) }
    var nameDraft by rememberSaveable { mutableStateOf(earlier.name.trim()) }
    var birthDraft by rememberSaveable { mutableStateOf(birthStart(earlier.birthDate, today).toString()) }
    var weightDraft by rememberSaveable { mutableFloatStateOf(weightStart(earlier.weightKg)) }
    var heightDraft by rememberSaveable { mutableIntStateOf(heightStart(earlier.heightCm)) }
    var goalPick by rememberSaveable { mutableStateOf(goalChoice(earlier.goal)) }
    var goalOther by rememberSaveable { mutableStateOf(if (goalChoice(earlier.goal) == GOAL_OTHER) earlier.goal.trim() else "") }
    // Weight or height typed by hand: the text in the field, null while the ruler or the
    // wheel is in charge. [typedTried]: OK or "Continue" was pressed on a number that
    // cannot be used, so the range shows in red.
    var weightTyped by rememberSaveable { mutableStateOf<String?>(null) }
    var heightTyped by rememberSaveable { mutableStateOf<String?>(null) }
    var typedTried by rememberSaveable { mutableStateOf(false) }

    var nasUrl by rememberSaveable { mutableStateOf("") }
    var nasUser by rememberSaveable { mutableStateOf("") }
    var nasPassword by rememberSaveable { mutableStateOf("") }
    var base by rememberSaveable { mutableStateOf(NasSettings.DEFAULT_BASE_FOLDER) }
    var device by rememberSaveable { mutableStateOf(NasSettings.DEFAULT_DEVICE_NAME) }
    var note by rememberSaveable { mutableStateOf<String?>(null) }
    var nasStage by remember { mutableStateOf(NasStage.Form) }
    var nasCode by rememberSaveable { mutableStateOf("") }
    var nasBusy by remember { mutableStateOf(false) }
    var nasFailed by remember { mutableStateOf(false) }
    var nasJob by remember { mutableStateOf<Job?>(null) }
    val nasFilled = nasUrl.isNotBlank() && nasUser.isNotBlank() && nasPassword.isNotBlank()

    val tick: () -> Unit = { runCatching { context.vibrate(5) } }

    fun stopTyping() {
        if (weightTyped != null || heightTyped != null) focus.clearFocus()
        weightTyped = null
        heightTyped = null
        typedTried = false
    }

    fun goTo(target: OnboardingStep) {
        focus.clearFocus()
        stopTyping()
        note = null
        stepIndex = target.ordinal
    }

    fun next() {
        if (step != OnboardingStep.Nas) goTo(OnboardingStep.entries[step.ordinal + 1])
    }

    /** Stops a sign-in in progress and shows the NAS form again. */
    fun backToNasForm() {
        nasJob?.cancel()
        nasBusy = false
        nasStage = NasStage.Form
        note = null
        focus.clearFocus()
    }

    fun back() {
        if (step == OnboardingStep.Nas && (nasBusy || nasStage != NasStage.Form)) {
            backToNasForm()
            return
        }
        if (step != OnboardingStep.Welcome) goTo(OnboardingStep.entries[step.ordinal - 1])
    }

    PlatformBackHandler(enabled = step != OnboardingStep.Welcome) { back() }

    fun complete() {
        ProfileStore(context.filesPath).write(answers.toProfile())
        onDone()
    }

    /** The modules as chosen: on or off, with their reminders. */
    fun applyModules() {
        val switches = context.moduleSwitches()
        Modules.all.forEach { switches.set(it.id, it.id !in modulesOff) }
        runCatching { ReminderScheduler.reschedule(context) }
    }

    /** Past the Modules screen: on to the NAS, or straight into the app when no module chosen keeps anything there. */
    fun leaveModules() {
        applyModules()
        // Read again: "Skip" has just turned them all on.
        if (Modules.all.any { it.id !in modulesOff && it.nas != null }) next() else complete()
    }

    /** Signs in to the NAS saved a moment ago; [code] is the one-time code, once DSM asked for it. */
    fun connect(code: String?) {
        focus.clearFocus()
        note = null
        nasBusy = true
        nasJob?.cancel()
        nasJob = scope.launch {
            val result = try {
                nasLink.signIn(code)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                NasSignIn.Failed(e.message.orEmpty())
            }
            nasBusy = false
            when (result) {
                is NasSignIn.Success -> {
                    nasStage = NasStage.Connected
                    delay(CONNECTED_PAUSE_MS)
                    complete()
                }
                is NasSignIn.OtpRequired -> {
                    nasStage = NasStage.Code
                    nasCode = ""
                    note = when {
                        result.revoked -> simpleMessage(result.message)
                        code != null -> "That code wasn't accepted. Type the code the app shows now."
                        else -> null
                    }
                }
                is NasSignIn.Failed -> {
                    nasFailed = true
                    note = simpleMessage(result.message)
                }
            }
        }
    }

    fun finish(withNas: Boolean) {
        val folder = base.trim().ifBlank { NasSettings.DEFAULT_BASE_FOLDER }
        if (withNas && !folder.startsWith("/")) {
            note = "The base folder must start with /."
            return
        }
        val normalized = if (withNas) {
            runCatching { normalizeNasBaseUrl(nasUrl.trim()) }.getOrElse {
                note = if (it.message.orEmpty().contains("http")) {
                    "The NAS address must start with http:// or https://."
                } else {
                    "The NAS address isn't valid."
                }
                return
            }
        } else {
            null
        }
        val error = runCatching {
            nasLink.save { current ->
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
                }
            }
        }.exceptionOrNull()
        if (error != null && normalized != null) {
            note = "Couldn't save the NAS. Try again."
            return
        }
        if (normalized != null) connect(code = null) else complete()
    }

    /** "Not now": the app opens without (finishing) the NAS. What was saved stays for each module's settings. */
    fun skipNas() {
        nasJob?.cancel()
        nasBusy = false
        note = null
        finish(withNas = false)
    }

    /** OK on a typed weight or height: keep it when it can be used, otherwise say why. */
    fun typedDone() {
        when (step) {
            OnboardingStep.Weight -> {
                val kg = typedWeight(weightTyped)
                if (kg == null) typedTried = true else { weightDraft = kg; stopTyping() }
            }
            OnboardingStep.Height -> {
                val cm = typedHeight(heightTyped)
                if (cm == null) typedTried = true else { heightDraft = cm; stopTyping() }
            }
            else -> stopTyping()
        }
    }

    fun proceed() {
        when (step) {
            OnboardingStep.Welcome -> next()
            // An empty name is the same as skipping it.
            OnboardingStep.Name -> { answers = answers.copy(name = nameDraft.trim()); next() }
            OnboardingStep.Sex -> next()
            OnboardingStep.Birth -> { answers = answers.copy(birth = birthDraft); next() }
            OnboardingStep.Weight -> {
                if (weightTyped != null) {
                    weightDraft = typedWeight(weightTyped) ?: run { typedTried = true; return }
                }
                answers = answers.copy(weightKg = weightStored(weightDraft))
                next()
            }
            OnboardingStep.Height -> {
                if (heightTyped != null) {
                    heightDraft = typedHeight(heightTyped) ?: run { typedTried = true; return }
                }
                answers = answers.copy(heightCm = heightDraft.toString())
                next()
            }
            OnboardingStep.Goal -> { answers = answers.copy(goal = goalValue(goalPick, goalOther)); next() }
            OnboardingStep.Modules -> if (chosen.isNotEmpty()) leaveModules()
            OnboardingStep.Nas -> when {
                nasBusy -> Unit
                nasStage == NasStage.Code -> if (nasCode.length == NAS_CODE_LENGTH) connect(nasCode)
                nasStage == NasStage.Connected -> { nasJob?.cancel(); complete() }
                else -> finish(withNas = nasFilled)
            }
        }
    }

    fun skip() {
        if (step == OnboardingStep.Modules) {
            modulesOff = emptyList()
            leaveModules()
            return
        }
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
                OnboardingStep.Weight -> WeightPage(
                    kg = weightDraft,
                    onKg = { kg ->
                        // A light tick each time a whole kilo passes the needle.
                        if (floor(kg) != floor(weightDraft)) tick()
                        weightDraft = kg
                        stopTyping() // the ruler moved by hand takes over from the field
                    },
                    typed = weightTyped,
                    onTyped = { text ->
                        weightTyped = text
                        typedTried = false
                        // The ruler follows each number that can be used.
                        typedWeight(text)?.let { weightDraft = it }
                    },
                    problem = weightTyped?.let { typedWeightProblem(it, typedTried) },
                    onTypedDone = ::typedDone,
                )
                OnboardingStep.Height -> HeightPage(
                    cm = heightDraft,
                    onCm = { cm ->
                        heightDraft = cm
                        stopTyping()
                    },
                    onTick = tick,
                    typed = heightTyped,
                    onTyped = { text ->
                        heightTyped = text
                        typedTried = false
                        typedHeight(text)?.let { heightDraft = it }
                    },
                    problem = heightTyped?.let { typedHeightProblem(it, typedTried) },
                    onTypedDone = ::typedDone,
                )
                OnboardingStep.Goal -> GoalPage(
                    choice = goalPick,
                    other = goalOther,
                    onChoice = { goalPick = it },
                    onOther = { goalOther = it },
                    onDone = { if (goalValue(goalPick, goalOther).isNotEmpty()) proceed() },
                )
                OnboardingStep.Modules -> ModulesPage(
                    off = modulesOff.toSet(),
                    onToggle = { id -> modulesOff = if (id in modulesOff) modulesOff - id else (modulesOff + id).sorted() },
                )
                OnboardingStep.Nas -> AnimatedContent(
                    targetState = nasStage,
                    transitionSpec = { fadeIn(tween(240, delayMillis = 60)) togetherWith fadeOut(tween(140)) },
                    label = "nasStage",
                ) { stage ->
                    when (stage) {
                        NasStage.Form -> NasPage(
                            nasUrl, { nasUrl = it; note = null },
                            nasUser, { nasUser = it },
                            nasPassword, { nasPassword = it },
                            base, { base = it; note = null },
                            device, { device = it },
                            enabled = !nasBusy,
                            keeps = chosen.filter { it.nas != null }.map { it.title },
                        )
                        NasStage.Code -> NasCodePage(
                            code = nasCode,
                            onCode = { nasCode = it; note = null },
                            onSubmit = ::proceed,
                            onEdit = ::backToNasForm,
                            enabled = !nasBusy,
                        )
                        NasStage.Connected -> NasConnectedPage()
                    }
                }
            }
        }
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            val onNas = step == OnboardingStep.Nas
            val enabled = when (step) {
                OnboardingStep.Sex -> answers.sex.isNotEmpty()
                OnboardingStep.Goal -> goalValue(goalPick, goalOther).isNotEmpty()
                OnboardingStep.Modules -> chosen.isNotEmpty()
                OnboardingStep.Nas -> !nasBusy && (nasStage != NasStage.Code || nasCode.length == NAS_CODE_LENGTH)
                else -> true
            }
            GlowButton(onClick = ::proceed, enabled = enabled, modifier = Modifier.fillMaxWidth().height(58.dp)) {
                if (onNas && nasBusy) {
                    CircularProgressIndicator(
                        color = Lime,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Text(
                    when {
                        step == OnboardingStep.Welcome -> "Let's start"
                        step == OnboardingStep.Modules && !needsNas -> "Start"
                        !onNas -> "Continue"
                        nasBusy && nasStage == NasStage.Code -> "Checking the code…"
                        nasBusy -> "Connecting to the NAS…"
                        nasStage == NasStage.Code -> "Confirm code"
                        nasStage == NasStage.Connected -> "Continue"
                        nasFilled && nasFailed -> "Try again"
                        nasFilled -> "Connect and start"
                        else -> "Start"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (onNas) {
                Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 4.dp), contentAlignment = Alignment.Center) {
                    when {
                        nasStage == NasStage.Connected -> Unit
                        nasFilled -> TextButton(onClick = ::skipNas, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Not now", color = TextSecondary)
                        }
                        else -> Text("You can connect it later, in each module's settings.", color = TextTertiary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/** Back arrow, a thin progress bar and "Skip". Nothing on the welcome screen. */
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
                        Icon(painterResource(Res.drawable.ic_arrow_back), contentDescription = "Back", tint = TextPrimary, modifier = Modifier.size(22.dp))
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
                    Text("Skip", color = TextSecondary, style = MaterialTheme.typography.labelLarge)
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
            .semantics { contentDescription = "Step ${step.ordinal} of $total" },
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
