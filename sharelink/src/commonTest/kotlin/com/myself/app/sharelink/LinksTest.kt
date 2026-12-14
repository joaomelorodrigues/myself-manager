package com.myself.app.sharelink

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LinksTest {
    @Test
    fun appLinkGoesBothWays() {
        val link = joinAppLink("http://192.168.1.20:4010/", "Ab_9-x")
        assertEquals("myself://join?server=http%3A%2F%2F192.168.1.20%3A4010&code=Ab_9-x", link)
        assertEquals(JoinLink("http://192.168.1.20:4010", "Ab_9-x"), parseJoinLink(link))
    }

    @Test
    fun thePageLinkIsAnInviteToo() {
        assertEquals(
            JoinLink("http://nas.local:4010", "k3Y_z"),
            parseJoinLink("Join «Groceries» in Myself: http://nas.local:4010/join/k3Y_z"),
        )
        assertEquals(
            JoinLink("https://myself.example.com/api", "abc"),
            parseJoinLink("https://myself.example.com/api/join/abc"),
        )
    }

    @Test
    fun textWithoutAnInviteIsNone() {
        assertNull(parseJoinLink("see you at 8"))
        assertNull(parseJoinLink("myself://join?code=abc"))
        assertNull(parseJoinLink("myself://join?server=ftp%3A%2F%2Fx&code=abc"))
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
