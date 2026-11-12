package com.myself.app.treino

import android.app.Application
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.myself.app.export.LisbonTime
import com.myself.app.notify.Notifier
import com.myself.app.notify.ReminderPrefs
import com.myself.app.notify.ReminderScheduler
import com.myself.app.health.HealthConnectGateway
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

data class TreinoUi(
    val week: Int = 1,
    val day: String = "A",
    val planId: String = "corpo-12",
    val planName: String = "Corpo inteiro 12 semanas",
    val startDate: LocalDate = PLAN_START,
    val detailPlanId: String? = null,
    val date: LocalDate = PLAN_START,
    val phaseName: String = "",
    val light: Boolean = false,
    val session: TreinoSession = TreinoSession(date = PLAN_START.toString(), week = 1, day = "A"),
    val readiness: Readiness = Readiness(null, null, null),
    val hrvText: String = "",
    val hrText: String = "",
    val hints: Map<String, String> = emptyMap(),
    val restLabel: String? = null,
    val restLeft: Int? = null,
    val restPaused: Boolean = false,
    val history: List<TreinoSession> = emptyList(),
    val page: String = "lista",
    val exerciseIndex: Int = 0,
    val showSummary: Boolean = false,
    val banner: String? = null,
    val busy: Boolean = false,
    val tennis: Set<DayOfWeek> = emptySet(),
)

class TreinoViewModel(app: Application) : AndroidViewModel(app) {
    private val store = TreinoStore(app.filesDir)
    private val gateway = HealthConnectGateway(app)
    private val _ui = MutableStateFlow(TreinoUi())
    val ui: StateFlow<TreinoUi> = _ui.asStateFlow()
    private var restJob: Job? = null

    init {
        val active = store.readActive()
        val program = programById(active.planId)
        val start = runCatching { LocalDate.parse(active.start) }.getOrDefault(PLAN_START)
        val tennis = TennisPrefs.days(getApplication())
        val pick = pickSession(program, start, LisbonTime.today(), tennis)
        open(pick.week, pick.dayId, announce = false)
        viewModelScope.launch {
            val restored = withContext(Dispatchers.IO) {
                runCatching { restoreTreinos(getApplication()) }.getOrDefault(0)
            }
            if (restored > 0) {
                open(_ui.value.week, _ui.value.day, announce = false)
                _ui.update { it.copy(banner = "Recuperados $restored treinos que já estavam no NAS.") }
            }
            refreshSleep()
        }
    }

    fun setTennis(days: Set<DayOfWeek>) {
        TennisPrefs.save(getApplication(), days)
        ReminderScheduler.reschedule(getApplication())
        val active = store.readActive()
        val program = programById(active.planId)
        val start = runCatching { LocalDate.parse(active.start) }.getOrDefault(PLAN_START)
        val pick = pickSession(program, start, LisbonTime.today(), days)
        open(pick.week, pick.dayId, announce = false)
        _ui.update { it.copy(tennis = days, page = "lista") }
    }

    /** Re-reads plan, tennis days and history from disk, e.g. after onboarding or a backup import. */
    fun reload() {
        stopRest()
        val active = store.readActive()
        val program = programById(active.planId)
        val start = runCatching { LocalDate.parse(active.start) }.getOrDefault(PLAN_START)
        val tennis = TennisPrefs.days(getApplication())
        val pick = pickSession(program, start, LisbonTime.today(), tennis)
        _ui.update { it.copy(session = TreinoSession(date = PLAN_START.toString(), week = 1, day = "A")) }
        open(pick.week, pick.dayId, announce = false)
        _ui.update { it.copy(page = "lista", showSummary = false, exerciseIndex = 0) }
    }

    fun mostrarPlanos() {
        _ui.update { it.copy(page = "planos", showSummary = false) }
    }

    fun abrirPlano(id: String) {
        _ui.update { it.copy(page = "detalhe", detailPlanId = id, showSummary = false) }
    }

    fun comecarPlano(id: String, start: LocalDate) {
        store.writeActive(ActivePlan(id, start.toString()))
        val program = programById(id)
        val pick = pickSession(program, start, maxOf(start, LisbonTime.today()), TennisPrefs.days(getApplication()))
        open(pick.week, pick.dayId, announce = false)
        _ui.update { it.copy(page = "lista", banner = "Plano ativo: ${program.name}. O histórico anterior mantém-se.") }
    }

    fun open(week: Int, day: String, announce: Boolean = true) {
        val current = _ui.value.session
        if (current.finishedAt == null && current.exercises.any { ex -> ex.sets.any { it.done || it.kg != null } }) {
            store.save(current)
        }
        val active = store.readActive()
        val program = programById(active.planId)
        val start = runCatching { LocalDate.parse(active.start) }.getOrDefault(PLAN_START)
        val tennis = TennisPrefs.days(getApplication())
        val date = dateOf(program, start, week, day, tennis)
        val existing = store.find(date.toString(), day)?.takeIf { it.planId == program.id }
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
                tennis = tennis,
                banner = if (announce) null else it.banner,
                hrvText = session.hrvMs?.let { value -> formatKg(value) }.orEmpty(),
                hrText = session.restingHr?.toString().orEmpty(),
            )
        }
        viewModelScope.launch { refreshSleep() }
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
        val state = _ui.value
        val session = state.session
        if (session.finishedAt == null) store.discard(session)
        val program = programById(state.planId)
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

    fun comecar() {
        val active = store.readActive()
        val program = programById(active.planId)
        val start = runCatching { LocalDate.parse(active.start) }.getOrDefault(PLAN_START)
        val pick = pickSession(program, start, LisbonTime.today(), TennisPrefs.days(getApplication()))
        open(pick.week, pick.dayId, announce = false)
        val current = _ui.value.session
        if (current.finishedAt != null) {
            _ui.update { it.copy(page = "resumo", exerciseIndex = 0, showSummary = true) }
            return
        }
        val session = current.copy(startedAt = current.startedAt ?: LisbonTime.format(Instant.now()))
        store.save(session)
        _ui.update { it.copy(session = session, page = "sessao", exerciseIndex = 0, showSummary = false) }
    }

    fun focar(index: Int) {
        val last = (_ui.value.session.exercises.size - 1).coerceAtLeast(0)
        _ui.update { it.copy(page = "sessao", exerciseIndex = index.coerceIn(0, last), showSummary = false) }
    }

    fun toggleSet(exerciseIndex: Int, setIndex: Int) {
        val before = _ui.value.session
        val focus = _ui.value.exerciseIndex
        val wasDone = before.exercises.getOrNull(exerciseIndex)?.sets?.getOrNull(setIndex)?.done == true
        edit(exerciseIndex) { exercise ->
            exercise.copy(
                sets = exercise.sets.mapIndexed { index, set ->
                    if (index == setIndex) set.copy(done = !set.done) else set
                },
            )
        }
        val after = _ui.value.session
        val nowDone = after.exercises.getOrNull(exerciseIndex)?.sets?.getOrNull(setIndex)?.done == true
        val nextFocus = focusAfterToggle(before, after, exerciseIndex, setIndex, focus)
        if (nextFocus != focus) _ui.update { it.copy(exerciseIndex = nextFocus) }
        if (!wasDone && nowDone) {
            vibrate()
            val program = programById(_ui.value.planId)
            val dayPlan = program.days.first { it.id == _ui.value.day }
            val logged = after.exercises.getOrNull(exerciseIndex)
            val plan = logged?.let { item ->
                dayPlan.exercises.firstOrNull { it.id == item.id || it.substitute.id == item.id }
            }
            if (plan != null && plan.id != "3666") {
                startRest(prescriptionFor(program, _ui.value.week, plan, _ui.value.light).rest)
            }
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

    fun swap(exerciseIndex: Int) {
        val state = _ui.value
        val plan = programById(state.planId).days.first { it.id == state.day }.exercises.getOrNull(exerciseIndex) ?: return
        val current = state.session.exercises.getOrNull(exerciseIndex) ?: return
        val useSub = !current.substitute
        val id = if (useSub) plan.substitute.id else plan.id
        val prior = lastLoads(store.list(), id)
        val sets = current.sets.mapIndexed { index, set ->
            val previous = prior.getOrNull(index)
            if (!set.done && set.kg == null && set.reps == null && previous != null) {
                LoggedSet(kg = previous.kg, reps = previous.reps, done = false)
            } else {
                set
            }
        }
        val updated = current.copy(
            id = id,
            name = if (useSub) plan.substitute.pt else plan.pt,
            datasetName = if (useSub) plan.substitute.name else plan.name,
            substitute = useSub,
            sets = sets,
        )
        val exercises = state.session.exercises.toMutableList()
        exercises[exerciseIndex] = updated
        val session = state.session.copy(exercises = exercises)
        store.save(session)
        _ui.update { it.copy(session = session, hints = hintsFor(session)) }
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
        val endsAt = SystemClock.elapsedRealtime() + seconds * 1000L
        _ui.update { it.copy(restLeft = seconds, restPaused = false) }
        if (ReminderPrefs.restEnabled(getApplication())) {
            ReminderScheduler.scheduleRest(getApplication(), seconds)
        }
        restJob = viewModelScope.launch {
            var left = seconds
            while (left > 0) {
                val untilTick = ((endsAt - SystemClock.elapsedRealtime()) % 1000L).let { if (it <= 0L) 1000L else it }
                delay(untilTick)
                left = restSecondsLeft(endsAt, SystemClock.elapsedRealtime())
                _ui.update { state -> state.copy(restLeft = left) }
            }
            // The alarm is left alone: it shows the notification when the app is in the background.
            if (com.myself.app.notify.AppVisibility.visible) vibrate()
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
            ReminderScheduler.cancelRest(getApplication())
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
        ReminderScheduler.cancelRest(getApplication())
        _ui.update { it.copy(restLeft = null, restLabel = null, restPaused = false) }
    }

    fun finish(walk: Boolean) {
        stopRest()
        val state = _ui.value
        val now = LisbonTime.format(Instant.now())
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
        runCatching { ReminderScheduler.reschedule(getApplication()) }
        viewModelScope.launch {
            val nasReady = withContext(Dispatchers.IO) {
                runCatching { com.myself.app.settings.SettingsRepository(getApplication()).get().isComplete }.getOrDefault(false)
            }
            val sent = withContext(Dispatchers.IO) {
                runCatching { uploadPendingTreinos(getApplication()) }
            }
            val outcome = finishOutcome(nasReady, sent.getOrNull(), sent.exceptionOrNull()?.message)
            if (nasReady && ReminderPrefs.nasEnabled(getApplication())) {
                Notifier.show(
                    getApplication(),
                    14,
                    outcome.title,
                    outcome.body,
                    openWorkout = false,
                    channel = com.myself.app.notify.NoticeChannel.TREINO,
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
        val started = state.session.startedAt ?: LisbonTime.format(Instant.now())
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
        val day = program.days.firstOrNull { it.id == session.day } ?: return emptyMap()
        return session.exercises.mapNotNull { logged ->
            val exercise = day.exercises.firstOrNull { it.id == logged.id || it.substitute.id == logged.id } ?: return@mapNotNull null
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
                if (prior.isEmpty()) logged else logged.copy(
                    sets = logged.sets.mapIndexed { index, set ->
                        val previous = prior.getOrNull(index)
                        set.copy(kg = previous?.kg, reps = previous?.reps)
                    },
                )
            },
        )
    }

    private fun resize(session: TreinoSession, week: Int, day: String, light: Boolean): TreinoSession {
        val program = programById(session.planId)
        val exercises = session.exercises.map { logged ->
            val plan = program.days.firstOrNull { it.id == day }?.exercises
                ?.firstOrNull { it.id == logged.id || it.substitute.id == logged.id }
            val count = if (plan == null) logged.sets.size else prescriptionFor(program, week, plan, light).sets
            val sets = when {
                logged.sets.size == count -> logged.sets
                logged.sets.size > count -> logged.sets.take(count)
                else -> logged.sets + List(count - logged.sets.size) { LoggedSet() }
            }
            logged.copy(sets = sets)
        }
        return session.copy(light = light, exercises = exercises)
    }

    private fun vibrate() {
        val app = getApplication<Application>()
        val vibrator = if (Build.VERSION.SDK_INT >= 31) {
            val manager = app.getSystemService(VibratorManager::class.java)
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            app.getSystemService(Vibrator::class.java)
        } ?: return
        if (!vibrator.hasVibrator()) return
        runCatching { vibrator.vibrate(VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE)) }
    }

    private fun elapsedMinutes(startedIso: String): Int {
        val started = runCatching { java.time.OffsetDateTime.parse(startedIso).toInstant() }.getOrNull() ?: return 0
        val minutes = java.time.Duration.between(started, Instant.now()).toMinutes().toInt()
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
