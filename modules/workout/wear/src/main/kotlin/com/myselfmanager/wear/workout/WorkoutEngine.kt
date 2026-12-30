package com.myselfmanager.wear.workout

import com.myselfmanager.wear.core.Lisbon

import android.content.Context
import com.myselfmanager.app.wearlink.WearDay
import com.myselfmanager.app.wearlink.WearPlan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The workout in progress, for the whole process: the screens and [WorkoutService] read it, and
 * every change is written to the watch's file. While a rest or a timed set counts down a
 * one-second clock runs; the countdowns are wall-clock times, so they stay right while the screen
 * is off and the watch sleeps.
 */
object WorkoutEngine {
    private lateinit var app: Context
    private lateinit var store: WatchStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _workout = MutableStateFlow<Workout?>(null)
    private val _now = MutableStateFlow(System.currentTimeMillis())
    private val _finished = MutableStateFlow<List<Finished>>(emptyList())
    private var clock: Job? = null
    /** Asks the writer to save the workout as it is now; a burst of bezel clicks makes one write. */
    private val saves = Channel<Unit>(Channel.CONFLATED)

    val workout: StateFlow<Workout?> = _workout.asStateFlow()

    /** Wall-clock time, moved every second while something counts down. */
    val now: StateFlow<Long> = _now.asStateFlow()

    /** Workouts finished on this watch, newest first. */
    val finished: StateFlow<List<Finished>> = _finished.asStateFlow()

    /** Loads the workout left in progress, if any. Safe to call more than once. */
    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        store = WatchStore(app.filesDir)
        _finished.value = store.finished()
        _workout.value = store.current()
        // The one writer of the workout file, off the main thread: the latest state wins.
        scope.launch(Dispatchers.IO) {
            for (request in saves) runCatching { store.saveCurrent(_workout.value) }
        }
        if (_workout.value != null) {
            WorkoutService.start(app)
            runClock()
        }
    }

    fun start(plan: WearPlan, day: WearDay) {
        val now = System.currentTimeMillis()
        val recent = _finished.value.map { it.session }
        set(startWorkout(plan, day, Lisbon.today(now), Lisbon.format(now), recent))
        WorkoutService.start(app)
    }

    /** Changes the workout in progress; [change] gets the current wall-clock time. */
    fun update(change: Workout.(now: Long) -> Workout) {
        val workout = _workout.value ?: return
        val now = System.currentTimeMillis()
        _now.value = now
        val next = workout.change(now)
        if (next != workout) set(next)
    }

    fun completeSet() = update { completeSet(it) }

    /**
     * Ends the workout: kept on the watch as finished and handed to the Data Layer for the phone.
     * Returns it for the summary.
     */
    fun finish(link: PhoneLink): Finished? {
        val workout = _workout.value ?: return null
        val session = workout.copy(rest = null, timer = null).toSession(Lisbon.format(System.currentTimeMillis()))
        val item = Finished(session, workout.dayLabel, Finished.NOT_SENT)
        saveFinished(item)
        set(null)
        WorkoutService.stop(app)
        send(link, item)
        return item
    }

    /** Throws the workout in progress away. */
    fun discard() {
        set(null)
        WorkoutService.stop(app)
    }

    /** Hands [item] to the Data Layer; on failure it stays "not sent" and [resend] tries again. */
    fun send(link: PhoneLink, item: Finished) {
        scope.launch {
            val queued = link.send(item.session)
            if (queued) setStatus(item.session.date, item.session.day, Finished.QUEUED)
        }
    }

    /**
     * Brings the finished list in line with the Data Layer: a queued workout whose item is gone was
     * taken by the phone; one never handed over is handed over again.
     */
    suspend fun reconcile(link: PhoneLink) {
        val waiting = link.waiting() ?: return
        _finished.value.forEach { item ->
            val key = item.session.date to item.session.day
            when (item.status) {
                Finished.QUEUED -> if (key !in waiting) setStatus(key.first, key.second, Finished.ARRIVED)
                Finished.NOT_SENT -> send(link, item)
            }
        }
    }

    fun arrived(date: String, day: String) = setStatus(date, day, Finished.ARRIVED)

    private fun setStatus(date: String, day: String, status: String) {
        store.setStatus(date, day, status)
        _finished.value = store.finished()
    }

    private fun saveFinished(item: Finished) {
        store.saveFinished(item)
        _finished.value = store.finished()
    }

    private fun set(workout: Workout?) {
        _workout.value = workout
        saves.trySend(Unit)
        WorkoutService.refresh(app)
        runClock()
    }

    /** Starts or stops the one-second clock as the workout needs. */
    private fun runClock() {
        val workout = _workout.value
        if (workout == null || !workout.counting) {
            clock?.cancel()
            clock = null
            return
        }
        if (clock?.isActive == true) return
        clock = scope.launch {
            while (isActive) {
                val current = _workout.value ?: break
                if (!current.counting) break
                // Wake on the next whole second of whatever counts down, so the display stays in step.
                val target = listOfNotNull(current.rest?.endsAt, current.timer?.takeIf { it.pausedLeft == null }?.endsAt).minOrNull()
                    ?: break
                val untilTick = ((target - System.currentTimeMillis()) % 1000L).let { if (it <= 0L) 1000L else it }
                delay(untilTick)
                val now = System.currentTimeMillis()
                _now.value = now
                val next = (_workout.value ?: break).tick(now)
                if (next != _workout.value) {
                    _workout.value = next
                    saves.trySend(Unit)
                    WorkoutService.refresh(app)
                }
            }
            clock = null
            if (_workout.value?.counting == true) runClock()
        }
    }

}
