package com.myselfmanager.app.migration

import com.myselfmanager.app.workout.ALL_PROGRAMS
import com.myselfmanager.app.workout.CUSTOM_PLAN_PREFIX
import com.myselfmanager.app.workout.CustomDay
import com.myselfmanager.app.workout.CustomItem
import com.myselfmanager.app.workout.LoggedExercise
import com.myselfmanager.app.workout.PlanExercise
import com.myselfmanager.app.workout.TrainingProgram
import com.myselfmanager.app.workout.equipmentLabel
import com.myselfmanager.app.workout.muscleLabel
import com.myselfmanager.app.workout.targetLabel

/*
 * Portuguese text that plans and workouts saved before December 2026 carry. A plan of yours keeps
 * a copy of each exercise's labels, dose and (for a copied plan) name and steps, and a workout keeps
 * the names of its exercises, so that text turns into English when it is read.
 */

/** The catalogue's Portuguese target labels, to the dataset's word: [targetLabel] names it now. */
private val TARGET_TERMS = mapOf(
    "Peitorais" to "pectorals",
    "Dorsais" to "lats",
    "Costas (superior)" to "upper back",
    "Trapézios" to "traps",
    "Deltoides" to "delts",
    "Bíceps" to "biceps",
    "Tríceps" to "triceps",
    "Antebraços" to "forearms",
    "Abdominais" to "abs",
    "Lombar" to "spine",
    "Glúteos" to "glutes",
    "Quadríceps" to "quads",
    "Isquiotibiais" to "hamstrings",
    "Gémeos" to "calves",
    "Adutores" to "adductors",
    "Abdutores" to "abductors",
    "Serrátil anterior" to "serratus anterior",
    "Elevador da escápula" to "levator scapulae",
    "Sistema cardiovascular" to "cardiovascular system",
)

/** The catalogue's Portuguese equipment labels, to the dataset's word: [equipmentLabel] names it now. */
private val EQUIPMENT_TERMS = mapOf(
    "Peso corporal" to "body weight",
    "Halteres" to "dumbbell",
    "Cabo" to "cable",
    "Barra" to "barbell",
    "Máquina" to "leverage machine",
    "Elástico" to "band",
    "Máquina Smith" to "smith machine",
    "Disco ou peso" to "weighted",
    "Bola de pilates" to "stability ball",
    "Barra EZ" to "ez barbell",
    "Máquina assistida" to "assisted",
    "Bola medicinal" to "medicine ball",
    "Corda" to "rope",
    "Rolo" to "roller",
    "Barra olímpica" to "olympic barbell",
    "Roda abdominal" to "wheel roller",
    "Ergómetro de braços" to "upper body ergometer",
    "Marreta" to "hammer",
    "Bicicleta" to "stationary bike",
    "Pneu" to "tire",
    "Barra hexagonal" to "trap bar",
    "Elíptica" to "elliptical machine",
    "Máquina de escadas" to "stepmill machine",
)

/** The catalogue's Portuguese secondary muscles, to the dataset's word: [muscleLabel] names it now. */
private val MUSCLE_TERMS = mapOf(
    "ombros" to "shoulders",
    "isquiotibiais" to "hamstrings",
    "antebraços" to "forearms",
    "tríceps" to "triceps",
    "bíceps" to "biceps",
    "quadríceps" to "quadriceps",
    "gémeos" to "calves",
    "glúteos" to "glutes",
    "peito" to "chest",
    "flexores da anca" to "hip flexors",
    "oblíquos" to "obliques",
    "lombar" to "lower back",
    "romboides" to "rhomboids",
    "trapézio" to "trapezius",
    "costas (superior)" to "upper back",
    "trapézios" to "traps",
    "deltoides" to "deltoids",
    "deltoides posteriores" to "rear deltoids",
    "braquial" to "brachialis",
    "costas" to "back",
    "tornozelos" to "ankles",
    "pés" to "feet",
    "coifa dos rotadores" to "rotator cuff",
    "grande dorsal" to "latissimus dorsi",
    "estabilizadores do tornozelo" to "ankle stabilizers",
    "sóleo" to "soleus",
    "pulsos" to "wrists",
    "peito (superior)" to "upper chest",
    "flexores do pulso" to "wrist flexors",
    "extensores do pulso" to "wrist extensors",
    "abdominais" to "abdominals",
    "esternocleidomastoideu" to "sternocleidomastoid",
    "mãos" to "hands",
    "virilhas" to "groin",
    "músculos da pega" to "grip muscles",
    "abdominais inferiores" to "lower abs",
    "dorsais" to "lats",
    "parte interna das coxas" to "inner thighs",
    "canelas" to "shins",
    "peitorais" to "pectorals",
)

/** Labels only the built-in plans used, and so only plans copied from them carry. */
private val PLAN_TARGETS = mapOf(
    "Anca" to "Hips",
    "Flexores da anca" to "Hip flexors",
    "Glúteos (médio)" to "Glute medius",
    "Oblíquos" to "Obliques",
)

private val PLAN_EQUIPMENT = mapOf(
    "Cadeira ou banco" to "Chair or bench",
    "Cadeira" to "Chair",
    "Parede" to "Wall",
    "Degrau" to "Step",
    "Toalha" to "Towel",
    "Chão" to "Floor",
    "Tapete" to "Mat",
    "Banco" to "Bench",
    "Passadeira" to "Treadmill",
    "Peso" to "Weight",
)

private val PLAN_MUSCLES = mapOf(
    "abdutores" to "abductors",
    "adutores" to "adductors",
    "anca" to "hips",
    "coluna" to "spine",
    "sistema cardiovascular" to "cardio",
    "tornozelo" to "ankles",
)

/** Words of a dose ("30 s por lado", "8/lado", "10 por perna"). */
private val DOSE_WORDS = listOf(
    "por lado" to "per side",
    "por perna" to "per leg",
    "por braço" to "per arm",
    "cada lado" to "each side",
    "/lado" to "/side",
    "/perna" to "/leg",
    "/braço" to "/arm",
)

private val SECONDS = Regex("(\\d)\\s*seg\\b")

/** "Treino A", the name new workouts of a plan got. */
private val WORKOUT_LABEL = Regex("^Treino (\\S+)$")

fun englishTarget(label: String): String = TARGET_TERMS[label]?.let(::targetLabel) ?: PLAN_TARGETS[label] ?: label

fun englishEquipment(label: String): String = EQUIPMENT_TERMS[label]?.let(::equipmentLabel) ?: PLAN_EQUIPMENT[label] ?: label

/** "tríceps, ombros" → "triceps, shoulders". */
fun englishMuscles(list: String): String {
    if (list.isBlank()) return list
    return list.split(',').joinToString(", ") { part ->
        val word = part.trim()
        MUSCLE_TERMS[word]?.let(::muscleLabel) ?: PLAN_MUSCLES[word] ?: word
    }
}

fun englishDose(text: String): String =
    DOSE_WORDS.fold(text) { acc, (old, new) -> acc.replace(old, new) }.replace(SECONDS, "$1 s")

fun englishDayLabel(label: String): String = when {
    label.trim() == "Zona 2" -> "Zone 2"
    else -> WORKOUT_LABEL.matchEntire(label.trim())?.let { "Workout ${it.groupValues[1]}" } ?: label
}

private fun TrainingProgram.allExercises(): List<PlanExercise> =
    days.flatMap { day -> (day.exercises + day.stages.flatten()) }

/** Each built-in exercise by id, from any built-in plan, as the plans name it now. */
private val builtInExercises: Map<String, PlanExercise> by lazy {
    buildMap {
        ALL_PROGRAMS.forEach { program -> program.allExercises().forEach { getOrPut(it.id) { it } } }
    }
}

private val builtInTitles: Map<String, String> by lazy {
    buildMap {
        ALL_PROGRAMS.forEach { program ->
            program.allExercises().forEach { exercise ->
                getOrPut(exercise.id) { exercise.title }
                getOrPut(exercise.substitute.id) { exercise.substitute.title }
            }
        }
    }
}

/**
 * The built-in exercise an item or a workout's exercise was copied from. A catalogue exercise is
 * named after the dataset ("Barbell bench press" for "barbell bench press"); one from a built-in
 * plan had its own (Portuguese) name.
 */
private fun copiedFromPlan(name: String, datasetName: String): Boolean =
    datasetName.isNotBlank() && !name.equals(datasetName, ignoreCase = true)

internal fun CustomItem.inEnglish(): CustomItem {
    val builtIn = builtInExercises[exerciseId]?.takeIf { copiedFromPlan(name, datasetName) }
    return copy(
        name = builtIn?.title ?: name,
        steps = builtIn?.steps ?: steps,
        target = englishTarget(target),
        secondary = englishMuscles(secondary),
        equip = englishEquipment(equip),
        reps = englishDose(reps),
        rest = englishDose(rest),
    )
}

internal fun CustomDay.inEnglish(): CustomDay = copy(label = englishDayLabel(label), items = items.map { it.inEnglish() })

/** A workout's exercises and plan named as the built-in plan names them now. Plans of yours keep their name. */
internal fun englishWorkoutNames(planId: String, planName: String, exercises: List<LoggedExercise>): Pair<String, List<LoggedExercise>> {
    val program = ALL_PROGRAMS.firstOrNull { it.id == planId }
    val titles = program?.allExercises()?.associate { it.id to it.title }.orEmpty()
    val named = exercises.map { logged ->
        if (!copiedFromPlan(logged.name, logged.datasetName)) return@map logged
        val title = titles[logged.id] ?: builtInTitles[logged.id]
        if (title == null) logged else logged.copy(name = title)
    }
    val name = if (planId.startsWith(CUSTOM_PLAN_PREFIX)) planName else program?.name ?: planName
    return name to named
}
