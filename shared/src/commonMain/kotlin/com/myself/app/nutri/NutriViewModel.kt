package com.myself.app.nutri

import com.myself.app.modules.ModuleController
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.myself.app.export.LisbonTime
import com.myself.app.notify.ReminderScheduler
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.localTimeNow
import com.myself.app.platform.plusDays
import com.myself.app.vitals.FoodView
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

data class NutriUi(
    val plan: NutriPlan? = null,
    val section: String = "plan",
    val day: String = dayCode(LisbonTime.today()),
    val recipeId: String? = null,
    val servings: Double = 1.0,
    val query: String = "",
    val tag: String? = null,
    val eaten: Set<String> = emptySet(),
    val shop: Set<String> = emptySet(),
    val checks: Set<String> = emptySet(),
    /** Gym days of the active plan, for the dots on the week. Empty without a plan. */
    val gymDays: Set<String> = emptySet(),
    val food: FoodView? = null,
    val loading: Boolean = true,
    val selectedDate: LocalDate = LisbonTime.today(),
    val mode: String = FREE_MODE,
    val windowStart: String? = null,
    val windowEnd: String? = null,
    val editingWindow: Boolean = false,
    val now: LocalTime = localTimeNow(),
    val today: LocalDate = LisbonTime.today(),
    val todayChoice: DayChoice = DayChoice(),
    val tomorrowChoice: DayChoice = DayChoice(),
)

val NutriUi.selectedChoice: DayChoice get() = DayChoice(mode, windowStart, windowEnd)
val NutriUi.isToday: Boolean get() = selectedDate == today

class NutriViewModel(private val app: PlatformContext) : ViewModel(), ModuleController {
    private val _ui = MutableStateFlow(NutriUi())
    val ui: StateFlow<NutriUi> = _ui.asStateFlow()

    init {
        val context = app
        val plan = runCatching { loadNutriPlan(context) }.getOrNull()
        val today = LisbonTime.today()
        val choice = NutriPrefs.choice(context, today)
        _ui.value = NutriUi(
            plan = plan,
            day = dayCode(today),
            eaten = NutriPrefs.eaten(context),
            shop = NutriPrefs.shop(context),
            gymDays = runCatching { activeGymDays(context) }.getOrDefault(emptySet()),
            food = runCatching { foodLogFor(context, today) }.getOrNull(),
            loading = false,
            selectedDate = today,
            mode = choice.mode,
            windowStart = choice.start,
            windowEnd = choice.end,
            now = localTimeNow(),
            today = today,
            todayChoice = choice,
            tomorrowChoice = NutriPrefs.choice(context, today.plusDays(1)),
        )
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) { runCatching { refreshNutriPlan(context) }.getOrNull() }
            if (updated != null) {
                _ui.update { it.copy(plan = updated) }
                ReminderScheduler.reschedule(context)
            }
        }
    }

    override fun reload() = refresh()

    /** On resume: the clock, the date (after midnight) and anything changed elsewhere, e.g. a backup import. */
    fun refresh() {
        val context = app
        val today = LisbonTime.today()
        _ui.update { state ->
            val dayChanged = state.today != today
            val selected = if (dayChanged) today else state.selectedDate
            val choice = NutriPrefs.choice(context, selected)
            state.copy(
                now = localTimeNow(),
                today = today,
                selectedDate = selected,
                day = dayCode(selected),
                mode = choice.mode,
                windowStart = choice.start,
                windowEnd = choice.end,
                todayChoice = NutriPrefs.choice(context, today),
                tomorrowChoice = NutriPrefs.choice(context, today.plusDays(1)),
                eaten = NutriPrefs.eaten(context),
                shop = NutriPrefs.shop(context),
                gymDays = runCatching { activeGymDays(context) }.getOrDefault(state.gymDays),
                food = runCatching { foodLogFor(context, today) }.getOrNull(),
            )
        }
    }

    private fun saveChoice(date: LocalDate, choice: DayChoice) {
        val context = app
        NutriPrefs.saveChoice(context, date, choice)
        _ui.update { state ->
            state.copy(
                todayChoice = if (date == state.today) choice else state.todayChoice,
                tomorrowChoice = if (date == state.today.plusDays(1)) choice else state.tomorrowChoice,
            )
        }
        ReminderScheduler.reschedule(context)
        viewModelScope.launch(Dispatchers.IO) { runCatching { NutriPrefs.syncChoices(context) } }
    }

    fun section(value: String) = _ui.update { it.copy(section = value, recipeId = null) }
    fun selectDay(code: String) = _ui.update {
        val date = dateForCode(LisbonTime.today(), code)
        val choice = NutriPrefs.choice(app, date)
        it.copy(day = code, selectedDate = date, recipeId = null, mode = choice.mode, windowStart = choice.start, windowEnd = choice.end, editingWindow = false)
    }

    fun setMode(mode: String) {
        val state = _ui.value
        val plan = state.plan ?: return
        val choice = if (mode == FREE_MODE) {
            DayChoice(FREE_MODE)
        } else {
            val fast = plan.fasting.mode(mode) ?: return
            com.myself.app.nutri.shiftWindow(fast, DayChoice(mode), 0)
        }
        // The mode is picked inside the open window card; keep it open so the times can be nudged next.
        _ui.update { it.copy(mode = choice.mode, windowStart = choice.start, windowEnd = choice.end) }
        saveChoice(state.selectedDate, choice)
    }

    fun editWindow(open: Boolean) = _ui.update { it.copy(editingWindow = open) }

    fun nudgeWindow(minutes: Int) {
        val state = _ui.value
        val fast = state.plan?.fasting?.mode(state.mode) ?: return
        val choice = com.myself.app.nutri.shiftWindow(fast, DayChoice(state.mode, state.windowStart, state.windowEnd), minutes)
        _ui.update { it.copy(windowStart = choice.start, windowEnd = choice.end) }
        saveChoice(state.selectedDate, choice)
    }
    fun openRecipe(id: String, servings: Double) = _ui.update { it.copy(recipeId = id, servings = servings) }
    fun closeRecipe() = _ui.update { it.copy(recipeId = null) }
    fun setServings(value: Double) = _ui.update { it.copy(servings = value.coerceIn(0.25, 4.0)) }
    fun search(value: String) = _ui.update { it.copy(query = value) }
    fun tag(value: String?) = _ui.update { it.copy(tag = value) }

    fun toggleEaten(key: String) {
        NutriPrefs.toggleEaten(app, key)
        _ui.update { it.copy(eaten = NutriPrefs.eaten(app)) }
        ReminderScheduler.reschedule(app)
    }

    fun toggleShop(key: String) {
        NutriPrefs.toggleShop(app, key)
        _ui.update { it.copy(shop = NutriPrefs.shop(app)) }
    }

    fun toggleCheck(key: String) = _ui.update { state ->
        val next = state.checks.toMutableSet()
        if (!next.add(key)) next.remove(key)
        state.copy(checks = next)
    }
}
