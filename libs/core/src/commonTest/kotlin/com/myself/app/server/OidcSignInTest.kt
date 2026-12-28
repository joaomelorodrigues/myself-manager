package com.myself.app.server

import com.myself.app.sharelink.AuthConfig
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class OidcSignInTest {
    @Test
    fun aSignInWithoutHttpsNeverGetsTheToken() = runTest {
        val config = AuthConfig("http://auth.example.com/realms/myself", "myself-app", listOf("openid"))
        val refused = assertFailsWith<ServerUnreachable> { OidcSignIn.refresh(config, "secret") }
        assertEquals("The server's sign-in must be on HTTPS, and it is at http://auth.example.com/realms/myself.", refused.message)
    }
}
