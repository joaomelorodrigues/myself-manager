package com.myselfmanager.app.testing

import com.myselfmanager.app.backfill.EarliestScan
import com.myselfmanager.app.export.HealthDayDocument
import com.myselfmanager.app.export.HealthDayInputs
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.export.OriginInput
import com.myselfmanager.app.export.StepsInput
import com.myselfmanager.app.export.buildHealthDay
import com.myselfmanager.app.health.HealthAccess
import com.myselfmanager.app.health.HealthGateway
import com.myselfmanager.app.health.HealthStoreStatus
import com.myselfmanager.app.platform.plusSeconds
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atStartOfDayIn
import kotlin.time.Instant

/** Health store that has steps on every day and remembers which days were read. */
class FakeHealth : HealthGateway {
    val reads = mutableListOf<LocalDate>()

    override val storeName: String = "Health Connect"
    override val recordTypeNames: List<String> = listOf("steps")
    override fun status(): HealthStoreStatus = HealthStoreStatus.AVAILABLE
    override fun historyFeatureAvailable(): Boolean = true
    override suspend fun access(): HealthAccess = HealthAccess(1, 1, dataGranted = true, backgroundGranted = true, historyGranted = true)
    override suspend fun findEarliest(floor: LocalDate): EarliestScan = EarliestScan()
    override suspend fun readTodaySteps(date: LocalDate): Long? = null
    override suspend fun readNightSleepHours(morning: LocalDate): Double? = null
    override suspend fun readDay(date: LocalDate, exportedAt: Instant, activeTypes: Set<String>?): HealthDayDocument {
        reads += date
        return stepDay(date)
    }
}

/** A Lisbon day with one steps record. */
fun stepDay(date: LocalDate): HealthDayDocument {
    val origin = OriginInput(
        recordId = "r",
        sourcePackage = "com.sec.android.app.shealth",
        recordingMethod = "automatic",
        lastModified = Instant.parse("2020-01-01T00:00:00Z"),
    )
    val start = date.atStartOfDayIn(LisbonTime.zone)
    return buildHealthDay(
        date,
        Instant.parse("2026-11-12T10:00:00Z"),
        HealthDayInputs(steps = listOf(StepsInput(start, start.plusSeconds(60), 12, origin))),
    )
}
