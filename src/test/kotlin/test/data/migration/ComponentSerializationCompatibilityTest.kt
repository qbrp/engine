package org.lain.engine.test.data.migration

import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import org.lain.cyberia.ecs.Component
import org.lain.cyberia.ecs.componentTypeOf
import org.lain.engine.container.AssignedSlot
import org.lain.engine.container.SlotId
import org.lain.engine.data.BoolVariant
import org.lain.engine.data.ComponentPersistentRecord
import org.lain.engine.data.ComponentSnapshot
import org.lain.engine.data.ComponentsTable
import org.lain.engine.data.DictionaryVariant
import org.lain.engine.data.EntityDatabaseKind
import org.lain.engine.data.EntityPersistentRecord
import org.lain.engine.data.IntVariant
import org.lain.engine.data.ListVariant
import org.lain.engine.data.Nil
import org.lain.engine.data.NumVariant
import org.lain.engine.data.PersistentId
import org.lain.engine.data.SavingComponentSnapshot
import org.lain.engine.data.StringVariant
import org.lain.engine.data.TaggedVariant
import org.lain.engine.data.Variant
import org.lain.engine.data.VariantTag
import org.lain.engine.data.asRawEngineId
import org.lain.engine.test.support.connectTestDatabase
import org.lain.engine.data.decode
import org.lain.engine.test.support.disconnectTestDatabase
import org.lain.engine.data.loadEntity
import org.lain.engine.data.saveEntity
import org.lain.engine.data.serializeToComponentPayload
import org.lain.engine.data.snapshot
import org.lain.engine.item.Barrel
import org.lain.engine.item.Count
import org.lain.engine.item.FireMode
import org.lain.engine.item.Gun
import org.lain.engine.item.GunDisplay
import org.lain.engine.item.GunFireState
import org.lain.engine.item.GunMagazines
import org.lain.engine.item.Item
import org.lain.engine.item.ItemAssets
import org.lain.engine.item.ItemName
import org.lain.engine.item.ItemSounds
import org.lain.engine.item.ItemTooltip
import org.lain.engine.item.Magazine
import org.lain.engine.item.Mass
import org.lain.engine.item.Writable
import org.lain.engine.item.toItemPrefabId
import org.lain.engine.player.Equippable
import org.lain.engine.script.EngineId
import org.lain.engine.script.toScriptComponentId
import org.lain.engine.test.support.EngineTest
import org.lain.engine.util.DebugName
import org.lain.engine.util.ecs.ComponentSerializerRegistry
import org.lain.engine.util.ecs.ComponentTypeRegistry
import org.lain.engine.util.math.ImmutableEVec3
import org.lain.engine.world.ImmutableVoxelPos
import org.lain.engine.world.LightBehaviour
import org.lain.engine.world.LightSource
import org.lain.engine.world.Luminance
import org.lain.engine.world.VoxelDoor
import org.lain.engine.world.WorldId
import org.lain.engine.world.toSoundEventId

class ComponentSerializationCompatibilityTest : EngineTest() {
    // Удалённые компоненты остаются в замороженных БД; эталоны действующих компонентов не меняем.
    private val removedComponentIds = setOf("core/item/progression_animations")

    @Test
    fun fixturesCoverEverySavableCommonKotlinComponent() {
        val registered = ComponentTypeRegistry.listEntries()
            .filter { (className, entry) ->
                entry.meta.savable && entry.type.id.startsWith("core/") &&
                    !className.startsWith("org.lain.engine.client.")
            }
            .mapTo(mutableSetOf()) { it.value.type.id }
        val covered = ComponentSerializationFixtures.entities.flatMap { it.components }
            .filterIsInstance<ComponentSnapshot.Kotlin<*>>()
            .mapTo(mutableSetOf()) { it.id }

        // У ContainedIn сейчас нет сериализатора; фиксируем исключение, чтобы новые типы не пропускались молча.
        val withoutSerializer = setOf("core/item/contained_in")
        withoutSerializer.forEach { assertNull(ComponentSerializerRegistry.get(it)?.serializer, it) }
        assertEquals(registered, covered + withoutSerializer, "Add a frozen fixture for each new savable component")
    }

    @TestFactory
    fun frozenDatabaseComponentsDeserialize(): List<DynamicTest> = runBlocking {
        val database = connectTestDatabase("components-v4.db")
        try {
            assertEquals(expectedKeys(), database.storedComponents().keys)
            ComponentSerializationFixtures.entities.flatMap { fixture ->
                val entity = requireNotNull(database.loadEntity(fixture.id)) { "Missing entity ${fixture.id}" }
                val expected = fixture.components.associateBy { it.id }
                val components = entity.components.filterNot { it.id.id in removedComponentIds }
                assertEquals(expected.keys, components.mapTo(mutableSetOf()) { it.id.id }, fixture.id.value)
                components.map { record ->
                    dynamicTest("${fixture.id}: ${record.id.id}") {
                        assertEquals(fixture.version, record.version)
                        assertNull(record.error)
                        assertEquals(expected.getValue(record.id.id), record.decode())
                    }
                }
            }
        } finally {
            disconnectTestDatabase(database)
        }
    }

    @TestFactory
    fun legacyKotlinDatabaseComponentsDeserialize(): List<DynamicTest> = runBlocking {
        listOf("components-v1.db", "components-v2.db", "components-v3.db").flatMap { resource ->
            val database = connectTestDatabase(resource)
            try {
                ComponentSerializationFixtures.entities.filter { fixture ->
                    fixture.components.all { it is ComponentSnapshot.Kotlin<*> }
                }.flatMap { fixture ->
                    val entity = requireNotNull(database.loadEntity(fixture.id))
                    val expected = fixture.components.associateBy { it.id }
                    val components = entity.components.filterNot { it.id.id in removedComponentIds }
                    assertEquals(expected.keys, components.mapTo(mutableSetOf()) { it.id.id })
                    components.map { record ->
                        dynamicTest("$resource ${fixture.id}: ${record.id.id}") {
                            assertEquals(fixture.version, record.version)
                            assertNull(record.error)
                            assertEquals(expected.getValue(record.id.id), record.decode())
                        }
                    }
                }
            } finally {
                disconnectTestDatabase(database)
            }
        }
    }

    @TestFactory
    fun legacyScriptDatabaseComponentsMigrateToCurrentVariants(): List<DynamicTest> = runBlocking {
        val fixture = ComponentSerializationFixtures.entities.single { entity ->
            entity.components.all { it is ComponentSnapshot.Script }
        }
        val expected = fixture.components.associateBy { it.id }

        listOf("components-v1.db", "components-v2.db", "components-v3.db").flatMap { resource ->
            val database = connectTestDatabase(resource)
            try {
                val entity = requireNotNull(database.loadEntity(fixture.id))
                assertEquals(expected.keys, entity.components.mapTo(mutableSetOf()) { it.id.id })
                entity.components.map { record ->
                    dynamicTest("$resource ${fixture.id}: ${record.id.id}") {
                        assertEquals(fixture.version, record.version)
                        assertNull(record.error)
                        assertEquals(expected.getValue(record.id.id), record.decode())
                    }
                }
            } finally {
                disconnectTestDatabase(database)
            }
        }
    }

    @TestFactory
    fun savedComponentsKeepTheFrozenFormat(): List<DynamicTest> = runBlocking {
        val frozenDatabase = connectTestDatabase("components-v4.db")
        val frozen = try {
            frozenDatabase.storedComponents()
        } finally {
            disconnectTestDatabase(frozenDatabase)
        }

        val database = connectTestDatabase()
        val saved = try {
            ComponentSerializationFixtures.entities.forEach { fixture ->
                database.saveEntity(EntityDatabaseKind.PLAYER, fixture.record())
            }
            database.storedComponents()
        } finally {
            disconnectTestDatabase(database)
        }

        assertEquals(expectedKeys(), frozen.keys)
        assertEquals(frozen.keys, saved.keys)
        frozen.map { (key, expected) ->
            dynamicTest("${key.first}: ${key.second}") {
                val actual = saved.getValue(key)
                assertEquals(expected.version, actual.version)
                assertEquals(expected.error, actual.error)
                // Сравниваем сохранённый CBOR, включая оболочку payload, а не результат того же декодера.
                assertArrayEquals(expected.bytes, actual.bytes, "Stored component format changed: $key")
            }
        }
    }

    private fun expectedKeys() = ComponentSerializationFixtures.entities.flatMap { fixture ->
        fixture.components.map { fixture.id.toString() to it.id }
    }.toSet()

    private fun Database.storedComponents(): Map<Pair<String, String>, StoredComponent> = transaction(this) {
        ComponentsTable.selectAll().filterNot { it[ComponentsTable.id] in removedComponentIds }.associate { row ->
            (row[ComponentsTable.entity] to row[ComponentsTable.id]) to StoredComponent(
                row[ComponentsTable.version], row[ComponentsTable.component].bytes, row[ComponentsTable.error],
            )
        }
    }

    private data class StoredComponent(val version: Int, val bytes: ByteArray, val error: String?)
}

// Ожидаемые значения задаются независимо от байтов БД, включая непустые поля с default-значениями.
private object ComponentSerializationFixtures {
    data class Entity(
        val id: PersistentId,
        val components: List<ComponentSnapshot>,
        val version: Int = 0,
    ) {
        fun record() = EntityPersistentRecord(
            id, null,
            components.map { snapshot ->
                when (snapshot) {
                    is ComponentSnapshot.Kotlin<*> -> SavingComponentSnapshot(
                        snapshot.component.snapshot(), componentTypeOf(snapshot.component),
                    ).serializeToRecord()
                    is ComponentSnapshot.Script -> ComponentPersistentRecord(
                        snapshot.id.asRawEngineId(), version, snapshot.serializeToComponentPayload(), null,
                    )
                }
            },
            emptyList(),
        )
    }

    private fun kotlinEntity(name: String, vararg components: Component) = Entity(
        PersistentId("serialization/$name"), components.map { ComponentSnapshot.Kotlin(it) },
    )

    private val ammunition = EngineId("fixture/ammunition").toItemPrefabId()
    private val magazine = EngineId("fixture/magazine").toItemPrefabId()

    val entities = listOf(
        kotlinEntity(
            "populated",
            DebugName("Тестовая сущность"),
            LightSource(LightBehaviour.Cone(radius = 3.5f, distance = 17.25f)),
            Luminance(13),
            VoxelDoor(true),
            Equippable(),
            Item(PersistentId("12345678-1234-5678-9abc-123456789abc"), EngineId("fixture/rifle").toItemPrefabId()),
            AssignedSlot(SlotId("left_pocket")),
            ItemName("Тестовый предмет"),
            ItemTooltip("<gold>Описание\nВторая строка"),
            ItemSounds(linkedMapOf(
                "gunfire" to EngineId("fixture/gunfire").toSoundEventId(),
                "click" to EngineId("fixture/click").toSoundEventId(),
            )),
            Count(7, 64),
            Mass(2.75f),
            Writable(5, listOf("Первая страница", "\"Цитата\"\nВторая строка"), "fixture/paper"),
            ItemAssets(linkedMapOf("default" to EngineId("fixture/rifle"), "alternate" to EngineId("fixture/alternate"))),
            Gun(ImmutableEVec3(0.25f, -1.5f, 2.75f), 4, listOf(FireMode.AUTO, FireMode.SINGLE, FireMode.SAFETY)),
            GunDisplay("Патроны: {bullets}", "Магазин: {capacity}", selectorStatus = false),
            GunFireState(6, FireMode.AUTO, clicked = true, triggerPressed = true, triggerSoundPlayed = true, fired = true),
            GunMagazines(magazine, Magazine(30, 17, ammunition)),
            Barrel(1, 2, ammunition),
            Magazine(20, 9, ammunition),
        ),
        kotlinEntity(
            "defaults",
            LightSource(LightBehaviour.Cone()),
            Luminance(0),
            VoxelDoor(false),
            Item(PersistentId("fixture/custom-item"), EngineId("fixture/book").toItemPrefabId()),
            ItemSounds(emptyMap()),
            ItemAssets(emptyMap()),
            Writable(1, emptyList()),
            Gun(),
            GunDisplay(),
            GunFireState(),
            GunMagazines(magazine),
            Barrel(0, 1, null),
        ),
        kotlinEntity(
            "sphere",
            LightSource(LightBehaviour.Sphere(11)),
            Item(
                PersistentId("fixture/world:-17, 64, 33"),
                EngineId("fixture/voxel-item").toItemPrefabId(),
            ),
            GunFireState(mode = FireMode.SINGLE),
        ),
        Entity(
            PersistentId("serialization/script-values"),
            listOf<Variant>(
                NumVariant(-12.75), IntVariant(-42), StringVariant("Привет, мир!\n\"Текст\""), BoolVariant(true),
                TaggedVariant(VariantTag("instant"), StringVariant("2026-01-02T03:04:05.123456789Z")),
                TaggedVariant(VariantTag("id"), DictionaryVariant(linkedMapOf(
                    StringVariant("namespace") to StringVariant("fixture"),
                    StringVariant("local") to StringVariant("identifier"),
                ))),
                TaggedVariant(VariantTag("vec3"), DictionaryVariant(linkedMapOf(
                    StringVariant("x") to NumVariant(-3.25), StringVariant("y") to NumVariant(0.5),
                    StringVariant("z") to NumVariant(17.0),
                ))),
                TaggedVariant(VariantTag("vec2"), DictionaryVariant(linkedMapOf(
                    StringVariant("x") to NumVariant(1.25), StringVariant("y") to NumVariant(-2.5),
                ))), Nil,
                ListVariant(listOf(IntVariant(1), Nil, BoolVariant(false), ListVariant(emptyList()))),
                DictionaryVariant(linkedMapOf(
                    StringVariant("nested") to DictionaryVariant(mapOf(StringVariant("value") to IntVariant(9))),
                    IntVariant(3) to ListVariant(listOf(StringVariant("value"), Nil)),
                    DictionaryVariant(mapOf(StringVariant("key") to BoolVariant(true))) to StringVariant("complex key"),
                )),
            ).mapIndexed { index, value ->
                ComponentSnapshot.Script(EngineId("fixture/value_$index").toScriptComponentId(), value)
            },
            version = 3,
        ),
    )
}
