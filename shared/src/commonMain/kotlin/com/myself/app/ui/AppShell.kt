package com.myself.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import com.myself.app.export.LisbonTime
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.PlatformBackHandler
import com.myself.app.platform.appContext
import com.myself.app.platform.filesPath
import com.myself.app.settings.ProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import com.myself.app.platform.localTimeNow
import com.myself.app.platform.minusDays
import com.myself.app.resources.Res
import com.myself.app.resources.ic_fitness
import com.myself.app.resources.ic_health
import com.myself.app.resources.ic_layers
import com.myself.app.resources.ic_mind
import com.myself.app.resources.ic_nav_chart
import com.myself.app.resources.ic_nav_home
import com.myself.app.resources.ic_nutri
import com.myself.app.resources.ic_network
import com.myself.app.resources.ic_settings
import com.myself.app.resources.ic_tasks
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.DrawableResource
import com.myself.app.mind.MindScreen
import com.myself.app.nutri.NutriTab
import com.myself.app.network.NetworkTab
import com.myself.app.modules.AppModule
import com.myself.app.modules.Modules
import com.myself.app.modules.moduleSwitches
import com.myself.app.tasks.TasksTab
import com.myself.app.tasks.tasksModel
import com.myself.app.tasks.tasksForToday
import com.myself.app.nutri.NutriViewModel
import com.myself.app.nutri.nextMeal
import com.myself.app.nutri.scaled
import com.myself.app.vitals.VitalsTab
import com.myself.app.vitals.VitalsViewModel
import com.myself.app.vitals.formatGrams
import com.myself.app.vitals.formatHours
import com.myself.app.vitals.formatSteps
import com.myself.app.workout.ProgressScreen
import com.myself.app.workout.simpleMessage
import com.myself.app.workout.findProgram
import com.myself.app.workout.weekStrip
import com.myself.app.workout.WorkoutScreen
import com.myself.app.workout.WorkoutUi
import com.myself.app.ui.theme.Blue
import com.myself.app.ui.theme.DismissDialog
import com.myself.app.ui.theme.ListRow
import com.myself.app.ui.theme.Toast
import androidx.compose.foundation.verticalScroll
import com.myself.app.ui.theme.Muted
private enum class Destination(val label: String, val icon: DrawableResource) {
    TODAY("Today", Res.drawable.ic_nav_home),
    WORKOUT("Workout", Res.drawable.ic_fitness),
    NUTRI("Nutrition", Res.drawable.ic_nutri),
    PROGRESS("Progress", Res.drawable.ic_nav_chart),
    MORE("More", Res.drawable.ic_layers),
}

@Composable
fun AppShell(
    health: UiState,
    workout: WorkoutUi,
    onStartWorkout: () -> Unit,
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
    onDismissOtp: () -> Unit,
    onSubmitOtp: (String) -> Unit,
    onClearLog: () -> Unit,
    onSave: (String, String, String, String, Boolean, String) -> String?,
    onFocus: (Int) -> Unit,
    onToggle: (Int, Int) -> Unit,
    onBumpKg: (Int, Int, Double) -> Unit,
    onBumpReps: (Int, Int, Int) -> Unit,
    onLight: (Boolean) -> Unit,
    onStopRest: () -> Unit,
    onPauseRest: () -> Unit,
    onFinish: (Boolean) -> Unit,
    onBackToList: () -> Unit,
    onPickWorkout: (String) -> Unit = {},
    onCancelWorkout: () -> Unit = {},
    onResumeWorkout: () -> Unit = {},
    onAddSet: (Int) -> Unit = {},
    onSkip: () -> Unit = {},
    onAddRest: (Int) -> Unit = {},
    onNotes: (String) -> Unit = {},
    onStartWork: (Int, Int) -> Unit = { _, _ -> },
    onPauseWork: () -> Unit = {},
    onStopWork: () -> Unit = {},
    onClearBanner: () -> Unit = {},
    onClearWorkoutBanner: () -> Unit = {},
    onImported: () -> Unit = {},
    onOpenEditor: () -> Unit = {},
    onPlansChanged: () -> Unit = {},
) {
    var destination by rememberSaveable { mutableStateOf(Destination.TODAY) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var mind by rememberSaveable { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf<String?>(null) }
    val ctx = LocalPlatformContext.current
    var networkPeople by remember { mutableStateOf<List<com.myself.app.network.Person>>(emptyList()) }
    var networkPerson by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Network can change in its own tab, in Settings (backup) or from the home card.
    LaunchedEffect(destination, more, settings) {
        if (destination == Destination.TODAY) {
            networkPeople = withContext(Dispatchers.IO) { com.myself.app.network.NetworkStore(ctx.filesPath).list() }
        }
    }
    // Re-read after Settings closes, where the name can change (or a backup be imported).
    var profileName by remember { mutableStateOf("") }
    LaunchedEffect(settings) {
        if (!settings) {
            profileName = withContext(Dispatchers.IO) { ProfileStore(ctx.filesPath).read().name }
        }
    }
    val vitalsModel: VitalsViewModel = viewModel { VitalsViewModel(ctx.appContext) }
    val vitals by vitalsModel.ui.collectAsStateWithLifecycle()
    val nutriModel: NutriViewModel = viewModel { NutriViewModel(ctx.appContext) }
    val nutri by nutriModel.ui.collectAsStateWithLifecycle()
    // The same model as the Tasks screens, so the home card always shows what they show.
    val tasksModel = tasksModel()
    val tasks by tasksModel.ui.collectAsStateWithLifecycle()
    // Modules: each one's live side whether it is on or off, so an import reaches them all.
    val switches = remember(ctx) { ctx.moduleSwitches() }
    val modulesOff by switches.off.collectAsStateWithLifecycle()
    val controllers = Modules.all.associate { it.id to it.controller() }
    val modules = Modules.all.filter { it.id !in modulesOff }
    val openModule = if (destination == Destination.MORE) modules.firstOrNull { it.id == more } else null
    var shellNote by remember { mutableStateOf<String?>(null) }
    val clearShellNote = { shellNote = null }
    // "Share → Myself" from another app: the module that takes shares opens and asks where it goes.
    val shared by AppEvents.shared.collectAsStateWithLifecycle()
    LaunchedEffect(shared) {
        val text = shared ?: return@LaunchedEffect
        AppEvents.shared.value = null
        val taker = modules.firstOrNull { it.takesShares }
        if (taker == null) {
            shellNote = Modules.all.firstOrNull { it.takesShares }?.let { "Turn on ${it.title} in Settings → Modules to keep what you share." }
            return@LaunchedEffect
        }
        controllers[taker.id]?.receiveShared(text)
        settings = false
        mind = false
        destination = Destination.MORE
        more = taker.id
    }
    LaunchedEffect(workout.page) {
        if (workout.page == "session" || workout.page == "plans" || workout.page == "detail" || workout.page == "editor") {
            destination = Destination.WORKOUT
            settings = false
        }
    }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        nutriModel.refresh()
        onPauseOrDispose { }
    }
    val workoutSub = workout.page == "summary"
    PlatformBackHandler(
        enabled = settings || (destination == Destination.MORE && more != null) || (destination == Destination.WORKOUT && workoutSub) || destination != Destination.TODAY,
    ) {
        when {
            settings -> settings = false
            destination == Destination.MORE && more != null -> more = null
            destination == Destination.WORKOUT && workoutSub -> onBackToList()
            else -> destination = Destination.TODAY
        }
    }
    // Tasks and some modules are typed into all the time: without the bar, the page ends at the keyboard.
    val typing = (destination == Destination.MORE && more == "tasks") || openModule?.hidesNavBar == true
    val hideNav = settings || mind || typing || workout.page == "session" || workout.page == "editor"
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = if (hideNav) WindowInsets.systemBars.union(WindowInsets.ime) else WindowInsets.statusBars.union(WindowInsets.ime),
        bottomBar = {
            if (!hideNav) {
                com.myself.app.ui.theme.NavBar(
                    items = Destination.entries.map { it.label to it.icon },
                    selected = Destination.entries.indexOf(destination),
                    onSelect = { index ->
                        settings = false
                        more = null
                        destination = Destination.entries[index]
                    },
                )
            }
        },
    ) { padding ->
        androidx.compose.foundation.layout.Box(Modifier.padding(padding)) {
            if (mind) {
                MindScreen(onClose = { mind = false })
            } else if (settings) {
                SettingsScreen(
                    state = health,
                    onSave = onSave,
                    onGrant = onGrant,
                    onHealthSettings = onHealthSettings,
                    onInstall = onInstall,
                    onSync = onSync,
                    onBackfill = onBackfill,
                    onAllHistory = onAllHistory,
                    onAllowPast = onAllowPast,
                    onTest = onTest,
                    onBattery = onBattery,
                    onOtp = onOtp,
                    onClearLog = onClearLog,
                    onBack = { settings = false },
                    onImported = {
                        onImported()
                        nutriModel.refresh()
                        vitalsModel.refresh()
                        tasksModel.reload()
                        controllers.values.forEach { it.reload() }
                    },
                    modulesOff = modulesOff,
                    onModule = switches::set,
                )
            } else when (destination) {
                Destination.TODAY -> {
                    val program = workout.planId?.let { findProgram(it) }
                    val today = LisbonTime.today()
                    val todayHealth = vitals.days.find { it.date == today }
                    val yesterday = vitals.days.find { it.date == today.minusDays(1) }
                    val nutriPlan = nutri.plan
                    val todayChoice = nutri.todayChoice
                    val upcoming = if (nutriPlan == null) null else com.myself.app.nutri.nextAgenda(nutriPlan, today, localTimeNow(), todayChoice, nutri.tomorrowChoice)
                    val upcomingRecipe = upcoming?.let { meal -> nutriPlan?.recipes?.firstOrNull { it.id == meal.recipeId } }
                    val upcomingMacros = if (upcoming != null && upcomingRecipe != null) scaled(upcomingRecipe, upcoming.servings) else null
                    val fastingChip = nutriPlan?.fasting?.modes?.firstOrNull { it.id == todayChoice.mode }?.let { mode ->
                        val window = com.myself.app.nutri.windowOf(mode, todayChoice)
                        "${todayChoice.mode} · ${com.myself.app.nutri.fastingLabel(localTimeNow(), window.first, window.second).substringBefore(" · ")}"
                    }
                    // Without a plan the week shows only once something was trained this week.
                    val week = weekStrip(today, workout.history, hasPlan = program != null)
                        .takeIf { dots -> program != null || dots.any { it.state == "done" } }
                        .orEmpty()
                    HomeScreen(
                        week = week,
                        greeting = greetingFor(profileName),
                        dateLabel = longDate(today),
                        todayVitals = TodayVitals(
                            sleep = formatHours(yesterday?.sleep?.hours),
                            steps = formatSteps(todayHealth?.activity?.steps),
                            protein = formatGrams(todayHealth?.food?.proteinG),
                        ),
                        onSettings = { settings = true },
                        nasAlert = health.nasAlert,
                        onHealth = {
                            destination = Destination.MORE
                            more = "vitals"
                        },
                        dayRows = todayRows(program, workout, nutri, today),
                        mindNote = "Today's session · about 10 min",
                        onMind = { mind = true },
                        next = upcoming?.let {
                            NextMeal(
                                title = it.recipeName,
                                meta = "${upcomingMacros?.kcal?.toInt() ?: "—"} kcal · ${upcomingMacros?.protein_g?.toInt() ?: "—"} g",
                                image = upcomingRecipe?.imageFile,
                                fasting = fastingChip,
                            )
                        },
                        onMeal = {
                            upcoming?.let { nutriModel.openRecipe(it.recipeId, it.servings) }
                            destination = Destination.NUTRI
                        },
                        network = if (networkPeople.isEmpty()) null else NetworkToday(com.myself.app.network.followUps(networkPeople, today)),
                        onNetwork = {
                            destination = Destination.MORE
                            more = "network"
                        },
                        onPerson = { id ->
                            networkPerson = id
                            destination = Destination.MORE
                            more = "network"
                        },
                        onContacted = { id ->
                            scope.launch {
                                networkPeople = withContext(Dispatchers.IO) {
                                    val store = com.myself.app.network.NetworkStore(ctx.filesPath)
                                    store.list().firstOrNull { it.id == id }?.let { store.save(it.copy(lastContact = today.toString())) }
                                    store.list()
                                }
                            }
                        },
                        tasks = tasks.tasks.count { !it.done }.takeIf { it > 0 }?.let { open ->
                            TasksCard(tasksForToday(tasks.tasks, com.myself.app.platform.localDateNow()), open)
                        },
                        onTasks = {
                            tasksModel.openStart()
                            destination = Destination.MORE
                            more = "tasks"
                        },
                        onTask = { id ->
                            tasksModel.openFromHome(id)
                            destination = Destination.MORE
                            more = "tasks"
                        },
                        onTaskDone = { id -> tasksModel.toggle(id) },
                    )
                }
                Destination.WORKOUT -> WorkoutScreen(
                    state = workout,
                    onStart = onStartWorkout,
                    onFocus = onFocus,
                    onToggle = onToggle,
                    onBumpKg = onBumpKg,
                    onBumpReps = onBumpReps,
                    onLight = onLight,
                    onStopRest = onStopRest,
                    onPauseRest = onPauseRest,
                    onFinish = onFinish,
                    onCancel = onCancelWorkout,
                    onResume = onResumeWorkout,
                    onAddSet = onAddSet,
                    onSkip = onSkip,
                    onAddRest = onAddRest,
                    onNotes = onNotes,
                    onStartWork = onStartWork,
                    onPauseWork = onPauseWork,
                    onStopWork = onStopWork,
                    onBackToList = onBackToList,
                    onPickWorkout = onPickWorkout,
                    onOpenEditor = onOpenEditor,
                    onPlansChanged = onPlansChanged,
                )
                Destination.NUTRI -> NutriTab(nutriModel)
                Destination.MORE -> if (openModule != null) {
                    key(openModule.id) { openModule.Screen(onClose = { more = null }) }
                } else when (more) {
                    "vitals" -> VitalsTab(onClose = { more = null })
                    "tasks" -> TasksTab(
                        onClose = { more = null },
                        // A task opened from the home card closes back to it.
                        onReturnHome = {
                            more = null
                            destination = Destination.TODAY
                        },
                    )
                    "network" -> {
                        val open = networkPerson
                        NetworkTab(onClose = { more = null }, openPersonId = open)
                        // Opened once from the home card; later visits start on the list.
                        LaunchedEffect(open) { networkPerson = null }
                    }
                    else -> MoreScreen(
                        onTasks = {
                            tasksModel.openStart()
                            more = "tasks"
                        },
                        tasksNote = tasks.tasks.count { !it.done }.takeIf { it > 0 }?.let { if (it == 1) "1 task to do" else "$it tasks to do" },
                        modules = modules.map { module -> key(module.id) { module.moreEntry(module.moreNote()) } },
                        onModule = { id ->
                            controllers[id]?.openStart()
                            more = id
                        },
                        onVitals = { more = "vitals" },
                        onNetwork = { more = "network" },
                        onMind = { mind = true },
                        onSettings = { settings = true },
                        syncNote = syncNote(health),
                        syncError = health.nasAlert != null,
                    )
                }
                Destination.PROGRESS -> ProgressScreen(
                    history = workout.history,
                    program = workout.planId?.let { findProgram(it) },
                    start = workout.startDate,
                    onStart = {
                        onStartWorkout()
                        destination = Destination.WORKOUT
                    },
                )
            }
            // Workout notes (lighter session, plan changed, NAS restore) share the toast; the summary shows its own.
            val workoutNote = workout.banner?.takeIf { workout.page != "summary" && workout.page != "session" && !workout.showSummary && !mind && !settings }
            val healthNote = health.banner
            Toast(
                message = healthNote ?: shellNote ?: workoutNote,
                onDismiss = when {
                    healthNote != null -> onClearBanner
                    shellNote != null -> clearShellNote
                    else -> onClearWorkoutBanner
                },
                error = healthNote != null && (health.bannerError || health.banner == health.lastError),
                modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter),
            )
        }
    }
    health.otpPrompt?.let { prompt ->
        var code by rememberSaveable { mutableStateOf("") }
        DismissDialog(
            onDismiss = onDismissOtp,
            title = "NAS code",
            confirm = {
                Button(onClick = { onSubmitOtp(code) }, enabled = code.length >= 6) { Text("Sign in") }
            },
            dismiss = { TextButton(onClick = onDismissOtp) { Text("Cancel") } },
        ) { ColumnDialog(prompt.message, code) { code = it } }
    }
}

@Composable
internal fun MoreScreen(
    onVitals: () -> Unit,
    onNetwork: () -> Unit,
    onMind: () -> Unit,
    onSettings: () -> Unit,
    syncNote: String? = null,
    syncError: Boolean = false,
    onTasks: () -> Unit = {},
    /** How many tasks are open, once there are some. */
    tasksNote: String? = null,
    /** The modules that are on, in their order, each with its line. */
    modules: List<MoreEntry> = emptyList(),
    onModule: (String) -> Unit = {},
) {
    Column(
        Modifier
            .verticalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("More", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        ListRow("Tasks", detail = tasksNote ?: "Projects, deadlines and what's to do", icon = Res.drawable.ic_tasks, tint = com.myself.app.ui.theme.TaskStart, onClick = onTasks)
        modules.forEach { entry ->
            ListRow(entry.title, detail = entry.detail, icon = entry.icon, tint = entry.tint, onClick = { onModule(entry.id) })
        }
        ListRow("Health", detail = "Sleep, activity, heart and body", icon = Res.drawable.ic_health, tint = com.myself.app.ui.theme.HeartStart, onClick = onVitals)
        ListRow("Mind", detail = "Today's session and exercises", icon = Res.drawable.ic_mind, tint = com.myself.app.ui.theme.Lilac, onClick = onMind)
        ListRow("Network", detail = "People and contacts", icon = Res.drawable.ic_network, tint = com.myself.app.ui.theme.BodyStart, onClick = onNetwork)
        ListRow(
            "Settings",
            detail = syncNote ?: "Profile, NAS, reminders and backup",
            icon = Res.drawable.ic_settings,
            tint = if (syncError) com.myself.app.ui.theme.HeartStart else com.myself.app.ui.theme.Lime,
            onClick = onSettings,
        )
    }
}

/** A module's row in More. */
internal data class MoreEntry(val id: String, val title: String, val detail: String, val icon: DrawableResource, val tint: Color)

/** Its row in More, with [note] in place of its summary once there is one. */
internal fun AppModule.moreEntry(note: String? = null) = MoreEntry(id, title, note ?: summary, icon, tint)

/** One line for More: when the NAS last answered, or why it did not. Null without a NAS. */
internal fun syncNote(health: UiState): String? = when {
    !health.settingsComplete -> null
    health.lastError != null -> "NAS: ${simpleMessage(health.lastError)}"
    health.pendingCount > 0 -> "NAS: ${health.pendingCount} ${if (health.pendingCount == 1) "day" else "days"} to send"
    health.lastSuccess != null -> "NAS up to date"
    else -> null
}

/** Today's to-dos: the workout once one was started or done today, and the meals. */
private fun todayRows(
    program: com.myself.app.workout.TrainingProgram?,
    workout: WorkoutUi,
    nutri: com.myself.app.nutri.NutriUi,
    today: LocalDate,
): List<DayRow> {
    val lines = mutableListOf<DayRow>()
    // No weekday is a training day: the workout joins the day when you start one.
    val day = today.toString()
    val done = workout.history.any { it.finishedAt != null && it.date == day } ||
        (workout.session.finishedAt != null && workout.session.date == day)
    val started = workout.session.startedAt != null && workout.session.date == day
    if (program != null && (done || started)) lines += DayRow("Workout", done)
    val plan = nutri.plan
    if (plan != null) {
        com.myself.app.nutri.agenda(plan, today, nutri.todayChoice).forEach { meal ->
            lines += DayRow(meal.title.ifBlank { meal.recipeName }, meal.key in nutri.eaten)
        }
    }
    return lines
}

@Composable
private fun ColumnDialog(message: String, code: String, onCode: (String) -> Unit) {
    androidx.compose.foundation.layout.Column {
        Text(message)
        OutlinedTextField(
            value = code,
            onValueChange = { onCode(it.filter { ch -> !ch.isWhitespace() }.take(12)) },
            label = { Text("Code") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        )
    }
}
