package org.lain.engine.test.data.serialization

import java.time.Instant
import kotlin.reflect.KClass
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.cbor.Cbor
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.lain.engine.data.InstantSerializer
import org.lain.engine.data.IntVariant
import org.lain.engine.data.StringVariant
import org.lain.engine.data.TaggedVariant
import org.lain.engine.data.Variant
import org.lain.engine.data.VariantTag
import org.lain.engine.data.VariantTagSerializerRegistry
import org.lain.engine.data.encodeToTaggedVariant
import org.lain.engine.script.EngineId
import org.lain.engine.util.Color
import org.lain.engine.util.ColorSerializer
import org.lain.engine.util.text.ClickEvent
import org.lain.engine.util.text.Fragment
import org.lain.engine.util.text.HoverEvent
import org.lain.engine.util.text.Literal
import org.lain.engine.util.text.TextNode
import org.lain.engine.util.text.TextStyle

@OptIn(ExperimentalSerializationApi::class)
class VariantTagSerializerRegistryTest {
    @Test
    fun textNodeSerializerPreservesConcreteNodesAndNestedChildren() {
        assertRegisteredRoundTrips(
            "text_node", TextNode::class,
            listOf(
                Literal("Текст"),
                Fragment(
                    style = TextStyle(color = Color(12, 34, 56, 78), bold = false),
                    kind = "test",
                    children = listOf(Literal("Первая строка"), Fragment(children = listOf(Literal("Вторая")))),
                ),
            ),
        )
    }

    @Test
    fun textStyleSerializerPreservesColorAndPolymorphicEvents() {
        assertRegisteredRoundTrips(
            "text_style", TextStyle::class,
            listOf(
                TextStyle.EMPTY,
                TextStyle(
                    color = Color(12, 34, 56, 78),
                    bold = false,
                    italic = true,
                    clickEvent = ClickEvent.SuggestCommand("/test"),
                    hoverEvent = HoverEvent.ShowText("Подсказка"),
                    insertion = "Вставка",
                ),
            ),
        )
    }

    @Test
    fun clickEventSerializerPreservesEveryVariant() {
        assertRegisteredRoundTrips(
            "click_event", ClickEvent::class,
            listOf(
                ClickEvent.OpenUrl("https://example.com"),
                ClickEvent.RunCommand("/test"),
                ClickEvent.SuggestCommand("/suggest"),
                ClickEvent.Copy("Скопировать"),
            ),
        )
    }

    @Test
    fun hoverEventSerializerPreservesItsConcreteType() {
        assertRegisteredRoundTrips("hover_event", HoverEvent::class, listOf(HoverEvent.ShowText("Подсказка")))
    }

    @Test
    fun engineIdSerializerPreservesNamespaceAndLocalName() {
        assertRegisteredRoundTrips("id", EngineId::class, listOf(EngineId("test/nested/identifier")))
    }

    @Test
    fun colorUsesTheArgbSerializerAndPreservesTransparency() {
        assertSame(ColorSerializer, VariantTagSerializerRegistry.getEntryTyped(Color::class).serializer)
        assertRegisteredRoundTrips("color", Color::class, listOf(Color(12, 34, 56, 78)))
    }

    @Test
    fun instantUsesItsRegisteredSerializerAndPreservesNanoseconds() {
        assertSame(InstantSerializer, VariantTagSerializerRegistry.getEntryTyped(Instant::class).serializer)
        assertRegisteredRoundTrips(
            "instant", Instant::class,
            listOf(Instant.EPOCH, Instant.parse("2026-01-02T03:04:05.123456789Z")),
        )
    }

    @Test
    fun scalarSerializersProduceTaggedSnapshots() {
        val instant = Instant.parse("2026-01-02T03:04:05.123456789Z")
        val color = Color(12, 34, 56, 78)
        val snapshots = listOf(
            instant.encodeToTaggedVariant() to TaggedVariant(VariantTag("instant"), StringVariant(instant.toString())),
            color.encodeToTaggedVariant() to TaggedVariant(VariantTag("color"), IntVariant(color.rgb)),
        )
        snapshots.forEach { (snapshot, expected) ->
            assertEquals(expected, snapshot)
            val encoded = Cbor.encodeToByteArray(Variant.serializer(), snapshot)
            assertEquals(snapshot, Cbor.decodeFromByteArray(Variant.serializer(), encoded))
        }
    }

    private fun <T : Any> assertRegisteredRoundTrips(id: String, kClass: KClass<T>, values: List<T>) {
        val entry = VariantTagSerializerRegistry.getEntryTyped(kClass)
        assertEquals(VariantTag(id), entry.id)
        assertSame(entry.serializer, VariantTagSerializerRegistry.get(entry.id))
        values.forEach { value ->
            val encoded = Cbor.encodeToByteArray(entry.serializer, value)
            assertEquals(value, Cbor.decodeFromByteArray(entry.serializer, encoded))
        }
    }
}
