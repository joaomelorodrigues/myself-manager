package com.myself.app.rede

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
internal data class PeopleFile(val people: List<Person> = emptyList())

/** Contacts stay in filesDir. They are not uploaded. */
class RedeStore(root: File) {
    private val file = File(root, "rede/people.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Synchronized
    fun list(): List<Person> {
        if (!file.isFile) return emptyList()
        return runCatching { json.decodeFromString<PeopleFile>(file.readText(Charsets.UTF_8)).people }.getOrDefault(emptyList())
    }

    @Synchronized
    fun save(person: Person) {
        val next = list().filterNot { it.id == person.id } + person
        write(next)
    }

    @Synchronized
    fun delete(id: String) {
        write(list().filterNot { it.id == id })
    }

    @Synchronized
    fun replaceAll(people: List<Person>) = write(people)

    private fun write(people: List<Person>) {
        file.parentFile?.mkdirs()
        val text = json.encodeToString(PeopleFile(people))
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(text, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(text, Charsets.UTF_8)
            tmp.delete()
        }
    }
}
