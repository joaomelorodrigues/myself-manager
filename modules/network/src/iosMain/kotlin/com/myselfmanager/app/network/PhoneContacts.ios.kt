package com.myselfmanager.app.network

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.onMain
import platform.Contacts.CNAuthorizationStatusAuthorized
import platform.Contacts.CNAuthorizationStatusLimited
import platform.Contacts.CNContact
import platform.Contacts.CNContactEmailAddressesKey
import platform.Contacts.CNContactFamilyNameKey
import platform.Contacts.CNContactFetchRequest
import platform.Contacts.CNContactGivenNameKey
import platform.Contacts.CNContactIdentifierKey
import platform.Contacts.CNContactOrganizationNameKey
import platform.Contacts.CNContactPhoneNumbersKey
import platform.Contacts.CNContactSortOrder
import platform.Contacts.CNContactStore
import platform.Contacts.CNEntityType
import platform.Contacts.CNLabeledValue
import platform.Contacts.CNPhoneNumber

actual object PhoneContacts {
    actual val detectsWhatsApp: Boolean = false

    actual fun hasAccess(context: PlatformContext): Boolean {
        val status = CNContactStore.authorizationStatusForEntityType(CNEntityType.CNEntityTypeContacts)
        return status == CNAuthorizationStatusAuthorized || status == CNAuthorizationStatusLimited
    }

    actual fun read(context: PlatformContext): List<PhoneContact> {
        val request = CNContactFetchRequest(
            keysToFetch = listOf(
                CNContactIdentifierKey,
                CNContactGivenNameKey,
                CNContactFamilyNameKey,
                CNContactOrganizationNameKey,
                CNContactPhoneNumbersKey,
                CNContactEmailAddressesKey,
            ),
        )
        request.sortOrder = CNContactSortOrder.CNContactSortOrderGivenName
        val found = mutableListOf<PhoneContact>()
        CNContactStore().enumerateContactsWithFetchRequest(request, error = null) { contact: CNContact?, _ ->
            contact?.toPhoneContact()?.let { found += it }
        }
        return found
    }

    private fun CNContact.toPhoneContact(): PhoneContact? {
        val name = listOf(givenName, familyName).filter { it.isNotBlank() }.joinToString(" ").ifBlank { organizationName }.trim()
        val phones = phoneNumbers.mapNotNull { ((it as? CNLabeledValue)?.value as? CNPhoneNumber)?.stringValue?.trim() }
            .filter { it.isNotEmpty() }
        val emails = emailAddresses.mapNotNull { ((it as? CNLabeledValue)?.value as? String)?.trim() }
            .filter { it.isNotEmpty() }
        if (name.isEmpty() || (phones.isEmpty() && emails.isEmpty())) return null
        return PhoneContact(identifier, name, phones, emails)
    }
}

@Composable
actual fun rememberContactsAccessRequest(onResult: (Boolean) -> Unit): () -> Unit {
    val callback by rememberUpdatedState(onResult)
    return remember {
        {
            CNContactStore().requestAccessForEntityType(CNEntityType.CNEntityTypeContacts) { granted, _ ->
                onMain { callback(granted) }
            }
        }
    }
}
