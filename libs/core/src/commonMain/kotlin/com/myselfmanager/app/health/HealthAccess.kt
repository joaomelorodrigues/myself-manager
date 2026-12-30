package com.myselfmanager.app.health

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Asks the platform for health read access (Health Connect's permission screens, the HealthKit
 * sheet), then sends [com.myselfmanager.app.ui.AppEvents.refresh]. The app provides it; a preview or a
 * test has none.
 */
val LocalRequestHealthAccess = staticCompositionLocalOf<() -> Unit> { {} }
