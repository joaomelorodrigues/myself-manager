package com.myself.app.workout

import com.myself.app.modules.ModuleController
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
import com.myself.app.watch.WATCH_SAVED
import com.myself.app.watch.WatchLink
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
import com.myself.app.modules.ModuleData
import com.myself.app.server.serverClient
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlin.time.Instant

data class WorkoutUi(
    val week: Int = 1,
    val day: String = "",
    /** Your plan, or null before you make it (a fresh install): Workout then suggests making it. */
    val planId: String? = null,
    val planName: String = "",
    val startDate: LocalDate = PLAN_START,
    val date: LocalDate = PLAN_START,
    val phaseName: String = "",
    val light: Boolean = false,
    val session: WorkoutSession = placeholderSession(),
    val readiness: Readiness = Readiness(null, null, null),
    val hrvText: String = "",
    val hrText: String = "",
    val hints: Map<String, String> = emptyMap(),
    val restLabel: String? = null,
    val restLeft: Int? = null,
    val restPaused: Boolean = false,
    /** The timed set being counted down, if any. */
    val work: WorkTimer? = null,
    val history: List<WorkoutSession> = emptyList(),
    /**
     * "list" (the plan's workouts), "exercises" (the workout under way: its exercises as a checklist),
     * "session" (one of them, [exerciseIndex]), "summary" or "editor".
     */
    val page: String = "list",
    val exerciseIndex: Int = 0,
    val showSummary: Boolean = false,
    val banner: String? = null,
    val busy: Boolean = false,
)

/** There is a plan to train. Without one, Workout suggests making it. */
val WorkoutUi.hasPlan: Boolean get() = planId != null

/** What the screen holds before the plan's session is opened, and while there is no plan. */
private fun placeholderSession() =
    WorkoutSession(date = PLAN_START.toString(), week = 1, day = "", planId = "", planName = "")

/** Pages about today's session; without a plan they give way to the list (the "no plan" card). */
private val TODAY_PAGES = setOf("today", "list", "exercises", "session", "summary")

/** The pages of a workout under way: its list of exercises and the one being done. */
val WORKOUT_PAGES = setOf("exercises", "session")

class WorkoutViewModel(private val app: PlatformContext) : ViewModel(), ModuleController {
    private val store = WorkoutStore(app.filesPath)
    private val gateway = healthGateway(app)
    private val _ui = MutableStateFlow(WorkoutUi())
    val ui: StateFlow<WorkoutUi> = _ui.asStateFlow()
    private var restJob: Job? = null
    private var workJob: Job? = null

    init {
        // Your plan, read fresh at start.
        CustomPlanRegistry.reload(app.filesPath)
        val current = current()
        if (current == null) {
            showNoPlan()
        } else {
            val program = current.second
            open(todaysDay(program), announce = false)
            prefetchAnimations(program)
        }
        WatchLink.planChanged(app)
        viewModelScope.launch { refreshSleep() }
        // Brought back from the server (a phone that had none): the history shows them.
        viewModelScope.launch {
            ModuleData.changes.collect { id ->
                if (id == WorkoutModule.id) _ui.update { it.copy(history = store.list().filter { item -> item.finishedAt != null }) }
            }
        }
    }

    /** Re-reads plan and history from disk, e.g. after onboarding or a backup import. */
    override fun reload() {
        stopRest()
        stopWork()
        val program = current()?.second ?: run {
            showNoPlan(page = "list")
            return
        }
        _ui.update { it.copy(session = placeholderSession()) }
        open(todaysDay(program), announce = false, page = "list")
        _ui.update { it.copy(showSummary = false, exerciseIndex = 0) }
    }

    /** Your plan and its program, or null before there is one. Never the gym plan in its place. */
    private fun current(): Pair<ActivePlan, TrainingProgram>? {
        val active = store.readActive() ?: return null
        val program = active.program() ?: return null
        return active to program
    }

    /** No plan to train yet: Workout suggests making it. The history stays, and the editor stays open. */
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
                page = page ?: if (it.page in TODAY_PAGES) "list" else it.page,
            )
        }
    }

    /**
     * The workout the Workout tab shows first: one started or done today with this plan, otherwise the one
     * after the last you did (A, B, C, A…). Only a suggestion: you pick any of the plan's workouts.
     */
    private fun todaysDay(program: TrainingProgram): String {
        val today = LisbonTime.today().toString()
        val sessions = store.list()
        val todays = sessions.filter { session -> session.date == today && session.planId == program.id && program.days.any { it.id == session.day } }
        todays.firstOrNull { it.finishedAt == null && it.startedAt != null }?.let { return it.day }
        todays.firstOrNull { it.finishedAt != null }?.let { return it.day }
        return suggestedDay(program, sessions).orEmpty()
    }

    /** Picks the workout to do now, any of the plan's. The page stays where it is. */
    fun chooseWorkout(dayId: String) {
        val state = _ui.value
        if (state.planId == null || dayId == state.day) return
        open(dayId, announce = false, page = state.page)
    }

    /**
     * A workout done on the watch was saved ([date], [day]). Workout shows it as done, as if it was
     * finished here, unless another workout is open on the phone: then only the history moves.
     */
    fun fromWatch(date: String, day: String) {
        val state = _ui.value
        val program = current()?.second
        val sameOne = state.session.date == date && state.session.day == day
        val openHere = state.session.startedAt != null && state.session.finishedAt == null && !sameOne
        if (program == null || openHere) {
            _ui.update { it.copy(history = store.list().filter { item -> item.finishedAt != null }, banner = WATCH_SAVED) }
            return
        }
        if (sameOne) {
            stopRest()
            stopWork()
        }
        val page = if (sameOne && state.page in WORKOUT_PAGES) "list" else state.page
        open(todaysDay(program), announce = false, page = page)
        _ui.update { it.copy(banner = WATCH_SAVED) }
    }

    /** The plan's editor page (its content lives in PlanBuilderViewModel). */
    fun openEditor() {
        _ui.update { it.copy(page = "editor", showSummary = false) }
    }

    /**
     * The plan was saved or imported: today's session is rebuilt from it unless it already
     * started, and the page stays where it is.
     */
    fun refreshPlan() {
        val state = _ui.value
        val (active, program) = current() ?: run {
            showNoPlan()
            runCatching { ReminderScheduler.reschedule(app) }
            WatchLink.planChanged(app)
            return
        }
        val sameDay = state.planId == program.id && program.days.any { it.id == state.day } && state.startDate == active.startDate()
        val day = if (sameDay) state.day else todaysDay(program)
        if (state.session.startedAt == null && state.session.finishedAt == null) {
            _ui.update { it.copy(session = placeholderSession()) }
        }
        open(day, announce = false, page = state.page)
        prefetchAnimations(program)
        runCatching { ReminderScheduler.reschedule(app) }
        WatchLink.planChanged(app)
    }

    /** Your plan's animations are downloaded in the background, for workouts without internet. */
    private fun prefetchAnimations(program: TrainingProgram) {
        if (!program.custom) return
        val gifs = program.days.flatMap { day -> day.exercises.map { it.gif } }
        runCatching { ExerciseGifs.cache(app).prefetchInBackground(program.id, gifs) }
    }

    /**
     * Today's session of the workout [day]: the one already started or done today, or a new one
     * filled with your last loads. The week counts from the plan's start.
     */
    fun open(day: String, announce: Boolean = true, page: String = "today") {
        if (day != _ui.value.day) stopWork()
        val shown = _ui.value.session
        // Never over a workout finished meanwhile (on the watch): the screen's copy is the older one.
        if (shown.finishedAt == null && shown.exercises.any { ex -> ex.sets.any { it.done || it.kg != null } } &&
            store.find(shown.date, shown.day)?.finishedAt == null
        ) {
            store.save(shown)
        }
        val (active, program) = current() ?: run {
            showNoPlan()
            return
        }
        val start = active.startDate()
        val date = LisbonTime.today()
        val week = weekOf(start, date, program.weeks)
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
                page = page,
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

    fun backToList() {
        // The summary already showed where the workout was saved; do not repeat it as a toast.
        _ui.update { it.copy(page = "list", showSummary = false, banner = if (it.showSummary || it.page == "summary") null else it.banner) }
    }

    override fun dismissNote() = clearBanner()

    fun clearBanner() {
        _ui.update { it.copy(banner = null) }
    }

    /** Back into the workout: on the exercise you were doing, if it is under way, else on its list. */
    fun resumeWorkout() {
        val state = _ui.value
        if (!canResume(state.session)) return
        val page = if (exerciseUnderWay(state.session.exercises.getOrNull(state.exerciseIndex))) "session" else "exercises"
        _ui.update { it.copy(page = page, showSummary = false) }
    }

    fun cancelWorkout() {
        stopRest()
        stopWork()
        val state = _ui.value
        val session = state.session
        if (session.finishedAt == null) store.discard(session)
        val program = state.planId?.let(::findProgram) ?: run {
            showNoPlan(page = "list")
            return
        }
        val fresh = prefilled(state.date, state.week, state.day, light = false, program)
        _ui.update {
            it.copy(
                session = fresh.copy(startedAt = null, finishedAt = null),
                light = false,
                page = "list",
                showSummary = false,
                exerciseIndex = 0,
                restLeft = null,
                restLabel = null,
                banner = null,
            )
        }
    }

    /**
     * Starts the workout picked (or suggested) for today. Without a plan (a reminder tapped,
     * Progress) Workout shows the "no plan" card.
     */
    fun startWorkout() {
        val program = current()?.second ?: run {
            showNoPlan(page = "list")
            return
        }
        val picked = _ui.value.day.takeIf { id -> _ui.value.planId == program.id && program.days.any { it.id == id } }
        open(picked ?: todaysDay(program), announce = false)
        val current = _ui.value.session
        if (current.finishedAt != null) {
            _ui.update { it.copy(page = "summary", exerciseIndex = 0, showSummary = true) }
            return
        }
        val session = current.copy(startedAt = current.startedAt ?: LisbonTime.format(Clock.System.now()))
        store.save(session)
        // Its exercises first: you pick which to do, in any order.
        _ui.update { it.copy(session = session, page = "exercises", exerciseIndex = 0, showSummary = false) }
    }

    /** The workout's list of exercises, to pick the next one. */
    fun showExercises() {
        if (_ui.value.session.exercises.isEmpty()) return
        _ui.update { it.copy(page = "exercises", showSummary = false) }
    }

    fun focusExercise(index: Int) {
        val last = (_ui.value.session.exercises.size - 1).coerceAtLeast(0)
        _ui.update { it.copy(page = "session", exerciseIndex = index.coerceIn(0, last), showSummary = false) }
    }

    fun toggleSet(exerciseIndex: Int, setIndex: Int) {
        val state = _ui.value
        val before = state.session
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
        // Its last set: back to the list of exercises, to pick the next one.
        if (completedBy(before, after, exerciseIndex, setIndex) && _ui.value.page == "session") _ui.update { it.copy(page = "exercises") }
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
                // Halfway through a "per side" set: time to switch sides.
                if (sideBefore == 1 && _ui.value.work?.side == 2) vibrate()
            }
            workJob = null
            _ui.update { it.copy(work = null) }
            val done = _ui.value.session.exercises.getOrNull(timer.exercise)?.sets?.getOrNull(timer.set)?.done == true
            if (done) vibrate() else toggleSet(timer.exercise, timer.set)
        }
    }

    fun addSet(exerciseIndex: Int) {
        val next = withExtraSet(_ui.value.session, exerciseIndex)
        if (next == _ui.value.session) return
        val added = next.exercises.getOrNull(exerciseIndex) ?: return
        edit(exerciseIndex) { added }
    }

    /**
     * Ticks exercise [exerciseIndex] whole, from the list: its sets left are done with the kg and
     * reps they show. No rest starts.
     */
    fun checkExercise(exerciseIndex: Int) {
        val state = _ui.value
        val logged = state.session.exercises.getOrNull(exerciseIndex) ?: return
        if (exerciseDone(logged)) return
        val program = state.planId?.let(::findProgram)
        val dose = program?.let { planFor(it, state.day, logged, state.week) }?.let { prescriptionFor(program, state.week, it, state.light) }
        val ticked = withExerciseChecked(state.session, exerciseIndex, dose?.let { timedWork(it.reps)?.total })
        edit(exerciseIndex) { ticked.exercises[exerciseIndex] }
        state.work?.let { if (it.exercise == exerciseIndex) stopWork() }
        vibrate()
    }

    /** Unticks exercise [exerciseIndex], from the list: every set of it back to not done. */
    fun uncheckExercise(exerciseIndex: Int) {
        val unticked = withExerciseUnchecked(_ui.value.session, exerciseIndex)
        if (unticked == _ui.value.session) return
        edit(exerciseIndex) { unticked.exercises[exerciseIndex] }
    }

    /** The kg of set [setIndex]; the sets after it not done yet follow. */
    fun setKg(exerciseIndex: Int, setIndex: Int, text: String) {
        val kg = text.replace(',', '.').toDoubleOrNull()
        val changed = withKgFrom(_ui.value.session, exerciseIndex, setIndex, kg).exercises.getOrNull(exerciseIndex) ?: return
        edit(exerciseIndex) { changed }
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

    /** The reps of set [setIndex]; the sets after it not done yet follow. */
    fun setReps(exerciseIndex: Int, setIndex: Int, text: String) {
        val reps = text.toIntOrNull()
        val changed = withRepsFrom(_ui.value.session, exerciseIndex, setIndex, reps).exercises.getOrNull(exerciseIndex) ?: return
        edit(exerciseIndex) { changed }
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
            WorkoutReminders.scheduleRest(app, seconds)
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
            WorkoutReminders.cancelRest(app)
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
        WorkoutReminders.cancelRest(app)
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
            notes = if (walk && state.session.notes.isBlank()) "Walk 30–40 min" else state.session.notes,
            sleepHours = state.readiness.sleepHours,
        )
        store.save(session)
        _ui.update { it.copy(session = session, busy = true, showSummary = true, page = "summary", banner = "Saving on the phone…") }
        runCatching { ReminderScheduler.reschedule(app) }
        WatchLink.planChanged(app)
        viewModelScope.launch {
            val serverReady = app.serverClient(WorkoutModule) != null
            val sent = withContext(Dispatchers.IO) {
                runCatching {
                    queuePending(app)
                    if (serverReady) WorkoutServer.syncNow(app) else null
                }
            }
            val outcome = finishOutcome(
                serverReady,
                sent = if (sent.isFailure) null else if (sent.getOrNull() != null) 1 else 0,
                error = sent.exceptionOrNull()?.message,
            )
            if (serverReady && ReminderPrefs.nasEnabled(app, WorkoutModule.id)) {
                Notifier.show(
                    app,
                    14,
                    outcome.title,
                    outcome.body,
                    openWorkout = false,
                    channel = NoticeChannel.WORKOUT,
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
                    ready.suggestWalk && !state.readiness.suggestWalk -> "Two signs of tiredness. A 30–40 min walk will do you more good."
                    suggest -> "You slept under 6 h. The light version is on."
                    else -> state.banner
                },
            ).let { updated ->
                if (suggest) updated.copy(session = resize(updated.session, updated.week, updated.day, true)) else updated
            }
        }
    }

    private fun readiness(sleep: Double?, hrv: Double?, hr: Int?) = Readiness(sleep, hrv, hr)

    private fun hintsFor(session: WorkoutSession): Map<String, String> = progressionHints(session, store.list())

    private fun prefilled(date: LocalDate, week: Int, day: String, light: Boolean, program: TrainingProgram): WorkoutSession =
        prefilledSession(date, week, day, light, program, store.list())

    private fun resize(session: WorkoutSession, week: Int, day: String, light: Boolean): WorkoutSession {
        val program = programById(session.planId)
        val exercises = session.exercises.map { logged ->
            val plan = planFor(program, day, logged, week)
            val count = if (plan == null) logged.sets.size else prescriptionFor(program, week, plan, light).sets
            // A new set starts from the kg and reps of the last one.
            val seed = logged.sets.lastOrNull().let { LoggedSet(kg = it?.kg, reps = it?.reps) }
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
