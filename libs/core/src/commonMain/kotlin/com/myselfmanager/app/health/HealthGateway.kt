package com.myselfmanager.app.health

import com.myselfmanager.app.backfill.EarliestScan
import com.myselfmanager.app.backfill.HISTORY_FLOOR
import com.myselfmanager.app.export.HealthDayDocument
import com.myselfmanager.app.platform.PlatformContext
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlin.time.Instant

/** Whether the platform health store can be used at all. */
enum class HealthStoreStatus {
    /** Health Connect installed and current / HealthKit available. */
    AVAILABLE,

    /** Health Connect is installed but needs a Play Store update. */
    NEEDS_UPDATE,

    /** Health Connect is not installed. */
    NOT_INSTALLED,

    /** The device cannot store health data (iPad without Health, old Android). */
    UNSUPPORTED,
}

/**
 * What the person has allowed.
 *
 * Health Connect reports each read permission. HealthKit never says whether read access
 * was granted (Apple hides that on purpose), so on iOS [dataGranted] means "the
 * authorization sheet has been answered" and the counts cover the types asked for.
 */
data class HealthAccess(
    val grantedCount: Int = 0,
    val requiredCount: Int = 0,
    /** At least one record type can be read. */
    val dataGranted: Boolean = false,
    /** Reads are allowed while the app is in the background. */
    val backgroundGranted: Boolean = false,
    /** Reads older than ~30 days are allowed (always true on iOS). */
    val historyGranted: Boolean = false,
)

/**
 * The phone's health store: Health Connect on Android, HealthKit on iOS.
 *
 * Both map their records to the same [com.myselfmanager.app.export.HealthDayInputs] so the
 * days on the server keep one format.
 */
interface HealthGateway {
    /** Product name shown in the UI ("Health Connect", "Apple Health"). */
    val storeName: String

    /** JSON record groups this platform can fill, in export order. */
    val recordTypeNames: List<String>

    fun status(): HealthStoreStatus

    fun isAvailable(): Boolean = status() == HealthStoreStatus.AVAILABLE

    /** False when this store cannot read past data at all. */
    fun historyFeatureAvailable(): Boolean

    suspend fun access(): HealthAccess

    /** Earliest Lisbon day with data, per record type, from [floor] forward. */
    suspend fun findEarliest(floor: LocalDate = HISTORY_FLOOR): EarliestScan

    /** Steps for that Lisbon day, de-duplicated across sources. Null when unknown. */
    suspend fun readTodaySteps(date: LocalDate): Long?

    /** Sleep hours from 18:00 the previous Lisbon day until 14:00 on [morning]. */
    suspend fun readNightSleepHours(morning: LocalDate): Double?

    /**
     * Every record for that Lisbon day.
     *
     * @param activeTypes when set, only these record groups are read (backfill skips
     *   types that have no data yet).
     * @throws HealthPermissionException when nothing can be read.
     */
    suspend fun readDay(
        date: LocalDate,
        exportedAt: Instant = Clock.System.now(),
        activeTypes: Set<String>? = null,
    ): HealthDayDocument
}

/** Health Connect on Android, HealthKit on iOS. */
expect fun healthGateway(context: PlatformContext): HealthGateway
