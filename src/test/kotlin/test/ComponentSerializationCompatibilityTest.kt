package org.lain.engine.test

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import org.junit.jupiter.api.io.TempDir
import org.lain.cyberia.ecs.Component
import org.lain.cyberia.ecs.componentTypeOf
import org.lain.engine.container.AssignedSlot
import org.lain.engine.container.SlotId
import org.lain.engine.data.ComponentPersistentRecord
import org.lain.engine.data.ComponentSnapshot
import org.lain.engine.data.ComponentsTable
import org.lain.engine.data.CustomPersistentId
import org.lain.engine.data.EntityDatabaseKind
import org.lain.engine.data.EntityPersistentRecord
import org.lain.engine.data.SavingComponentSnapshot
import org.lain.engine.data.Uuid
import org.lain.engine.data.VoxelPosId
import org.lain.engine.data.asRawEngineId
import org.lain.engine.data.connectDatabase
import org.lain.engine.data.decode
import org.lain.engine.data.disconnectDatabase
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
import org.lain.engine.item.ItemProgressionAnimations
import org.lain.engine.item.ItemSounds
import org.lain.engine.item.ItemTooltip
import org.lain.engine.item.Magazine
import org.lain.engine.item.Mass
import org.lain.engine.item.Writable
import org.lain.engine.item.toItemPrefabId
import org.lain.engine.player.Equippable
import org.lain.engine.player.interaction.ProgressionAnimationId
import org.lain.engine.script.EngineId
import org.lain.engine.data.BoolVariant
import org.lain.engine.data.VariantTag
import org.lain.engine.data.TaggedVariant
import org.lain.engine.data.IntVariant
import org.lain.engine.data.ListVariant
import org.lain.engine.data.Nil
import org.lain.engine.data.NumVariant
import org.lain.engine.data.StringVariant
import org.lain.engine.data.DictionaryVariant
import org.lain.engine.data.Variant
import org.lain.engine.script.toScriptComponentId
import org.lain.engine.util.DebugName
import org.lain.engine.util.ecs.ComponentTypeRegistry
import org.lain.engine.util.ecs.ComponentSerializerRegistry
import org.lain.engine.util.math.ImmutableEVec3
import org.lain.engine.world.ImmutableVoxelPos
import org.lain.engine.world.LightBehaviour
import org.lain.engine.world.LightSource
import org.lain.engine.world.Luminance
import org.lain.engine.world.VoxelDoor
import org.lain.engine.world.WorldId
import org.lain.engine.world.toSoundEventId
import java.nio.file.Files
import java.nio.file.Path

class ComponentSerializationCompatibilityTest : EngineTest() {
    @field:TempDir
    lateinit var tempDir: Path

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
        val directory = copyFrozenDatabase()
        val database = connectDatabase(directory.toString())
        try {
            assertEquals(expectedKeys(), database.storedComponents().keys)
            ComponentSerializationFixtures.entities.flatMap { fixture ->
                val entity = requireNotNull(database.loadEntity(fixture.id)) { "Missing entity ${fixture.id}" }
                val expected = fixture.components.associateBy { it.id }
                assertEquals(expected.keys, entity.components.mapTo(mutableSetOf()) { it.id.id }, fixture.id.id)
                entity.components.map { record ->
                    dynamicTest("${fixture.id}: ${record.id.id}") {
                        assertEquals(fixture.version, record.version)
                        assertNull(record.error)
                        assertEquals(expected.getValue(record.id.id), record.decode())
                    }
                }
            }
        } finally {
            disconnectDatabase(database)
        }
    }

    @TestFactory
    fun legacyKotlinDatabaseComponentsDeserialize(): List<DynamicTest> = runBlocking {
        val database = connectDatabase(copyFrozenDatabase("components-v1.db").toString())
        try {
            ComponentSerializationFixtures.entities.filter { fixture ->
                fixture.components.all { it is ComponentSnapshot.Kotlin<*> }
            }.flatMap { fixture ->
                val entity = requireNotNull(database.loadEntity(fixture.id))
                val expected = fixture.components.associateBy { it.id }
                assertEquals(expected.keys, entity.components.mapTo(mutableSetOf()) { it.id.id })
                entity.components.map { record ->
                    dynamicTest("v1 ${fixture.id}: ${record.id.id}") {
                        assertEquals(fixture.version, record.version)
                        assertNull(record.error)
                        assertEquals(expected.getValue(record.id.id), record.decode())
                    }
                }
            }
        } finally {
            disconnectDatabase(database)
        }
    }

    @TestFactory
    fun legacyScriptClassNamesRequireMigration(): List<DynamicTest> = runBlocking {
        val database = connectDatabase(copyFrozenDatabase("components-v1.db").toString())
        try {
            val fixture = ComponentSerializationFixtures.entities.single { entity ->
                entity.components.all { it is ComponentSnapshot.Script }
            }
            val entity = requireNotNull(database.loadEntity(fixture.id))
            assertEquals(fixture.components.mapTo(mutableSetOf()) { it.id }, entity.components.mapTo(mutableSetOf()) { it.id.id })
            entity.components.map { record ->
                dynamicTest("v1 ${fixture.id}: ${record.id.id}") {
                    assertEquals(fixture.version, record.version)
                    assertNull(record.error)
                    // Старые полные имена SNumber/SVec2 и других классов больше не входят в новую схему.
                    val failure = assertThrows(SerializationException::class.java) { record.decode() }
                    assertTrue(failure.message.orEmpty().contains("org.lain.engine.script.S"), failure.message)
                }
            }
        } finally {
            disconnectDatabase(database)
        }
    }

    @TestFactory
    fun legacyVariantShapesPreserveCompatibleValuesAndRejectChangedFormats(): List<DynamicTest> = runBlocking {
        val database = connectDatabase(copyFrozenDatabase("components-v2.db").toString())
        try {
            val fixture = ComponentSerializationFixtures.entities.single { entity ->
                entity.components.all { it is ComponentSnapshot.Script }
            }
            val entity = requireNotNull(database.loadEntity(fixture.id))
            val expected = fixture.components.associateBy { it.id }
            assertEquals(expected.keys, entity.components.mapTo(mutableSetOf()) { it.id.id })
            entity.components.map { record ->
                dynamicTest("v2 ${fixture.id}: ${record.id.id}") {
                    assertEquals(fixture.version, record.version)
                    assertNull(record.error)
                    val snapshot = expected.getValue(record.id.id) as ComponentSnapshot.Script
                    val changedField = when (snapshot.value) {
                        is TaggedVariant -> "typed"
                        is DictionaryVariant -> "entries"
                        else -> null
                    }
                    if (changedField == null) {
                        assertEquals(snapshot, record.decode())
                    } else {
                        val failure = assertThrows(SerializationException::class.java) { record.decode() }
                        assertTrue(failure.message.orEmpty().contains(changedField), failure.message)
                    }
                }
            }
        } finally {
            disconnectDatabase(database)
        }
    }

    @TestFactory
    fun savedComponentsKeepTheFrozenFormat(): List<DynamicTest> = runBlocking {
        val frozenDatabase = connectDatabase(copyFrozenDatabase().toString())
        val frozen = try {
            frozenDatabase.storedComponents()
        } finally {
            disconnectDatabase(frozenDatabase)
        }

        val database = connectDatabase(Files.createDirectory(tempDir.resolve("written")).toString())
        val saved = try {
            ComponentSerializationFixtures.entities.forEach { fixture ->
                database.saveEntity(EntityDatabaseKind.PLAYER, fixture.record())
            }
            database.storedComponents()
        } finally {
            disconnectDatabase(database)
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

    private fun copyFrozenDatabase(resource: String = "components-v3.db"): Path {
        val directory = Files.createDirectory(tempDir.resolve("frozen"))
        // v1 хранит имена S-классов, v2 — typed и values, v3 — tagged и entries модели Variant.
        // Эталоны не обновляются при запуске тестов; все записи выполняются в @TempDir.
        requireNotNull(javaClass.getResourceAsStream("/persistence/$resource")).use { input ->
            Files.copy(input, directory.resolve("engine.db"))
        }
        return directory
    }

    private fun expectedKeys() = ComponentSerializationFixtures.entities.flatMap { fixture ->
        fixture.components.map { fixture.id.toString() to it.id }
    }.toSet()

    private fun Database.storedComponents(): Map<Pair<String, String>, StoredComponent> = transaction(this) {
        ComponentsTable.selectAll().associate { row ->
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
        val id: CustomPersistentId,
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
        CustomPersistentId("serialization/$name"), components.map { ComponentSnapshot.Kotlin(it) },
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
            Item(Uuid.from("12345678-1234-5678-9abc-123456789abc"), EngineId("fixture/rifle").toItemPrefabId()),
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
            ItemProgressionAnimations(mapOf("reload" to ProgressionAnimationId(EngineId("fixture/reload")))),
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
            Item(CustomPersistentId("fixture/custom-item"), EngineId("fixture/book").toItemPrefabId()),
            ItemSounds(emptyMap()),
            ItemAssets(emptyMap()),
            ItemProgressionAnimations(emptyMap()),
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
                VoxelPosId(WorldId("fixture/world"), ImmutableVoxelPos(-17, 64, 33)),
                EngineId("fixture/voxel-item").toItemPrefabId(),
            ),
            GunFireState(mode = FireMode.SINGLE),
        ),
        Entity(
            CustomPersistentId("serialization/script-values"),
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
