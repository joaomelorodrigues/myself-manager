package com.myselfmanager.app.migration

/**
 * Portuguese forms of profile values written before December 2026, when the app's text was
 * in Portuguese. They are only read, so data saved by an older version still works; new data
 * is written in English.
 */
object LegacyUiTexts {
    /** The ready-made onboarding goals, saved as their label in the profile: Portuguese → English. */
    val goals: Map<String, String> = mapOf(
        "Ganhar músculo" to "Build muscle",
        "Perder gordura" to "Lose fat",
        "Ganhar força" to "Get stronger",
        "Manter a forma" to "Stay fit",
    )
}
