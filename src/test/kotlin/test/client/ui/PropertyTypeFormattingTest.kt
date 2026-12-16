package org.lain.engine.test.client.ui

import imgui.type.ImBoolean
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.lain.engine.client.render.ui.property.PropertyEditor
import org.lain.engine.client.render.ui.property.formatString
import org.lain.engine.data.BoolVariant
import org.lain.engine.data.DictionaryVariant
import org.lain.engine.data.IdVariant
import org.lain.engine.data.IntVariant
import org.lain.engine.data.NumVariant
import org.lain.engine.data.StringVariant
import org.lain.engine.data.TaggedVariant
import org.lain.engine.data.VariantTag
import org.lain.engine.data.encodeToTaggedVariant
import org.lain.engine.util.Color
import org.lain.engine.util.property.ClassKind
import org.lain.engine.util.property.Property
import org.lain.engine.util.property.PropertyCompound
import org.lain.engine.util.property.PropertyPathDto
import org.lain.engine.util.property.PropertyTree
import org.lain.engine.util.property.PropertyTypeDescriptor
import org.lain.engine.util.property.PropertyTypeDescriptorId
import org.lain.engine.util.property.PropertyValue

class PropertyTypeFormattingTest {
    @Test
    fun integerDescriptorPreservesTheFullLongRange() = with(editor()) {
        val descriptor = PropertyTypeDescriptor.Scalar(ClassKind.INT)
        assertEquals(Long.MAX_VALUE.toString(), IntVariant(Long.MAX_VALUE).formatString(descriptor))
        assertEquals(Long.MIN_VALUE.toString(), IntVariant(Long.MIN_VALUE).formatString(descriptor))
    }

    @Test
    fun colorFormattingSupportsTaggedSnapshotsAndPackedPropertyEdits() = with(editor()) {
        val color = Color(18, 52, 86, 120)
        val descriptor = PropertyTypeDescriptor.Scalar(ClassKind.COLOR)
        assertEquals("Color", descriptor.formatString())
        assertEquals("#78123456", color.encodeToTaggedVariant().formatString())
        assertEquals("#78123456", IntVariant(color.integer).formatString(descriptor))
    }

    @Test
    fun decimalValuesKeepTheirNumericFormWhenRoundingIsDisabled() {
        val type = PropertyTypeDescriptorId(1)
        val root = Property(null, PropertyPathDto(emptyList()), type)
        val editor = PropertyEditor(
            "test", root, PropertyTree(emptyMap(), emptyMap(), emptyMap()), ImBoolean(false),
        ) { _, _ -> }

        with(editor) {
            assertEquals("1.25", NumVariant(1.25).formatString())
            assertEquals("1.2", NumVariant(1.2f.toDouble()).formatString(PropertyTypeDescriptor.Scalar(ClassKind.FLOAT)))
        }
    }

    @Test
    fun descriptorDeterminesHowSharedScalarRepresentationsAreFormatted() = with(editor()) {
        val text = StringVariant("FIRST")
        assertEquals("FIRST", text.formatString(PropertyTypeDescriptor.Enum("test.Mode", listOf("FIRST"))))
        assertEquals("\"FIRST\"", text.formatString())
        assertEquals("x", StringVariant("x").formatString(PropertyTypeDescriptor.Scalar(ClassKind.CHAR)))
        assertEquals("test/id", StringVariant("test/id").formatString(PropertyTypeDescriptor.Scalar(ClassKind.ID)))
        assertEquals("uuid", StringVariant("uuid").formatString(PropertyTypeDescriptor.Scalar(ClassKind.UUID)))
    }

    @Test
    fun unknownDescriptorFallsBackToVariantType() = with(editor()) {
        assertEquals("true", BoolVariant(true).formatString())
        assertEquals("7", IntVariant(7).formatString())
        assertEquals("1.25", NumVariant(1.25).formatString())
        assertEquals("test/id", IdVariant("test/id").formatString())
        assertEquals("\"text\"", StringVariant("text").formatString())
    }

    @Test
    fun taggedValuesUseKnownTypesAndPreserveUnknownTags() = with(editor()) {
        val instant = Instant.parse("2026-01-02T03:04:05.123456789Z")
        val value = TaggedVariant(VariantTag("instant"), StringVariant(instant.toString()))
        assertEquals(
            LocalDateTime.ofInstant(instant, ZoneId.systemDefault()).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
            value.formatString(),
        )
        assertEquals("\"$instant\"", value.formatString(PropertyTypeDescriptor.Scalar(ClassKind.STRING)))
        assertEquals("custom(\"text\")", TaggedVariant(VariantTag("custom"), StringVariant("text")).formatString())
        assertEquals(
            "7-3",
            TaggedVariant(VariantTag("entity_id"), DictionaryVariant(mapOf(
                StringVariant("index") to IntVariant(7),
                StringVariant("generation") to IntVariant(3),
            ))).formatString(),
        )
    }

    @Test
    fun compoundPreviewUsesChildDescriptors() {
        val enumType = PropertyTypeDescriptorId(1)
        val floatType = PropertyTypeDescriptorId(2)
        val nullableType = PropertyTypeDescriptorId(3)
        val enumProperty = Property(PropertyValue.Scalar(StringVariant("FIRST")), PropertyPathDto(emptyList()), nullableType)
        val floatProperty = Property(PropertyValue.Scalar(NumVariant(1.2f.toDouble())), PropertyPathDto(emptyList()), floatType)
        val types = mapOf(
            enumType to PropertyTypeDescriptor.Enum("test.Mode", listOf("FIRST")),
            floatType to PropertyTypeDescriptor.Scalar(ClassKind.FLOAT),
            nullableType to PropertyTypeDescriptor.Nullable(enumType),
        )
        val editor = PropertyEditor("test", enumProperty, PropertyTree(emptyMap(), emptyMap(), types), ImBoolean(false)) { _, _ -> }
        with(editor) {
            val compound = PropertyCompound.Record(mapOf("mode" to enumProperty, "value" to floatProperty))
            assertEquals("{ mode: FIRST, value: 1.2 }", compound.formatString())
        }
    }

    private fun editor(): PropertyEditor {
        val root = Property(null, PropertyPathDto(emptyList()), PropertyTypeDescriptorId(1))
        return PropertyEditor("test", root, PropertyTree(emptyMap(), emptyMap(), emptyMap()), ImBoolean(false)) { _, _ -> }
    }

    @Test
    fun nestedTypesUseShortNamesAndCanShowFullNames() {
        val stringId = PropertyTypeDescriptorId(1)
        val recordId = PropertyTypeDescriptorId(2)
        val collectionId = PropertyTypeDescriptorId(3)
        val nullableId = PropertyTypeDescriptorId(4)
        val mapId = PropertyTypeDescriptorId(5)
        val enumId = PropertyTypeDescriptorId(6)
        val types = mapOf(
            stringId to PropertyTypeDescriptor.Scalar(ClassKind.STRING),
            recordId to PropertyTypeDescriptor.Record("org.lain.example.Position", emptyList()),
            collectionId to PropertyTypeDescriptor.Collection(recordId),
            nullableId to PropertyTypeDescriptor.Nullable(collectionId),
            mapId to PropertyTypeDescriptor.Map(stringId, nullableId),
            enumId to PropertyTypeDescriptor.Enum("org.lain.example.State", listOf("ACTIVE")),
        )
        val root = Property(null, PropertyPathDto(emptyList()), mapId)
        val editor = PropertyEditor("test", root, PropertyTree(emptyMap(), emptyMap(), types)) { _, _ -> }

        with(editor) {
            assertEquals("Map<String, Collection<Position>?>", types.getValue(mapId).formatString())
            assertEquals(
                "Map<String, Collection<org.lain.example.Position>?>",
                types.getValue(mapId).formatString(fullName = true),
            )
            assertEquals("State", types.getValue(enumId).formatString())
            assertEquals("org.lain.example.State", types.getValue(enumId).formatString(fullName = true))
        }
    }
}
