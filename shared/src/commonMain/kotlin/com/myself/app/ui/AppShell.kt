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
import com.myself.app.lists.ListsTab
import com.myself.app.lists.ListsTint
import com.myself.app.lists.listsModel
import com.myself.app.resources.ic_collections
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
    TODAY("Hoje", Res.drawable.ic_nav_home),
    WORKOUT("Treino", Res.drawable.ic_fitness),
    NUTRI("Nutrição", Res.drawable.ic_nutri),
    PROGRESS("Progresso", Res.drawable.ic_nav_chart),
    MORE("Mais", Res.drawable.ic_layers),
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
    val listsModel = listsModel()
    val lists by listsModel.ui.collectAsStateWithLifecycle()
    // "Partilhar → Myself" from another app: Lists opens and asks which list it goes into.
    val shared by AppEvents.shared.collectAsStateWithLifecycle()
    LaunchedEffect(shared) {
        val text = shared ?: return@LaunchedEffect
        AppEvents.shared.value = null
        listsModel.receiveShared(text)
        settings = false
        mind = false
        destination = Destination.MORE
        more = "lists"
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
    // Tasks and Lists are typed into all the time: without the bar, the page ends at the keyboard.
    val inTasks = destination == Destination.MORE && (more == "tasks" || more == "lists")
    val hideNav = settings || mind || inTasks || workout.page == "session" || workout.page == "editor"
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
                        listsModel.reload()
                    },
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
                        .takeIf { dots -> program != null || dots.any { it.state == "feito" } }
                        .orEmpty()
                    HomeScreen(
                        week = week,
                        greeting = greetingFor(profileName),
                        dateLabel = ptLongDate(today),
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
                        mindNote = "Sessão do dia · cerca de 10 min",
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
                Destination.MORE -> when (more) {
                    "vitals" -> VitalsTab(onClose = { more = null })
                    "tasks" -> TasksTab(
                        onClose = { more = null },
                        // A task opened from the home card closes back to it.
                        onReturnHome = {
                            more = null
                            destination = Destination.TODAY
                        },
                    )
                    "lists" -> ListsTab(onClose = { more = null })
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
                        tasksNote = tasks.tasks.count { !it.done }.takeIf { it > 0 }?.let { if (it == 1) "1 tarefa por fazer" else "$it tarefas por fazer" },
                        onLists = {
                            listsModel.openStart()
                            more = "lists"
                        },
                        listsNote = lists.lists.size.takeIf { it > 0 }?.let { if (it == 1) "1 lista" else "$it listas" },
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
            val healthNote = health.banner?.let { simpleMessage(it) }
            Toast(
                message = healthNote ?: workoutNote,
                onDismiss = if (healthNote != null) onClearBanner else onClearWorkoutBanner,
                error = healthNote != null && (health.bannerError || health.banner == health.lastError),
                modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter),
            )
        }
    }
    health.otpPrompt?.let { prompt ->
        var code by rememberSaveable { mutableStateOf("") }
        DismissDialog(
            onDismiss = onDismissOtp,
            title = "Código do NAS",
            confirm = {
                Button(onClick = { onSubmitOtp(code) }, enabled = code.length >= 6) { Text("Entrar") }
            },
            dismiss = { TextButton(onClick = onDismissOtp) { Text("Cancelar") } },
        ) { ColumnDialog(simpleMessage(prompt.message), code) { code = it } }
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
    onLists: () -> Unit = {},
    /** How many lists there are, once there are some. */
    listsNote: String? = null,
) {
    Column(
        Modifier
            .verticalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Mais", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        ListRow("Tarefas", detail = tasksNote ?: "Projetos, prazos e o que há para fazer", icon = Res.drawable.ic_tasks, tint = com.myself.app.ui.theme.TaskStart, onClick = onTasks)
        ListRow("Listas", detail = listsNote ?: "Filmes, séries, livros e listas para riscar", icon = Res.drawable.ic_collections, tint = ListsTint, onClick = onLists)
        ListRow("Saúde", detail = "Sono, atividade, coração e corpo", icon = Res.drawable.ic_health, tint = com.myself.app.ui.theme.HeartStart, onClick = onVitals)
        ListRow("Mente", detail = "Sessão do dia e exercícios", icon = Res.drawable.ic_mind, tint = com.myself.app.ui.theme.Lilac, onClick = onMind)
        ListRow("Rede", detail = "Pessoas e contactos", icon = Res.drawable.ic_network, tint = com.myself.app.ui.theme.BodyStart, onClick = onNetwork)
        ListRow(
            "Definições",
            detail = syncNote ?: "Perfil, NAS, lembretes e cópia",
            icon = Res.drawable.ic_settings,
            tint = if (syncError) com.myself.app.ui.theme.HeartStart else com.myself.app.ui.theme.Lime,
            onClick = onSettings,
        )
    }
}

/** One line for More: when the NAS last answered, or why it did not. Null without a NAS. */
internal fun syncNote(health: UiState): String? = when {
    !health.settingsComplete -> null
    health.lastError != null -> "NAS: ${simpleMessage(health.lastError)}"
    health.pendingCount > 0 -> "NAS: ${health.pendingCount} dias por enviar"
    health.lastSuccess != null -> "NAS em dia"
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
    if (program != null && (done || started)) lines += DayRow("Treino", done)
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
            label = { Text("Código") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        )
    }
}
