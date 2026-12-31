package com.myselfmanager.app.sharelink

/**
 * How much of an exercise a plan starts with, by its kind: the same whether it is picked in the app
 * or added by an assistant through the server.
 */
data class ExerciseDose(val sets: Int, val reps: String, val rest: String) {
    companion object {
        /** For the catalogue's [bodyPart] and [name] ("cardio", "side plank"). */
        fun of(bodyPart: String, name: String): ExerciseDose {
            val lower = name.lowercase()
            return when {
                bodyPart == "cardio" -> ExerciseDose(1, "10 min", "—")
                "stretch" in lower -> ExerciseDose(1, "30 s", "—")
                "plank" in lower || "hold" in lower || "wall sit" in lower -> ExerciseDose(3, "30 s", "45 s")
                else -> ExerciseDose(3, "10–12", "60 s")
            }
        }
    }
}
