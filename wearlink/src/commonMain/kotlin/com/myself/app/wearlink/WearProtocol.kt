package com.myself.app.wearlink

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/*
 * Workout's part of the phone ↔ watch link, over the Wearable Data Layer (the skeleton's part,
 * which modules are on, is [WearShellPaths]).
 *
 * The phone stays the source of truth: it holds the plan, the history, the NAS login and Health
 * Connect. It publishes [WearPlan] (the active plan, ready to train) as one data item. The watch
 * answers with one data item per finished workout ([WearSession]); the phone saves it like a
 * workout done on the phone, sends it to the NAS and deletes the item, which tells the watch it
 * arrived. Data items wait while the two are apart and are delivered when they meet again.
 */
object WearPaths {
    /** The plan, published by the phone. */
    const val PLAN = "/myself/workout/plan"

    /** One finished workout per item, published by the watch: `/myself/workout/session/<date>_<day>`. */
    const val SESSION_PREFIX = "/myself/workout/session/"

    /**
     * The exercise animations of the plan, published by the phone: one item whose assets are the
     * GIFs, keyed by file name (`0025-EIeI8Vf.gif`). Unchanged GIFs are not sent again.
     */
    const val GIFS = "/myself/workout/gifs"

    /** Message from the watch: "send me the plan again". */
    const val REQUEST = "/myself/workout/request"

    /** Declared by the phone app (`android_wear_capabilities`), so the watch finds it. */
    const val PHONE_CAPABILITY = "myself_phone"

    /** Declared by the watch app. */
    const val WATCH_CAPABILITY = "myself_watch"

    fun session(date: String, day: String): String = "$SESSION_PREFIX${date}_$day"

    /**
     * The (date, day) of a workout item, at [SESSION_PREFIX] or at the prefix an older version
     * used ([Legacy.SESSION_PREFIX]); null for any other path.
     */
    fun sessionKey(path: String): Pair<String, String>? {
        val prefix = listOf(SESSION_PREFIX, Legacy.SESSION_PREFIX).firstOrNull { path.startsWith(it) } ?: return null
        val key = path.removePrefix(prefix)
        val date = key.substringBefore('_', "")
        val day = key.substringAfter('_', "")
        return if (date.isEmpty() || day.isEmpty()) null else date to day
    }

    /**
     * The paths of the versions before December 2026. Still read, so a workout or a plan left in
     * the Data Layer by one of them arrives; never written. They can go once no device has them.
     */
    object Legacy {
        const val PLAN = "/myself/treino/plano"
        const val SESSION_PREFIX = "/myself/treino/sessao/"
        const val GIFS = "/myself/treino/gifs"
        const val REQUEST = "/myself/treino/pedir"
    }
}

/** One set as the watch shows and logs it. */
@Serializable
data class WearSet(
    val kg: Double? = null,
    val reps: Int? = null,
    val done: Boolean = false,
    /** Seconds of work in a timed set, both sides together. */
    val seconds: Int? = null,
)

/** One exercise of a workout, with today's dose and the sets filled from last time. */
@Serializable
data class WearExercise(
    val id: String,
    /** The name the phone shows. */
    val name: String,
    val datasetName: String = "",
    /** The dose as the plan writes it: "8–10", "8/side", "30 s", "5 min". */
    val reps: String = "",
    /** "60 s", "2 min", "—". */
    val rest: String = "",
    /** Rest after each set, in seconds; null for none. */
    val restSeconds: Int? = null,
    /** A set against the clock: its seconds, both sides together. Null for sets of reps. */
    val timedSeconds: Int? = null,
    /** 2 for "per side" / "per leg" timed sets: the watch buzzes halfway to switch. */
    val sides: Int = 1,
    /** "Effort 7/10", when the plan gives one. */
    val effort: String? = null,
    /** Your own note for the exercise. */
    val note: String? = null,
    /** Whether a load is logged (kg). Off for body weight, timed work and plans with nothing to load. */
    val load: Boolean = true,
    /** One per prescribed set, with the kg and reps of last time. */
    val sets: List<WearSet> = emptyList(),
    /** The progression hint: "Go up to 62.5 kg (+2.5)." */
    val hint: String? = null,
    /** The animation's file name, sent as an asset of [WearPaths.GIFS]. */
    val gif: String? = null,
    /** "Chest · triceps, shoulders". */
    val muscles: String? = null,
    /** How to do it, as the phone shows it. */
    val steps: List<String> = emptyList(),
)

/** One workout of the plan (Workout A, Workout B…). */
@Serializable
data class WearDay(
    val id: String,
    val label: String,
    /** Easy cardio (zone 2). */
    val easy: Boolean = false,
    /** About how long it takes, in minutes. */
    val minutes: Int? = null,
    val exercises: List<WearExercise> = emptyList(),
)

/** The active plan, as the phone publishes it. No [planId] means there is no plan to train. */
@Serializable
data class WearPlan(
    val version: Int = 1,
    /** When the phone built it, ISO-8601 with the Lisbon offset. */
    val generatedAt: String = "",
    /** The Lisbon day it was built for: the week, the suggestion and [doneToday] belong to it. */
    val date: String = "",
    val planId: String? = null,
    val planName: String = "",
    val week: Int = 1,
    val phaseName: String = "",
    /** The workout after the last one done (A, B, C, A…). Only a suggestion. */
    val suggestedDay: String? = null,
    /** Workouts finished on [date]. */
    val doneToday: List<String> = emptyList(),
    val days: List<WearDay> = emptyList(),
)

/** One exercise as done on the watch. */
@Serializable
data class WearLogged(
    val id: String,
    val name: String,
    val datasetName: String = "",
    val sets: List<WearSet> = emptyList(),
)

/** A workout done on the watch. The phone turns it into a `workout_<date>_<day>.json` session. */
@Serializable
data class WearSession(
    /** The Lisbon day it was done. */
    val date: String,
    val day: String,
    val planId: String,
    val planName: String = "",
    val week: Int = 1,
    val startedAt: String,
    val finishedAt: String,
    val exercises: List<WearLogged> = emptyList(),
)

object WearJson {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun encodePlan(plan: WearPlan): String = json.encodeToString(WearPlan.serializer(), plan)

    fun decodePlan(text: String): WearPlan = json.decodeFromString(WearPlan.serializer(), text)

    fun encodeSession(session: WearSession): String = json.encodeToString(WearSession.serializer(), session)

    fun decodeSession(text: String): WearSession = json.decodeFromString(WearSession.serializer(), text)

    fun encodeModules(modules: WearModules): String = json.encodeToString(WearModules.serializer(), modules)

    fun decodeModules(text: String): WearModules = json.decodeFromString(WearModules.serializer(), text)
}
