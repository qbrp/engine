package org.lain.engine.test.data.persistence

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.AfterEach
import org.lain.engine.test.support.TestDatabase
import org.lain.engine.data.CharactersTable
import org.lain.engine.data.EntityDatabaseKind
import org.lain.engine.data.EntityPersistenceData
import org.lain.engine.data.EntityPersistentRecord
import org.lain.engine.data.EntityTable
import org.lain.engine.data.PersistentId
import org.lain.engine.data.loadEntity
import org.lain.engine.data.saveEntity
import org.lain.engine.player.toEquipmentSlotId
import org.lain.engine.script.EngineId

class DatabasePersistenceTest {
    private val memory = TestDatabase()

    @AfterEach
    fun closeDatabase() = memory.close()

    @Test
    fun characterDataRoundTrips() = runBlocking {
        val database = memory.connect()
        try {
            val persistentId = PersistentId("player-variant")
            val expected = EntityPersistenceData.Character(
                look = "test-look",
                inventory = "serialized-inventory",
            )

            database.saveEntity(
                EntityDatabaseKind.CHARACTER,
                EntityPersistentRecord(
                    persistentId,
                    expected,
                    emptyList(),
                    emptyList(),
                )
            )

            assertEquals(expected, database.loadEntity(persistentId)?.data)
        } finally {
            memory.disconnect(database)
        }
    }

    @Test
    fun existingCharacterTableGetsEquipmentColumn() = runBlocking {
        val persistentId = PersistentId("legacy-player-variant")
        val legacyDatabase = memory.connect(initialize = false)
        transaction(legacyDatabase) {
            SchemaUtils.create(EntityTable, LegacyCharactersTable)
            EntityTable.insert {
                it[EntityTable.uuid] = persistentId.toString()
                it[EntityTable.kind] = EntityDatabaseKind.CHARACTER
            }
            LegacyCharactersTable.insert {
                it[LegacyCharactersTable.uuid] = persistentId.toString()
                it[LegacyCharactersTable.look] = "legacy-look"
                it[LegacyCharactersTable.items] = "legacy-inventory"
            }
        }
        memory.disconnect(legacyDatabase)

        val migratedDatabase = memory.connect()

        assertEquals(
            EntityPersistenceData.Character("legacy-look", "legacy-inventory"),
            migratedDatabase.loadEntity(persistentId)?.data,
        )
        memory.disconnect(migratedDatabase)
    }

    @Test
    fun legacyItemsColumnIsMovedToInventoryAndSurvivesReopening() = runBlocking {
        val persistentId = PersistentId("legacy-items-inventory")
        val legacyDatabase = memory.connect(initialize = false)
        transaction(legacyDatabase) {
            SchemaUtils.create(EntityTable, LegacyItemsTable)
            EntityTable.insert {
                it[EntityTable.uuid] = persistentId.toString()
                it[EntityTable.kind] = EntityDatabaseKind.CHARACTER
            }
            LegacyItemsTable.insert {
                it[LegacyItemsTable.uuid] = persistentId.toString()
                it[LegacyItemsTable.look] = "legacy-look"
                it[LegacyItemsTable.items] = LEGACY_INVENTORY
            }
        }
        memory.disconnect(legacyDatabase)

        repeat(2) {
            val database = memory.connect()
            try {
                assertEquals(
                    EntityPersistenceData.Character("legacy-look", LEGACY_INVENTORY),
                    database.loadEntity(persistentId)?.data,
                )
                assertCharacterColumns(database, persistentId, LEGACY_INVENTORY, "[]")
            } finally {
                memory.disconnect(database)
            }
        }
    }

    @Test
    fun partiallyMigratedSnbtIsRecoveredWithoutChangingEquipment() = runBlocking {
        val persistentId = PersistentId("partial-inventory-migration")
        val equipment = mapOf(EngineId("test/head").toEquipmentSlotId() to PersistentId("equipped-item"))
        val initialDatabase = memory.connect()
        initialDatabase.saveEntity(
            EntityDatabaseKind.CHARACTER,
            EntityPersistentRecord(persistentId,
                EntityPersistenceData.Character("base", "{}", equipment), emptyList(), emptyList()),
        )
        transaction(initialDatabase) {
            CharactersTable.update({ CharactersTable.uuid eq persistentId.toString() }) {
                it[CharactersTable.items] = LEGACY_INVENTORY
            }
        }
        memory.disconnect(initialDatabase)

        val database = memory.connect()
        try {
            assertEquals(
                EntityPersistenceData.Character("base", LEGACY_INVENTORY, equipment),
                database.loadEntity(persistentId)?.data,
            )
            assertCharacterColumns(database, persistentId, LEGACY_INVENTORY, "[]")
        } finally {
            memory.disconnect(database)
        }
    }

    @Test
    fun oldEmptyObjectItemsAreRepairedAndModernItemReferencesArePreserved() = runBlocking {
        val legacyId = PersistentId("legacy-empty-items")
        val modernId = PersistentId("modern-items")
        val modern = EntityPersistenceData.Character("modern", LEGACY_INVENTORY,
            items = listOf(PersistentId("stored-item")))
        val initialDatabase = memory.connect()
        initialDatabase.saveEntity(EntityDatabaseKind.CHARACTER,
            EntityPersistentRecord(legacyId, EntityPersistenceData.Character("base", LEGACY_INVENTORY),
                emptyList(), emptyList()))
        initialDatabase.saveEntity(EntityDatabaseKind.CHARACTER,
            EntityPersistentRecord(modernId, modern, emptyList(), emptyList()))
        transaction(initialDatabase) {
            CharactersTable.update({ CharactersTable.uuid eq legacyId.toString() }) {
                it[CharactersTable.items] = "{}"
            }
        }
        memory.disconnect(initialDatabase)

        val database = memory.connect()
        try {
            assertEquals(EntityPersistenceData.Character("base", LEGACY_INVENTORY), database.loadEntity(legacyId)?.data)
            assertCharacterColumns(database, legacyId, LEGACY_INVENTORY, "[]")
            assertEquals(modern, database.loadEntity(modernId)?.data)
        } finally {
            memory.disconnect(database)
        }
    }

    @Test
    fun conflictingInventoriesAbortMigrationWithoutOverwritingEitherValue() = runBlocking {
        val persistentId = PersistentId("conflicting-inventories")
        val canonicalInventory = "{Inventory:[]}"
        val initialDatabase = memory.connect()
        initialDatabase.saveEntity(EntityDatabaseKind.CHARACTER,
            EntityPersistentRecord(persistentId, EntityPersistenceData.Character("base", canonicalInventory),
                emptyList(), emptyList()))
        transaction(initialDatabase) {
            CharactersTable.update({ CharactersTable.uuid eq persistentId.toString() }) {
                it[CharactersTable.items] = LEGACY_INVENTORY
            }
        }
        memory.disconnect(initialDatabase)

        assertThrows(IllegalStateException::class.java) { memory.connect() }
        val rawDatabase = memory.connect(initialize = false)
        try {
            assertCharacterColumns(rawDatabase, persistentId, canonicalInventory, LEGACY_INVENTORY)
        } finally {
            memory.disconnect(rawDatabase)
        }
    }

    @Test
    fun invalidItemsJsonIsStillReportedAndRemainsIntact() = runBlocking {
        val persistentId = PersistentId("invalid-items-json")
        val initialDatabase = memory.connect()
        initialDatabase.saveEntity(EntityDatabaseKind.CHARACTER,
            EntityPersistentRecord(persistentId, EntityPersistenceData.Character("base", LEGACY_INVENTORY),
                emptyList(), emptyList()))
        transaction(initialDatabase) {
            CharactersTable.update({ CharactersTable.uuid eq persistentId.toString() }) {
                it[CharactersTable.items] = "{invalid-json"
            }
        }
        memory.disconnect(initialDatabase)

        val database = memory.connect()
        try {
            assertThrows(SerializationException::class.java) {
                runBlocking { database.loadEntity(persistentId) }
            }
            assertCharacterColumns(database, persistentId, LEGACY_INVENTORY, "{invalid-json")
        } finally {
            memory.disconnect(database)
        }
    }

    private fun assertCharacterColumns(database: Database, id: PersistentId, inventory: String, items: String) {
        transaction(database) {
            val row = CharactersTable.selectAll().where { CharactersTable.uuid eq id.toString() }.single()
            assertEquals(inventory, row[CharactersTable.inventory])
            assertEquals(items, row[CharactersTable.items])
        }
    }

    private object LegacyCharactersTable : Table("Characters") {
        val uuid = reference("uuid", EntityTable.uuid)
        val look = text("look")
        val items = text("inventory")

        override val primaryKey = PrimaryKey(uuid)
    }

    private object LegacyItemsTable : Table("Characters") {
        val uuid = reference("uuid", EntityTable.uuid)
        val look = text("look")
        val items = text("items")

        override val primaryKey = PrimaryKey(uuid)
    }

    companion object {
        private const val LEGACY_INVENTORY = """{Inventory:[{Slot:2b,id:"minecraft:stone",count:4}]}"""
    }
}
