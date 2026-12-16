package org.lain.engine.test.data.persistence

import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.lain.engine.test.support.TestDatabase

class TestDatabaseTest {
    @Test
    fun databaseSurvivesDisconnectUntilItsOwnerCloses() {
        TestDatabase().use { memory ->
            val first = memory.connect()
            transaction(first) {
                exec("CREATE TABLE probe (value INTEGER)")
                exec("INSERT INTO probe VALUES (42)")
            }
            memory.disconnect(first)

            val second = memory.connect()

            assertEquals(42, transaction(second) { exec("SELECT value FROM probe") { rows -> rows.next(); rows.getInt(1) } })
        }
    }

    @Test
    fun independentOwnersHaveIndependentDatabases() {
        TestDatabase().use { left ->
            TestDatabase().use { right ->
                val first = left.connect()
                val second = right.connect()
                transaction(first) { exec("CREATE TABLE probe (value INTEGER)") }

                assertEquals(1, first.probeTables())
                assertEquals(0, second.probeTables())
            }
        }
    }

    @Test
    fun closedOwnerCannotBeReopenedAndCanBeClosedRepeatedly() {
        val memory = TestDatabase()
        memory.connect()

        memory.close()
        memory.close()

        assertThrows<IllegalStateException> { memory.connect() }
    }

    private fun Database.probeTables(): Int? = transaction(this) {
        exec("SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = 'probe'") {
            rows -> rows.next(); rows.getInt(1)
        }
    }
}
