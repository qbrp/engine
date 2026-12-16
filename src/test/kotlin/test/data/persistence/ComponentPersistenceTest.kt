package org.lain.engine.test.data.persistence

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lain.cyberia.ecs.Component
import org.lain.cyberia.ecs.componentTypeOf
import org.lain.engine.data.ComponentBatchDto
import org.lain.engine.data.ComponentByteArray
import org.lain.engine.data.ComponentPayload
import org.lain.engine.data.ComponentPersistentRecord
import org.lain.engine.data.ComponentSnapshot
import org.lain.engine.data.ComponentsTable
import org.lain.engine.data.DictionaryVariant
import org.lain.engine.data.EntityDatabaseKind
import org.lain.engine.data.EntityPersistentRecord
import org.lain.engine.data.IntVariant
import org.lain.engine.data.LegacyPersistentComponentDto
import org.lain.engine.data.ListVariant
import org.lain.engine.data.PersistentId
import org.lain.engine.data.SavingComponentSnapshot
import org.lain.engine.data.StringVariant
import org.lain.engine.data.WorldPersistent
import org.lain.engine.data.asRawEngineId
import org.lain.engine.data.decode
import org.lain.engine.data.decodeComponentPayload
import org.lain.engine.data.decodeWorldPersistent
import org.lain.engine.test.support.disconnectTestDatabase
import org.lain.engine.data.encode
import org.lain.engine.data.loadEntity
import org.lain.engine.data.migrate
import org.lain.engine.data.saveEntity
import org.lain.engine.data.serializeToComponentPayload
import org.lain.engine.data.snapshot
import org.lain.engine.data.toJsonComponentPayload
import org.lain.engine.data.upsertComponentsBatchTransaction
import org.lain.engine.item.Barrel
import org.lain.engine.item.Count
import org.lain.engine.item.GunFireState
import org.lain.engine.item.ItemAssets
import org.lain.engine.item.ItemName
import org.lain.engine.item.ItemSounds
import org.lain.engine.script.EngineId
import org.lain.engine.script.toScriptComponentId
import org.lain.engine.test.support.connectTestDatabase
import org.lain.engine.test.support.EngineTest

@Serializable
private data class LegacyWorldPersistentFixture(
    val components: List<LegacyPersistentComponentDto.Script>
)

class ComponentPersistenceTest : EngineTest() {
    @Test
    fun mutableComponentSnapshotsDoNotTrackLiveMutations() {
        val barrel = Barrel(5, 10, null)
        val fireState = GunFireState(triggerSoundPlayed = false, fired = true)

        val barrelSnapshot = (barrel.snapshot() as ComponentSnapshot.Kotlin<*>).component as Barrel
        val fireStateSnapshot =
            (fireState.snapshot() as ComponentSnapshot.Kotlin<*>).component as GunFireState

        barrel.bullets = 2
        fireState.triggerSoundPlayed = true
        fireState.fired = false

        assertEquals(5, barrelSnapshot.bullets)
        assertFalse(fireStateSnapshot.triggerSoundPlayed)
        assertTrue(fireStateSnapshot.fired)
    }

    @Test
    fun kotlinComponentRoundTripsThroughDatabase() = runBlocking {
        val database = connectTestDatabase()
        try {
            val persistentId = PersistentId("component-payload")
            val record = SavingComponentSnapshot(
                ComponentSnapshot.Kotlin(Count(3, 12)),
                componentTypeOf(Count::class),
            ).serializeToRecord()

            database.saveEntity(
                EntityDatabaseKind.PLAYER,
                EntityPersistentRecord(persistentId, null, listOf(record), emptyList()),
            )

            val loadedRecord = database.loadEntity(persistentId)!!.components.single()
            assertInstanceOf(ComponentPayload.Kotlin::class.java, loadedRecord.payload)
            assertEquals(Count(3, 12), (loadedRecord.decode() as ComponentSnapshot.Kotlin<*>).component)
        } finally {
            disconnectTestDatabase(database)
        }
    }

    @Test
    fun loadingLeavesStoredIdsUntouchedAndSavingRewritesHealthyLegacyRecords() = runBlocking {
        val database = connectTestDatabase()
        try {
            val persistentId = PersistentId("legacy-component-ids")
            val components: Map<String, Component> = linkedMapOf(
                "count" to Count(3, 12),
                "itemname" to ItemName("Saved name"),
                "itemassets" to ItemAssets(mapOf("default" to EngineId("test/model"))),
                "itemsounds" to ItemSounds(emptyMap()),
            )
            val records = components.map { (legacyId, component) ->
                SavingComponentSnapshot(component.snapshot(), componentTypeOf(component))
                    .serializeToRecord()
                    .copy(id = legacyId.asRawEngineId(), version = 7)
            }
            database.saveEntity(
                EntityDatabaseKind.PLAYER,
                EntityPersistentRecord(persistentId, null, records, emptyList()),
            )

            val loaded = requireNotNull(database.loadEntity(persistentId))
            val expectedIds = components.values.mapTo(mutableSetOf()) { componentTypeOf(it).id }
            assertEquals(components.keys, loaded.components.mapTo(mutableSetOf()) { it.id.id })
            loaded.components.forEach { record ->
                val component = (record.decode() as ComponentSnapshot.Kotlin<*>).component
                assertEquals(components[record.id.id], component)
                assertEquals(7, record.version)
                assertNull(record.error)
            }

            val storedIds = transaction(database) {
                ComponentsTable.selectAll()
                    .where { ComponentsTable.entity eq persistentId.toString() }
                    .mapTo(mutableSetOf()) { it[ComponentsTable.id] }
            }
            assertEquals(components.keys, storedIds)
            val resolvedRecords = loaded.components.map { record ->
                val snapshot = record.decode() as ComponentSnapshot.Kotlin<*>
                SavingComponentSnapshot(snapshot, componentTypeOf(snapshot.component)).serializeToRecord()
            }
            database.saveEntity(EntityDatabaseKind.PLAYER, loaded.copy(components = resolvedRecords))
            val saved = requireNotNull(database.loadEntity(persistentId))
            assertEquals(expectedIds, saved.components.mapTo(mutableSetOf()) { it.id.id })
            assertEquals(components.size, saved.components.size)
            assertEquals(components.size, loaded.components.size)
        } finally {
            disconnectTestDatabase(database)
        }
    }

    @Test
    fun unresolvedLegacyRecordsKeepTheirOriginalIdAndArePreservedBySaving() = runBlocking {
        val database = connectTestDatabase()
        try {
            val persistentId = PersistentId("unresolved-legacy-component")
            val count = SavingComponentSnapshot(Count(3, 12).snapshot(), componentTypeOf(Count::class))
                .serializeToRecord()
            val unresolved = listOf(
                count.copy(
                    id = "count".asRawEngineId(),
                    version = 7,
                    payload = ComponentPayload.Kotlin(ComponentByteArray(byteArrayOf(0))),
                    error = "invalid payload",
                ),
                count.copy(id = "unregistered_component".asRawEngineId(), error = "missing serializer"),
            )
            database.saveEntity(EntityDatabaseKind.PLAYER,
                EntityPersistentRecord(persistentId, null, unresolved, emptyList()))

            val loaded = requireNotNull(database.loadEntity(persistentId)).components
            assertThrows(SerializationException::class.java) {
                loaded.single { it.id.id == "count" }.decode()
            }
            database.upsertComponentsBatchTransaction(loaded.map { ComponentBatchDto(persistentId, it) })
            database.saveEntity(EntityDatabaseKind.PLAYER,
                EntityPersistentRecord(persistentId, null, listOf(count), emptyList()))
            val saved = requireNotNull(database.loadEntity(persistentId)).components.associateBy { it.id.id }
            assertEquals(unresolved.mapTo(mutableSetOf(count.id.id)) { it.id.id }, saved.keys)
            assertEquals(Count(3, 12), (saved.getValue(count.id.id).decode() as ComponentSnapshot.Kotlin<*>).component)
            unresolved.forEach { original ->
                val preserved = saved.getValue(original.id.id)
                assertEquals(original.version, preserved.version)
                assertEquals(original.error, preserved.error)
                assertArrayEquals(original.payload.encode(), preserved.payload.encode())
            }
        } finally {
            disconnectTestDatabase(database)
        }
    }

    @Test
    fun identifierMigrationIsExactAndIdempotent() {
        // Исторические id фиксированы и не зависят от имён классов и текущего флага savable.
        val legacyIds = mapOf(
            "detachedequipment" to "core/client/player/detached_equipment",
            "eyelevel" to "core/client/player/eye_level",
            "playerrendernode" to "core/client/player/render_node",
            "lightsample" to "core/client/render/light_sample",
            "propmodel" to "core/client/render/prop_model",
            "assignedslot" to "core/item/assigned_slot",
            "containedin" to "core/item/contained_in",
            "barrel" to "core/item/gun/barrel",
            "count" to "core/item/count",
            "gun" to "core/item/gun/component",
            "gundisplay" to "core/item/gun/display",
            "gunfirestate" to "core/item/gun/fire_state",
            "gunmagazines" to "core/item/gun/magazines",
            "item" to "core/item/component",
            "itemassets" to "core/item/assets",
            "itemname" to "core/item/name",
            "itemprogressionanimations" to "core/item/progression_animations",
            "itemsounds" to "core/item/sounds",
            "itemtooltip" to "core/item/tooltip",
            "magazine" to "core/item/magazine/component",
            "mass" to "core/item/mass",
            "writable" to "core/item/writable",
            "equippable" to "core/item/equippable",
            "core/equippable" to "core/item/equippable",
            "entityrpcreceiver" to "core/networking/rpc_receiver",
            "debugname" to "core/entity/debug_name",
            "lightsource" to "core/world/light_source",
            "luminance" to "core/world/luminance",
            "voxeldoor" to "core/world/voxel_door",
            "characterphysical" to "core/character/physical",
        )
        legacyIds.forEach { (legacy, expected) ->
            val migrated = legacy.asRawEngineId().migrate()
            assertEquals(expected, migrated.id, legacy)
            assertEquals(migrated, migrated.migrate(), legacy)
        }
        for (id in listOf("core/item/assets", "custom/itemassets", "core/player/effective", "unknown_component")) {
            val raw = id.asRawEngineId()
            assertEquals(raw, raw.migrate())
            assertEquals(raw.migrate(), raw.migrate().migrate())
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    @Test
    fun legacyKotlinPayloadAcceptsMigratedRecordIdAndRejectsAnotherComponent() {
        val component = Count(3, 12)
        val payload = component.snapshot().serializeToComponentPayload() as ComponentPayload.Kotlin
        val legacy = LegacyPersistentComponentDto.Payload("count", payload.cbor)
        val encoded = Cbor.encodeToByteArray<LegacyPersistentComponentDto>(legacy)

        val decoded = decodeComponentPayload(encoded, "core/item/count".asRawEngineId())
        assertEquals(component, (decoded.decode("count".asRawEngineId()) as ComponentSnapshot.Kotlin<*>).component)
        assertThrows(IllegalArgumentException::class.java) {
            decodeComponentPayload(encoded, "core/item/name".asRawEngineId())
        }
    }

    @Test
    fun scriptComponentRoundTripsThroughCborPayload() {
        val id = EngineId("test/component").toScriptComponentId()
        val value = DictionaryVariant(mapOf(StringVariant("entries") to ListVariant(listOf(IntVariant(1), IntVariant(2)))))
        val snapshot = ComponentSnapshot.Script(id, value)
        val payload = snapshot.serializeToComponentPayload()
        val record = ComponentPersistentRecord(id.toString().asRawEngineId(), 2, payload, null)

        assertInstanceOf(ComponentPayload.Script.Cbor::class.java, payload)
        assertEquals(snapshot, record.decode())
    }

    @Test
    fun scriptComponentRoundTripsThroughWorldJson() {
        val id = EngineId("test/component").toScriptComponentId()
        val value = DictionaryVariant(mapOf(DictionaryVariant(mapOf(StringVariant("key") to IntVariant(1))) to StringVariant("value")))
        val snapshot = ComponentSnapshot.Script(id, value)
        val persistent = WorldPersistent(
            listOf(
                ComponentPersistentRecord(
                    id.toString().asRawEngineId(),
                    3,
                    snapshot.toJsonComponentPayload(),
                    null,
                )
            )
        )

        val decoded = decodeWorldPersistent(persistent.encode()).components.single()
        assertInstanceOf(ComponentPayload.Script.Inline::class.java, decoded.payload)
        assertEquals(snapshot, decoded.decode())
        assertEquals(3, decoded.version)
    }

    @OptIn(ExperimentalSerializationApi::class)
    @Test
    fun legacyCborPayloadIsConverted() {
        val id = EngineId("test/component").toScriptComponentId()
        val value = ListVariant(listOf(IntVariant(1), StringVariant("legacy")))
        val legacy = LegacyPersistentComponentDto.Script(id, value)
        val encoded = Cbor.encodeToByteArray<LegacyPersistentComponentDto>(legacy)

        val payload = decodeComponentPayload(encoded, id.toString().asRawEngineId())
        val record = ComponentPersistentRecord(id.toString().asRawEngineId(), 1, payload, null)

        assertInstanceOf(ComponentPayload.Script.Cbor::class.java, payload)
        assertEquals(ComponentSnapshot.Script(id, value), record.decode())
    }

    @Test
    fun legacyWorldJsonIsConverted() {
        val id = EngineId("test/component").toScriptComponentId()
        val value = ListVariant(listOf(IntVariant(1), StringVariant("legacy")))
        val encoded = Json.encodeToString(
            LegacyWorldPersistentFixture(
                listOf(LegacyPersistentComponentDto.Script(id, value))
            )
        )

        val record = decodeWorldPersistent(encoded).components.single()

        assertInstanceOf(ComponentPayload.Script.Inline::class.java, record.payload)
        assertEquals(ComponentSnapshot.Script(id, value), record.decode())
        assertEquals(0, record.version)
    }
}
