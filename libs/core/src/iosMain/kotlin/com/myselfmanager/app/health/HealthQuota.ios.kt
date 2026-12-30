package com.myselfmanager.app.health

/** HealthKit has no read quota, so only the message checks in [HealthQuota.isRateLimit] apply. */
internal actual fun isPlatformRateLimit(error: Throwable): Boolean = false
