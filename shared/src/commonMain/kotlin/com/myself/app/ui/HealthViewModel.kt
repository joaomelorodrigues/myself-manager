package com.myself.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.myself.app.backfill.summaryMessage
import com.myself.app.health.HealthAccess
import com.myself.app.health.HealthStoreStatus
import com.myself.app.health.healthGateway
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.batteryUnrestricted
import com.myself.app.platform.filesPath
import com.myself.app.platform.isIos
import com.myself.app.settings.NasSettings
import com.myself.app.settings.SettingsRepository
import com.myself.app.store.LocalHealthStore
import com.myself.app.store.SyncLogEntry
import com.myself.app.sync.NasSignIn
import com.myself.app.sync.SyncScheduler
import com.myself.app.sync.signInToNas
import com.myself.app.workout.simpleMessage

/** Product name of the phone's health store before the gateway answers. */
internal val defaultHealthStoreName: String get() = if (isIos) "Apple Health" else "Health Connect"

data class UiState(
    val healthAvailable: Boolean = false,
    val healthNeedsUpdate: Boolean = false,
    val healthStatus: String = "Checking $defaultHealthStoreName…",
    /** "Health Connect" or "Apple Health", for labels that name the store. */
    val healthStore: String = defaultHealthStoreName,
    val grantedCount: Int = 0,
    val requiredCount: Int = 0,
    val backgroundGranted: Boolean = false,
    val historyGranted: Boolean = false,
    val dataGranted: Boolean = false,
    val settingsComplete: Boolean = false,
    val baseUrl: String = NasSettings.DEFAULT_BASE_URL,
    val username: String = "",
    val folder: String = NasSettings.DEFAULT_BASE_FOLDER,
    val deviceName: String = NasSettings.DEFAULT_DEVICE_NAME,
    val trustSelfSigned: Boolean = true,
    val hasPassword: Boolean = false,
    val lastSuccess: String? = null,
    val lastError: String? = null,
    val pendingCount: Int = 0,
    val log: List<SyncLogEntry> = emptyList(),
    val batteryUnrestricted: Boolean = false,
    val syncRunning: Boolean = false,
    val todaySteps: Long? = null,
    val sleepHours: Double? = null,
    val historyFeatureAvailable: Boolean = false,
    val history: HistoryUi = HistoryUi(),
    /** Ready to show: raw sync messages go through [simpleMessage] before they get here. */
    val banner: String? = null,
    /** The banner reports a failure, so the toast is drawn as an error. */
    val bannerError: Boolean = false,
    /** A NAS problem that needs the person (see [com.myself.app.sync.nasAlert]). */
    val nasAlert: String? = null,
    val deviceTrusted: Boolean = false,
    val otpNeeded: Boolean = false,
    val otpPrompt: OtpPrompt? = null,
)

data class HistoryUi(
    val running: Boolean = false,
    val paused: Boolean = false,
    val currentDate: String? = null,
    val done: Int = 0,
    val total: Int = 0,
    val uploaded: Int = 0,
    val emptyDays: Int = 0,
    /** Days not sent again because their file was already on the NAS. */
    val alreadyOnNas: Int = 0,
    val errors: Int = 0,
    val earliest: String? = null,
    val through: String? = null,
    val earliestByType: Map<String, String> = emptyMap(),
    val finished: Boolean = false,
    val message: String? = null,
)

fun historyAccessMessage(featureAvailable: Boolean): String = if (featureAvailable) {
    "Without the history permission, Health Connect only shows about 30 days before you first allowed access. Open Health Connect and allow past data."
} else {
    "This version of Health Connect can't read past data. Readings are limited to about 30 days."
}

data class OtpPrompt(
    /** Ready to show, like [UiState.banner]. */
    val message: String,
    val kind: String,
    val backfillDays: Int,
)

/**
 * Status line for the health store. Android keeps its original wording; on iOS there is
 * nothing to install, so a missing store means the device cannot keep health data.
 */
internal fun healthStatusText(status: HealthStoreStatus, storeName: String): String = when (status) {
    HealthStoreStatus.AVAILABLE -> "$storeName is ready."
    HealthStoreStatus.NEEDS_UPDATE -> "$storeName needs an update."
    HealthStoreStatus.NOT_INSTALLED -> if (isIos) {
        "$storeName isn't available on this device."
    } else {
        "$storeName isn't installed. Samsung Health syncs to it."
    }
    HealthStoreStatus.UNSUPPORTED -> "This device doesn't keep health data."
}

private const val NAS_NOT_SET_UP = "The NAS isn't set up yet."

private fun readAccessFirst(store: String) = "Allow read access in $store first."

class HealthViewModel(private val app: PlatformContext) : ViewModel() {
    private val gateway = healthGateway(app)
    private val settings = SettingsRepository(app)
    private val store = LocalHealthStore(app.filesPath)
    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            SyncScheduler.activity(app).collect { activity ->
                reload(syncRunning = activity.syncing, historyRunning = activity.backingUp)
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            reload(syncRunning = _ui.value.syncRunning, historyRunning = _ui.value.history.running)
        }
    }

    fun clearBanner() {
        _ui.update { it.copy(banner = null, bannerError = false) }
    }

    fun clearLog() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.clearLog() }
            reload(
                syncRunning = _ui.value.syncRunning,
                historyRunning = _ui.value.history.running,
                banner = "Sync history cleared.",
            )
        }
    }

    /** Every module that is on syncs; Health checks Health Connect itself and says so on its card. */
    fun syncNow() = contactNas("manual", 0, requireHealth = false)

    fun backfill(days: Int) = contactNas("backfill", days, requireHealth = true)

    fun backfillAll() {
        val state = _ui.value
        // HealthKit has no separate past-data permission; Health Connect does.
        if (!isIos && (!state.historyFeatureAvailable || !state.historyGranted)) {
            warn(historyAccessMessage(state.historyFeatureAvailable))
            return
        }
        contactNas("history", 0, requireHealth = true)
    }

    fun testNas() = contactNas("test", 0, requireHealth = false)

    fun requestOtpPrompt() {
        val state = _ui.value
        _ui.update {
            it.copy(
                otpPrompt = OtpPrompt(
                    message = state.lastError?.let { simpleMessage(it) }
                        ?: "Type the current code from your authenticator app. Myself will then remember this phone.",
                    kind = "test",
                    backfillDays = 0,
                ),
            )
        }
    }

    fun dismissOtp() {
        _ui.update { it.copy(otpPrompt = null) }
    }

    fun submitOtp(code: String) {
        val prompt = _ui.value.otpPrompt ?: return
        val trimmed = code.trim()
        if (trimmed.length < 6) {
            _ui.update {
                it.copy(otpPrompt = prompt.copy(message = "Type the code from your authenticator app."))
            }
            return
        }
        viewModelScope.launch {
            _ui.update { it.copy(banner = "Signing in with the code…", otpPrompt = null) }
            val auth = withContext(Dispatchers.IO) { signInToNas(app, trimmed) }
            handleAuth(auth, prompt.kind, prompt.backfillDays)
        }
    }

    private fun contactNas(kind: String, days: Int, requireHealth: Boolean) {
        if (!readyForNas(requireHealth)) return
        viewModelScope.launch {
            _ui.update { it.copy(banner = "Talking to the NAS…", otpPrompt = null) }
            val auth = withContext(Dispatchers.IO) { signInToNas(app, otpCode = null) }
            handleAuth(auth, kind, days)
        }
    }

    private suspend fun handleAuth(auth: NasSignIn, kind: String, days: Int) {
        when (auth) {
            is NasSignIn.Success -> {
                if (kind == "test") {
                    reload(syncRunning = _ui.value.syncRunning, historyRunning = _ui.value.history.running, banner = simpleMessage(auth.message))
                } else {
                    val queued = when (kind) {
                        "backfill" ->
                            "Connected. ${if (days == 1) "1 day" else "$days days"} queued. The files stay on the phone until the NAS accepts them."
                        "history" ->
                            "Connected. Your whole history is being sent, from the first record to yesterday. Empty days are skipped."
                        else ->
                            "Connected. Sync is queued and runs when there's a network."
                    }
                    enqueue(kind, days, queued)
                    reload(
                        syncRunning = kind != "history" || _ui.value.syncRunning,
                        historyRunning = kind == "history" || _ui.value.history.running,
                        banner = queued,
                    )
                }
            }
            is NasSignIn.OtpRequired -> {
                val message = simpleMessage(auth.message)
                reload(syncRunning = _ui.value.syncRunning, banner = message, error = true)
                _ui.update {
                    it.copy(
                        otpPrompt = OtpPrompt(message, kind, days),
                        banner = message,
                        bannerError = true,
                    )
                }
            }
            is NasSignIn.Failed -> {
                if (auth.unreachable && kind != "test") {
                    val queued = "${simpleMessage(auth.message)} It stays queued and tries again."
                    enqueue(kind, days, queued)
                    reload(
                        syncRunning = kind != "history" || _ui.value.syncRunning,
                        historyRunning = kind == "history" || _ui.value.history.running,
                        banner = queued,
                    )
                } else {
                    reload(
                        syncRunning = _ui.value.syncRunning,
                        historyRunning = _ui.value.history.running,
                        banner = simpleMessage(auth.message),
                        error = true,
                    )
                }
            }
        }
    }

    private fun readyForNas(requireHealth: Boolean): Boolean {
        val state = _ui.value
        if (!state.settingsComplete) {
            warn(NAS_NOT_SET_UP)
            return false
        }
        if (!requireHealth) return true
        if (!state.healthAvailable) {
            warn(state.healthStatus)
            return false
        }
        if (!state.dataGranted) {
            warn(readAccessFirst(state.healthStore))
            return false
        }
        return true
    }

    fun saveSettings(
        baseUrl: String,
        username: String,
        password: String,
        folder: String,
        trustSelfSigned: Boolean,
        deviceName: String = NasSettings.DEFAULT_DEVICE_NAME,
    ): String? {
        val existing = settings.get()
        val resolvedPassword = password.ifBlank { existing.password }
        val normalized = try {
            normalizeNasBaseUrl(baseUrl.trim())
        } catch (e: IllegalArgumentException) {
            return simpleMessage(e.message)
        }
        val folderTrimmed = folder.trim()
        if (!folderTrimmed.startsWith("/")) {
            return "The folder must start with /."
        }
        if (username.trim().isBlank() || resolvedPassword.isBlank()) {
            return "Username and password are missing."
        }
        val sameAccount = existing.username == username.trim() &&
            runCatching { normalizeNasBaseUrl(existing.baseUrl) }.getOrDefault(existing.baseUrl) == normalized
        settings.save(
            NasSettings(
                baseUrl = normalized,
                username = username.trim(),
                password = resolvedPassword,
                destinationFolder = folderTrimmed,
                trustSelfSigned = trustSelfSigned,
                deviceId = if (sameAccount) existing.deviceId else null,
                otpNeeded = if (sameAccount) existing.otpNeeded else false,
                baseFolder = folderTrimmed,
                deviceName = deviceName.trim().ifBlank { NasSettings.DEFAULT_DEVICE_NAME },
            ),
        )
        viewModelScope.launch {
            reload(
                syncRunning = _ui.value.syncRunning,
                historyRunning = _ui.value.history.running,
                banner = "NAS settings saved.",
            )
        }
        return null
    }

    private fun enqueue(kind: String, days: Int, banner: String) {
        val state = _ui.value
        if (!state.settingsComplete) {
            _ui.update { it.copy(banner = NAS_NOT_SET_UP) }
            return
        }
        // Past days and all history are Health's: they need Health Connect. A sync does not.
        val pastDays = kind == "backfill" || kind == "history"
        if (pastDays && !state.healthAvailable) {
            _ui.update { it.copy(banner = state.healthStatus) }
            return
        }
        if (pastDays && !state.dataGranted) {
            _ui.update { it.copy(banner = readAccessFirst(state.healthStore)) }
            return
        }
        if (kind == "history") {
            SyncScheduler.enqueueHistory(app)
        } else {
            SyncScheduler.enqueue(app, kind, days)
        }
        _ui.update {
            it.copy(
                syncRunning = if (kind == "history") it.syncRunning else true,
                history = if (kind == "history") it.history.copy(running = true, paused = false) else it.history,
                banner = banner,
            )
        }
    }

    private suspend fun reload(
        syncRunning: Boolean,
        historyRunning: Boolean = _ui.value.history.running,
        banner: String? = null,
        error: Boolean = false,
    ) {
        val loaded = withContext(Dispatchers.IO) { snapshot(syncRunning, historyRunning) }
        _ui.update { current ->
            loaded.copy(
                banner = banner ?: current.banner,
                bannerError = if (banner != null) error else current.bannerError,
                otpPrompt = current.otpPrompt,
            )
        }
    }

    private fun warn(message: String) {
        _ui.update { it.copy(banner = message, bannerError = true) }
    }

    private suspend fun snapshot(syncRunning: Boolean, historyRunning: Boolean): UiState {
        val saved = settings.get()
        val status = gateway.status()
        val available = status == HealthStoreStatus.AVAILABLE
        val needsUpdate = status == HealthStoreStatus.NEEDS_UPDATE
        val access = try {
            gateway.access()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            HealthAccess()
        }
        val dataGranted = available && access.dataGranted
        val snapshot = store.snapshot()
        val cursor = store.readBackfill()
        val history = if (cursor == null) {
            HistoryUi(running = historyRunning)
        } else {
            HistoryUi(
                running = historyRunning,
                paused = !cursor.finished && !historyRunning,
                currentDate = cursor.currentDate ?: cursor.nextDate.takeIf { !cursor.finished },
                done = cursor.doneDays,
                total = cursor.totalDays,
                uploaded = cursor.uploaded,
                emptyDays = cursor.emptyDays,
                alreadyOnNas = cursor.alreadyOnNas,
                errors = cursor.errorCount,
                earliest = cursor.earliest.takeIf { it.isNotBlank() },
                through = cursor.lastInclusive,
                earliestByType = cursor.earliestByType,
                finished = cursor.finished,
                message = if (cursor.finished || cursor.doneDays > 0) summaryMessage(cursor) else null,
            )
        }
        return UiState(
            healthAvailable = available,
            healthNeedsUpdate = needsUpdate,
            healthStatus = healthStatusText(status, gateway.storeName),
            healthStore = gateway.storeName,
            grantedCount = access.grantedCount,
            requiredCount = access.requiredCount,
            backgroundGranted = access.backgroundGranted,
            historyGranted = access.historyGranted,
            historyFeatureAvailable = if (available) gateway.historyFeatureAvailable() else false,
            history = history,
            dataGranted = dataGranted,
            settingsComplete = saved.isComplete,
            baseUrl = saved.baseUrl,
            username = saved.username,
            folder = saved.baseFolder,
            deviceName = saved.deviceName,
            trustSelfSigned = saved.trustSelfSigned,
            hasPassword = saved.password.isNotEmpty(),
            deviceTrusted = !saved.deviceId.isNullOrBlank(),
            otpNeeded = saved.otpNeeded,
            lastSuccess = snapshot.lastSuccessAt,
            lastError = snapshot.lastError,
            nasAlert = com.myself.app.sync.nasAlert(saved.isComplete, snapshot.lastError, saved.otpNeeded),
            pendingCount = store.pendingDates().size,
            log = store.log(),
            batteryUnrestricted = app.batteryUnrestricted(),
            syncRunning = syncRunning,
            todaySteps = if (available && dataGranted) {
                runCatching { gateway.readTodaySteps(com.myself.app.export.LisbonTime.today()) }.getOrNull()
            } else {
                null
            },
            sleepHours = if (available && dataGranted) {
                runCatching { gateway.readNightSleepHours(com.myself.app.export.LisbonTime.today()) }.getOrNull()
            } else {
                null
            },
        )
    }
}
