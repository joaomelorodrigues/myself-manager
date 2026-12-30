package com.myselfmanager.app.vitals

import com.myselfmanager.app.health.HealthGateway
import com.myselfmanager.app.health.HealthStoreStatus
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.isIos
import com.myselfmanager.app.platform.openHealthInstall
import com.myselfmanager.app.platform.openHealthSettings
import com.myselfmanager.app.ui.UiState

/** The one thing to do next for Health to read the phone's days; [action] is its button. */
enum class HealthStep(val action: String) {
    INSTALL("Install Health Connect"),
    UPDATE("Update Health Connect"),
    ACCESS("Review permissions"),
    HISTORY("Allow past data"),
    ;

    /** Opens where it is done: [requestAccess] is the platform's own question. */
    fun start(context: PlatformContext, requestAccess: () -> Unit) = when (this) {
        INSTALL, UPDATE -> openHealthInstall(context)
        ACCESS -> requestAccess()
        HISTORY -> openHealthSettings(context)
    }
}

/** What its settings ask for next; null when all that can be allowed is. */
internal fun UiState.nextStep(): HealthStep? {
    // Past data counts as one of the permissions, and some versions of Health Connect can't give it.
    val typesMissing = requiredCount - grantedCount - if (historyGranted) 0 else 1
    return when {
        // Still checking.
        requiredCount == 0 -> null
        // iOS has nothing to install: Health is part of the system.
        !healthAvailable -> if (isIos) null else if (healthNeedsUpdate) HealthStep.UPDATE else HealthStep.INSTALL
        !dataGranted || typesMissing > 0 -> HealthStep.ACCESS
        !historyGranted && historyFeatureAvailable -> HealthStep.HISTORY
        else -> null
    }
}

/** What a day with nothing in it may be missing; null when the phone's days can be read. */
internal suspend fun HealthGateway.stepToRead(): HealthStep? = when (status()) {
    HealthStoreStatus.AVAILABLE -> HealthStep.ACCESS.takeIf { !access().dataGranted }
    HealthStoreStatus.NEEDS_UPDATE -> HealthStep.UPDATE
    HealthStoreStatus.NOT_INSTALLED -> HealthStep.INSTALL.takeIf { !isIos }
    HealthStoreStatus.UNSUPPORTED -> null
}
