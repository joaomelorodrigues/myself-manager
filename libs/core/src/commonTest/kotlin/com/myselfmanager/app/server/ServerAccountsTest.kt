package com.myselfmanager.app.server

import com.myselfmanager.app.platform.MemoryPrefs
import com.myselfmanager.app.sharelink.AuthConfig
import com.myselfmanager.app.testing.FAKE_SERVER_URL
import com.myselfmanager.app.testing.FakeServer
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

        override suspend fun signIn(config: AuthConfig, create: Boolean): Tokens {
            configs += config
            return Tokens("alex", "refresh-1", "id-1", expiresIn = 300)
        }

        override suspend fun refresh(config: AuthConfig, refreshToken: String): Tokens {
            if (rejects) throw SignInNeeded()
            refreshes += 1
            return Tokens("alex", "refresh-${refreshes + 1}", null, expiresIn = 300)
        }

        override suspend fun signOut(config: AuthConfig, refreshToken: String) {
            signedOut += refreshToken
        }
    }

    private var clock = 1_000_000L
    private val provider = Provider()
    private val prefs = MemoryPrefs()
    private val accounts = ServerAccounts(prefs, provider, http = { _ -> server.http() }, now = { clock })

    @Test
    fun signingInAsksTheServerWhereAndWho() = runTest {
        val account = accounts.signIn(FAKE_SERVER_URL)
        assertEquals("http://auth.test/realms/myself-manager", provider.configs.single().issuer)
        assertEquals("alex", account.userId)
        assertEquals("Alex Doe", account.label)
        assertTrue(account.signedIn)
        assertEquals(account, accounts.account(FAKE_SERVER_URL))
    }

    @Test
    fun aTokenAboutToRunOutIsRenewedFirst() = runTest {
        accounts.signIn(FAKE_SERVER_URL)
        assertEquals("alex", accounts.token(FAKE_SERVER_URL))
        assertEquals(0, provider.refreshes)
        clock += 290_000
        accounts.token(FAKE_SERVER_URL)
        assertEquals(1, provider.refreshes)
        assertEquals("refresh-2", accounts.account(FAKE_SERVER_URL)!!.refreshToken)
        // Refused by the server: renewed at once.
        accounts.token(FAKE_SERVER_URL, renew = true)
        assertEquals(2, provider.refreshes)
    }

    @Test
    fun aRefreshTheProviderNoLongerTakesSignsOutButRemembersWho() = runTest {
        accounts.signIn(FAKE_SERVER_URL)
        provider.rejects = true
        clock += 600_000
        assertFailsWith<SignInNeeded> { accounts.token(FAKE_SERVER_URL) }
        val account = accounts.account(FAKE_SERVER_URL)!!
        assertFalse(account.signedIn)
        assertEquals("Alex Doe", account.label)
        assertFailsWith<SignInNeeded> { accounts.token(FAKE_SERVER_URL) }
    }

    @Test
    fun signingOutEndsTheSessionAndForgetsTheAccount() = runTest {
        accounts.signIn(FAKE_SERVER_URL)
        accounts.signOut(FAKE_SERVER_URL)
        assertEquals(listOf("refresh-1"), provider.signedOut)
        assertNull(accounts.account(FAKE_SERVER_URL))
        assertFailsWith<SignInNeeded> { accounts.token(FAKE_SERVER_URL) }
    }
}
