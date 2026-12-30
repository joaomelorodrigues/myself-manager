package com.myselfmanager.app.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ContactImportTest {
    private val ana = PhoneContact("1", "Ana Sá", listOf("+351 912 345 678"), listOf("ana@example.pt"), hasWhatsApp = true)
    private val rui = PhoneContact("2", "Rui", listOf("21 000 1111"), emptyList())

    @Test
    fun whatsAppNumbersGetTheCountryCode() {
        assertEquals("351912345678", whatsAppNumber("912 345 678"))
        assertEquals("351912345678", whatsAppNumber("+351 912-345-678"))
        assertEquals("351912345678", whatsAppNumber("00351912345678"))
        assertEquals("447700900123", whatsAppNumber("+44 7700 900123"))
        assertNull(whatsAppNumber(""))
        assertNull(whatsAppNumber("112"))
    }

    @Test
    fun matchesByNamePhoneOrEmailIgnoringFormatting() {
        assertTrue(alreadyInNetwork(ana, listOf(Person("a", "ana sa"))))
        assertTrue(alreadyInNetwork(ana, listOf(Person("a", "Ana (work)", phone = "912345678"))))
        assertTrue(alreadyInNetwork(ana, listOf(Person("a", "A.", email = " ANA@example.pt "))))
        assertFalse(alreadyInNetwork(ana, listOf(Person("a", "Rui", phone = "210001111"))))
    }

    @Test
    fun importSkipsPeopleAlreadyInNetworkAndDuplicates() {
        var next = 0
        val added = peopleFromContacts(listOf(ana, rui, ana), listOf(Person("x", "Rui")), newId = { "id${next++}" })
        assertEquals(1, added.size)
        assertEquals(Person("id0", "Ana Sá", phone = "+351 912 345 678", email = "ana@example.pt"), added.single())
    }

    @Test
    fun searchAndWhatsAppFilter() {
        val state = ImportUi(loading = false, contacts = listOf(ana, rui))
        assertEquals(listOf(ana, rui), shownContacts(state))
        assertEquals(listOf(ana), shownContacts(state.copy(whatsOnly = true)))
        assertEquals(listOf(ana), shownContacts(state.copy(query = "ANA SA")))
        assertEquals(listOf(rui), shownContacts(state.copy(query = "0001111")))
    }
}
