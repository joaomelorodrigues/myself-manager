package com.myself.app.settings

import com.myself.app.migration.renamedBaseFolder
import com.myself.app.modules.Modules
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.Prefs
import com.myself.app.platform.securePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * One module's NAS ([moduleId]): its address, user, password, base folder, device name and
 * certificate toggle, in its own encrypted preferences file (Android: EncryptedSharedPreferences
 * with the key in the Android Keystore; iOS: the Keychain). Each module has its own, so two
 * modules can use other folders, other accounts or other NASes.
 *
 * Whether the phone is trusted (DSM's device id) and whether DSM asked for a one-time code are the
 * account's, not the module's ([NasTrust]): modules on the same address and user share them, so
 * one code trusts the phone for all of them.
 *
 * The first time a module's file is read it takes the one NAS the app had before modules had their
 * own (`nas_settings`), so a phone from then keeps its NAS in every module. A base folder saved
 * under the old name is renamed once ([renamedBaseFolder]).
 */
class SettingsRepository internal constructor(
    val moduleId: String,
    /** An encrypted preferences file by name ([securePreferences] in the app). */
    private val secure: (String) -> Prefs,
) {
    constructor(context: PlatformContext, moduleId: String) : this(moduleId, { name -> context.securePreferences(name) })

    private val prefs: Prefs = secure(FILE_PREFIX + moduleId)
    private val trust = NasTrust(secure(NasTrust.FILE))

    fun get(): NasSettings {
        takeSharedOnce()
        renameBaseOnce()
        val defaults = NasSettings.defaults()
        val baseUrl = prefs.getString(KEY_URL, defaults.baseUrl) ?: defaults.baseUrl
        val username = prefs.getString(KEY_USER, "") ?: ""
        val base = prefs.getString(KEY_BASE, defaults.baseFolder)?.ifBlank { null } ?: defaults.baseFolder
        val account = nasAccount(baseUrl, username)
        return NasSettings(
            baseUrl = baseUrl,
            username = username,
            password = prefs.getString(KEY_PASSWORD, "") ?: "",
            destinationFolder = base,
            trustSelfSigned = prefs.getBoolean(KEY_TRUST, true),
            deviceId = account?.let(trust::deviceId),
            otpNeeded = account?.let(trust::otpNeeded) ?: false,
            baseFolder = base,
            deviceName = prefs.getString(KEY_DEVICE_NAME, defaults.deviceName)?.ifBlank { null } ?: defaults.deviceName,
        )
    }

    /**
     * Saves the module's NAS. The trust ([NasSettings.deviceId], [NasSettings.otpNeeded]) is the
     * account's and is not written here: see [updateSession].
     */
    fun save(settings: NasSettings) {
        takeSharedOnce()
        renameBaseOnce()
        prefs.edit()
            .putString(KEY_URL, settings.baseUrl.trim())
            .putString(KEY_USER, settings.username.trim())
            .putString(KEY_PASSWORD, settings.password)
            .putString(KEY_BASE, settings.baseFolder.trim().ifBlank { NasSettings.DEFAULT_BASE_FOLDER })
            .putString(KEY_DEVICE_NAME, settings.deviceName.trim().ifBlank { NasSettings.DEFAULT_DEVICE_NAME })
            .putBoolean(KEY_TRUST, settings.trustSelfSigned)
            .commit()
        changed()
    }

    /** What DSM said about this phone, for the module's account (and so for every module on it). */
    fun updateSession(deviceId: String?, otpNeeded: Boolean) {
        val saved = get()
        val account = nasAccount(saved.baseUrl, saved.username) ?: return
        trust.set(account, deviceId?.takeIf { it.isNotBlank() }, otpNeeded)
        changed()
    }

    /** The NAS the app had before modules had their own, copied in once. */
    private fun takeSharedOnce() {
        if (prefs.getBoolean(KEY_SET, false)) return
        val shared = secure(SHARED_FILE)
        val url = shared.getString(KEY_URL, null).orEmpty()
        val user = shared.getString(KEY_USER, null).orEmpty()
        val editor = prefs.edit().putBoolean(KEY_SET, true)
        if (url.isNotBlank() || user.isNotBlank()) {
            editor
                .putString(KEY_URL, url)
                .putString(KEY_USER, user)
                .putString(KEY_PASSWORD, shared.getString(KEY_PASSWORD, null).orEmpty())
                .putString(KEY_BASE, shared.getString(KEY_BASE, null)?.ifBlank { null } ?: NasSettings.DEFAULT_BASE_FOLDER)
                .putString(KEY_DEVICE_NAME, shared.getString(KEY_DEVICE_NAME, null)?.ifBlank { null } ?: NasSettings.DEFAULT_DEVICE_NAME)
                .putBoolean(KEY_TRUST, shared.getBoolean(KEY_TRUST, true))
            nasAccount(url, user)?.let { account ->
                if (!trust.knows(account)) {
                    trust.set(
                        account,
                        shared.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() },
                        shared.getBoolean(KEY_OTP_NEEDED, false),
                    )
                }
            }
        }
        editor.commit()
    }

    /**
     * A base folder saved under the old name takes the new one, once: a folder saved after that
     * keeps the name it was given.
     */
    private fun renameBaseOnce() {
        if (prefs.getBoolean(KEY_BASE_RENAMED, false)) return
        val editor = prefs.edit().putBoolean(KEY_BASE_RENAMED, true)
        prefs.getString(KEY_BASE, null)?.let(::renamedBaseFolder)?.let { editor.putString(KEY_BASE, it) }
        editor.commit()
    }

    companion object {
        private const val FILE_PREFIX = "nas_settings_"
        /** The one NAS of the app before modules had their own. */
        internal const val SHARED_FILE = "nas_settings"
        private const val KEY_SET = "set"
        private const val KEY_BASE_RENAMED = "base_renamed"
        private const val KEY_URL = "base_url"
        private const val KEY_USER = "username"
        private const val KEY_PASSWORD = "password"
        private const val KEY_TRUST = "trust_self_signed"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_OTP_NEEDED = "otp_needed"
        private const val KEY_BASE = "base_folder"
        private const val KEY_DEVICE_NAME = "device_name"

        private val _changes = MutableStateFlow(0)

        /** Ticks when any module's NAS or an account's trust changes, so the screens read them again. */
        val changes: StateFlow<Int> = _changes.asStateFlow()

        internal fun changed() = _changes.update { it + 1 }
    }
}

/** [module]'s NAS. */
fun PlatformContext.nasSettings(moduleId: String): SettingsRepository = SettingsRepository(this, moduleId)

/** The modules with a side on the NAS, each with its NAS as saved. */
fun PlatformContext.moduleNasSettings(): List<Pair<String, NasSettings>> =
    Modules.all.filter { it.nas != null }.map { it.id to nasSettings(it.id).get() }

/**
 * The ids of the modules whose NAS is the same account as [settings] (address and user): a sign-in
 * that works, or a code, is theirs too.
 */
fun PlatformContext.modulesOnAccount(settings: NasSettings): List<String> {
    val account = nasAccount(settings.baseUrl, settings.username) ?: return emptyList()
    return moduleNasSettings().filter { (_, other) -> nasAccount(other.baseUrl, other.username) == account }.map { it.first }
}

/** A NAS account as the trust is kept by: the address (normalised) and the user. Null without both. */
internal fun nasAccount(baseUrl: String, username: String): String? {
    val user = username.trim().lowercase()
    val url = baseUrl.trim()
    if (user.isEmpty() || url.isEmpty()) return null
    val normalized = runCatching { normalizeNasBaseUrl(url) }.getOrDefault(url).trimEnd('/').lowercase()
    return "$normalized|$user"
}

/**
 * The phone's trust on each NAS account: the device id DSM gave after a one-time code, and whether
 * DSM asks for a code now. One file for every account.
 */
internal class NasTrust(private val prefs: Prefs) {
    fun knows(account: String): Boolean = prefs.contains(OTP + account)

    fun deviceId(account: String): String? = prefs.getString(DEVICE + account, null)?.takeIf { it.isNotBlank() }

    fun otpNeeded(account: String): Boolean = prefs.getBoolean(OTP + account, false)

    fun set(account: String, deviceId: String?, otpNeeded: Boolean) {
        val editor = prefs.edit().putBoolean(OTP + account, otpNeeded)
        if (deviceId == null) editor.remove(DEVICE + account) else editor.putString(DEVICE + account, deviceId)
        editor.commit()
    }

    companion object {
        const val FILE = "nas_trust"
        private const val DEVICE = "device_"
        private const val OTP = "otp_"
    }
}
