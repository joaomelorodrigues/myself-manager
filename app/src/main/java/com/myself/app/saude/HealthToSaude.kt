package com.myself.app.saude

import com.myself.app.export.HealthDayDocument
import com.myself.app.export.LisbonTime
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlin.math.roundToInt

fun saudeFromHealth(document: HealthDayDocument, manualHrv: Double? = null): SaudeDay {
    val date = runCatching { LocalDate.parse(document.date) }.getOrDefault(LisbonTime.today())
    val summary = document.summary
    val sleepSessions = document.records.sleepSessions
    val bedtime = sleepSessions.minOfOrNull { it.start }?.let(::clockOf)
    val wake = sleepSessions.maxOfOrNull { it.end }?.let(::clockOf)
    val stages = summary.sleep.stagesMinutes
    val hours = summary.sleep.asleepMinutes.takeIf { it > 0.0 }?.div(60.0)
        ?: sleepSessions.sumOf { it.durationMinutes }.takeIf { it > 0.0 }?.div(60.0)
    val samples = document.records.heartRate.flatMap { it.samples }.map { it.beatsPerMinute }
    val spo2Values = document.records.oxygenSaturation.map { spo2Percent(it.value) }
    val spo2 = spo2Values.minOrNull()
    val hrv = manualHrv ?: summary.avgHeartRateVariabilityRmssdMs
    return SaudeDay(
        date = date,
        sleep = SleepView(
            hours = hours,
            bedtime = bedtime,
            wake = wake,
            deepMin = stages.deep,
            lightMin = stages.light,
            remMin = stages.rem,
            awakeMin = stages.awake,
        ),
        activity = ActivityView(
            steps = summary.steps.takeIf { it > 0 },
            activeKcal = summary.activeCaloriesKcal.takeIf { it > 0.0 },
            distanceKm = summary.distanceMeters.takeIf { it > 0.0 }?.div(1000.0),
        ),
        heart = HeartView(
            restingBpm = summary.restingHeartRateBpm?.toInt(),
            sleepBpm = sleepHeart(document),
            minBpm = samples.minOrNull()?.toInt(),
            maxBpm = samples.maxOrNull()?.toInt(),
            spo2 = spo2,
            spo2Dip = spo2 != null && spo2 < SPO2_DIP,
            hrvMs = hrv,
            hrvManual = manualHrv != null,
        ),
        body = BodyView(
            weightKg = summary.latestWeightKg,
            fatPercent = summary.latestBodyFatPercent,
            muscleKg = document.records.leanBodyMass.maxByOrNull { it.time }?.value,
        ),
    )
}

private fun sleepHeart(document: HealthDayDocument): Int? {
    val windows = document.records.sleepSessions.mapNotNull { session ->
        val start = runCatching { OffsetDateTime.parse(session.start) }.getOrNull() ?: return@mapNotNull null
        val end = runCatching { OffsetDateTime.parse(session.end) }.getOrNull() ?: return@mapNotNull null
        start to end
    }
    if (windows.isEmpty()) return null
    val during = document.records.heartRate.flatMap { record ->
        record.samples.mapNotNull { sample ->
            val time = runCatching { OffsetDateTime.parse(sample.time) }.getOrNull() ?: return@mapNotNull null
            if (windows.any { time >= it.first && time <= it.second }) sample.beatsPerMinute else null
        }
    }
    if (during.isEmpty()) return null
    return during.average().roundToInt()
}

private fun spo2Percent(value: Double): Double = if (value <= 1.5) value * 100.0 else value

private fun clockOf(iso: String): String? = runCatching {
    OffsetDateTime.parse(iso).atZoneSameInstant(LisbonTime.zone).toLocalTime()
        .let { "%02d:%02d".format(it.hour, it.minute) }
}.getOrNull()
