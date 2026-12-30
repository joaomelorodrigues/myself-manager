package com.myselfmanager.server

import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import java.time.Duration

/** Starts the Myself Manager Server with the settings in its environment ([Config.fromEnv]). */
fun main() {
    val config = Config.fromEnv()
    val db = Db.connect(config.dbUrl, config.dbUser, config.dbPassword)
    db.migrate()
    val store = Store(db)
    val media = config.s3?.let { s3 ->
        S3MediaStore(s3.endpoint, s3.region, s3.accessKey, s3.secretKey, s3.bucket).also { it.ensureBucket() }
    } ?: FolderMediaStore(config.mediaDir)
    // The files beside the dumps: what the store lost comes back from them first.
    val backup = config.backupDir?.let { MediaBackup(media, it.resolve("media"), Duration.ofDays(config.keepDays)) }
    backup?.restore(store.allMedia())
    val services = Services(config, store, media, EventHub(), issuerKeys(config), config.keycloak?.let(::KeycloakAccounts) ?: noAccounts)
    embeddedServer(CIO, port = config.port, host = "0.0.0.0") {
        myselfManagerServer(services)
        config.exportDir?.let { Exporter(store, it).schedule(this, config.exportAt, config.zone) }
        backup?.schedule(this, config.exportAt, config.zone)
    }.start(wait = true)
}
