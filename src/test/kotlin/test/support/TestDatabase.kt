package org.lain.engine.test.support

import org.jetbrains.exposed.v1.jdbc.Database
import org.lain.engine.data.disconnectDatabase
import org.lain.engine.data.initializeDatabase
import org.sqlite.SQLiteConnection
import org.sqlite.SQLiteDataSource
import java.nio.file.Path
import java.util.IdentityHashMap
import java.util.UUID

class TestDatabase(resource: String? = null) : AutoCloseable {
    private val url = "jdbc:sqlite:file:test-${UUID.randomUUID()}?mode=memory&cache=shared"
    // Соединение удерживает общую SQLite-базу между транзакциями и повторными подключениями Exposed.
    private val keeper = SQLiteDataSource().also { it.url = url }.connection as SQLiteConnection
    private val databases = mutableSetOf<Database>()
    private var closed = false

    init {
        try {
            if (resource != null) {
                val fixture = requireNotNull(javaClass.getResource("/persistence/$resource"))
                check(fixture.protocol == "file") { "SQLite fixture must be a filesystem resource: $fixture" }
                check(keeper.database.restore("main", Path.of(fixture.toURI()).toString(), null) == 0)
            }
        } catch (failure: Throwable) {
            keeper.close()
            throw failure
        }
    }

    fun connect(initialize: Boolean = true): Database {
        check(!closed) { "Test database is closed" }
        val database = Database.connect(url)
        if (initialize) initializeDatabase(database)
        databases += database
        return database
    }

    fun disconnect(database: Database) {
        if (databases.remove(database)) disconnectDatabase(database)
    }

    override fun close() {
        if (closed) return
        closed = true
        var failure: Throwable? = null
        try {
            databases.toList().forEach { database ->
                try {
                    disconnect(database)
                } catch (cause: Throwable) {
                    if (failure == null) failure = cause else if (failure !== cause) failure.addSuppressed(cause)
                }
            }
        } finally {
            keeper.close()
        }
        failure?.let { throw it }
    }
}

private val testDatabaseOwners = IdentityHashMap<Database, TestDatabase>()

fun connectTestDatabase(resource: String? = null): Database {
    val owner = TestDatabase(resource)
    return try {
        owner.connect().also { synchronized(testDatabaseOwners) { testDatabaseOwners[it] = owner } }
    } catch (failure: Throwable) {
        owner.close()
        throw failure
    }
}

fun disconnectTestDatabase(database: Database) {
    val owner = synchronized(testDatabaseOwners) { testDatabaseOwners.remove(database) }
    if (owner != null) owner.close() else disconnectDatabase(database)
}
