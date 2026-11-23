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
import com.myself.app.resources.ic_mente
import com.myself.app.resources.ic_nav_chart
import com.myself.app.resources.ic_nav_home
import com.myself.app.resources.ic_nutri
import com.myself.app.resources.ic_rede
import com.myself.app.resources.ic_settings
import com.myself.app.resources.ic_tasks
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.DrawableResource
import com.myself.app.mente.MenteScreen
import com.myself.app.nutri.NutriTab
import com.myself.app.rede.RedeTab
import com.myself.app.tarefas.TarefasTab
import com.myself.app.tarefas.tarefasModel
import com.myself.app.tarefas.tarefasParaHoje
import com.myself.app.nutri.NutriViewModel
import com.myself.app.nutri.nextMeal
import com.myself.app.nutri.scaled
import com.myself.app.saude.SaudeTab
import com.myself.app.saude.SaudeViewModel
import com.myself.app.saude.formatGrams
import com.myself.app.saude.formatHours
import com.myself.app.saude.formatSteps
import com.myself.app.treino.canResume
import com.myself.app.treino.ProgressScreen
import com.myself.app.treino.mensagemSimples
import com.myself.app.treino.nextWorkout
import com.myself.app.treino.findProgram
import com.myself.app.treino.planBuilder
import com.myself.app.treino.weekStrip
import com.myself.app.treino.TreinoScreen
import com.myself.app.treino.TreinoUi
import com.myself.app.ui.theme.Blue
import com.myself.app.ui.theme.DismissDialog
import com.myself.app.ui.theme.ListRow
import com.myself.app.ui.theme.Toast
import androidx.compose.foundation.verticalScroll
import com.myself.app.ui.theme.Muted
private enum class Destino(val label: String, val icon: DrawableResource) {
    HOJE("Hoje", Res.drawable.ic_nav_home),
    TREINO("Treino", Res.drawable.ic_fitness),
    NUTRI("Nutrição", Res.drawable.ic_nutri),
    PROGRESSO("Progresso", Res.drawable.ic_nav_chart),
    MAIS("Mais", Res.drawable.ic_layers),
}

@Composable
fun AppShell(
    health: UiState,
    treino: TreinoUi,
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
    onOpenPlans: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onStartPlan: (String, LocalDate) -> Unit,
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
    onClearTreinoBanner: () -> Unit = {},
    onImported: () -> Unit = {},
    onOpenEditor: () -> Unit = {},
    onPlansChanged: () -> Unit = {},
) {
    var destino by rememberSaveable { mutableStateOf(Destino.HOJE) }
    var definicoes by rememberSaveable { mutableStateOf(false) }
    var mente by rememberSaveable { mutableStateOf(false) }
    var mais by rememberSaveable { mutableStateOf<String?>(null) }
    val ctx = LocalPlatformContext.current
    var redePeople by remember { mutableStateOf<List<com.myself.app.rede.Person>>(emptyList()) }
    var redePerson by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Rede can change in its own tab, in Definições (backup) or from the home card.
    LaunchedEffect(destino, mais, definicoes) {
        if (destino == Destino.HOJE) {
            redePeople = withContext(Dispatchers.IO) { com.myself.app.rede.RedeStore(ctx.filesPath).list() }
        }
    }
    // Re-read after Definições closes, where the name can change (or a backup be imported).
    var profileName by remember { mutableStateOf("") }
    LaunchedEffect(definicoes) {
        if (!definicoes) {
            profileName = withContext(Dispatchers.IO) { ProfileStore(ctx.filesPath).read().name }
        }
    }
    val saudeModel: SaudeViewModel = viewModel { SaudeViewModel(ctx.appContext) }
    val saude by saudeModel.ui.collectAsStateWithLifecycle()
    val nutriModel: NutriViewModel = viewModel { NutriViewModel(ctx.appContext) }
    val nutri by nutriModel.ui.collectAsStateWithLifecycle()
    // The same model as the Tarefas screens, so the home card always shows what they show.
    val tarefasModel = tarefasModel()
    val tarefas by tarefasModel.ui.collectAsStateWithLifecycle()
    LaunchedEffect(treino.page) {
        if (treino.page == "sessao" || treino.page == "planos" || treino.page == "detalhe" || treino.page == "editor") {
            destino = Destino.TREINO
            definicoes = false
        }
    }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        nutriModel.refresh()
        onPauseOrDispose { }
    }
    val treinoSub = treino.page == "planos" || treino.page == "detalhe" || treino.page == "resumo"
    PlatformBackHandler(
        enabled = definicoes || (destino == Destino.MAIS && mais != null) || (destino == Destino.TREINO && treinoSub) || destino != Destino.HOJE,
    ) {
        when {
            definicoes -> definicoes = false
            destino == Destino.MAIS && mais != null -> mais = null
            destino == Destino.TREINO && treino.page == "detalhe" && treino.detailFrom == "planos" -> onOpenPlans()
            destino == Destino.TREINO && treinoSub -> onBackToList()
            else -> destino = Destino.HOJE
        }
    }
    // Tarefas is typed into all the time: without the bar, the page ends at the keyboard.
    val inTarefas = destino == Destino.MAIS && mais == "tarefas"
    val hideNav = definicoes || mente || inTarefas || treino.page == "sessao" || treino.page == "detalhe" || treino.page == "editor"
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = if (hideNav) WindowInsets.systemBars.union(WindowInsets.ime) else WindowInsets.statusBars.union(WindowInsets.ime),
        bottomBar = {
            if (!hideNav) {
                com.myself.app.ui.theme.NavBar(
                    items = Destino.entries.map { it.label to it.icon },
                    selected = Destino.entries.indexOf(destino),
                    onSelect = { index ->
                        definicoes = false
                        mais = null
                        destino = Destino.entries[index]
                    },
                )
            }
        },
    ) { padding ->
        androidx.compose.foundation.layout.Box(Modifier.padding(padding)) {
            if (mente) {
                MenteScreen(onClose = { mente = false })
            } else if (definicoes) {
                DefinicoesScreen(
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
                    onBack = { definicoes = false },
                    onImported = {
                        onImported()
                        nutriModel.refresh()
                        saudeModel.refresh()
                        tarefasModel.reload()
                    },
                )
            } else when (destino) {
                Destino.HOJE -> {
                    // No plan (a fresh install): the workout card suggests making one.
                    val program = treino.planId?.let { findProgram(it) }
                    val today = LisbonTime.today()
                    val builder = if (program == null) planBuilder() else null
                    val todayHealth = saude.days.find { it.date == today }
                    val yesterday = saude.days.find { it.date == today.minusDays(1) }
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
                    val week = weekStrip(program, treino.startDate, today, treino.history)
                        .takeIf { dots -> program != null || dots.any { it.state == "feito" } }
                        .orEmpty()
                    HomeScreen(
                        treino = program?.let { hojeTreino(it, treino, today) },
                        week = week,
                        greeting = greetingFor(profileName),
                        dateLabel = ptLongDate(today),
                        hoje = HojeSaude(
                            sleep = formatHours(yesterday?.sleep?.hours),
                            steps = formatSteps(todayHealth?.activity?.steps),
                            protein = formatGrams(todayHealth?.food?.proteinG),
                        ),
                        onPlans = {
                            onOpenPlans()
                            destino = Destino.TREINO
                        },
                        onCreatePlan = {
                            builder?.newPlan()
                            onOpenEditor()
                            destino = Destino.TREINO
                        },
                        onStart = {
                            onStartWorkout()
                            destino = Destino.TREINO
                        },
                        resume = canResume(treino.session) && treino.page != "sessao",
                        onResume = {
                            destino = Destino.TREINO
                            onResumeWorkout()
                        },
                        onSettings = { definicoes = true },
                        nasAlert = health.nasAlert,
                        onHealth = {
                            destino = Destino.MAIS
                            mais = "saude"
                        },
                        dia = diaDeHoje(program, treino, nutri, today),
                        menteNote = "Sessão do dia · cerca de 10 min",
                        onMente = { mente = true },
                        proxima = upcoming?.let {
                            ProximaRefeicao(
                                title = it.recipeName,
                                meta = "${upcomingMacros?.kcal?.toInt() ?: "—"} kcal · ${upcomingMacros?.protein_g?.toInt() ?: "—"} g",
                                image = upcomingRecipe?.imageFile,
                                fasting = fastingChip,
                            )
                        },
                        onMeal = {
                            upcoming?.let { nutriModel.openRecipe(it.recipeId, it.servings) }
                            destino = Destino.NUTRI
                        },
                        rede = if (redePeople.isEmpty()) null else RedeHoje(com.myself.app.rede.followUps(redePeople, today)),
                        onRede = {
                            destino = Destino.MAIS
                            mais = "rede"
                        },
                        onPerson = { id ->
                            redePerson = id
                            destino = Destino.MAIS
                            mais = "rede"
                        },
                        onContacted = { id ->
                            scope.launch {
                                redePeople = withContext(Dispatchers.IO) {
                                    val store = com.myself.app.rede.RedeStore(ctx.filesPath)
                                    store.list().firstOrNull { it.id == id }?.let { store.save(it.copy(lastContact = today.toString())) }
                                    store.list()
                                }
                            }
                        },
                        tarefas = tarefas.tasks.count { !it.done }.takeIf { it > 0 }?.let { open ->
                            TarefasCard(tarefasParaHoje(tarefas.tasks, com.myself.app.platform.localDateNow()), open)
                        },
                        onTarefas = {
                            tarefasModel.openStart()
                            destino = Destino.MAIS
                            mais = "tarefas"
                        },
                        onTarefa = { id ->
                            tarefasModel.openFromHome(id)
                            destino = Destino.MAIS
                            mais = "tarefas"
                        },
                        onTarefaDone = { id -> tarefasModel.toggle(id) },
                    )
                }
                Destino.TREINO -> TreinoScreen(
                    state = treino,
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
                    onOpenPlans = onOpenPlans,
                    onOpenDetail = onOpenDetail,
                    onStartPlan = onStartPlan,
                    onOpenEditor = onOpenEditor,
                    onPlansChanged = onPlansChanged,
                )
                Destino.NUTRI -> NutriTab(nutriModel)
                Destino.MAIS -> when (mais) {
                    "saude" -> SaudeTab(onClose = { mais = null })
                    "tarefas" -> TarefasTab(
                        onClose = { mais = null },
                        // A task opened from the home card closes back to it.
                        onReturnHome = {
                            mais = null
                            destino = Destino.HOJE
                        },
                    )
                    "rede" -> {
                        val open = redePerson
                        RedeTab(onClose = { mais = null }, openPersonId = open)
                        // Opened once from the home card; later visits start on the list.
                        LaunchedEffect(open) { redePerson = null }
                    }
                    else -> MaisScreen(
                        onTarefas = {
                            tarefasModel.openStart()
                            mais = "tarefas"
                        },
                        tarefasNote = tarefas.tasks.count { !it.done }.takeIf { it > 0 }?.let { if (it == 1) "1 tarefa por fazer" else "$it tarefas por fazer" },
                        onSaude = { mais = "saude" },
                        onRede = { mais = "rede" },
                        onMente = { mente = true },
                        onDefinicoes = { definicoes = true },
                        syncNote = syncNote(health),
                        syncError = health.nasAlert != null,
                    )
                }
                Destino.PROGRESSO -> ProgressScreen(
                    history = treino.history,
                    program = treino.planId?.let { findProgram(it) },
                    start = treino.startDate,
                    onStart = {
                        onStartWorkout()
                        destino = Destino.TREINO
                    },
                )
            }
            // Workout notes (lighter session, plan changed, NAS restore) share the toast; the summary shows its own.
            val treinoNote = treino.banner?.takeIf { treino.page != "resumo" && treino.page != "sessao" && !treino.showSummary && !mente && !definicoes }
            val healthNote = health.banner?.let { mensagemSimples(it) }
            Toast(
                message = healthNote ?: treinoNote,
                onDismiss = if (healthNote != null) onClearBanner else onClearTreinoBanner,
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
        ) { ColumnDialog(mensagemSimples(prompt.message), code) { code = it } }
    }
}

@Composable
internal fun MaisScreen(
    onSaude: () -> Unit,
    onRede: () -> Unit,
    onMente: () -> Unit,
    onDefinicoes: () -> Unit,
    syncNote: String? = null,
    syncError: Boolean = false,
    onTarefas: () -> Unit = {},
    /** How many tasks are open, once there are some. */
    tarefasNote: String? = null,
) {
    Column(
        Modifier
            .verticalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Mais", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        ListRow("Tarefas", detail = tarefasNote ?: "Projetos, prazos e o que há para fazer", icon = Res.drawable.ic_tasks, tint = com.myself.app.ui.theme.TaskStart, onClick = onTarefas)
        ListRow("Saúde", detail = "Sono, atividade, coração e corpo", icon = Res.drawable.ic_health, tint = com.myself.app.ui.theme.HeartStart, onClick = onSaude)
        ListRow("Mente", detail = "Sessão do dia e exercícios", icon = Res.drawable.ic_mente, tint = com.myself.app.ui.theme.Lilac, onClick = onMente)
        ListRow("Rede", detail = "Pessoas e contactos", icon = Res.drawable.ic_rede, tint = com.myself.app.ui.theme.BodyStart, onClick = onRede)
        ListRow(
            "Definições",
            detail = syncNote ?: "Perfil, NAS, lembretes e cópia",
            icon = Res.drawable.ic_settings,
            tint = if (syncError) com.myself.app.ui.theme.HeartStart else com.myself.app.ui.theme.Lime,
            onClick = onDefinicoes,
        )
    }
}

/** One line for Mais: when the NAS last answered, or why it did not. Null without a NAS. */
internal fun syncNote(health: UiState): String? = when {
    !health.settingsComplete -> null
    health.lastError != null -> "NAS: ${mensagemSimples(health.lastError)}"
    health.pendingCount > 0 -> "NAS: ${health.pendingCount} dias por enviar"
    health.lastSuccess != null -> "NAS em dia"
    else -> null
}

/** Today's (or the next) session of the active plan, for the workout card on Hoje. */
private fun hojeTreino(program: com.myself.app.treino.TrainingProgram, treino: TreinoUi, today: LocalDate): HojeTreino {
    val next = nextWorkout(program, treino.startDate, today)
    val nextDay = program.days.first { it.id == next.dayId }
    val shown = program.days.firstOrNull { it.id == treino.day } ?: nextDay
    // Plans with harder versions in later phases show that week's exercises.
    val shownWeek = if (shown.id == treino.day) treino.week else next.week
    val shownExercises = com.myself.app.treino.exercisesFor(program, shown.id, shownWeek)
    return HojeTreino(
        plan = program,
        sessionTitle = shown.label,
        heroGif = com.myself.app.treino.heroGif(shownExercises),
        exerciseCount = shownExercises.size,
        sessionDuration = com.myself.app.treino.durationLabel(
            com.myself.app.treino.sessionSeconds(program, shownWeek, shownExercises, light = shown.id == treino.day && treino.light),
        ),
        nextWhen = if (next.date == today) "Hoje · ${nextDay.label}" else "${ptWeekday(next.date)} · ${nextDay.label}",
    )
}

/** Today's to-dos: the workout (with a plan that trains today) and the meals. */
private fun diaDeHoje(
    program: com.myself.app.treino.TrainingProgram?,
    treino: TreinoUi,
    nutri: com.myself.app.nutri.NutriUi,
    today: LocalDate,
): List<DiaLinha> {
    val lines = mutableListOf<DiaLinha>()
    val slot = program?.let { com.myself.app.treino.slotOn(it, treino.startDate, today) }
    if (slot != null) {
        val done = treino.history.any { it.finishedAt != null && it.date == today.toString() && it.day == slot.dayId } ||
            (treino.session.finishedAt != null && treino.session.date == today.toString() && treino.session.day == slot.dayId)
        lines += DiaLinha("Treino", done)
    }
    val plan = nutri.plan
    if (plan != null) {
        com.myself.app.nutri.agenda(plan, today, nutri.todayChoice).forEach { meal ->
            lines += DiaLinha(meal.title.ifBlank { meal.recipeName }, meal.key in nutri.eaten)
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
