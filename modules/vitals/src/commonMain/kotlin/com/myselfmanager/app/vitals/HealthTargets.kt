package com.myselfmanager.app.vitals

import com.myselfmanager.app.platform.isoDateOrNull
import com.myselfmanager.app.settings.UserProfile
import kotlinx.datetime.LocalDate
import kotlinx.datetime.yearsUntil
import kotlin.math.pow
import kotlin.math.roundToInt

/** What a day should have, for this person: an estimate to aim at, not medical advice. */
data class HealthTargets(val proteinG: Int, val kcal: Int?)

/**
 * [profile]'s targets, by the last weight measured ([measuredKg]) or else the one they gave. Null
 * without a weight.
 *
 * - Protein: grams per kilo by goal, inside the 1.4 to 2.0 the sports nutrition reviews give people who
 *   train (Morton 2018, doi 10.1136/bjsports-2017-097608: gains level off about 1.6). Above a body
 *   mass index of 30 it follows the weight of 30: the rest needs no protein.
 * - Calories: the resting ones by Mifflin-St Jeor (1990, doi 10.1093/ajcn/51.2.241), times 1.5 for
 *   someone who trains a few times a week, 10% more to build muscle or 15% less to lose fat, never
 *   under the resting ones. Null for a minor, who the formula isn't for, or without age and height.
 */
fun healthTargets(profile: UserProfile, measuredKg: Double?, today: LocalDate): HealthTargets? {
    val kg = measuredKg ?: profile.weightKg.toDoubleOrNull() ?: return null
    val cm = profile.heightCm.toDoubleOrNull()
    val perKg = when (profile.goal) {
        "Lose fat" -> 2.0
        "Build muscle", "Get stronger" -> 1.6
        else -> 1.4
    }
    val forProtein = if (cm == null) kg else minOf(kg, 30 * (cm / 100).pow(2))
    val age = isoDateOrNull(profile.birthDate)?.yearsUntil(today)
    val kcal = if (cm == null || age == null || age < 18) null else {
        // Halfway between a man's and a woman's when they'd rather not say.
        val sex = when (profile.sex) { "M" -> 5; "F" -> -161; else -> -78 }
        val resting = 10 * kg + 6.25 * cm - 5 * age + sex
        val goal = when (profile.goal) { "Build muscle" -> 1.10; "Lose fat" -> 0.85; else -> 1.0 }
        ((resting * 1.5 * goal).coerceAtLeast(resting) / 50).roundToInt() * 50
    }
    return HealthTargets(proteinG = (forProtein * perKg / 5).roundToInt() * 5, kcal = kcal)
}
