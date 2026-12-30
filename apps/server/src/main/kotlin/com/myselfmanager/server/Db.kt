package com.myselfmanager.server

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.flywaydb.core.Flyway
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Types
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import javax.sql.DataSource

/** The database: a pool, its schema brought up to date (Flyway, `db/migration`), and transactions. */
class Db(private val source: DataSource) {
    fun migrate() {
        Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate()
    }

    /** Runs [block] in one transaction: committed when it returns, rolled back when it throws. */
    fun <T> tx(block: Tx.() -> T): T = source.connection.use { connection ->
        connection.autoCommit = false
        try {
            Tx(connection).block().also { connection.commit() }
        } catch (e: Throwable) {
            connection.rollback()
            throw e
        }
    }

    companion object {
        fun connect(url: String, user: String, password: String, poolSize: Int = 8): Db {
            val config = HikariConfig().apply {
                jdbcUrl = url
                username = user
                this.password = password
                maximumPoolSize = poolSize
                poolName = "myself-manager"
            }
            return Db(HikariDataSource(config))
        }
    }
}

/** Plain SQL with `?` arguments: strings (one, or a collection for a `text[]`), numbers, booleans, instants and nulls. */
class Tx(val connection: Connection) {
    fun update(sql: String, vararg args: Any?): Int = prepare(sql, args.asList()).use { it.executeUpdate() }

    /** [sql] once for each of [rows], sent to the database together. */
    fun batch(sql: String, rows: List<List<Any?>>) {
        connection.prepareStatement(sql).use { statement ->
            rows.forEach { args ->
                bind(statement, args)
                statement.addBatch()
            }
            statement.executeBatch()
        }
    }

    fun <T> query(sql: String, vararg args: Any?, row: (ResultSet) -> T): List<T> = prepare(sql, args.asList()).use { statement ->
        statement.executeQuery().use { rs ->
            buildList { while (rs.next()) add(row(rs)) }
        }
    }

    fun <T> one(sql: String, vararg args: Any?, row: (ResultSet) -> T): T? = query(sql, *args, row = row).firstOrNull()

    private fun prepare(sql: String, args: List<Any?>): PreparedStatement = connection.prepareStatement(sql).also { bind(it, args) }

    private fun bind(statement: PreparedStatement, args: List<Any?>) {
        args.forEachIndexed { index, value ->
            val i = index + 1
            when (value) {
                null -> statement.setNull(i, Types.VARCHAR)
                is String -> statement.setString(i, value)
                is Int -> statement.setInt(i, value)
                is Long -> statement.setLong(i, value)
                is Boolean -> statement.setBoolean(i, value)
                is Instant -> statement.setObject(i, OffsetDateTime.ofInstant(value, ZoneOffset.UTC))
                is Collection<*> -> statement.setArray(i, connection.createArrayOf("text", value.map { it as String }.toTypedArray()))
                else -> error("Can't bind ${value::class.simpleName}")
            }
        }
    }
}

fun ResultSet.instant(column: String): Instant = getObject(column, OffsetDateTime::class.java).toInstant()

fun ResultSet.instantOrNull(column: String): Instant? = getObject(column, OffsetDateTime::class.java)?.toInstant()
