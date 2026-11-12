package com.myself.app.health

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * Health Connect answers a burst of reads with error 7
 * (`ERROR_RATE_LIMIT_EXCEEDED`). The platform client wraps that as a generic
 * exception, so the code is read reflectively and the message is checked too.
 */
object HealthQuota {
    const val ERROR_RATE_LIMIT_EXCEEDED = 7

    fun isRateLimit(error: Throwable): Boolean {
        var current: Throwable? = error
        while (current != null) {
            if (current.javaClass.name == "android.health.connect.HealthConnectException") {
                val code = runCatching {
                    current.javaClass.getMethod("getErrorCode").invoke(current) as Int
                }.getOrNull()
                if (code == ERROR_RATE_LIMIT_EXCEEDED) return true
            }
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
