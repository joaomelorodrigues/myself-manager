package com.myselfmanager.server

import com.auth0.jwk.Jwk
import com.auth0.jwk.JwkProvider
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.testcontainers.postgresql.PostgreSQLContainer
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.util.Base64
import java.util.Date

/**
 * The server as the tests run it: a real PostgreSQL (Testcontainers, one per test run, emptied
 * before each test) and tokens signed here, with a key the server takes as the issuer's.
 */
object TestServer {
    const val ISSUER = "http://keycloak.test/realms/myself-manager"
    const val AUDIENCE = "myself-manager-server"
    const val PUBLIC_URL = "http://nas.test:4010"
    private const val KID = "test-key"

    private val postgres: PostgreSQLContainer by lazy {
        PostgreSQLContainer("postgres:18.7-alpine").also { it.start() }
    }

    val db: Db by lazy {
        Db.connect(postgres.jdbcUrl, postgres.username, postgres.password, poolSize = 4).also { it.migrate() }
    }

    private val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val algorithm = Algorithm.RSA256(keys.public as RSAPublicKey, keys.private as RSAPrivateKey)

    /** The issuer's one key. */
    val issuerKeys = JwkProvider { kid ->
        require(kid == KID) { "Unknown key $kid" }
        val public = keys.public as RSAPublicKey
        fun b64(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.dropWhile { it == 0.toByte() }.toByteArray())
        Jwk.fromValues(
            mapOf(
                "kid" to KID,
                "kty" to "RSA",
                "alg" to "RS256",
                "use" to "sig",
                "n" to b64(public.modulus.toByteArray()),
                "e" to b64(public.publicExponent.toByteArray()),
            ),
        )
    }

    fun config(media: Path = Files.createTempDirectory("media"), export: Path? = null) = Config(
        port = 0,
        publicUrl = PUBLIC_URL,
        oidcIssuer = ISSUER,
        oidcJwksUrl = "$ISSUER/protocol/openid-connect/certs",
        oidcAudience = AUDIENCE,
        oidcClientId = "myself-manager-app",
        oidcScopes = listOf("openid", "profile", "offline_access"),
        dbUrl = "",
        dbUser = "",
        dbPassword = "",
        mediaDir = media,
        exportDir = export,
        exportAt = LocalTime.of(3, 30),
        zone = ZoneId.of("Europe/Lisbon"),
    )

    /** Empties every table. */
    fun reset() {
        db.tx { update("truncate media, entries, invites, members, spaces, users cascade") }
    }

    /** An access token as Keycloak would give it. */
    fun token(
        sub: String,
        name: String = sub.replaceFirstChar { it.uppercase() },
        username: String = sub,
        issuer: String = ISSUER,
        audience: String = AUDIENCE,
        expires: Instant = Instant.now().plusSeconds(300),
        client: String = "myself-manager-app",
    ): String = JWT.create()
        .withKeyId(KID)
        .withIssuer(issuer)
        .withAudience(audience, "account")
        .withSubject(sub)
        .withClaim("preferred_username", username)
        .withClaim("name", name)
        .withClaim("azp", client)
        .withIssuedAt(Date.from(Instant.now()))
        .withExpiresAt(Date.from(expires))
        .sign(algorithm)
}

/** A test against the whole server, with [store] and [hub] at hand. */
fun serverTest(
    clock: () -> Instant = Instant::now,
    media: Path = Files.createTempDirectory("media"),
    files: MediaStore = FolderMediaStore(media),
    accounts: Accounts = Accounts {},
    block: suspend ServerTestScope.() -> Unit,
) {
    TestServer.reset()
    val store = Store(TestServer.db, clock)
    val hub = EventHub()
    val services = Services(TestServer.config(media), store, files, hub, TestServer.issuerKeys, accounts)
    testApplication {
        application { myselfManagerServer(services) }
        val client = createClient { install(ContentNegotiation) { json(wire) } }
        ServerTestScope(this, client, store, hub, media).block()
    }
}

class ServerTestScope(
    val app: ApplicationTestBuilder,
    val client: HttpClient,
    val store: Store,
    val hub: EventHub,
    val media: Path,
)

fun HttpRequestBuilder.signedInAs(user: String) = bearerAuth(TestServer.token(user))
