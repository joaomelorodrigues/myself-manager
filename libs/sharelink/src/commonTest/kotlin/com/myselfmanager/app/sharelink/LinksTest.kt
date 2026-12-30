package com.myselfmanager.app.sharelink

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LinksTest {
    @Test
    fun appLinkGoesBothWays() {
        val link = joinAppLink("https://api.example.com/", "Ab_9-x")
        assertEquals("myselfmanager://join?server=https%3A%2F%2Fapi.example.com&code=Ab_9-x", link)
        assertEquals(JoinLink("https://api.example.com", "Ab_9-x"), parseJoinLink(link))
    }

    @Test
    fun thePageLinkIsAnInviteToo() {
        assertEquals(
            JoinLink("https://api.example.com", "k3Y_z"),
            parseJoinLink("Join «Groceries» in Myself Manager: https://api.example.com/join/k3Y_z"),
        )
        assertEquals(
            JoinLink("https://myself.example.com/api", "abc"),
            parseJoinLink("https://myself.example.com/api/join/abc"),
        )
    }

    @Test
    fun textWithoutAnInviteIsNone() {
        assertNull(parseJoinLink("see you at 8"))
        assertNull(parseJoinLink("myselfmanager://join?code=abc"))
        assertNull(parseJoinLink("myselfmanager://join?server=ftp%3A%2F%2Fx&code=abc"))
    }

    @Test
    fun accentsSurviveEncoding() {
        assertEquals("Lista de compras ç", percentDecode(percentEncode("Lista de compras ç")))
    }

    @Test
    fun rolesSayWhatTheyMay() {
        assertTrue(Role.OWNER.canManage && Role.OWNER.canEdit)
        assertTrue(Role.EDITOR.canEdit)
        assertFalse(Role.EDITOR.canManage)
        assertFalse(Role.VIEWER.canEdit)
        assertEquals("Viewer", Role.VIEWER.label)
    }
}
