@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package org.lain.engine.test.data.serialization

import java.time.Instant
import kotlin.reflect.typeOf
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import org.lain.cyberia.ecs.EntityId
import org.lain.engine.data.AbstractVariantEncoder
import org.lain.engine.data.BoolVariant
import org.lain.engine.data.CommonVariantFormat
import org.lain.engine.data.DictionaryVariant
import org.lain.engine.data.IdVariant
import org.lain.engine.data.IntVariant
import org.lain.engine.data.ListVariant
import org.lain.engine.data.Nil
import org.lain.engine.data.NumVariant
import org.lain.engine.data.ObjectRef
import org.lain.engine.data.StringVariant
import org.lain.engine.data.TaggedVariant
import org.lain.engine.data.Variant
import org.lain.engine.data.VariantRootDecoder
import org.lain.engine.data.VariantTag
import org.lain.engine.data.VariantTagSerializerRegistry
import org.lain.engine.data.decode
import org.lain.engine.data.encodeToTaggedVariant
import org.lain.engine.data.encodeToVariant
import org.lain.engine.data.persistentId
import org.lain.engine.player.PlayerInventory
import org.lain.engine.script.ComponentInspectionResult
import org.lain.engine.script.ComponentInspectionSnapshot
import org.lain.engine.script.EngineId
import org.lain.engine.script.EntityInspectionSnapshotDto
import org.lain.engine.test.support.EngineTest
import org.lain.engine.test.support.TestComponentWorld
import org.lain.engine.transport.packet.EntityDebugDataPacket
import org.lain.engine.util.Color
import org.lain.engine.util.math.ImmutableVec2
import org.lain.engine.util.property.PropertyCompound
import org.lain.engine.util.property.PropertyLocation
import org.lain.engine.util.property.PropertyTreeBuilder
import org.lain.engine.util.property.PropertyValue
import org.lain.engine.util.property.jvmProperty
import org.lain.engine.util.text.Fragment
import org.lain.engine.util.text.Literal
import org.lain.engine.util.text.TextNode
import org.lain.engine.util.text.TextStyle

class VariantEncodingTest : EngineTest() {
    @TestFactory
    fun primitiveSerializersPreserveValuesAndRepresentations(): List<DynamicTest> = listOf(
        codecTests("byte", Byte.serializer(), (-8).toByte(), IntVariant(-8)),
        codecTests("short", Short.serializer(), (-1200).toShort(), IntVariant(-1200)),
        codecTests("minimum int", Int.serializer(), Int.MIN_VALUE, IntVariant(Int.MIN_VALUE)),
        codecTests("maximum int", Int.serializer(), Int.MAX_VALUE, IntVariant(Int.MAX_VALUE)),
        codecTests("long", Long.serializer(), 5_000_000_000L, IntVariant(5_000_000_000L)),
        codecTests("float", Float.serializer(), 1.2f, NumVariant(1.2f.toDouble())),
        codecTests("double", Double.serializer(), -12.75, NumVariant(-12.75)),
        codecTests("negative zero", Double.serializer(), -0.0, NumVariant(-0.0)),
        codecTests("boolean", Boolean.serializer(), false, BoolVariant(false)),
        codecTests("char", Char.serializer(), 'Ж', StringVariant("Ж")),
        codecTests("string", String.serializer(), "Текст\n\"quoted\"", StringVariant("Текст\n\"quoted\"")),
        codecTests("nullable null", String.serializer().nullable, null, Nil),
        codecTests("nullable value", String.serializer().nullable, "present", StringVariant("present")),
    ).flatten()

    @TestFactory
    fun collectionsPreserveOrderKeysAndNulls(): List<DynamicTest> {
        val firstEntity = EntityId(42, 7)
        val secondEntity = EntityId(43, 3)
        return listOf(
            codecTests("empty list", ListSerializer(Int.serializer()), emptyList(), ListVariant(emptyList())),
            codecTests(
                "ordered list", ListSerializer(Int.serializer()), listOf(10, 20, 30),
                ListVariant(listOf(IntVariant(10), IntVariant(20), IntVariant(30))),
            ),
            codecTests(
                "nullable list elements", ListSerializer(Int.serializer().nullable), listOf(null, 7, null),
                ListVariant(listOf(Nil, IntVariant(7), Nil)),
            ),
            codecTests(
                "empty map", MapSerializer(String.serializer(), Int.serializer()), emptyMap(),
                DictionaryVariant(emptyMap()),
            ),
            codecTests(
                "integer map keys", MapSerializer(Int.serializer(), String.serializer()),
                linkedMapOf(3 to "first", -2 to "second"),
                DictionaryVariant(mapOf(IntVariant(3) to StringVariant("first"), IntVariant(-2) to StringVariant("second"))),
            ),
            codecTests(
                "nullable map keys and values", MapSerializer(String.serializer().nullable, Int.serializer().nullable),
                linkedMapOf(null to 1, "empty" to null, "last" to 3),
                DictionaryVariant(mapOf(Nil to IntVariant(1), StringVariant("empty") to Nil, StringVariant("last") to IntVariant(3))),
            ),
            codecTests(
                "tagged map keys", MapSerializer(EntityId.serializer(), String.serializer()),
                linkedMapOf(firstEntity to "first", secondEntity to "second"),
                DictionaryVariant(mapOf(
                    firstEntity.encodeToTaggedVariant() to StringVariant("first"),
                    secondEntity.encodeToTaggedVariant() to StringVariant("second"),
                )),
            ),
            codecTests(
                "nested map and lists", MapSerializer(String.serializer(), ListSerializer(Int.serializer().nullable)),
                linkedMapOf("values" to listOf(1, null, 2), "empty" to emptyList()),
                DictionaryVariant(mapOf(
                    StringVariant("values") to ListVariant(listOf(IntVariant(1), Nil, IntVariant(2))),
                    StringVariant("empty") to ListVariant(emptyList()),
                )),
            ),
        ).flatten()
    }

    @TestFactory
    fun registeredSerializersPreserveTagsAndPayloads(): List<DynamicTest> {
        val record = SampleRecord("example", -3, true, null)
        val recordVariant = TaggedVariant(RECORD_TAG, DictionaryVariant(linkedMapOf(
            StringVariant("enabled") to BoolVariant(true),
            StringVariant("note") to Nil,
            StringVariant("label") to StringVariant("example"),
            StringVariant("count") to IntVariant(-3),
        )))
        val instant = Instant.parse("2026-01-02T03:04:05.123456789Z")
        val color = Color(12, 34, 56, 78)
        return listOf(
            registeredCodecTests("record with serialized field names", record, recordVariant),
            registeredCodecTests(
                "nested records", RecordEnvelope(record, null),
                TaggedVariant(ENVELOPE_TAG, DictionaryVariant(mapOf(
                    StringVariant("child") to recordVariant,
                    StringVariant("previous") to Nil,
                ))),
            ),
            registeredCodecTests(
                "float vector", ImmutableVec2(1.2f, -2.5f),
                TaggedVariant(VariantTag("vec2"), DictionaryVariant(mapOf(
                    StringVariant("x") to NumVariant(1.2f.toDouble()),
                    StringVariant("y") to NumVariant(-2.5),
                ))),
            ),
            registeredCodecTests("instant", instant, TaggedVariant(VariantTag("instant"), StringVariant(instant.toString()))),
            registeredCodecTests("color", color, TaggedVariant(VariantTag("color"), IntVariant(color.rgb))),
        ).flatten()
    }

    @Test
    fun literalAliasUsesBaseTagAndSerializer() {
        val literal = Literal("Текст")
        val variant = literal.encodeToTaggedVariant()

        assertEquals(VariantTag("text_node"), variant.id)
        assertEquals(literal.encodeToTaggedVariant(TextNode::class), variant)
        assertEquals(variant, literal.encodeToVariant())
        assertEquals(literal, variant.decode())
    }

    @Test
    fun fragmentAliasUsesBaseTagAndSerializerForNestedNodes() {
        val fragment = Fragment(
            style = TextStyle(bold = false),
            kind = "test",
            children = listOf(Literal("Текст"), Fragment(children = listOf(Literal("Вложенный текст")))),
        )
        val variant = fragment.encodeToTaggedVariant()

        assertEquals(VariantTag("text_node"), variant.id)
        assertEquals(fragment.encodeToTaggedVariant(TextNode::class), variant)
        assertEquals(variant, fragment.encodeToVariant())
        assertEquals(fragment, variant.decode())
    }

    @Test
    fun idVariantDecodesToEngineId() {
        assertEquals(EngineId("test/nested/identifier"), IdVariant("test/nested/identifier").decode())
    }

    @Test
    fun entityIdDecodesFromItsTagIndexAndGeneration() {
        val variant = TaggedVariant(VariantTag("entity_id"), DictionaryVariant(mapOf(
            StringVariant("index") to IntVariant(42),
            StringVariant("generation") to IntVariant(7),
        )))

        assertEquals(EntityId(42, 7), variant.decode())
    }

    @Test
    fun absentOptionalFieldsUseConstructorDefaults() {
        val variant = TaggedVariant(DEFAULTS_TAG, DictionaryVariant(mapOf(StringVariant("label") to StringVariant("saved"))))

        assertEquals(RecordWithDefaults("saved", 7, "default"), variant.decode())
    }

    @Test
    fun explicitNilOverridesNullableFieldDefault() {
        val variant = TaggedVariant(DEFAULTS_TAG, DictionaryVariant(mapOf(
            StringVariant("label") to StringVariant("saved"),
            StringVariant("note") to Nil,
        )))

        assertEquals(RecordWithDefaults("saved", 7, null), variant.decode())
    }

    @Test
    fun unknownTagCannotBeDecoded() {
        val variant = TaggedVariant(VariantTag("test/variant_encoding/unknown"), DictionaryVariant(emptyMap()))

        val failure = assertThrows(IllegalStateException::class.java) { variant.decode() }
        assertTrue(failure.message.orEmpty().contains(variant.id.value))
    }

    @Test
    fun recordDecoderRejectsMismatchedTag() {
        val variant = TaggedVariant(VariantTag("entity_id"), DictionaryVariant(mapOf(
            StringVariant("label") to StringVariant("example"),
            StringVariant("count") to IntVariant(1),
            StringVariant("enabled") to BoolVariant(false),
            StringVariant("note") to Nil,
        )))

        assertThrows(IllegalArgumentException::class.java) { decode(SampleRecord.serializer(), variant) }
    }

    @Test
    fun recordDecoderRejectsUntaggedDictionary() {
        assertThrows(IllegalStateException::class.java) {
            decode(SampleRecord.serializer(), DictionaryVariant(emptyMap()))
        }
    }

    @Test
    fun recordDecoderRejectsNonDictionaryPayload() {
        assertThrows(IllegalStateException::class.java) {
            TaggedVariant(RECORD_TAG, ListVariant(emptyList())).decode()
        }
    }

    @Test
    fun recordDecoderRejectsMissingRequiredFields() {
        assertThrows(SerializationException::class.java) {
            TaggedVariant(RECORD_TAG, DictionaryVariant(emptyMap())).decode()
        }
    }

    @Test
    fun unregisteredRecordCannotBeEncoded() {
        assertThrows(IllegalStateException::class.java) { UnregisteredRecord(1).encodeToTaggedVariant() }
    }

    @Test
    fun unregisteredRuntimeObjectPreservesItsReference() {
        val source = UnregisteredRecord(1)

        val variant = assertInstanceOf(ObjectRef::class.java, source.encodeToVariant())

        assertSame(source, variant.value)
    }

    @Test
    fun registeredRuntimeObjectKeepsItsTaggedSnapshot() {
        val instant = Instant.parse("2026-01-02T03:04:05.123456789Z")

        assertEquals(
            TaggedVariant(VariantTag("instant"), StringVariant(instant.toString())),
            instant.encodeToVariant(),
        )
    }

    @Test
    fun registeredSerializerFailureDoesNotFallBackToObjectReference() {
        val source = RecordWithUnregisteredChild(UnregisteredRecord(1))

        assertThrows(IllegalStateException::class.java) { source.encodeToVariant() }
    }

    @Test
    fun nestedRuntimeObjectReferenceCannotBeSerialized() {
        val variant = DictionaryVariant(mapOf(StringVariant("runtime") to ListVariant(listOf(ObjectRef(Any())))))

        assertThrows(SerializationException::class.java) {
            Cbor.encodeToByteArray(Variant.serializer(), variant)
        }
    }

    @TestFactory
    fun variantGraphSurvivesBinaryFormats(): List<DynamicTest> {
        val variant = DictionaryVariant(mapOf(
            IdVariant("test/item") to ListVariant(listOf(IntVariant(7), NumVariant(-1.25), BoolVariant(true), Nil)),
            ListVariant(listOf(StringVariant("complex key"), IntVariant(1))) to TaggedVariant(
                VariantTag("test/unknown_payload"), DictionaryVariant(mapOf(StringVariant("value") to Nil)),
            ),
        ))
        return listOf("CBOR" to Cbor, "Protobuf" to ProtoBuf).map { (name, format) ->
            dynamicTest(name) {
                val bytes = format.encodeToByteArray(Variant.serializer(), variant)
                assertEquals(variant, format.decodeFromByteArray(Variant.serializer(), bytes))
            }
        }
    }

    @Test
    fun entityIdSnapshotPreservesItsTagIndexAndGeneration() {
        assertEquals(
            TaggedVariant(
                VariantTag("entity_id"),
                DictionaryVariant(
                    mapOf(StringVariant("index") to IntVariant(42), StringVariant("generation") to IntVariant(7)),
                ),
            ),
            EntityId(42, 7).encodeToTaggedVariant(),
        )
    }

    @Test
    fun inventoryInspectionPreservesEntityReferencesInTheDebugPacket() {
        val item = EntityId(42, 7)
        val mainHand = EntityId(43, 3)
        val offHand = EntityId(44, 5)
        val inventory = PlayerInventory(mutableSetOf(item), mainHand, offHand, mainHandItem = item)
        val builder = PropertyTreeBuilder(TestComponentWorld())
        val root = with(builder) { inventory.jvmProperty(typeOf<PlayerInventory>(), PropertyLocation()) }
        val record = builder.compounds.getValue((root.value as PropertyValue.Reference).objectId) as PropertyCompound.Record
        val items = builder.compounds.getValue(
            (record.fields.getValue("items").value as PropertyValue.Reference).objectId,
        ) as PropertyCompound.Collection

        assertEquals(PropertyValue.Tagged(item.encodeToTaggedVariant()), items.values.single().value)
        assertEquals(PropertyValue.Tagged(item.encodeToTaggedVariant()), record.fields.getValue("mainHandItem").value)
        assertEquals(PropertyValue.Tagged(mainHand.encodeToTaggedVariant()), record.fields.getValue("mainHandInteractor").value)
        assertEquals(PropertyValue.Tagged(offHand.encodeToTaggedVariant()), record.fields.getValue("offHandInteractor").value)

        val snapshot = EntityInspectionSnapshotDto(
            EntityId(1, 0), false, "snapshot",
            listOf(
                ComponentInspectionSnapshot(
                    "core/player/state/inventory",
                    false,
                    ComponentInspectionResult.Value(root, builder.build().tree),
                ),
            ),
        )
        val packet = EntityDebugDataPacket(persistentId("inventory-owner"), snapshot)
        val bytes = ProtoBuf.encodeToByteArray(EntityDebugDataPacket.serializer(), packet)
        assertEquals(packet, ProtoBuf.decodeFromByteArray(EntityDebugDataPacket.serializer(), bytes))
    }

    private fun <T> codecTests(name: String, serializer: KSerializer<T>, value: T, variant: Variant): List<DynamicTest> = listOf(
        dynamicTest("$name encoding") { assertEquals(variant, encode(serializer, value)) },
        dynamicTest("$name decoding") { assertEquals(value, decode(serializer, variant)) },
    )

    private inline fun <reified T : Any> registeredCodecTests(name: String, value: T, variant: TaggedVariant): List<DynamicTest> = listOf(
        dynamicTest("$name encoding") { assertEquals(variant, value.encodeToTaggedVariant()) },
        dynamicTest("$name decoding") { assertEquals(value, variant.decode()) },
    )

    private fun <T> encode(serializer: KSerializer<T>, value: T): Variant {
        var result: Variant? = null
        serializer.serialize(object : AbstractVariantEncoder(CommonVariantFormat) {
            override fun consume(value: Variant) {
                result = value
            }
        }, value)
        return checkNotNull(result)
    }

    private fun <T> decode(serializer: KSerializer<T>, variant: Variant): T =
        serializer.deserialize(VariantRootDecoder(CommonVariantFormat, variant))

    @Serializable
    private data class SampleRecord(
        @SerialName("label") val name: String,
        val count: Int,
        val enabled: Boolean,
        val note: String?,
    )

    @Serializable
    private data class RecordEnvelope(val child: SampleRecord, val previous: SampleRecord?)

    @Serializable
    private data class RecordWithDefaults(val label: String, val count: Int = 7, val note: String? = "default")

    @Serializable
    private data class UnregisteredRecord(val value: Int)

    @Serializable
    private data class RecordWithUnregisteredChild(val child: UnregisteredRecord)

    companion object {
        private val RECORD_TAG = VariantTag("test/variant_encoding/record")
        private val ENVELOPE_TAG = VariantTag("test/variant_encoding/envelope")
        private val DEFAULTS_TAG = VariantTag("test/variant_encoding/defaults")

        @JvmStatic
        @BeforeAll
        fun registerTestVariants() {
            VariantTagSerializerRegistry.register<SampleRecord>(RECORD_TAG.value)
            VariantTagSerializerRegistry.register<RecordEnvelope>(ENVELOPE_TAG.value)
            VariantTagSerializerRegistry.register<RecordWithDefaults>(DEFAULTS_TAG.value)
            VariantTagSerializerRegistry.register<RecordWithUnregisteredChild>("test/variant_encoding/unregistered_child")
        }
    }
}
