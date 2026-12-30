package com.myselfmanager.wear.workout

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myselfmanager.app.wearlink.WearDay
import com.myselfmanager.app.wearlink.WearPlan
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeState(
    /** The phone's latest copy of the plan, or null before the first one arrives. */
    val plan: WearPlan? = null,
    /** Waiting for the phone's answer. */
    val asking: Boolean = true,
    /** Whether the phone app was in reach the last time we asked; null before asking. */
    val phoneInReach: Boolean? = null,
)

class WorkoutViewModel(app: Application) : AndroidViewModel(app) {
    private val link = PhoneLink(app)
    private val _home = MutableStateFlow(HomeState())
    private var asking: Job? = null

    val home: StateFlow<HomeState> = _home.asStateFlow()
    val workout = WorkoutEngine.workout
    val now = WorkoutEngine.now
    val finished = WorkoutEngine.finished

    init {
        WorkoutEngine.init(app)
        WatchGifs.init(app)
        viewModelScope.launch {
            link.events().collect { event ->
                when (event) {
                    is PhoneEvent.Gifs -> viewModelScope.launch { link.syncGifs(event.item) }
                    is PhoneEvent.Plan -> _home.update { it.copy(plan = newer(it.plan, event.plan), asking = false, phoneInReach = true) }
                    is PhoneEvent.Arrived -> WorkoutEngine.arrived(event.date, event.day)
                }
            }
        }
        viewModelScope.launch {
            link.cachedPlan()?.let { cached -> _home.update { it.copy(plan = newer(it.plan, cached)) } }
            refresh()
            WorkoutEngine.reconcile(link)
            link.syncGifs()
        }
    }

    /** Asks the phone for a fresh plan; the answer comes through [PhoneLink.events]. */
    fun refresh() {
        asking?.cancel()
        asking = viewModelScope.launch {
            _home.update { it.copy(asking = true) }
            val inReach = link.requestPlan()
            _home.update { it.copy(phoneInReach = inReach, asking = inReach) }
            if (inReach) {
                delay(ANSWER_WAIT_MS)
                _home.update { it.copy(asking = false) }
            }
        }
    }

    fun start(day: WearDay) {
        val plan = _home.value.plan ?: return
        WorkoutEngine.start(plan, day)
    }

    fun completeSet() = WorkoutEngine.completeSet()

    fun adjustKg(delta: Double) = WorkoutEngine.update { adjustKg(delta) }

    fun adjustReps(delta: Int) = WorkoutEngine.update { adjustReps(delta) }

    fun skipRest() = WorkoutEngine.update { skipRest() }

    fun addRest(seconds: Int) = WorkoutEngine.update { addRest(seconds, it) }

    fun startTimer() = WorkoutEngine.update { startTimer(it) }

    fun toggleTimer() = WorkoutEngine.update { toggleTimer(it) }

    fun focus(index: Int) = WorkoutEngine.update { focus(index) }

    fun addSet() = WorkoutEngine.update { addSet() }

    fun cancelExercise() = WorkoutEngine.update { cancelExercise() }

    fun checkExercise(index: Int) = WorkoutEngine.update { checkExercise(index) }

    fun uncheckExercise(index: Int) = WorkoutEngine.update { uncheckExercise(index) }

    fun undo() = WorkoutEngine.update { undoLast() }

    fun undoSet() = WorkoutEngine.update { undoSet() }

    fun finish(): Finished? = WorkoutEngine.finish(link)

    fun discard() = WorkoutEngine.discard()

    private companion object {
        const val ANSWER_WAIT_MS = 8_000L

        /** The later of two copies of the plan. */
        fun newer(current: WearPlan?, incoming: WearPlan): WearPlan =
            if (current == null || incoming.generatedAt >= current.generatedAt) incoming else current
    }
}
