package com.myselfmanager.app.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.server.ServerSyncs
import com.myselfmanager.app.server.mergeById
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.filesPath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okio.Path

/** The exercise picker over the catalogue, adding to the day [dayId]. */
data class PickerUi(
    val dayId: String,
    val filter: CatalogFilter = CatalogFilter(),
    /** Exercises ticked to add together, in the order they were ticked. */
    val selected: List<String> = emptyList(),
    /** The exercise open in the detail view, if any. */
    val detailId: String? = null,
)

data class BuilderUi(
    /** The plan being edited. Null when the editor is closed. */
    val draft: CustomPlan? = null,
    /** The workout it opens on; the first without one. */
    val openAt: String? = null,
    /** The draft was saved at least once. */
    val stored: Boolean = false,
    /** Changed since it was opened or last saved. */
    val dirty: Boolean = false,
    /** Shown after "Save" while something is missing. */
    val problems: List<String> = emptyList(),
    val picker: PickerUi? = null,
    /** A short line after an action ("2 exercises added to Workout A."). */
    val message: String? = null,
)

/**
 * The editor of your plan. Pure state changes live in [PlanEdits] (tested on their own); this
 * keeps the draft, loads the catalogue, saves through [CustomPlanStore] and starts the GIF
 * downloads of a saved plan.
 */
class PlanBuilderViewModel(private val app: PlatformContext) : ViewModel() {
    private val root: Path = app.filesPath
    private val store = CustomPlanStore(root)
    private val _ui = MutableStateFlow(BuilderUi())
    val ui: StateFlow<BuilderUi> = _ui.asStateFlow()
    private val _catalog = MutableStateFlow<ExerciseCatalog?>(Catalog.peek())
    val catalog: StateFlow<ExerciseCatalog?> = _catalog.asStateFlow()

    init {
        CustomPlanRegistry.ensureLoaded(root)
        if (_catalog.value == null) {
            viewModelScope.launch { _catalog.value = runCatching { Catalog.get() }.getOrNull() }
        }
    }

    /** Opens your plan, on the workout [dayId], or a new one (one empty workout) before there is any. */
    fun editPlan(dayId: String? = null) {
        val id = WorkoutStore(root).peekActive()?.planId
        val plan = id?.let { store.find(it) }?.takeIf { !it.deleted }
        if (plan != null) open(plan, stored = true, openAt = dayId) else open(blankCustomPlan(), stored = false)
    }

    /** The plan as it was when it was opened or last saved: what the draft changed is what differs from it. */
    private var base: CustomPlan? = null

    private fun open(plan: CustomPlan, stored: Boolean, openAt: String? = null) {
        base = plan.takeIf { stored }
        _ui.value = BuilderUi(draft = plan, openAt = openAt, stored = stored, dirty = !stored)
    }

    fun close() {
        _ui.value = BuilderUi()
    }

    private fun change(block: (CustomPlan) -> CustomPlan) {
        _ui.update { state ->
            val draft = state.draft ?: return@update state
            val next = block(draft)
            if (next == draft) state else state.copy(
                draft = next,
                dirty = true,
                problems = if (state.problems.isEmpty()) emptyList() else planProblems(next),
                message = null,
            )
        }
    }

    /** A new, empty workout at the end ("Workout C"). Returns its id. */
    fun addDay(): String? {
        var added: String? = null
        change { plan ->
            val next = PlanEdits.addDay(plan)
            added = next.days.lastOrNull()?.id
            next
        }
        return added
    }

    fun renameDay(dayId: String, label: String) = change { PlanEdits.renameDay(it, dayId, label) }

    fun moveDay(dayId: String, delta: Int) = change { PlanEdits.moveDay(it, dayId, delta) }

    fun removeDay(dayId: String) = change { plan -> plan.copy(days = plan.days.filter { it.id != dayId }) }

    fun duplicateDay(dayId: String) = change { plan ->
        val day = plan.days.firstOrNull { it.id == dayId } ?: return@change plan
        duplicateDay(plan, day)
    }

    fun updateItem(dayId: String, index: Int, item: CustomItem) = change { PlanEdits.updateItem(it, dayId, index, item) }

    fun moveItem(dayId: String, index: Int, delta: Int) = change { PlanEdits.moveItem(it, dayId, index, delta) }

    fun removeItem(dayId: String, index: Int) = change { PlanEdits.removeItem(it, dayId, index) }

    // ------------------------------------------------------------------ Picker

    fun openPicker(dayId: String) {
        _ui.update { it.copy(picker = PickerUi(dayId)) }
    }

    fun closePicker() {
        _ui.update { it.copy(picker = null) }
    }

    private fun picker(block: (PickerUi) -> PickerUi) {
        _ui.update { state -> state.picker?.let { state.copy(picker = block(it)) } ?: state }
    }

    fun setQuery(query: String) = picker { it.copy(filter = it.filter.copy(query = query)) }

    fun setBodyPart(label: String?) = picker { it.copy(filter = it.filter.copy(bodyPart = label)) }

    fun setEquipment(label: String?) = picker { it.copy(filter = it.filter.copy(equipment = label)) }

    fun setTarget(label: String?) = picker { it.copy(filter = it.filter.copy(target = label)) }

    fun clearFilters() = picker { it.copy(filter = CatalogFilter()) }

    fun toggleSelected(id: String) = picker { state ->
        state.copy(selected = if (id in state.selected) state.selected - id else state.selected + id)
    }

    fun openDetail(id: String) = picker { it.copy(detailId = id) }

    fun closeDetail() = picker { it.copy(detailId = null) }

    /** Adds every ticked exercise to the picker's day and closes the picker. */
    fun addSelected() {
        val state = _ui.value.picker ?: return
        val catalog = _catalog.value ?: return
        val exercises = state.selected.mapNotNull { catalog.byId(it) }
        change { PlanEdits.addExercises(it, state.dayId, exercises) }
        val day = _ui.value.draft?.days?.firstOrNull { it.id == state.dayId }
        _ui.update {
            it.copy(
                picker = null,
                message = day?.let { d -> "${exercises.size} ${if (exercises.size == 1) "exercise" else "exercises"} added to ${d.label}." },
            )
        }
    }

    /** "Add to Workout A" in the detail view: adds that one exercise and goes back to the list. */
    fun addFromDetail(id: String) {
        val state = _ui.value.picker ?: return
        val exercise = _catalog.value?.byId(id) ?: return
        change { PlanEdits.addExercises(it, state.dayId, listOf(exercise)) }
        picker { it.copy(detailId = null, selected = it.selected - id) }
    }

    // ------------------------------------------------------------------ Save

    /**
     * Saves the draft when nothing is missing; otherwise shows what is. Saved, it is the plan
     * Workout trains from now on (a new plan from today). True when saved.
     */
    fun save(): Boolean {
        val draft = _ui.value.draft ?: return false
        val cleaned = PlanEdits.cleaned(draft)
        val problems = planProblems(cleaned)
        if (problems.isNotEmpty()) {
            _ui.update { it.copy(problems = problems, message = null) }
            return false
        }
        val workouts = WorkoutStore(root)
        val active = workouts.readActive()
        // Onto the plan as it is now: a workout that came from the server while this was open stays.
        store.update { plans ->
            val now = plans.firstOrNull { it.id == cleaned.id }
            val merged = (now ?: cleaned).let { cleaned.copy(days = mergeById(it.days, base?.days.orEmpty(), cleaned.days) { day -> day.id }) }
            val saved = merged.inOrderOf(cleaned).ranked()
            val next = if (now == null) plans + saved else plans.map { if (it.id == saved.id) saved else it }
            if (active != null && active.planId != saved.id) next.joining(active.planId, saved.id) else next
        }
        if (active?.planId != cleaned.id) workouts.writeActive(ActivePlan(cleaned.id, LisbonTime.today().toString()))
        val saved = store.find(cleaned.id) ?: cleaned
        base = saved
        _ui.update { it.copy(draft = saved, stored = true, dirty = false, problems = emptyList(), message = null) }
        ServerSyncs.saved(app, WorkoutModule.id)
        prefetch(saved)
        return true
    }

    /** Downloads, in the background, every animation the plan needs for a workout without internet. */
    fun prefetch(plan: CustomPlan) {
        ExerciseGifs.cache(app).prefetchInBackground(plan.id, plan.gifs())
    }
}

/** The workouts in [order]'s order; those it doesn't have (they came meanwhile) after the one they followed. */
internal fun CustomPlan.inOrderOf(order: CustomPlan): CustomPlan {
    val out = order.days.mapNotNull { wanted -> days.firstOrNull { it.id == wanted.id } }.toMutableList()
    days.forEachIndexed { index, day ->
        if (out.none { it.id == day.id }) out.add(out.indexOfFirst { it.id == days.getOrNull(index - 1)?.id } + 1, day)
    }
    return copy(days = out)
}

/** The editor's changes to a plan, as plain functions. */
object PlanEdits {
    /** A new, empty workout at the end, with the next free name ("Workout C"). */
    fun addDay(plan: CustomPlan): CustomPlan =
        plan.copy(days = plan.days + CustomDay(id = newCustomDayId(), label = nextDayLabel(plan.days)))

    /** New name for a workout. Its place in the plan stays. */
    fun renameDay(plan: CustomPlan, dayId: String, label: String): CustomPlan =
        plan.copy(days = plan.days.map { if (it.id == dayId) it.copy(label = label) else it })

    /** Moves a workout up ([delta] −1) or down (+1) in the plan's order. */
    fun moveDay(plan: CustomPlan, dayId: String, delta: Int): CustomPlan {
        val index = plan.days.indexOfFirst { it.id == dayId }
        val target = index + delta
        if (index < 0 || target !in plan.days.indices) return plan
        return plan.copy(days = plan.days.toMutableList().also { it.add(target, it.removeAt(index)) })
    }

    /** Adds the exercises the day does not have yet, at its end, each with a dose that suits it. */
    fun addExercises(plan: CustomPlan, dayId: String, exercises: List<CatalogExercise>): CustomPlan = plan.copy(
        days = plan.days.map { day ->
            if (day.id != dayId) return@map day
            val have = day.items.map { it.exerciseId }.toMutableSet()
            val added = exercises.filter { have.add(it.id) }.map { it.toCustomItem() }
            day.copy(items = day.items + added)
        },
    )

    fun updateItem(plan: CustomPlan, dayId: String, index: Int, item: CustomItem): CustomPlan = onDay(plan, dayId) { items ->
        if (index !in items.indices) items else items.toMutableList().also { it[index] = item }
    }

    /** Moves an exercise up ([delta] −1) or down (+1) in its day. */
    fun moveItem(plan: CustomPlan, dayId: String, index: Int, delta: Int): CustomPlan = onDay(plan, dayId) { items ->
        val target = index + delta
        if (index !in items.indices || target !in items.indices) items else items.toMutableList().also {
            val moved = it.removeAt(index)
            it.add(target, moved)
        }
    }

    fun removeItem(plan: CustomPlan, dayId: String, index: Int): CustomPlan = onDay(plan, dayId) { items ->
        if (index !in items.indices) items else items.filterIndexed { i, _ -> i != index }
    }

    /** Trims names and writes reps and rest the way the player reads them. */
    fun cleaned(plan: CustomPlan): CustomPlan = plan.copy(
        name = plan.name.trim(),
        days = plan.days.map { day -> day.copy(label = day.label.trim(), items = day.items.map(::cleaned)) },
    )

    fun cleaned(item: CustomItem): CustomItem = item.copy(
        reps = normalizeReps(item.reps),
        rest = normalizeRest(item.rest),
        note = item.note.trim(),
        sets = item.sets.coerceIn(1, 20),
    )

    private fun onDay(plan: CustomPlan, dayId: String, block: (List<CustomItem>) -> List<CustomItem>): CustomPlan =
        plan.copy(days = plan.days.map { if (it.id == dayId) it.copy(items = block(it.items)) else it })
}
