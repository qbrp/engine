@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package org.lain.engine.test.data.serialization

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.lain.engine.data.ChunkPersistent
import org.lain.engine.data.PersistentId
import org.lain.engine.data.decodeWithPersistentIds
import org.lain.engine.world.ImmutableVoxelPos

class PersistentIdSerializationTest {
    private val cases = listOf(
        "custom" to "legacy/custom",
        "uuid" to "12345678-1234-5678-9abc-123456789abc",
        "voxel" to "legacy/world:-17, 64, 33",
    )

    @Test
    fun idsAreWrittenAsStringsInEveryFormat() {
        for ((_, value) in cases) {
            val id = PersistentId(value)
            assertEquals(Json.encodeToString(String.serializer(), value), Json.encodeToString(PersistentId.serializer(), id))
            assertArrayEquals(
                Cbor.encodeToByteArray(String.serializer(), value),
                Cbor.encodeToByteArray(PersistentId.serializer(), id),
            )
            assertArrayEquals(
                ProtoBuf.encodeToByteArray(TextRecord.serializer(), TextRecord(value)),
                ProtoBuf.encodeToByteArray(IdRecord.serializer(), IdRecord(id)),
            )
        }
    }

    @Test
    fun newStringsRoundTripInEveryFormat() {
        for ((_, value) in cases) {
            val expected = IdRecord(PersistentId(value))
            for (format in listOf(Cbor, ProtoBuf)) {
                val encoded = format.encodeToByteArray(IdRecord.serializer(), expected)
                assertEquals(expected, format.decodeFromByteArray(IdRecord.serializer(), encoded))
            }
            val json = Json.encodeToString(IdRecord.serializer(), expected)
            assertEquals(expected, Json.decodeFromString(IdRecord.serializer(), json))
        }
    }

    @Test
    fun legacyJsonIdsPreserveTheirDatabaseKeys() {
        for ((label, value) in cases) {
            val json = fixture("persistent-id-$label-v1.json").toString(Charsets.UTF_8)

            val id = Json.decodeFromString(PersistentId.serializer(), json)

            assertEquals(PersistentId(value), id)
            assertEquals(value, id.toString())
            assertEquals(JsonPrimitive(value), Json.parseToJsonElement(Json.encodeToString(PersistentId.serializer(), id)))
        }
    }

    @Test
    fun legacyCborIdsPreserveTheirDatabaseKeysAndAreRewrittenAsStrings() {
        for ((label, value) in cases) {
            val id = Cbor.decodeWithPersistentIds(PersistentId.serializer(), fixture("persistent-id-$label-v1.cbor"))

            assertEquals(PersistentId(value), id)
            assertArrayEquals(
                Cbor.encodeToByteArray(String.serializer(), value),
                Cbor.encodeToByteArray(PersistentId.serializer(), id),
            )
        }
    }

    @Test
    fun jsonCollectionsAcceptBothLegacyAndStringIds() {
        val legacy = cases.map { (label, _) ->
            Json.parseToJsonElement(fixture("persistent-id-$label-v1.json").toString(Charsets.UTF_8))
        }
        val input = JsonArray(legacy + JsonPrimitive("current"))
        val expected = cases.map { PersistentId(it.second) } + PersistentId("current")

        assertEquals(expected, Json.decodeFromJsonElement(ListSerializer(PersistentId.serializer()), input))
    }

    @Test
    fun equipmentMapsAcceptLegacyAndCurrentIds() {
        val input = buildJsonObject {
            put("head", Json.parseToJsonElement(fixture("persistent-id-uuid-v1.json").toString(Charsets.UTF_8)))
            put("body", "current/body")
        }

        assertEquals(
            mapOf("head" to PersistentId(cases[1].second), "body" to PersistentId("current/body")),
            Json.decodeFromJsonElement(MapSerializer(String.serializer(), PersistentId.serializer()), input),
        )
    }

    @Test
    fun legacyChunkRetainsItsVoxelReference() {
        val chunk = Cbor.decodeWithPersistentIds(ChunkPersistent.serializer(), fixture("chunk-persistent-id-v1.cbor"))

        assertEquals(
            mapOf(ImmutableVoxelPos(-17, 64, 33) to PersistentId("legacy/world:-17, 64, 33")),
            chunk.voxels,
        )
        val bytes = Cbor.encodeToByteArray(ChunkPersistent.serializer(), chunk)
        assertEquals(chunk, Cbor.decodeFromByteArray(ChunkPersistent.serializer(), bytes))
        assertFalse(bytes.toString(Charsets.ISO_8859_1).contains("VoxelPosId"))
    }

    @Test
    fun differentLegacyRepresentationsOfTheSameKeyAreEqual() {
        val uuid = cases[1].second
        val custom = """{"type":"org.lain.engine.data.CustomPersistentId","id":"$uuid"}"""
        val fromUuid = Json.decodeFromString(PersistentId.serializer(), fixture("persistent-id-uuid-v1.json").toString(Charsets.UTF_8))

        assertEquals(fromUuid, Json.decodeFromString(PersistentId.serializer(), custom))
        assertEquals(fromUuid, PersistentId(uuid))
    }

    @Test
    fun unknownLegacyTypesAreRejected() {
        val json = """{"type":"unknown","id":"legacy/custom"}"""

        assertThrows(SerializationException::class.java) { Json.decodeFromString(PersistentId.serializer(), json) }
    }

    @Test
    fun corruptCborIsNotAcceptedAsAnId() {
        assertThrows(SerializationException::class.java) {
            Cbor.decodeWithPersistentIds(PersistentId.serializer(), byteArrayOf(0x9f.toByte()))
        }
    }

    @Test
    fun generatedIdsAreIndependentOfTheirRepresentation() {
        val first = PersistentId.random()
        val second = PersistentId.random()

        assertNotEquals(first, second)
        assertEquals(first.value, java.util.UUID.fromString(first.value).toString())
    }

    private fun fixture(name: String): ByteArray = requireNotNull(javaClass.getResourceAsStream("/persistence/$name"))
        .use { it.readBytes() }

    @Serializable
    private data class IdRecord(val id: PersistentId)

    @Serializable
    private data class TextRecord(val id: String)
}
