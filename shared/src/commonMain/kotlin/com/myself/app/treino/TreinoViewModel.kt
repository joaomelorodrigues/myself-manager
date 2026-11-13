package com.myself.app.treino

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myself.app.export.LisbonTime
import com.myself.app.health.healthGateway
import com.myself.app.notify.AppVisibility
import com.myself.app.notify.NoticeChannel
import com.myself.app.notify.Notifier
import com.myself.app.notify.ReminderPrefs
import com.myself.app.notify.ReminderScheduler
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.elapsedRealtimeMillis
import com.myself.app.platform.filesPath
import com.myself.app.platform.plusDays
import com.myself.app.platform.plusWeeks
import com.myself.app.platform.vibrate
import com.myself.app.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlin.time.Instant

data class TreinoUi(
    val week: Int = 1,
    val day: String = "",
    /**
     * The active plan, or null when there is none (a fresh install starts so, and deleting the
     * active plan of yours comes back to it): Hoje and Treino then suggest making a plan.
     */
    val planId: String? = null,
    val planName: String = "",
    val startDate: LocalDate = PLAN_START,
    val detailPlanId: String? = null,
    /** Where the plan page was opened from ("lista" or "planos"), so closing it goes back there. */
    val detailFrom: String = "lista",
    val date: LocalDate = PLAN_START,
    val phaseName: String = "",
    val light: Boolean = false,
    val session: TreinoSession = placeholderSession(),
    val readiness: Readiness = Readiness(null, null, null),
    val hrvText: String = "",
    val hrText: String = "",
    val hints: Map<String, String> = emptyMap(),
    val restLabel: String? = null,
    val restLeft: Int? = null,
    val restPaused: Boolean = false,
    /** The timed set being counted down, if any. */
    val work: WorkTimer? = null,
    val history: List<TreinoSession> = emptyList(),
    val page: String = "lista",
    val exerciseIndex: Int = 0,
    val showSummary: Boolean = false,
    val banner: String? = null,
    val busy: Boolean = false,
)

/** There is a plan to train. Without one, Hoje and Treino suggest making one or picking a ready one. */
val TreinoUi.hasPlan: Boolean get() = planId != null

/** What the screen holds before the plan's session is opened, and while there is no plan. */
private fun placeholderSession() =
    TreinoSession(date = PLAN_START.toString(), week = 1, day = "", planId = "", planName = "")

/** Pages about today's session; without a plan they give way to the list (the "no plan" card). */
private val TODAY_PAGES = setOf("hoje", "lista", "sessao", "resumo")

/** Said once when the active plan went away (deleted): calm, the history is all there. */
internal const val NO_PLAN_NOTE = "Ficaste sem plano ativo. Os treinos feitos ficam no histórico; cria ou escolhe outro quando quiseres."

/** Said once after a plan that left the library was replaced by the new one. Nothing is lost, so nothing alarming. */
internal fun replacedPlanNote(program: TrainingProgram): String =
    "O teu plano passou a ser ${program.name}. Os treinos feitos ficam no histórico."

class TreinoViewModel(private val app: PlatformContext) : ViewModel() {
    private val store = TreinoStore(app.filesPath)
    private val gateway = healthGateway(app)
    private val _ui = MutableStateFlow(TreinoUi())
    val ui: StateFlow<TreinoUi> = _ui.asStateFlow()
    private var restJob: Job? = null
    private var workJob: Job? = null

    init {
        // Your plans, read fresh at start: the active plan may be one of them.
        CustomPlanRegistry.reload(app.filesPath)
        val current = current()
        if (current == null) {
            showNoPlan()
        } else {
            val (active, program) = current
            val pick = pickSession(program, active.startDate(), LisbonTime.today())
            open(pick.week, pick.dayId, announce = false)
            noteReplacedPlan(active, program)
            prefetchAnimations(program)
        }
        viewModelScope.launch {
            val restored = withContext(Dispatchers.IO) {
                runCatching { restoreTreinos(app) }.getOrDefault(0)
            }
            if (restored > 0) {
                open(_ui.value.week, _ui.value.day, announce = false)
                _ui.update { it.copy(banner = "Recuperados $restored treinos que já estavam no NAS.") }
            }
            refreshSleep()
        }
    }

    /** Re-reads plan and history from disk, e.g. after onboarding or a backup import. */
    fun reload() {
        stopRest()
        stopWork()
        val (active, program) = current() ?: run {
            showNoPlan(page = "lista")
            return
        }
        val pick = pickSession(program, active.startDate(), LisbonTime.today())
        _ui.update { it.copy(session = placeholderSession()) }
        open(pick.week, pick.dayId, announce = false)
        _ui.update { it.copy(page = "lista", showSummary = false, exerciseIndex = 0) }
        noteReplacedPlan(active, program)
    }

    /** The active plan and its program, or null without a plan. Never the gym plan in its place. */
    private fun current(): Pair<ActivePlan, TrainingProgram>? {
        val active = store.readActive() ?: return null
        val program = active.program() ?: return null
        return active to program
    }

    /**
     * No plan to train: Hoje and Treino suggest making one or picking a ready one. The history
     * stays, and a page other than today's (the library, a plan's page, the editor) stays open.
     */
    private fun showNoPlan(page: String? = null) {
        _ui.update {
            it.copy(
                planId = null,
                planName = "",
                week = 1,
                day = "",
                phaseName = "",
                light = false,
                session = placeholderSession(),
                hints = emptyMap(),
                exerciseIndex = 0,
                showSummary = false,
                history = store.list().filter { item -> item.finishedAt != null },
                page = page ?: if (it.page in TODAY_PAGES) "lista" else it.page,
            )
        }
    }

    /** After an old plan moved to the new one (TreinoStore.readActive), tell the person once. */
    private fun noteReplacedPlan(active: ActivePlan, program: TrainingProgram) {
        if (active.replaced == null) return
        store.writeActive(active.copy(replaced = null))
        _ui.update { it.copy(banner = replacedPlanNote(program)) }
    }

    fun mostrarPlanos() {
        _ui.update { it.copy(page = "planos", showSummary = false) }
    }

    fun abrirPlano(id: String) {
        _ui.update {
            val from = when (it.page) {
                "planos" -> "planos"
                "editor", "detalhe" -> it.detailFrom
                else -> "lista"
            }
            it.copy(page = "detalhe", detailPlanId = id, detailFrom = from, showSummary = false)
        }
    }

    fun comecarPlano(id: String, start: LocalDate) {
        val program = findProgram(id) ?: return
        store.writeActive(ActivePlan(id, start.toString()))
        val pick = pickSession(program, start, maxOf(start, LisbonTime.today()))
        open(pick.week, pick.dayId, announce = false)
        _ui.update { it.copy(page = "lista", banner = "Plano ativo: ${program.name}. O histórico anterior mantém-se.") }
        prefetchAnimations(program)
    }

    /** "Criar o meu plano": the editor page (its content lives in PlanBuilderViewModel). */
    fun abrirEditor() {
        _ui.update { it.copy(page = "editor", showSummary = false) }
    }

    /**
     * A plan of yours was saved, deleted or imported. The active plan may have changed: today's
     * session is rebuilt from it unless it already started, and the page stays where it is.
     */
    fun refreshPlan() {
        val state = _ui.value
        val (active, program) = current() ?: run {
            showNoPlan()
            // The active plan was deleted: say so once, calmly.
            if (state.planId != null) _ui.update { it.copy(banner = NO_PLAN_NOTE) }
            runCatching { ReminderScheduler.reschedule(app) }
            return
        }
        val start = active.startDate()
        val sameDay = state.planId == program.id && program.days.any { it.id == state.day } && state.startDate == start
        val (week, day) = if (sameDay) state.week to state.day else pickSession(program, start, LisbonTime.today()).let { it.week to it.dayId }
        if (state.session.startedAt == null && state.session.finishedAt == null) {
            _ui.update { it.copy(session = placeholderSession()) }
        }
        val page = state.page
        open(week, day, announce = false)
        _ui.update { it.copy(page = page) }
        runCatching { ReminderScheduler.reschedule(app) }
    }

    /** A plan of yours: its animations are downloaded in the background, for workouts without internet. */
    private fun prefetchAnimations(program: TrainingProgram) {
        if (!program.custom) return
        val gifs = program.days.flatMap { day -> day.exercises.map { it.gif } }
        runCatching { ExerciseGifs.cache(app).prefetchInBackground(program.id, gifs) }
    }

    fun open(week: Int, day: String, announce: Boolean = true) {
        if (week != _ui.value.week || day != _ui.value.day) stopWork()
        val shown = _ui.value.session
        if (shown.finishedAt == null && shown.exercises.any { ex -> ex.sets.any { it.done || it.kg != null } }) {
            store.save(shown)
        }
        val (active, program) = current() ?: run {
            showNoPlan()
            return
        }
        val start = active.startDate()
        val date = dateOf(program, start, week, day)
        val existing = store.find(date.toString(), day)?.takeIf { it.planId == program.id }
            ?: replacedSessionOn(date, program)
        val session = existing ?: prefilled(date, week, day, light = false, program)
        _ui.update {
            it.copy(
                week = week,
                day = day,
                date = date,
                planId = program.id,
                planName = program.name,
                startDate = start,
                phaseName = phaseFor(program, week).name,
                light = session.light,
                session = session,
                hints = hintsFor(session),
                history = store.list().filter { item -> item.finishedAt != null },
                page = "hoje",
                banner = if (announce) null else it.banner,
                hrvText = session.hrvMs?.let { value -> formatKg(value) }.orEmpty(),
                hrText = session.restingHr?.toString().orEmpty(),
            )
        }
        viewModelScope.launch { refreshSleep() }
    }

    /**
     * A workout already finished on [date] with a plan the active one replaced: on the day the plan
     * changed, that day shows as done (its summary) instead of offering the session again.
     */
    private fun replacedSessionOn(date: LocalDate, program: TrainingProgram): TreinoSession? =
        store.list().firstOrNull {
            it.date == date.toString() && it.finishedAt != null && it.planId != program.id && currentPlanId(it.planId) == program.id
        }

    fun show(page: String) {
        _ui.update { it.copy(page = page, history = store.list().filter { item -> item.finishedAt != null }) }
    }

    fun setLight(light: Boolean) {
        val state = _ui.value
        if (state.session.finishedAt != null) return
        val session = resize(state.session, state.week, state.day, light)
        store.save(session)
        _ui.update { it.copy(light = light, session = session, hints = hintsFor(session)) }
    }

    fun voltarLista() {
        // The summary already showed where the workout was saved; do not repeat it as a toast.
        _ui.update { it.copy(page = "lista", showSummary = false, banner = if (it.showSummary || it.page == "resumo") null else it.banner) }
    }

    fun clearBanner() {
        _ui.update { it.copy(banner = null) }
    }

    fun retomar() {
        if (!canResume(_ui.value.session)) return
        _ui.update { it.copy(page = "sessao", showSummary = false) }
    }

    fun cancelar() {
        stopRest()
        stopWork()
        val state = _ui.value
        val session = state.session
        if (session.finishedAt == null) store.discard(session)
        val program = state.planId?.let(::findProgram) ?: run {
            showNoPlan(page = "lista")
            return
        }
        val fresh = prefilled(state.date, state.week, state.day, light = false, program)
        _ui.update {
            it.copy(
                session = fresh.copy(startedAt = null, finishedAt = null),
                light = false,
                page = "lista",
                showSummary = false,
                exerciseIndex = 0,
                restLeft = null,
                restLabel = null,
                banner = null,
            )
        }
    }

    /** Today's session. Without a plan (a reminder tapped, Progresso) Treino shows the "no plan" card. */
    fun comecar() {
        val (active, program) = current() ?: run {
            showNoPlan(page = "lista")
            return
        }
        val pick = pickSession(program, active.startDate(), LisbonTime.today())
        open(pick.week, pick.dayId, announce = false)
        val current = _ui.value.session
        if (current.finishedAt != null) {
            _ui.update { it.copy(page = "resumo", exerciseIndex = 0, showSummary = true) }
            return
        }
        val session = current.copy(startedAt = current.startedAt ?: LisbonTime.format(Clock.System.now()))
        store.save(session)
        _ui.update { it.copy(session = session, page = "sessao", exerciseIndex = 0, showSummary = false) }
    }

    fun focar(index: Int) {
        val last = (_ui.value.session.exercises.size - 1).coerceAtLeast(0)
        _ui.update { it.copy(page = "sessao", exerciseIndex = index.coerceIn(0, last), showSummary = false) }
    }

    fun toggleSet(exerciseIndex: Int, setIndex: Int) {
        val state = _ui.value
        val before = state.session
        val focus = state.exerciseIndex
        val wasDone = before.exercises.getOrNull(exerciseIndex)?.sets?.getOrNull(setIndex)?.done == true
        val program = state.planId?.let(::findProgram) ?: return
        val plan = before.exercises.getOrNull(exerciseIndex)?.let { planFor(program, state.day, it, state.week) }
        val dose = plan?.let { prescriptionFor(program, state.week, it, state.light) }
        // A timed set records its seconds when ticked, and forgets them when unticked.
        val timedTotal = dose?.let { timedWork(it.reps)?.total }
        edit(exerciseIndex) { exercise ->
            exercise.copy(
                sets = exercise.sets.mapIndexed { index, set ->
                    if (index != setIndex) {
                        set
                    } else {
                        val done = !set.done
                        set.copy(done = done, seconds = if (timedTotal == null) set.seconds else if (done) timedTotal else null)
                    }
                },
            )
        }
        val after = _ui.value.session
        val nowDone = after.exercises.getOrNull(exerciseIndex)?.sets?.getOrNull(setIndex)?.done == true
        val nextFocus = focusAfterToggle(before, after, exerciseIndex, setIndex, focus)
        if (nextFocus != focus) _ui.update { it.copy(exerciseIndex = nextFocus) }
        // Ticked by hand while its countdown runs: the countdown is no longer needed.
        _ui.value.work?.let { work -> if (work.exercise == exerciseIndex && work.set == setIndex) stopWork() }
        if (!wasDone && nowDone) {
            vibrate()
            // The library's treadmill walk has no rest; in a plan of yours the rest you wrote counts.
            if (plan != null && dose != null && (program.custom || plan.id != "3666")) startRest(dose.rest)
        }
    }

    /** Counts down the timed set [setIndex] of [exerciseIndex]; at zero the set is ticked and the rest starts. */
    fun startWork(exerciseIndex: Int, setIndex: Int) {
        val state = _ui.value
        if (state.session.finishedAt != null) return
        val logged = state.session.exercises.getOrNull(exerciseIndex) ?: return
        if (setIndex !in logged.sets.indices) return
        val program = state.planId?.let(::findProgram) ?: return
        val plan = planFor(program, state.day, logged, state.week) ?: return
        val work = timedWork(prescriptionFor(program, state.week, plan, state.light).reps) ?: return
        stopRest()
        if (state.session.startedAt == null) edit(exerciseIndex) { it }
        runWork(WorkTimer(exerciseIndex, setIndex, left = work.total, total = work.total, sides = work.sides))
    }

    /** Pauses the running countdown, or resumes a paused one. */
    fun pauseWork() {
        val work = _ui.value.work ?: return
        if (work.paused) {
            runWork(work)
        } else {
            workJob?.cancel()
            _ui.update { it.copy(work = work.copy(paused = true)) }
        }
    }

    /** Stops the countdown without ticking the set. */
    fun stopWork() {
        workJob?.cancel()
        workJob = null
        if (_ui.value.work != null) _ui.update { it.copy(work = null) }
    }

    /** Same clock as the rest timer (elapsedRealtime), so a locked screen does not stall the count. */
    private fun runWork(timer: WorkTimer) {
        workJob?.cancel()
        val endsAt = elapsedRealtimeMillis() + timer.left * 1000L
        _ui.update { it.copy(work = timer.copy(paused = false), exerciseIndex = timer.exercise) }
        workJob = viewModelScope.launch {
            var left = timer.left
            while (left > 0) {
                val untilTick = ((endsAt - elapsedRealtimeMillis()) % 1000L).let { if (it <= 0L) 1000L else it }
                delay(untilTick)
                val sideBefore = _ui.value.work?.side
                left = restSecondsLeft(endsAt, elapsedRealtimeMillis())
                _ui.update { state -> state.copy(work = state.work?.copy(left = left)) }
                // Halfway through a "por lado" set: time to switch sides.
                if (sideBefore == 1 && _ui.value.work?.side == 2) vibrate()
            }
            workJob = null
            _ui.update { it.copy(work = null) }
            val done = _ui.value.session.exercises.getOrNull(timer.exercise)?.sets?.getOrNull(timer.set)?.done == true
            if (done) vibrate() else toggleSet(timer.exercise, timer.set)
        }
    }

    fun adicionarSerie(exerciseIndex: Int) {
        val next = withExtraSet(_ui.value.session, exerciseIndex)
        if (next == _ui.value.session) return
        val added = next.exercises.getOrNull(exerciseIndex) ?: return
        edit(exerciseIndex) { added }
    }

    fun saltar() {
        val state = _ui.value
        val next = state.exerciseIndex + 1
        if (next < state.session.exercises.size) focar(next)
    }

    fun setKg(exerciseIndex: Int, setIndex: Int, text: String) {
        val kg = text.replace(',', '.').toDoubleOrNull()
        edit(exerciseIndex) { exercise ->
            exercise.copy(sets = exercise.sets.mapIndexed { index, set ->
                if (index == setIndex) set.copy(kg = kg) else set
            })
        }
    }

    fun bumpKg(exerciseIndex: Int, setIndex: Int, delta: Double) {
        val current = _ui.value.session.exercises.getOrNull(exerciseIndex)?.sets?.getOrNull(setIndex)?.kg ?: 0.0
        val next = (current + delta).coerceAtLeast(0.0)
        setKg(exerciseIndex, setIndex, if (next == 0.0) "" else next.toString())
    }

    fun bumpReps(exerciseIndex: Int, setIndex: Int, delta: Int) {
        val current = _ui.value.session.exercises.getOrNull(exerciseIndex)?.sets?.getOrNull(setIndex)?.reps ?: 0
        val next = (current + delta).coerceAtLeast(0)
        setReps(exerciseIndex, setIndex, if (next == 0) "" else next.toString())
    }

    fun setReps(exerciseIndex: Int, setIndex: Int, text: String) {
        val reps = text.toIntOrNull()
        edit(exerciseIndex) { exercise ->
            exercise.copy(sets = exercise.sets.mapIndexed { index, set ->
                if (index == setIndex) set.copy(reps = reps) else set
            })
        }
    }

    fun setHrv(text: String) {
        val value = text.replace(',', '.').toDoubleOrNull()
        val session = _ui.value.session.copy(hrvMs = value)
        _ui.update { it.copy(hrvText = text, session = session, readiness = readiness(it.readiness.sleepHours, value, session.restingHr)) }
    }

    fun setHr(text: String) {
        val value = text.toIntOrNull()
        val session = _ui.value.session.copy(restingHr = value)
        _ui.update { it.copy(hrText = text, session = session, readiness = readiness(it.readiness.sleepHours, session.hrvMs, value)) }
    }

    fun setNotes(text: String) {
        val session = _ui.value.session.copy(notes = text)
        if (session.startedAt != null) store.save(session)
        _ui.update { it.copy(session = session) }
    }

    fun startRest(rest: String) {
        val total = restSeconds(rest) ?: return
        _ui.update { it.copy(restLabel = rest) }
        runRest(total)
    }

    /**
     * Counts down against an end time on the elapsedRealtime clock, which keeps running in deep sleep.
     * A plain `delay(1000)` loop stalls while the screen is off and comes back showing time still left.
     */
    private fun runRest(seconds: Int) {
        restJob?.cancel()
        val endsAt = elapsedRealtimeMillis() + seconds * 1000L
        _ui.update { it.copy(restLeft = seconds, restPaused = false) }
        if (ReminderPrefs.restEnabled(app)) {
            ReminderScheduler.scheduleRest(app, seconds)
        }
        restJob = viewModelScope.launch {
            var left = seconds
            while (left > 0) {
                val untilTick = ((endsAt - elapsedRealtimeMillis()) % 1000L).let { if (it <= 0L) 1000L else it }
                delay(untilTick)
                left = restSecondsLeft(endsAt, elapsedRealtimeMillis())
                _ui.update { state -> state.copy(restLeft = left) }
            }
            // The alarm is left alone: it shows the notification when the app is in the background.
            if (AppVisibility.visible) vibrate()
            _ui.update { it.copy(restLeft = null, restLabel = null, restPaused = false) }
        }
    }

    /** Pauses a running rest timer, or resumes a paused one from where it stopped. */
    fun pauseRest() {
        val state = _ui.value
        val left = state.restLeft ?: return
        if (state.restPaused) {
            runRest(left)
        } else {
            restJob?.cancel()
            ReminderScheduler.cancelRest(app)
            _ui.update { it.copy(restPaused = true) }
        }
    }

    fun addRest(seconds: Int) {
        val state = _ui.value
        val left = state.restLeft ?: return
        val next = (left + seconds).coerceAtLeast(1)
        if (state.restPaused) _ui.update { it.copy(restLeft = next) } else runRest(next)
    }

    fun stopRest() {
        restJob?.cancel()
        ReminderScheduler.cancelRest(app)
        _ui.update { it.copy(restLeft = null, restLabel = null, restPaused = false) }
    }

    fun finish(walk: Boolean) {
        stopRest()
        stopWork()
        val state = _ui.value
        val now = LisbonTime.format(Clock.System.now())
        val started = state.session.startedAt ?: now
        val minutes = if (walk) 35 else elapsedMinutes(started)
        val session = state.session.copy(
            light = state.light,
            walkInstead = walk,
            startedAt = started,
            finishedAt = now,
            durationMinutes = minutes,
            notes = if (walk && state.session.notes.isBlank()) "Caminhada 30–40 min" else state.session.notes,
            sleepHours = state.readiness.sleepHours,
        )
        store.save(session)
        _ui.update { it.copy(session = session, busy = true, showSummary = true, page = "resumo", banner = "A guardar no telemóvel…") }
        runCatching { ReminderScheduler.reschedule(app) }
        viewModelScope.launch {
            val nasReady = withContext(Dispatchers.IO) {
                runCatching { SettingsRepository(app).get().isComplete }.getOrDefault(false)
            }
            val sent = withContext(Dispatchers.IO) {
                runCatching { uploadPendingTreinos(app) }
            }
            val outcome = finishOutcome(nasReady, sent.getOrNull(), sent.exceptionOrNull()?.message)
            if (nasReady && ReminderPrefs.nasEnabled(app)) {
                Notifier.show(
                    app,
                    14,
                    outcome.title,
                    outcome.body,
                    openWorkout = false,
                    channel = NoticeChannel.TREINO,
                )
            }
            val banner = outcome.banner
            _ui.update {
                it.copy(
                    busy = false,
                    banner = banner,
                    session = store.find(session.date, session.day) ?: session,
                    history = store.list().filter { item -> item.finishedAt != null },
                )
            }
        }
    }

    private fun edit(exerciseIndex: Int, block: (LoggedExercise) -> LoggedExercise) {
        val state = _ui.value
        if (state.session.finishedAt != null) return
        val exercises = state.session.exercises.toMutableList()
        if (exerciseIndex !in exercises.indices) return
        exercises[exerciseIndex] = block(exercises[exerciseIndex])
        val started = state.session.startedAt ?: LisbonTime.format(Clock.System.now())
        val session = state.session.copy(exercises = exercises, startedAt = started, light = state.light)
        store.save(session)
        _ui.update { it.copy(session = session, hints = hintsFor(session)) }
    }

    private suspend fun refreshSleep() {
        val morning = _ui.value.date
        val hours = withContext(Dispatchers.IO) {
            runCatching { gateway.readNightSleepHours(morning) }.getOrNull()
        }
        _ui.update { state ->
            val ready = readiness(hours, state.session.hrvMs, state.session.restingHr)
            val suggest = ready.suggestLight && !state.session.light && state.session.finishedAt == null
            state.copy(
                readiness = ready,
                session = state.session.copy(sleepHours = hours),
                light = if (suggest) true else state.light,
                banner = when {
                    ready.suggestWalk && !state.readiness.suggestWalk -> "Dois sinais de cansaço. Uma caminhada de 30–40 min chega melhor."
                    suggest -> "Dormiste menos de 6 h. A versão leve está ligada."
                    else -> state.banner
                },
            ).let { updated ->
                if (suggest) updated.copy(session = resize(updated.session, updated.week, updated.day, true)) else updated
            }
        }
    }

    private fun readiness(sleep: Double?, hrv: Double?, hr: Int?) = Readiness(sleep, hrv, hr)

    private fun hintsFor(session: TreinoSession): Map<String, String> {
        val history = store.list().filter { it.finishedAt != null && !(it.date == session.date && it.day == session.day) }
        val program = programById(session.planId)
        if (program.days.none { it.id == session.day }) return emptyMap()
        return session.exercises.mapNotNull { logged ->
            val exercise = planFor(program, session.day, logged, session.week) ?: return@mapNotNull null
            val rx = prescriptionFor(program, session.week, exercise, session.light)
            val previous = lastLoads(history, logged.id)
            val hint = progressionHint(exercise, rx.reps, previous) ?: return@mapNotNull null
            logged.id to hint.message
        }.toMap()
    }

    private fun prefilled(date: LocalDate, week: Int, day: String, light: Boolean, program: TrainingProgram): TreinoSession {
        val blank = blankSession(date, week, day, light, program)
        val history = store.list()
        return blank.copy(
            exercises = blank.exercises.map { logged ->
                val prior = lastLoads(history, logged.id)
                // Timed sets carry no reps; a set with no earlier value keeps the plan's starting reps.
                val timed = planFor(program, day, logged, week)?.timed == true
                if (prior.isEmpty()) logged else logged.copy(
                    sets = logged.sets.mapIndexed { index, set ->
                        val previous = prior.getOrNull(index)
                        set.copy(kg = previous?.kg, reps = if (timed) null else previous?.reps ?: set.reps)
                    },
                )
            },
        )
    }

    private fun resize(session: TreinoSession, week: Int, day: String, light: Boolean): TreinoSession {
        val program = programById(session.planId)
        val exercises = session.exercises.map { logged ->
            val plan = planFor(program, day, logged, week)
            val count = if (plan == null) logged.sets.size else prescriptionFor(program, week, plan, light).sets
            // At home a new set starts from the reps of the last one; gym sets start empty.
            val seed = if (program.home) LoggedSet(reps = logged.sets.lastOrNull()?.reps) else LoggedSet()
            val sets = when {
                logged.sets.size == count -> logged.sets
                logged.sets.size > count -> logged.sets.take(count)
                else -> logged.sets + List(count - logged.sets.size) { seed }
            }
            logged.copy(sets = sets)
        }
        return session.copy(light = light, exercises = exercises)
    }

    private fun vibrate() {
        runCatching { app.vibrate(45) }
    }

    private fun elapsedMinutes(startedIso: String): Int {
        val started = runCatching { Instant.parse(startedIso) }.getOrNull() ?: return 0
        val minutes = (Clock.System.now() - started).inWholeMinutes.toInt()
        return minutes.coerceAtLeast(1)
    }

    companion object {
        fun dateFor(week: Int, day: DayKey): LocalDate {
            val monday = PLAN_START.plusWeeks((week - 1).toLong())
            val offset = when (day) {
                DayKey.A -> 0L
                DayKey.B -> 2L
                DayKey.C -> 4L
                DayKey.Z -> 5L
            }
            return monday.plusDays(offset)
        }
    }
}
