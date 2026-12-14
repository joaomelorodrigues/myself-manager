package com.myself.app.server

import com.myself.app.platform.MemoryPrefs
import com.myself.app.sharelink.AuthConfig
import com.myself.app.testing.FAKE_SERVER_URL
import com.myself.app.testing.FakeServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The account on a server: signed in once for every module on it, its token renewed, and signed out. */
class ServerAccountsTest {
    private val server = FakeServer().apply { user("alex", "Alex Doe") }

    /** The sign-in provider: hands out tokens named after the user, and can stop taking a refresh token. */
    private class Provider : SignInProvider {
        var refreshes = 0
        var rejects = false
        var signedOut = mutableListOf<String>()
        var configs = mutableListOf<AuthConfig>()

        override suspend fun signIn(config: AuthConfig, trustSelfSigned: Boolean): Tokens {
            configs += config
            return Tokens("alex", "refresh-1", "id-1", expiresIn = 300)
        }

        override suspend fun refresh(config: AuthConfig, refreshToken: String, trustSelfSigned: Boolean): Tokens {
            if (rejects) throw SignInNeeded()
            refreshes += 1
            return Tokens("alex", "refresh-${refreshes + 1}", null, expiresIn = 300)
        }

        override suspend fun signOut(config: AuthConfig, refreshToken: String, trustSelfSigned: Boolean) {
            signedOut += refreshToken
        }
    }

    private var clock = 1_000_000L
    private val provider = Provider()
    private val prefs = MemoryPrefs()
    private val accounts = ServerAccounts(prefs, provider, http = { _, _ -> server.http() }, now = { clock })

    @Test
    fun signingInAsksTheServerWhereAndWho() = runTest {
        val account = accounts.signIn(FAKE_SERVER_URL, trustSelfSigned = false)
        assertEquals("http://auth.test/realms/myself", provider.configs.single().issuer)
        assertEquals("alex", account.userId)
        assertEquals("Alex Doe", account.label)
        assertTrue(account.signedIn)
        assertEquals(account, accounts.account(FAKE_SERVER_URL))
    }

    @Test
    fun aTokenAboutToRunOutIsRenewedFirst() = runTest {
        accounts.signIn(FAKE_SERVER_URL, trustSelfSigned = false)
        assertEquals("alex", accounts.token(FAKE_SERVER_URL, false))
        assertEquals(0, provider.refreshes)
        clock += 290_000
        accounts.token(FAKE_SERVER_URL, false)
        assertEquals(1, provider.refreshes)
        assertEquals("refresh-2", accounts.account(FAKE_SERVER_URL)!!.refreshToken)
        // Refused by the server: renewed at once.
        accounts.token(FAKE_SERVER_URL, false, renew = true)
        assertEquals(2, provider.refreshes)
    }

    @Test
    fun aRefreshTheProviderNoLongerTakesSignsOutButRemembersWho() = runTest {
        accounts.signIn(FAKE_SERVER_URL, trustSelfSigned = false)
        provider.rejects = true
        clock += 600_000
        assertFailsWith<SignInNeeded> { accounts.token(FAKE_SERVER_URL, false) }
        val account = accounts.account(FAKE_SERVER_URL)!!
        assertFalse(account.signedIn)
        assertEquals("Alex Doe", account.label)
        assertFailsWith<SignInNeeded> { accounts.token(FAKE_SERVER_URL, false) }
    }

    @Test
    fun signingOutEndsTheSessionAndForgetsTheAccount() = runTest {
        accounts.signIn(FAKE_SERVER_URL, trustSelfSigned = false)
        accounts.signOut(FAKE_SERVER_URL, false)
        assertEquals(listOf("refresh-1"), provider.signedOut)
        assertNull(accounts.account(FAKE_SERVER_URL))
        assertFailsWith<SignInNeeded> { accounts.token(FAKE_SERVER_URL, false) }
    }
}
