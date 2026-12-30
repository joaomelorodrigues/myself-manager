package com.myselfmanager.app.health

import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSDate
import platform.Foundation.NSError
import platform.Foundation.NSPredicate
import platform.Foundation.NSSortDescriptor
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeIntervalSince1970
import platform.HealthKit.HKAuthorizationRequestStatusUnnecessary
import platform.HealthKit.HKErrorAuthorizationDenied
import platform.HealthKit.HKErrorAuthorizationNotDetermined
import platform.HealthKit.HKErrorDatabaseInaccessible
import platform.HealthKit.HKErrorDomain
import platform.HealthKit.HKErrorNoData
import platform.HealthKit.HKHealthStore
import platform.HealthKit.HKObjectType
import platform.HealthKit.HKQuantityType
import platform.HealthKit.HKQuery
import platform.HealthKit.HKQueryDescriptor
import platform.HealthKit.HKQueryOptionNone
import platform.HealthKit.HKQueryOptionStrictStartDate
import platform.HealthKit.HKSample
import platform.HealthKit.HKSampleQuery
import platform.HealthKit.HKSampleSortIdentifierStartDate
import platform.HealthKit.HKSampleType
import platform.HealthKit.HKStatisticsOptionCumulativeSum
import platform.HealthKit.HKStatisticsQuery
import platform.HealthKit.HKUnit
import platform.HealthKit.predicateForSamplesWithStartDate
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToLong
import kotlin.time.Instant

/** A failed HealthKit query, keeping the `HKError` code. */
internal class HealthKitException(val code: Long, message: String) : Exception(message) {
    /** Health data is encrypted while the iPhone is locked, so nothing can be read. */
    val locked: Boolean get() = code == HKErrorDatabaseInaccessible

    /** The authorization sheet was never answered (or HealthKit refused the type). */
    val notAuthorized: Boolean get() = code == HKErrorAuthorizationNotDetermined || code == HKErrorAuthorizationDenied
}

private fun NSError.toHealthKitException(): HealthKitException =
    HealthKitException(code = if (domain == HKErrorDomain) code else -1L, message = localizedDescription)

internal fun Instant.asNSDate(): NSDate = NSDate.dateWithTimeIntervalSince1970(toEpochMilliseconds() / 1000.0)

internal fun NSDate.asInstant(): Instant = Instant.fromEpochMilliseconds((timeIntervalSince1970 * 1000.0).roundToLong())

/**
 * Suspend wrappers around HealthKit's callback queries. Cancelling the coroutine stops
 * the query.
 */
internal class HealthKitQueries(private val store: HKHealthStore) {

    /**
     * Samples of [types] whose time range overlaps [start, end), oldest first, like a
     * Health Connect `TimeRangeFilter.between`. [limit] 0 means no limit.
     */
    suspend fun samples(types: List<HKSampleType>, start: Instant, end: Instant, limit: Int = 0): List<HKSample> {
        if (types.isEmpty()) return emptyList()
        val predicate = overlapping(start, end)
        val oldestFirst = listOf(NSSortDescriptor(key = HKSampleSortIdentifierStartDate, ascending = true))
        return suspendCancellableCoroutine { continuation ->
            val handler = { _: HKSampleQuery?, results: List<*>?, error: NSError? ->
                if (error != null) {
                    continuation.resumeWithException(error.toHealthKitException())
                } else {
                    continuation.resume(results.orEmpty().filterIsInstance<HKSample>())
                }
            }
            val query = if (types.size == 1) {
                HKSampleQuery(
                    sampleType = types.single(),
                    predicate = predicate,
                    limit = limit.toULong(),
                    sortDescriptors = oldestFirst,
                    resultsHandler = handler,
                )
            } else {
                // One query for several types (iOS 15+): nutrients, distances.
                HKSampleQuery(
                    queryDescriptors = types.map { HKQueryDescriptor(sampleType = it, predicate = predicate) },
                    limit = limit.toLong(),
                    sortDescriptors = oldestFirst,
                    resultsHandler = handler,
                )
            }
            continuation.invokeOnCancellation { store.stopQuery(query) }
            store.executeQuery(query)
        }
    }

    /** Start of the oldest sample of any of [types] in [start, end), or null when there is none. */
    suspend fun earliest(types: List<HKSampleType>, start: Instant, end: Instant): Instant? =
        samples(types, start, end, limit = 1).firstOrNull()?.startDate?.asInstant()

    /**
     * Cumulative sum of [type] for samples that start in [start, end). HealthKit
     * de-duplicates overlapping sources here (iPhone and Watch steps), like the Health
     * Connect aggregate. Null when there is no data.
     */
    suspend fun sum(type: HKQuantityType, unit: HKUnit, start: Instant, end: Instant): Double? {
        val predicate = HKQuery.predicateForSamplesWithStartDate(start.asNSDate(), end.asNSDate(), HKQueryOptionStrictStartDate)
        return suspendCancellableCoroutine { continuation ->
            val query = HKStatisticsQuery(
                quantityType = type,
                quantitySamplePredicate = predicate,
                options = HKStatisticsOptionCumulativeSum,
            ) { _, statistics, error ->
                when {
                    error != null && error.domain == HKErrorDomain && error.code == HKErrorNoData -> continuation.resume(null)
                    error != null -> continuation.resumeWithException(error.toHealthKitException())
                    else -> continuation.resume(statistics?.sumQuantity()?.doubleValueForUnit(unit))
                }
            }
            continuation.invokeOnCancellation { store.stopQuery(query) }
            store.executeQuery(query)
        }
    }

    /** True once the read-authorization sheet has been answered for all of [readTypes]. */
    suspend fun authorizationAnswered(readTypes: Set<HKObjectType>): Boolean =
        suspendCancellableCoroutine { continuation ->
            store.getRequestStatusForAuthorizationToShareTypes(emptySet<HKObjectType>(), readTypes) { status, error ->
                if (error != null) {
                    continuation.resumeWithException(error.toHealthKitException())
                } else {
                    continuation.resume(status == HKAuthorizationRequestStatusUnnecessary)
                }
            }
        }

    private fun overlapping(start: Instant, end: Instant): NSPredicate =
        HKQuery.predicateForSamplesWithStartDate(start.asNSDate(), end.asNSDate(), HKQueryOptionNone)
}
