package com.myselfmanager.app.health

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * Health Connect answers a burst of reads with error 7
 * (`ERROR_RATE_LIMIT_EXCEEDED`). The platform client wraps that as a generic
 * exception, so the code is read reflectively on Android ([isPlatformRateLimit])
 * and the message is checked too. HealthKit has no such limit.
 */
object HealthQuota {
    const val ERROR_RATE_LIMIT_EXCEEDED = 7

    fun isRateLimit(error: Throwable): Boolean {
        var current: Throwable? = error
        while (current != null) {
            if (isPlatformRateLimit(current)) return true
            val text = current.message?.lowercase().orEmpty()
            if (text.contains("quota") || text.contains("rate limit") || text.contains("rate_limit")) {
                return true
            }
            current = current.cause
        }
        return false
    }

    suspend fun <T> retrying(
        attempts: Int = 6,
        initialDelayMillis: Long = 2_000,
        maxDelayMillis: Long = 60_000,
        sleep: suspend (Long) -> Unit = { delay(it) },
        block: suspend () -> T,
    ): T {
        var wait = initialDelayMillis
        var last: Exception? = null
        repeat(attempts) { index ->
            try {
                return block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                last = e
                if (!isRateLimit(e) || index == attempts - 1) throw e
                sleep(wait)
                wait = (wait * 2).coerceAtMost(maxDelayMillis)
            }
        }
        throw last ?: IllegalStateException("Health Connect rate limit")
    }
}

/**
 * True when [error] itself (not its causes) is the platform's rate-limit error.
 * Android: `android.health.connect.HealthConnectException` with
 * [HealthQuota.ERROR_RATE_LIMIT_EXCEEDED]. iOS: always false.
 */
internal expect fun isPlatformRateLimit(error: Throwable): Boolean
