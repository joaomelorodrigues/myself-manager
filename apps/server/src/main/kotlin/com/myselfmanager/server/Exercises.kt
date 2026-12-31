package com.myselfmanager.server

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** An exercise of the app's catalogue, as an assistant finds it. */
@Serializable
data class Exercise(
    val id: String,
    val name: String,
    val bodyPart: String,
    val equipment: String,
    val target: String,
    val secondary: List<String> = emptyList(),
) {
    /** As the app shows it: "Barbell full squat". */
    val title: String get() = name.replaceFirstChar { it.uppercaseChar() }
}

/** The app's exercise catalogue, packed with the server (`exercises.json`). */
object Exercises {
    @Serializable
    private data class File(val exercises: List<Exercise>)

    val all: List<Exercise> by lazy {
        val text = checkNotNull(Exercises::class.java.getResource("/exercises.json")) { "exercises.json isn't packed with the server." }.readText()
        Json { ignoreUnknownKeys = true }.decodeFromString<File>(text).exercises
    }

    private val byId by lazy { all.associateBy { it.id } }

    val bodyParts: List<String> by lazy { all.map { it.bodyPart }.distinct().sorted() }
    val equipment: List<String> by lazy { all.map { it.equipment }.distinct().sorted() }
    val muscles: List<String> by lazy { all.map { it.target }.distinct().sorted() }

    fun byId(id: String): Exercise? = byId[id]

    /** The one with this id, or with exactly this name. */
    fun find(idOrName: String): Exercise? = byId[idOrName.trim()] ?: normal(idOrName).let { name -> all.firstOrNull { normal(it.name) == name } }

    /** Those with every word of [query] in their name, muscles, equipment or part of the body; by name first. */
    fun search(query: String, bodyPart: String? = null, equipment: String? = null, muscle: String? = null): List<Exercise> {
        val wanted = normal(query)
        val words = wanted.split(' ').filter { it.isNotEmpty() }
        return all.filter { exercise ->
            val hay = normal("${exercise.name} ${exercise.bodyPart} ${exercise.equipment} ${exercise.target} ${exercise.secondary.joinToString(" ")}")
            (bodyPart == null || exercise.bodyPart == bodyPart) &&
                (equipment == null || exercise.equipment == equipment) &&
                (muscle == null || exercise.target == muscle) &&
                words.all { it in hay }
        }.sortedWith(
            compareBy<Exercise> { exercise ->
                val name = normal(exercise.name)
                when {
                    name == wanted -> 0
                    name.startsWith(wanted) -> 1
                    wanted in name -> 2
                    words.all { it in name } -> 3
                    else -> 4
                }
            }.thenBy { it.name.length }.thenBy { it.name },
        )
    }

    private fun normal(text: String): String = text.lowercase().replace(Regex("[^a-z0-9°/]+"), " ").trim()
}
