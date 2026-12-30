package com.myselfmanager.app.network

import kotlinx.serialization.Serializable

@Serializable
data class Person(
    val id: String,
    val name: String,
    val role: String = "",
    val phone: String = "",
    val email: String = "",
    val met: String = "",
    val tags: List<String> = emptyList(),
    val lastContact: String? = null,
    val notes: String = "",
)

data class PersonDraft(
    val id: String? = null,
    val name: String = "",
    val role: String = "",
    val phone: String = "",
    val email: String = "",
    val met: String = "",
    val tags: String = "",
    val lastContact: String? = null,
    val notes: String = "",
)

fun Person.toDraft() = PersonDraft(
    id = id,
    name = name,
    role = role,
    phone = phone,
    email = email,
    met = met,
    tags = tags.joinToString(", "),
    lastContact = lastContact,
    notes = notes,
)

/** Something is filled in beyond the name and the phone. */
fun PersonDraft.hasMore(): Boolean =
    lastContact != null || listOf(role, email, met, tags, notes).any { it.isNotBlank() }

fun parseTags(text: String): List<String> =
    text.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

fun Person.subtitle(): String {
    val bits = listOf(role, met).filter { it.isNotBlank() }
    return bits.joinToString(" · ")
}

fun matchesQuery(person: Person, query: String): Boolean {
    val needle = query.trim()
    if (needle.isEmpty()) return true
    val haystack = listOf(person.name, person.role, person.phone, person.email, person.met, person.notes)
        .plus(person.tags)
        .joinToString(" ")
    return haystack.contains(needle, ignoreCase = true)
}

fun sortPeople(people: List<Person>): List<Person> =
    people.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name.trim() })
