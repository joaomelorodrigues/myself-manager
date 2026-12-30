package com.myselfmanager.server

import java.nio.file.Path
import java.time.LocalTime
import java.time.ZoneId

/**
 * The server's settings, from its environment (the stack's `.env`). Nothing here names a host:
 * the folders are whatever the stack mounts, the sign-in is any OpenID Connect issuer.
 */
data class Config(
    val port: Int,
    /** Where the app reaches the server: in the invites' links. */
    val publicUrl: String,
    /** The tokens' issuer, as the app sees it (`https://auth.example.com/realms/myself-manager`). */
    val oidcIssuer: String,
    /** Where the server reads the issuer's keys; inside the stack, the identity provider's own address. */
    val oidcJwksUrl: String,
    /** What a token must be for (its `aud`). */
    val oidcAudience: String,
    /** The app's client at the issuer, told to the app by `GET /auth/config`. */
    val oidcClientId: String,
    val oidcScopes: List<String>,
    val dbUrl: String,
    val dbUser: String,
    val dbPassword: String,
    /** Where files (photos, PDFs) are kept when there is no S3 ([s3]): the tests. */
    val mediaDir: Path,
    /** Where the daily read-only copy of every space goes; null for none. */
    val exportDir: Path?,
    /** When the copy is made, in [zone]. */
    val exportAt: LocalTime,
    val zone: ZoneId,
    /** The S3 bucket the files are kept in (MinIO in the stack); null for [mediaDir]. */
    val s3: S3Config? = null,
    /** Where the dumps are, and the copy of the files beside them; null for no copy. */
    val backupDir: Path? = null,
    /** How long a file the store no longer has stays in the copy: as long as the dumps. */
    val keepDays: Long = 14,
    /** How the server deletes a person's sign-in account; null when it can't. */
    val keycloak: KeycloakConfig? = null,
) {
    companion object {
        fun fromEnv(env: Map<String, String> = System.getenv()): Config {
            fun need(name: String): String = env[name]?.takeIf { it.isNotBlank() }
                ?: error("$name is not set: see apps/server/README.md")
            fun opt(name: String, default: String): String = env[name]?.takeIf { it.isNotBlank() } ?: default
            val issuer = need("OIDC_ISSUER").trimEnd('/')
            return Config(
                port = opt("PORT", "8080").toInt(),
                publicUrl = need("PUBLIC_URL").trimEnd('/'),
                oidcIssuer = issuer,
                oidcJwksUrl = opt("OIDC_JWKS_URL", "$issuer/protocol/openid-connect/certs"),
                oidcAudience = opt("OIDC_AUDIENCE", "myself-manager-server"),
                oidcClientId = opt("OIDC_CLIENT_ID", "myself-manager-app"),
                oidcScopes = opt("OIDC_SCOPES", "openid profile offline_access").split(' ').filter { it.isNotBlank() },
                dbUrl = need("DB_URL"),
                dbUser = need("DB_USER"),
                dbPassword = need("DB_PASSWORD"),
                mediaDir = Path.of(opt("MEDIA_DIR", "/media")),
                exportDir = env["EXPORT_DIR"]?.takeIf { it.isNotBlank() }?.let(Path::of),
                exportAt = LocalTime.parse(opt("EXPORT_AT", "03:30")),
                zone = ZoneId.of(opt("TZ", "Europe/Lisbon")),
                s3 = env["S3_ENDPOINT"]?.takeIf { it.isNotBlank() }?.let { endpoint ->
                    S3Config(
                        endpoint = endpoint,
                        region = opt("S3_REGION", "us-east-1"),
                        bucket = opt("S3_BUCKET", "myself-manager-media"),
                        accessKey = need("S3_ACCESS_KEY"),
                        secretKey = need("S3_SECRET_KEY"),
                    )
                },
                backupDir = env["BACKUP_DIR"]?.takeIf { it.isNotBlank() }?.let(Path::of),
                keepDays = opt("KEEP_DAYS", "14").toLong(),
                keycloak = env["KEYCLOAK_API_SECRET"]?.takeIf { it.isNotBlank() }?.let { secret ->
                    KeycloakConfig(opt("KEYCLOAK_REALM_URL", issuer).trimEnd('/'), opt("KEYCLOAK_API_CLIENT", "myself-manager-api"), secret)
                },
            )
        }
    }
}

/** An S3 bucket: where, which, and the keys to it. */
data class S3Config(val endpoint: String, val region: String, val bucket: String, val accessKey: String, val secretKey: String) {
    override fun toString() = "S3Config(endpoint=$endpoint, region=$region, bucket=$bucket)"
}
