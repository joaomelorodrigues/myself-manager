package com.myself.app.network

import com.myself.app.migration.migrateLegacyFiles
import com.myself.app.platform.delete
import com.myself.app.platform.isFile
import com.myself.app.platform.mkdirs
import com.myself.app.platform.readText
import com.myself.app.platform.renameTo
import com.myself.app.platform.writeText
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.Path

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

    private fun write(people: List<Person>) {
        folder.mkdirs()
        val text = json.encodeToString(PeopleFile(people))
        val tmp = folder / (file.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.writeText(text)
            tmp.delete()
        }
    }
}
