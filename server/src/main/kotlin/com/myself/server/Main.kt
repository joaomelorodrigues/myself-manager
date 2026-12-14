package com.myself.server

import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer

/** Starts the Myself Server with the settings in its environment ([Config.fromEnv]). */
fun main() {
    val config = Config.fromEnv()
    val db = Db.connect(config.dbUrl, config.dbUser, config.dbPassword)
    db.migrate()
    val store = Store(db)
    val services = Services(config, store, FolderMediaStore(config.mediaDir), EventHub(), issuerKeys(config))
    embeddedServer(CIO, port = config.port, host = "0.0.0.0") {
        myselfServer(services)
        config.exportDir?.let { Exporter(store, it).schedule(this, config.exportAt, config.zone) }
    }.start(wait = true)
}
