package org.lain.engine.test

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.lain.engine.util.text.AwtColorSerializer
import org.lain.engine.util.text.TextStyle
import java.awt.Color

@OptIn(ExperimentalSerializationApi::class)
class AwtColorSerializerTest {
    @Test
    fun preservesAllArgbChannels() {
        val colors = listOf(
            Color(255, 128, 64, 255),
            Color(18, 52, 86, 120),
            Color(1, 2, 3, 0),
        )

        for (color in colors) {
            val encoded = Json.encodeToString(AwtColorSerializer, color)
            assertEquals(color.rgb.toString(), encoded)
            assertEquals(color, Json.decodeFromString(AwtColorSerializer, encoded))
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
}
