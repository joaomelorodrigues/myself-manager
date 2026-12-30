package com.myselfmanager.app.vitals

import com.myselfmanager.app.platform.minusDays
import kotlinx.datetime.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** The number a topic is known by, on its card and its page; null on a day without it. */
internal fun VitalsTopic.valueOn(day: VitalsDay): Double? = when (this) {
    VitalsTopic.SLEEP -> day.sleep.hours
    VitalsTopic.ACTIVITY -> day.activity.steps?.toDouble()
    VitalsTopic.HEART -> day.heart.restingBpm?.toDouble()
    VitalsTopic.BODY -> day.body.weightKg
    VitalsTopic.FOOD -> day.food.kcal?.toDouble()
}

/** Less apart than this is about the same. */
internal val VitalsTopic.same: Double
    get() = when (this) {
        VitalsTopic.SLEEP -> 10 / 60.0
        VitalsTopic.ACTIVITY -> 250.0
        VitalsTopic.HEART -> 1.0
        VitalsTopic.BODY -> 0.2
        VitalsTopic.FOOD -> 50.0
    }

/**
 * How [date] compares with the average of the person's 7 days before it: "2 below your week". Null
 * without a value or with fewer than 3 of those days.
 */
internal fun weekLine(topic: VitalsTopic, days: List<VitalsDay>, date: LocalDate, today: LocalDate): String? {
    val value = days.find { it.date == date }?.let(topic::valueOn) ?: return null
    val week = windowEnding(days, date.minusDays(1), 7).mapNotNull(topic::valueOn)
    if (week.size < 3) return null
    val diff = value - week.average()
    val size = abs(diff)
    if (size < topic.same) return "about the same as your week"
    // Steps and food still add up today: less than a whole day says nothing yet.
    if (diff < 0 && date == today && (topic == VitalsTopic.ACTIVITY || topic == VitalsTopic.FOOD)) return null
    val amount = when (topic) {
        VitalsTopic.SLEEP -> (size * 60).roundToInt().let { if (it < 60) "$it min" else formatHours(size) }
        VitalsTopic.ACTIVITY -> formatSteps(size.roundToLong())
        VitalsTopic.HEART -> "${size.roundToInt()}"
        VitalsTopic.BODY -> formatKg(size)
        VitalsTopic.FOOD -> formatKcal(size.roundToInt())
    }
    return "$amount ${if (diff < 0) "below" else "above"} your week"
}
