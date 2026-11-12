package com.myself.app.platform

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.ui.platform.LocalContext
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath

actual typealias PlatformContext = Context

actual val LocalPlatformContext: ProvidableCompositionLocal<PlatformContext>
    get() = LocalContext

actual val PlatformContext.appContext: PlatformContext
    get() = applicationContext

actual val PlatformContext.filesPath: Path
    get() = filesDir.toOkioPath()

actual val currentPlatform: PlatformKind = PlatformKind.ANDROID

internal actual val systemFileSystem: FileSystem = FileSystem.SYSTEM

actual fun elapsedRealtimeMillis(): Long = SystemClock.elapsedRealtime()

actual fun uptimeMillis(): Long = SystemClock.uptimeMillis()

actual fun PlatformContext.preferences(name: String): Prefs =
    SharedPrefs(getSharedPreferences(name, Context.MODE_PRIVATE))

/**
 * Same file, master key and schemes as the pre-multiplatform `SettingsRepository`, so the
 * saved NAS profile is still readable after the update.
 */
actual fun PlatformContext.securePreferences(name: String): Prefs = synchronized(encrypted) {
    encrypted.getOrPut(name) {
        val app = applicationContext
        val masterKey = MasterKey.Builder(app)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        @Suppress("DEPRECATION")
        SharedPrefs(
            EncryptedSharedPreferences.create(
                app,
                name,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            ),
        )
    }
}

private val encrypted = HashMap<String, Prefs>()

/** [Prefs] over a real `SharedPreferences`. */
class SharedPrefs(val prefs: SharedPreferences) : Prefs {
    override fun getString(key: String, defValue: String?): String? = prefs.getString(key, defValue)
    override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? =
        prefs.getStringSet(key, defValues)?.toSet()

    override fun getInt(key: String, defValue: Int): Int = prefs.getInt(key, defValue)
    override fun getLong(key: String, defValue: Long): Long = prefs.getLong(key, defValue)
    override fun getFloat(key: String, defValue: Float): Float = prefs.getFloat(key, defValue)
    override fun getBoolean(key: String, defValue: Boolean): Boolean = prefs.getBoolean(key, defValue)
    override fun contains(key: String): Boolean = prefs.contains(key)
    override fun edit(): Prefs.Editor = Editor(prefs.edit())

    private class Editor(private val editor: SharedPreferences.Editor) : Prefs.Editor {
        override fun putString(key: String, value: String?) = apply { editor.putString(key, value) }
        override fun putStringSet(key: String, values: Set<String>?) = apply { editor.putStringSet(key, values) }
        override fun putInt(key: String, value: Int) = apply { editor.putInt(key, value) }
        override fun putLong(key: String, value: Long) = apply { editor.putLong(key, value) }
        override fun putFloat(key: String, value: Float) = apply { editor.putFloat(key, value) }
        override fun putBoolean(key: String, value: Boolean) = apply { editor.putBoolean(key, value) }
        override fun remove(key: String) = apply { editor.remove(key) }
        override fun clear() = apply { editor.clear() }
        override fun apply() = editor.apply()
        override fun commit(): Boolean = editor.commit()
    }
}
