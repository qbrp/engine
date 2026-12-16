package org.lain.engine.test.util.color

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.lain.engine.data.IntVariant
import org.lain.engine.data.TaggedVariant
import org.lain.engine.data.VariantTag
import org.lain.engine.data.decode
import org.lain.engine.data.encodeToTaggedVariant
import org.lain.engine.util.Color
import org.lain.engine.util.ColorSerializer
import org.lain.engine.util.text.TextStyle

@OptIn(ExperimentalSerializationApi::class)
class ColorSerializerTest {
    @Test
    fun preservesAllArgbChannels() {
        val colors = listOf(
            Color(255, 128, 64, 255),
            Color(18, 52, 86, 120),
            Color(1, 2, 3, 0),
        )

        for (color in colors) {
            val encoded = Json.encodeToString(ColorSerializer, color)
            assertEquals(color.rgb.toString(), encoded)
            assertEquals(color, Json.decodeFromString(ColorSerializer, encoded))
        }
    }

    @Test
    fun textStyleRoundTripsWithNullableColor() {
        val styles = listOf(TextStyle(), TextStyle(color = Color(18, 52, 86, 120), bold = false))

        for (style in styles) {
            assertEquals(style, Json.decodeFromString(TextStyle.serializer(), Json.encodeToString(TextStyle.serializer(), style)))
            assertEquals(style, ProtoBuf.decodeFromByteArray(TextStyle.serializer(), ProtoBuf.encodeToByteArray(TextStyle.serializer(), style)))
        }
    }

    @Test
    fun packedColorKeepsItsIntegerWireFormat() {
        for (packed in listOf(0, -1, 0x78123456, 0xFF123456.toInt())) {
            val color = Color(packed)
            assertArrayEquals(Cbor.encodeToByteArray(Int.serializer(), packed), Cbor.encodeToByteArray(Color.serializer(), color))
            assertArrayEquals(
                ProtoBuf.encodeToByteArray(IntRecord.serializer(), IntRecord(packed)),
                ProtoBuf.encodeToByteArray(ColorRecord.serializer(), ColorRecord(color)),
            )
            assertEquals(color, Cbor.decodeFromByteArray(Color.serializer(), Cbor.encodeToByteArray(Color.serializer(), color)))
        }
    }

    @Test
    fun registeredVariantTagDecodesToEngineColor() {
        val color = Color(18, 52, 86, 120)
        assertEquals(color, TaggedVariant(VariantTag("color"), IntVariant(color.integer)).decode())
        assertEquals(TaggedVariant(VariantTag("color"), IntVariant(color.integer)), color.encodeToTaggedVariant())
    }

    @Serializable
    private data class ColorRecord(val value: Color)

    @Serializable
    private data class IntRecord(val value: Int)
}
