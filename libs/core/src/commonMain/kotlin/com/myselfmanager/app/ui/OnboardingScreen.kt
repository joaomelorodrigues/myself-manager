package com.myselfmanager.app.ui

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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.modules.Modules
import com.myselfmanager.app.modules.moduleSwitches
import com.myselfmanager.app.notify.ReminderScheduler
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.PlatformBackHandler
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.isoDateOrNull
import com.myselfmanager.app.platform.vibrate
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_arrow_back
import com.myselfmanager.app.settings.ProfileStore
import com.myselfmanager.app.settings.UserProfile
import com.myselfmanager.app.ui.theme.GlowButton
import com.myselfmanager.app.ui.theme.HeartStart
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.SurfaceHigh
import com.myselfmanager.app.ui.theme.SurfaceLow
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource
import kotlin.math.floor

/** Returns the first problem with the profile fields, or null when they can be saved. */
internal fun profileProblem(birth: String, height: String, weight: String): String? {
    val b = birth.trim()
    if (b.isNotEmpty() && isoDateOrNull(b) == null) return "Pick your date of birth on the calendar."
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

/**
 * One question per screen: welcome, name, sex, birth date, weight, height, goal, modules.
 * "Continue" keeps the answer, "Skip" leaves that question blank, the arrow and the
 * system back go one screen back. The modules chosen are switched on and off as the person
 * leaves their screen ("Skip" keeps them all), and the app opens from there ([onDone]).
 */
@Composable
fun OnboardingFlow(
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
    // The modules turned off on the Modules screen (as a list, so it survives a rotation).
    var modulesOff by rememberSaveable { mutableStateOf(context.moduleSwitches().off.value.sorted()) }
    val chosen = Modules.all.filter { it.id !in modulesOff }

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

    var note by rememberSaveable { mutableStateOf<String?>(null) }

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
        if (step != OnboardingStep.entries.last()) goTo(OnboardingStep.entries[step.ordinal + 1])
    }

    fun back() {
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

    /** Past the Modules screen: the modules as chosen, then into the app. */
    fun leaveModules() {
        applyModules()
        complete()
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
            val enabled = when (step) {
                OnboardingStep.Sex -> answers.sex.isNotEmpty()
                OnboardingStep.Goal -> goalValue(goalPick, goalOther).isNotEmpty()
                OnboardingStep.Modules -> chosen.isNotEmpty()
                else -> true
            }
            GlowButton(onClick = ::proceed, enabled = enabled, modifier = Modifier.fillMaxWidth().height(58.dp)) {
                Text(
                    when (step) {
                        OnboardingStep.Welcome -> "Let's start"
                        OnboardingStep.Modules -> "Start"
                        else -> "Continue"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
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
                .background(Accent),
        )
    }
}
