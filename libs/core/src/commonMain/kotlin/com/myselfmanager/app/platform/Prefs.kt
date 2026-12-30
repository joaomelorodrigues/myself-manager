package com.myselfmanager.app.platform

/**
 * Key/value store with the same shape as Android's `SharedPreferences`, so the
 * Android code ports by swapping `context.getSharedPreferences(name, MODE_PRIVATE)`
 * for [preferences].
 *
 * Android wraps the real `SharedPreferences` file of the same name, so values saved
 * by earlier versions of the app are still there. iOS uses `NSUserDefaults` with the
 * file name as a key prefix.
 */
interface Prefs {
    fun getString(key: String, defValue: String?): String?
    fun getStringSet(key: String, defValues: Set<String>?): Set<String>?
    fun getInt(key: String, defValue: Int): Int
    fun getLong(key: String, defValue: Long): Long
    fun getFloat(key: String, defValue: Float): Float
    fun getBoolean(key: String, defValue: Boolean): Boolean
    fun contains(key: String): Boolean
    fun edit(): Editor

    interface Editor {
        fun putString(key: String, value: String?): Editor
        fun putStringSet(key: String, values: Set<String>?): Editor
        fun putInt(key: String, value: Int): Editor
        fun putLong(key: String, value: Long): Editor
        fun putFloat(key: String, value: Float): Editor
        fun putBoolean(key: String, value: Boolean): Editor
        fun remove(key: String): Editor
        fun clear(): Editor

        /** Writes in the background on Android; immediately on iOS. */
        fun apply()

        /** Writes synchronously. */
        fun commit(): Boolean
    }
}

/** Plain preferences file `name`. */
expect fun PlatformContext.preferences(name: String): Prefs

/**
 * Encrypted preferences file `name`. Android: EncryptedSharedPreferences with a key in
 * the Android Keystore. iOS: one Keychain item per file, readable after first unlock so
 * background syncs can use it.
 */
expect fun PlatformContext.securePreferences(name: String): Prefs

/** In-memory [Prefs] for tests and previews. */
class MemoryPrefs : Prefs {
    private val values = linkedMapOf<String, Any>()

    override fun getString(key: String, defValue: String?): String? = values[key] as? String ?: defValue

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? =
        (values[key] as? Set<String>)?.toSet() ?: defValues

    override fun getInt(key: String, defValue: Int): Int = values[key] as? Int ?: defValue
    override fun getLong(key: String, defValue: Long): Long = values[key] as? Long ?: defValue
    override fun getFloat(key: String, defValue: Float): Float = values[key] as? Float ?: defValue
    override fun getBoolean(key: String, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue
    override fun contains(key: String): Boolean = key in values

    override fun edit(): Prefs.Editor = object : Prefs.Editor {
        private val ops = mutableListOf<(MutableMap<String, Any>) -> Unit>()
        private fun op(block: (MutableMap<String, Any>) -> Unit): Prefs.Editor = apply { ops += block }
        override fun putString(key: String, value: String?) = op { if (value == null) it.remove(key) else it[key] = value }
        override fun putStringSet(key: String, values: Set<String>?) =
            op { if (values == null) it.remove(key) else it[key] = values.toSet() }
        override fun putInt(key: String, value: Int) = op { it[key] = value }
        override fun putLong(key: String, value: Long) = op { it[key] = value }
        override fun putFloat(key: String, value: Float) = op { it[key] = value }
        override fun putBoolean(key: String, value: Boolean) = op { it[key] = value }
        override fun remove(key: String) = op { it.remove(key) }
        override fun clear() = op { it.clear() }
        override fun apply() {
            commit()
        }
        override fun commit(): Boolean {
            ops.forEach { it(values) }
            ops.clear()
            return true
        }
    }
}
