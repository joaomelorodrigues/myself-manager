package com.myselfmanager.app.network

import androidx.compose.runtime.Composable
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.stripAccents

/** One entry of the phone's address book. */
data class PhoneContact(
    val id: String,
    val name: String,
    val phones: List<String>,
    val emails: List<String>,
    /** Android only: WhatsApp has added this contact to its contacts account. */
    val hasWhatsApp: Boolean = false,
)

/**
 * The phone's address book. Android: `ContactsContract` (READ_CONTACTS). iOS: the Contacts
 * framework. Only contacts with a phone number or an email are returned.
 */
expect object PhoneContacts {
    /** Android can tell which contacts have WhatsApp; iOS can't. */
    val detectsWhatsApp: Boolean

    fun hasAccess(context: PlatformContext): Boolean

    /** Blocking read, sorted by name. Call off the main thread, after access was granted. */
    fun read(context: PlatformContext): List<PhoneContact>
}

/** Asks for access to the contacts; [onResult] gets whether it was granted. */
@Composable
expect fun rememberContactsAccessRequest(onResult: (Boolean) -> Unit): () -> Unit

/** Digits only (a leading `+` becomes `00`), for comparing numbers written differently. */
internal fun phoneDigits(raw: String): String {
    val trimmed = raw.trim()
    val digits = trimmed.filter { it.isDigit() }
    return if (trimmed.startsWith("+")) "00$digits" else digits
}

/**
 * Number for a `https://wa.me/<number>` link: country code and number, digits only.
 * Numbers without a country code are taken as Portuguese ([defaultCountry]).
 */
fun whatsAppNumber(phone: String, defaultCountry: String = "351"): String? {
    val digits = phoneDigits(phone)
    val international = when {
        digits.startsWith("00") -> digits.drop(2)
        digits.length == 9 -> defaultCountry + digits
        else -> digits
    }
    return international.takeIf { it.length in 8..15 }
}

/** The last 9 digits identify a number whether or not it was saved with +351 / 00351. */
private fun phoneKey(raw: String): String = phoneDigits(raw).takeLast(9)

private fun nameKey(raw: String): String = stripAccents(raw.trim().lowercase()).replace(SPACES, " ")

private val SPACES = Regex("\\s+")

/** True when this contact is already in Network: same name, or a shared phone number or email. */
fun alreadyInNetwork(contact: PhoneContact, people: List<Person>): Boolean {
    val name = nameKey(contact.name)
    val phones = contact.phones.map(::phoneKey).filter { it.length >= 6 }.toSet()
    val emails = contact.emails.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
    return people.any { person ->
        (name.isNotEmpty() && nameKey(person.name) == name) ||
            (person.phone.isNotBlank() && phoneKey(person.phone) in phones) ||
            (person.email.isNotBlank() && person.email.trim().lowercase() in emails)
    }
}

/**
 * New people for the chosen contacts, skipping anyone already in Network (or chosen twice).
 * Each gets the first phone number and email; the rest stays in the phone's contacts.
 */
fun peopleFromContacts(chosen: List<PhoneContact>, existing: List<Person>, newId: () -> String): List<Person> {
    val added = mutableListOf<Person>()
    for (contact in chosen) {
        if (contact.name.isBlank() || alreadyInNetwork(contact, existing + added)) continue
        added += Person(
            id = newId(),
            name = contact.name.trim(),
            phone = contact.phones.firstOrNull().orEmpty().trim(),
            email = contact.emails.firstOrNull().orEmpty().trim(),
        )
    }
    return added
}
