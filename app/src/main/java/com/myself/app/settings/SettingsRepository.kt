package com.myself.app.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * NAS password is stored with EncryptedSharedPreferences, which keeps the key
 * in the Android Keystore. The URL, user, folder, and certificate toggle live
 * in the same file so the whole NAS profile is encrypted at rest.
 */
class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences = createPrefs(context.applicationContext)

    fun get(): NasSettings {
        val defaults = NasSettings.defaults()
        return NasSettings(
            baseUrl = prefs.getString(KEY_URL, defaults.baseUrl) ?: defaults.baseUrl,
            username = prefs.getString(KEY_USER, "") ?: "",
            password = prefs.getString(KEY_PASSWORD, "") ?: "",
            destinationFolder = prefs.getString(KEY_FOLDER, defaults.destinationFolder)
                ?: defaults.destinationFolder,
            trustSelfSigned = prefs.getBoolean(KEY_TRUST, true),
            deviceId = prefs.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() },
            otpNeeded = prefs.getBoolean(KEY_OTP_NEEDED, false),
            baseFolder = prefs.getString(KEY_BASE, defaults.baseFolder) ?: defaults.baseFolder,
            deviceName = prefs.getString(KEY_DEVICE_NAME, defaults.deviceName)?.ifBlank { defaults.deviceName }
                ?: defaults.deviceName,
        )
    }

    fun save(settings: NasSettings) {
        val editor = prefs.edit()
            .putString(KEY_URL, settings.baseUrl.trim())
            .putString(KEY_USER, settings.username.trim())
            .putString(KEY_PASSWORD, settings.password)
            .putString(KEY_FOLDER, settings.healthFolder())
            .putString(KEY_BASE, settings.baseFolder.trim().ifBlank { NasSettings.DEFAULT_BASE_FOLDER })
            .putString(KEY_DEVICE_NAME, settings.deviceName.trim().ifBlank { NasSettings.DEFAULT_DEVICE_NAME })
            .putBoolean(KEY_TRUST, settings.trustSelfSigned)
            .putBoolean(KEY_OTP_NEEDED, settings.otpNeeded)
        if (settings.deviceId.isNullOrBlank()) {
            editor.remove(KEY_DEVICE_ID)
        } else {
            editor.putString(KEY_DEVICE_ID, settings.deviceId)
        }
        editor.apply()
    }

    fun updateSession(deviceId: String?, otpNeeded: Boolean) {
        val current = get()
        save(current.copy(deviceId = deviceId?.takeIf { it.isNotBlank() }, otpNeeded = otpNeeded))
    }

    @Suppress("DEPRECATION")
    private fun createPrefs(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    companion object {
        private const val FILE_NAME = "nas_settings"
        private const val KEY_URL = "base_url"
        private const val KEY_USER = "username"
        private const val KEY_PASSWORD = "password"
        private const val KEY_FOLDER = "folder"
        private const val KEY_TRUST = "trust_self_signed"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_OTP_NEEDED = "otp_needed"
        private const val KEY_BASE = "base_folder"
        private const val KEY_DEVICE_NAME = "device_name"
    }
}
