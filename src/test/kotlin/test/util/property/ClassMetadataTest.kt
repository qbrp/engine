package org.lain.engine.test.util.property

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.lain.cyberia.ecs.EntityId
import org.lain.engine.data.BoolVariant
import org.lain.engine.data.IdVariant
import org.lain.engine.data.IntVariant
import org.lain.engine.data.NumVariant
import org.lain.engine.data.ObjectRef
import org.lain.engine.data.StringVariant
import org.lain.engine.data.TaggedVariant
import org.lain.engine.data.Uuid as EngineUuid
import org.lain.engine.data.VariantTag
import org.lain.engine.data.encodeToTaggedVariant
import org.lain.engine.script.EngineId
import org.lain.engine.util.Color
import org.lain.engine.util.math.EVec3
import org.lain.engine.util.math.ImmutableEVec3
import org.lain.engine.util.math.ImmutableVec2
import org.lain.engine.util.math.MutableEVec3
import org.lain.engine.util.math.MutableVec2
import org.lain.engine.util.math.Vec2
import org.lain.engine.util.property.ClassKind
import org.lain.engine.util.property.ClassMetadata

class ClassMetadataTest {
    @Test
    fun allScalarKindsAndTheirDeclaredClassesAreRegistered() {
        val classes = mapOf(
            String::class to ClassKind.STRING, Char::class to ClassKind.CHAR,
            Boolean::class to ClassKind.BOOL, Int::class to ClassKind.INT,
            Long::class to ClassKind.INT, Short::class to ClassKind.INT, Byte::class to ClassKind.INT,
            Float::class to ClassKind.FLOAT, Double::class to ClassKind.DOUBLE,
            Color::class to ClassKind.COLOR, UUID::class to ClassKind.UUID, EngineUuid::class to ClassKind.UUID,
            EngineId::class to ClassKind.ID, EntityId::class to ClassKind.ENTITY_REF, Instant::class to ClassKind.INSTANT,
            EVec3::class to ClassKind.VEC_3, Vec2::class to ClassKind.VEC_2,
        )
        for ((kClass, kind) in classes) {
            val metadata = requireNotNull(ClassMetadata[kClass])
            assertEquals(kClass, metadata.kClass)
            assertEquals(kind, metadata.kind)
        }
        for (kind in ClassKind.entries) assertEquals(kind, ClassMetadata[kind].kind)
        assertNull(ClassMetadata[Any::class])
    }

    @Test
    fun primitiveFormattingPreservesRepresentationsAndIntegerWidth() {
        assertEquals("\"text\"", ClassMetadata[ClassKind.STRING].format(StringVariant("text")))
        assertEquals("x", ClassMetadata[ClassKind.CHAR].format(StringVariant("x")))
        assertEquals("true", ClassMetadata[ClassKind.BOOL].format(BoolVariant(true)))
        assertEquals(Long.MAX_VALUE.toString(), ClassMetadata[ClassKind.INT].format(IntVariant(Long.MAX_VALUE)))
        assertEquals("-3", ClassMetadata[ClassKind.INT].format(IntVariant(-3)))
        val uuid = "12345678-1234-5678-9abc-123456789abc"
        assertEquals(uuid, ClassMetadata[ClassKind.UUID].format(StringVariant(uuid)))
        assertEquals(uuid, requireNotNull(ClassMetadata[EngineUuid::class]).format(ObjectRef(EngineUuid.from(uuid))))
        assertEquals("test/id", ClassMetadata[ClassKind.ID].format(IdVariant("test/id")))
        assertEquals("test/id", ClassMetadata[ClassKind.ID].format(EngineId("test/id").encodeToTaggedVariant()))
    }

    @Test
    fun numericFormattingSupportsFloatPrecisionAndOptionalRounding() {
        val value = NumVariant(1.2f.toDouble())
        val float = ClassMetadata[ClassKind.FLOAT]
        val double = ClassMetadata[ClassKind.DOUBLE]
        assertEquals("1.2", float.format(value, shortDoubleFormatting = false))
        assertEquals(1.2f.toDouble().toString(), double.format(value, shortDoubleFormatting = false))
        assertEquals("%.2f".format(1.2f), float.format(value))
        assertEquals("%.2f".format(1.2f.toDouble()), double.format(value))
        assertEquals("7.0", float.format(IntVariant(7), shortDoubleFormatting = false))
    }

    @Test
    fun taggedAndDecodedValuesUseTheirScalarFormatting() {
        val color = Color(18, 52, 86, 120)
        assertEquals("#78123456", ClassMetadata[ClassKind.COLOR].format(color.encodeToTaggedVariant()))
        assertEquals("#78123456", ClassMetadata[ClassKind.COLOR].format(IntVariant(color.integer)))
        assertEquals("#78123456", ClassMetadata[ClassKind.COLOR].format(ObjectRef(color)))
        val entity = EntityId(17, 4)
        assertEquals("17-4", ClassMetadata[ClassKind.ENTITY_REF].format(entity.encodeToTaggedVariant()))

        val instant = Instant.parse("2026-01-02T03:04:05.123456789Z")
        val expected = instant.atZone(ZoneId.systemDefault()).toLocalDateTime().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        assertEquals(expected, ClassMetadata[ClassKind.INSTANT].format(instant.encodeToTaggedVariant()))
        assertEquals(expected, ClassMetadata[ClassKind.INSTANT].format(StringVariant(instant.toString())))
        assertEquals("invalid", ClassMetadata[ClassKind.INSTANT].format(StringVariant("invalid")))
        assertEquals("invalid", ClassMetadata[ClassKind.INSTANT].format(TaggedVariant(VariantTag("instant"), StringVariant("invalid"))))
    }

    @Test
    fun vectorImplementationsUseTheirInterfaceMetadata() {
        val customVec2 = object : Vec2 {
            override val x = 1.25f
            override val y = -2.5f
        }
        val customVec3 = object : EVec3 {
            override val x = 1.25f
            override val y = -2.5f
            override val z = 3.75f
        }
        val vectors = listOf(
            ImmutableVec2(1.25f, -2.5f) to "[x: 1.25, y: -2.5]",
            MutableVec2(1.25f, -2.5f) to "[x: 1.25, y: -2.5]",
            customVec2 to "[x: 1.25, y: -2.5]",
            ImmutableEVec3(1.25f, -2.5f, 3.75f) to "[x: 1.25, y: -2.5, z: 3.75]",
            MutableEVec3(1.25f, -2.5f, 3.75f) to "[x: 1.25, y: -2.5, z: 3.75]",
            customVec3 to "[x: 1.25, y: -2.5, z: 3.75]",
        )
        for ((value, expected) in vectors) {
            val metadata = requireNotNull(ClassMetadata[value::class])
            assertSame(ClassMetadata[if (value is EVec3) EVec3::class else Vec2::class], metadata)
            assertEquals(expected, metadata.format(ObjectRef(value)))
        }
        assertEquals(
            "[x: 1.25, y: -2.5, z: 3.75]",
            ClassMetadata[ClassKind.VEC_3].format(ImmutableEVec3(1.25f, -2.5f, 3.75f).encodeToTaggedVariant()),
        )
    }
}
