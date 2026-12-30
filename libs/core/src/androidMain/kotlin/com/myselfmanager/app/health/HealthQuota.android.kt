package com.myselfmanager.app.health

/**
 * The platform client throws `android.health.connect.HealthConnectException`, which
 * only exists on Android 14+, so its error code is read reflectively.
 */
internal actual fun isPlatformRateLimit(error: Throwable): Boolean {
    if (error.javaClass.name != "android.health.connect.HealthConnectException") return false
    val code = runCatching {
        error.javaClass.getMethod("getErrorCode").invoke(error) as Int
    }.getOrNull()
    return code == HealthQuota.ERROR_RATE_LIMIT_EXCEEDED
}
