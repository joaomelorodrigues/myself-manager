package com.myself.app.ui

import com.myself.app.migration.LegacyUiTexts
import com.myself.app.platform.formatFixed
import com.myself.app.platform.monthValue
import com.myself.app.settings.UserProfile
import com.myself.app.ui.theme.rulerSnap
import kotlinx.datetime.LocalDate
import kotlin.math.roundToInt

/** The onboarding screens, one question each, in order. */
enum class OnboardingStep {
    Welcome, Name, Sex, Birth, Weight, Height, Goal, Modules, Nas;

    /** Screens with a question that "Skip" can skip (everything between the welcome and the NAS). */
    val skippable: Boolean get() = this != Welcome && this != Nas

    companion object {
        /** Steps counted by the progress bar (the welcome screen is not one). */
        val counted: Int = entries.size - 1
    }
}

/**
 * What the person has confirmed so far, in the stored [UserProfile] format: `birth`
 * as `yyyy-MM-dd`, `heightCm`/`weightKg` as plain numbers with a dot, `sex` "", "M" or "F".
 * The pickers keep their own position; only "Continue" copies it here.
 */
data class OnboardingAnswers(
    val name: String = "",
    val sex: String = "",
    val birth: String = "",
    val weightKg: String = "",
    val heightCm: String = "",
    val goal: String = "",
) {
    /** "Skip": the question is left unanswered, even if it was answered before. */
    fun skip(step: OnboardingStep): OnboardingAnswers = when (step) {
        OnboardingStep.Name -> copy(name = "")
        OnboardingStep.Sex -> copy(sex = "")
        OnboardingStep.Birth -> copy(birth = "")
        OnboardingStep.Weight -> copy(weightKg = "")
        OnboardingStep.Height -> copy(heightCm = "")
        OnboardingStep.Goal -> copy(goal = "")
        // Skipping the modules keeps every one on: that is in the module switches, not here.
        OnboardingStep.Welcome, OnboardingStep.Modules, OnboardingStep.Nas -> this
    }

    fun toProfile(): UserProfile = onboardingProfile(name, sex, birth, heightCm, weightKg, goal)
}

/** Birth dates offered by the wheel: a hundred years back, up to today. */
fun birthRange(today: LocalDate): ClosedRange<LocalDate> = LocalDate(today.year - 100, 1, 1)..today

val DEFAULT_BIRTH = LocalDate(1990, 1, 1)

/** The wheel's starting date: the saved one when it is valid, otherwise 1 Jan 1990. */
fun birthStart(saved: String, today: LocalDate): LocalDate {
    val range = birthRange(today)
    val parsed = runCatching { LocalDate.parse(saved.trim()) }.getOrNull()
    return (parsed ?: DEFAULT_BIRTH).coerceIn(range.start, range.endInclusive)
}

/** Whole years from [birth] to [today]; the birthday this year counts only once it has come. */
fun ageOn(birth: LocalDate, today: LocalDate): Int {
    val beforeBirthday = today.monthValue < birth.monthValue ||
        (today.monthValue == birth.monthValue && today.day < birth.day)
    return (today.year - birth.year - if (beforeBirthday) 1 else 0).coerceAtLeast(0)
}

fun ageLabel(years: Int): String = if (years == 1) "1 year" else "$years years"

const val WEIGHT_MIN = 30f
const val WEIGHT_MAX = 200f
const val WEIGHT_STEP = 0.5f
const val DEFAULT_WEIGHT = 70f

/** The ruler's starting weight: the saved one snapped to 0.5 kg, or 70 kg. */
fun weightStart(saved: String): Float {
    val parsed = saved.trim().replace(',', '.').toFloatOrNull()?.takeIf { it in WEIGHT_MIN..WEIGHT_MAX }
    return rulerSnap(parsed ?: DEFAULT_WEIGHT, WEIGHT_MIN, WEIGHT_MAX, WEIGHT_STEP)
}

/** Weight as stored: "74" or "74.5". */
fun weightStored(kg: Float): String {
    val snapped = rulerSnap(kg, WEIGHT_MIN, WEIGHT_MAX, WEIGHT_STEP)
    return if (snapped == snapped.roundToInt().toFloat()) snapped.roundToInt().toString() else formatFixed(snapped.toDouble(), 1)
}

/** Weight as shown: the same as stored, "74" or "74.5". */
fun weightShown(kg: Float): String = weightStored(kg)

/**
 * A weight typed by hand ("74,5", "74.5", " 81 "), on the ruler's 0.5 kg marks
 * (74.3 → 74.5). Null when it is not a number or falls outside 30–200 kg.
 */
fun typedWeight(text: String?): Float? {
    val value = typedNumber(text ?: return null, decimals = true) ?: return null
    if (value < WEIGHT_MIN || value > WEIGHT_MAX) return null
    return rulerSnap(value.toFloat(), WEIGHT_MIN, WEIGHT_MAX, WEIGHT_STEP)
}

/** A height typed by hand, in whole centimetres. Null when it is not a number or falls outside 120–220 cm. */
fun typedHeight(text: String?): Int? {
    val value = typedNumber(text ?: return null, decimals = false) ?: return null
    return value.toInt().takeIf { it in HEIGHT_RANGE }
}

/** What the weight field lets through while typing: up to three digits, then "," or "." and one more. */
fun weightInputAllowed(text: String): Boolean = WEIGHT_INPUT.matches(text)

/** What the height field lets through while typing: up to three digits. */
fun heightInputAllowed(text: String): Boolean = HEIGHT_INPUT.matches(text)

const val WEIGHT_PROBLEM = "Weight must be 30 to 200 kg."
const val HEIGHT_PROBLEM = "Height must be 120 to 220 cm."

/**
 * The line under a typed weight: the range in grey, or [WEIGHT_PROBLEM] in red once it
 * is clear the number cannot be used ([tried]: the person pressed OK or "Continue").
 * A number still being typed ("7" on the way to "74") is not an error yet.
 */
fun typedWeightProblem(text: String, tried: Boolean): String? = when {
    typedWeight(text) != null -> null
    tried -> WEIGHT_PROBLEM
    (typedNumber(text, decimals = true) ?: 0.0) > WEIGHT_MAX -> WEIGHT_PROBLEM
    else -> null
}

/** Same as [typedWeightProblem], for the height. */
fun typedHeightProblem(text: String, tried: Boolean): String? = when {
    typedHeight(text) != null -> null
    tried -> HEIGHT_PROBLEM
    (typedNumber(text, decimals = false) ?: 0.0) > HEIGHT_RANGE.last -> HEIGHT_PROBLEM
    else -> null
}

private val WEIGHT_INPUT = Regex("\\d{0,3}([.,]\\d?)?")
private val HEIGHT_INPUT = Regex("\\d{0,3}")
private val TYPED_DECIMAL = Regex("\\d{1,3}([.,]\\d*)?")
private val TYPED_WHOLE = Regex("\\d{1,3}")

private fun typedNumber(text: String, decimals: Boolean): Double? {
    val clean = text.trim()
    if (!(if (decimals) TYPED_DECIMAL else TYPED_WHOLE).matches(clean)) return null
    return clean.replace(',', '.').removeSuffix(".").toDoubleOrNull()
}

val HEIGHT_RANGE = 120..220
const val DEFAULT_HEIGHT = 170

/** The wheel's starting height in cm: the saved one when it fits the wheel, or 170. */
fun heightStart(saved: String): Int {
    val parsed = saved.trim().replace(',', '.').toDoubleOrNull()?.roundToInt()
    return if (parsed != null && parsed in HEIGHT_RANGE) parsed else DEFAULT_HEIGHT
}

fun heightIndex(cm: Int): Int = cm.coerceIn(HEIGHT_RANGE) - HEIGHT_RANGE.first

fun heightAt(index: Int): Int = (HEIGHT_RANGE.first + index).coerceIn(HEIGHT_RANGE)

/** The ready-made goals; "Other" lets the person type one. The label is what gets saved. */
val GOAL_OPTIONS = listOf("Build muscle", "Lose fat", "Get stronger", "Stay fit")

/**
 * A saved goal as it reads now: a ready-made goal saved in Portuguese by an older version
 * becomes its English label ([LegacyUiTexts.goals]); anything else is kept, trimmed.
 */
fun currentGoal(saved: String): String = saved.trim().let { LegacyUiTexts.goals[it] ?: it }

/** Which card a saved goal selects: one of [GOAL_OPTIONS], "Other" for anything else, "" for none. */
fun goalChoice(saved: String): String {
    val goal = currentGoal(saved)
    return when {
        goal.isEmpty() -> ""
        goal in GOAL_OPTIONS -> goal
        else -> GOAL_OTHER
    }
}

const val GOAL_OTHER = "Other"

/** The goal "Continue" saves, or "" when nothing usable is chosen yet. */
fun goalValue(choice: String, other: String): String = when (choice) {
    GOAL_OTHER -> other.trim()
    in GOAL_OPTIONS -> choice
    else -> ""
}

/** "Health", "Health and Workout", "Health, Workout and Mind". */
internal fun joinTitles(titles: List<String>): String = when (titles.size) {
    0 -> ""
    1 -> titles[0]
    else -> titles.dropLast(1).joinToString(", ") + " and " + titles.last()
}
