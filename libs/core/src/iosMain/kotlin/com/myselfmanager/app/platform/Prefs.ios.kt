package com.myselfmanager.app.platform

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSArray
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDefaults
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemUpdate
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

actual fun PlatformContext.preferences(name: String): Prefs = UserDefaultsPrefs(name)

actual fun PlatformContext.securePreferences(name: String): Prefs = keychainPrefs.getOrPut(name) { KeychainPrefs(name) }

private val keychainPrefs = HashMap<String, KeychainPrefs>()

/** `NSUserDefaults.standardUserDefaults`, keys prefixed with the file name. */
private class UserDefaultsPrefs(name: String) : Prefs {
    private val defaults = NSUserDefaults.standardUserDefaults
    private val prefix = "$name."
    private fun k(key: String) = prefix + key

    override fun getString(key: String, defValue: String?): String? = defaults.stringForKey(k(key)) ?: defValue

    override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? =
        (defaults.arrayForKey(k(key)))?.mapNotNull { it as? String }?.toSet() ?: defValues

    override fun getInt(key: String, defValue: Int): Int = if (contains(key)) defaults.integerForKey(k(key)).toInt() else defValue
    override fun getLong(key: String, defValue: Long): Long = if (contains(key)) defaults.integerForKey(k(key)) else defValue
    override fun getFloat(key: String, defValue: Float): Float = if (contains(key)) defaults.floatForKey(k(key)) else defValue
    override fun getBoolean(key: String, defValue: Boolean): Boolean = if (contains(key)) defaults.boolForKey(k(key)) else defValue
    override fun contains(key: String): Boolean = defaults.objectForKey(k(key)) != null

    override fun edit(): Prefs.Editor = object : Prefs.Editor {
        private val ops = mutableListOf<() -> Unit>()
        private fun op(block: () -> Unit): Prefs.Editor = apply { ops += block }
        override fun putString(key: String, value: String?) =
            op { if (value == null) defaults.removeObjectForKey(k(key)) else defaults.setObject(value, k(key)) }
        override fun putStringSet(key: String, values: Set<String>?) =
            op { if (values == null) defaults.removeObjectForKey(k(key)) else defaults.setObject(values.toList(), k(key)) }
        override fun putInt(key: String, value: Int) = op { defaults.setInteger(value.toLong(), k(key)) }
        override fun putLong(key: String, value: Long) = op { defaults.setInteger(value, k(key)) }
        override fun putFloat(key: String, value: Float) = op { defaults.setFloat(value, k(key)) }
        override fun putBoolean(key: String, value: Boolean) = op { defaults.setBool(value, k(key)) }
        override fun remove(key: String) = op { defaults.removeObjectForKey(k(key)) }
        override fun clear() = op {
            defaults.dictionaryRepresentation().keys.mapNotNull { it as? String }
                .filter { it.startsWith(prefix) }
                .forEach { defaults.removeObjectForKey(it) }
        }
        override fun apply() {
            commit()
        }
        override fun commit(): Boolean {
            ops.forEach { it() }
            ops.clear()
            return true
        }
    }
}

/**
 * The whole preferences file as one JSON object in a Keychain generic-password item,
 * readable after the first unlock so background syncs can sign in to the server.
 */
private class KeychainPrefs(private val name: String) : Prefs {
    private val lock = SynchronizedObject()
    private var cache: MutableMap<String, JsonElement>? = null

    private fun values(): MutableMap<String, JsonElement> = cache ?: run {
        val loaded = Keychain.read(name)
            ?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
            ?.toMutableMap()
            ?: mutableMapOf()
        cache = loaded
        loaded
    }

    private fun prim(key: String): JsonPrimitive? = synchronized(lock) { values()[key] as? JsonPrimitive }

    override fun getString(key: String, defValue: String?): String? =
        prim(key)?.takeIf { it.isString }?.contentOrNull ?: defValue

    override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? = synchronized(lock) {
        (values()[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.toSet()
    } ?: defValues

    override fun getInt(key: String, defValue: Int): Int = prim(key)?.longOrNull?.toInt() ?: defValue
    override fun getLong(key: String, defValue: Long): Long = prim(key)?.longOrNull ?: defValue
    override fun getFloat(key: String, defValue: Float): Float = prim(key)?.doubleOrNull?.toFloat() ?: defValue
    override fun getBoolean(key: String, defValue: Boolean): Boolean = prim(key)?.booleanOrNull ?: defValue
    override fun contains(key: String): Boolean = synchronized(lock) { key in values() }

    override fun edit(): Prefs.Editor = object : Prefs.Editor {
        private val ops = mutableListOf<(MutableMap<String, JsonElement>) -> Unit>()
        private fun op(block: (MutableMap<String, JsonElement>) -> Unit): Prefs.Editor = apply { ops += block }
        override fun putString(key: String, value: String?) = op { m -> if (value == null) m.remove(key) else m[key] = JsonPrimitive(value) }
        override fun putStringSet(key: String, values: Set<String>?) =
            op { m -> if (values == null) m.remove(key) else m[key] = JsonArray(values.map { JsonPrimitive(it) }) }
        override fun putInt(key: String, value: Int) = op { it[key] = JsonPrimitive(value) }
        override fun putLong(key: String, value: Long) = op { it[key] = JsonPrimitive(value) }
        override fun putFloat(key: String, value: Float) = op { it[key] = JsonPrimitive(value) }
        override fun putBoolean(key: String, value: Boolean) = op { it[key] = JsonPrimitive(value) }
        override fun remove(key: String) = op { it.remove(key) }
        override fun clear() = op { it.clear() }
        override fun apply() {
            commit()
        }
        override fun commit(): Boolean = synchronized(lock) {
            val map = values()
            ops.forEach { it(map) }
            ops.clear()
            Keychain.write(name, JsonObject(map.filterValues { it != JsonNull }).toString())
        }
    }
}

private object Keychain {
    private const val SERVICE = "com.myselfmanager.app.prefs"

    fun read(account: String): String? = memScoped {
        val query = query(account)
        CFDictionaryAddValue(query, kSecReturnData, kCFBooleanTrue)
        CFDictionaryAddValue(query, kSecMatchLimit, kSecMatchLimitOne)
        val result = alloc<CFTypeRefVar>()
        val status = SecItemCopyMatching(query, result.ptr)
        CFRelease(query)
        if (status != errSecSuccess) return null
        val data = CFBridgingRelease(result.value) as? NSData ?: return null
        NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
    }

    fun write(account: String, value: String): Boolean {
        @Suppress("CAST_NEVER_SUCCEEDS")
        val data = (value as NSString).dataUsingEncoding(NSUTF8StringEncoding) ?: return false
        val cfData = CFBridgingRetain(data)
        val query = query(account)
        val update = CFDictionaryCreateMutable(null, 1, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        CFDictionaryAddValue(update, kSecValueData, cfData)
        var status = SecItemUpdate(query, update)
        if (status == errSecItemNotFound) {
            CFDictionaryAddValue(query, kSecValueData, cfData)
            CFDictionaryAddValue(query, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
            status = SecItemAdd(query, null)
        }
        CFRelease(update)
        CFRelease(query)
        CFRelease(cfData)
        return status == errSecSuccess
    }

    @Suppress("CAST_NEVER_SUCCEEDS")
    private fun query(account: String): CFMutableDictionaryRef? {
        val query = CFDictionaryCreateMutable(null, 6, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        CFDictionaryAddValue(query, kSecClass, kSecClassGenericPassword)
        val service = CFBridgingRetain(SERVICE as NSString)
        val acct = CFBridgingRetain(account as NSString)
        CFDictionaryAddValue(query, kSecAttrService, service)
        CFDictionaryAddValue(query, kSecAttrAccount, acct)
        CFRelease(service)
        CFRelease(acct)
        return query
    }
}

@Suppress("unused")
private fun NSArray.strings(): List<String> = (0 until count.toInt()).mapNotNull { objectAtIndex(it.toULong()) as? String }
