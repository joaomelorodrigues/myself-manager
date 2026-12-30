package com.myselfmanager.app.network

import com.myselfmanager.app.migration.migrateLegacyFiles
import com.myselfmanager.app.platform.delete
import com.myselfmanager.app.platform.isFile
import com.myselfmanager.app.platform.readText
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.Path
import com.myselfmanager.app.platform.writeTextAtomically

@Serializable
internal data class PeopleFile(val people: List<Person> = emptyList())

/** Contacts stay in filesDir. They are not uploaded. */
class NetworkStore(root: Path) {
    init {
        migrateLegacyFiles(root)
    }

    private val folder = root / "network"
    private val file = folder / "people.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = SynchronizedObject()

    fun list(): List<Person> = synchronized(lock) { read() }

    fun save(person: Person): Unit = synchronized(lock) {
        val next = read().filterNot { it.id == person.id } + person
        write(next)
    }

    fun delete(id: String): Unit = synchronized(lock) {
        write(read().filterNot { it.id == id })
    }

    fun replaceAll(people: List<Person>): Unit = synchronized(lock) { write(people) }

    private fun read(): List<Person> {
        if (!file.isFile) return emptyList()
        return runCatching { json.decodeFromString<PeopleFile>(file.readText()).people }.getOrDefault(emptyList())
    }

    private fun write(people: List<Person>) = file.writeTextAtomically(json.encodeToString(PeopleFile(people)))
}
