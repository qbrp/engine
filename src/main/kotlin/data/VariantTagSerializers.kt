package org.lain.engine.data

import kotlinx.serialization.InternalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.serializer
import org.lain.cyberia.ecs.EntityId
import org.lain.engine.player.PlayerId
import org.lain.engine.script.EngineId
import org.lain.engine.util.TypedHashMap
import org.lain.engine.util.TypedKey
import org.lain.engine.util.math.ImmutableEVec3
import org.lain.engine.util.math.ImmutableVec2
import org.lain.engine.util.ColorSerializer
import org.lain.engine.util.text.ClickEvent
import org.lain.engine.util.text.HoverEvent
import org.lain.engine.util.text.TextNode
import org.lain.engine.util.text.TextStyle
import org.lain.engine.util.Color
import org.lain.engine.util.text.Fragment
import org.lain.engine.util.text.ImmutableSpannedText
import org.lain.engine.util.text.Literal
import org.lain.engine.util.text.TextSpan
import java.time.Instant
import kotlin.reflect.KClass

object VariantTagSerializerRegistry {
    private val serializersByTypeId = HashMap<VariantTag, KSerializer<out Any>>()
    private val serializersByKClass = TypedHashMap()
    private val serializersByDescriptor = HashMap<SerialDescriptor, Entry<*>>()

    object ClassSerializers : ClassValue<Entry<*>>() {
        override fun computeValue(type: Class<*>): Entry<*> {
            return serializersByKClass[KClassKey(type.kotlin)]
                ?: error("There is not any serializer associated with dynamic typed class $type")
        }
    }

    init {
        register<ImmutableEVec3>("vec3")
        register<ImmutableVec2>("vec2")
        register<TextNode>("text_node")
        alias<Fragment>("text_node.fragment")
        alias<Literal>("text_node.literal")
        register<TextStyle>("text_style")
        register<ClickEvent>("click_event")
        alias<ClickEvent.Copy>("click_event.copy")
        alias<ClickEvent.OpenUrl>("click_event.open_url")
        alias<ClickEvent.SuggestCommand>("click_event.suggest_command")
        alias<ClickEvent.RunCommand>("click_event.run_command")
        register<HoverEvent>("hover_event")
        alias<HoverEvent.ShowText>("hover_event.show_text")
        register<EngineId>("id")
        register<EntityId>("entity_id")
        register("color", Color::class, ColorSerializer)
        register("instant", Instant::class, InstantSerializer)
        register<ImmutableSpannedText>("spanned_text.im")
        register<TextSpan>("text_span")
        alias<TextSpan.Bold>("text_span.bold")
        alias<TextSpan.Italic>("text_span.italic")
        alias<TextSpan.Underlined>("text_span.underlined")
        alias<TextSpan.Strikethrough>("text_span.strikethrough")
        alias<TextSpan.Obfuscated>("text_span.obfuscated")
        alias<TextSpan.Colored>("text_span.colored")
        alias<TextSpan.Clickable>("text_span.clickable")
        alias<TextSpan.Hoverable>("text_span.hoverable")
        alias<TextSpan.Insertion>("text_span.insertion")
        alias<TextSpan.Shake>("text_span.shake")
    }

    fun get(id: VariantTag): KSerializer<out Any>? = serializersByTypeId[id]

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> getEntryTyped(kClass: KClass<T>): Entry<T> = ClassSerializers.get(kClass.java) as Entry<T>

    fun getEntry(kClass: KClass<*>): Entry<*> = ClassSerializers.get(kClass.java)

    fun <T : Any> getEntryOrNull(kClass: KClass<T>): Entry<T>? = serializersByKClass[KClassKey(kClass)]

    fun getEntry(descriptor: SerialDescriptor): Entry<*> = serializersByDescriptor[descriptor]
        ?: error("There is not any serializer associated with variant descriptor $descriptor")

    fun <T : Any> register(id: String, kClass: KClass<T>, serializer: KSerializer<T>): KSerializer<T> {
        val tag = VariantTag(id)
        val entry = Entry(tag, serializer, kClass)
        serializersByTypeId[tag] = serializer
        serializersByKClass[KClassKey(kClass)] = entry
        serializersByDescriptor[serializer.descriptor] = entry
        return serializer
    }

    fun <T : Any> alias(id: String, kClass: KClass<T>, serializer: KSerializer<T>): KSerializer<T> {
        val tag = VariantTag(id)
        val baseSerializer = serializersByTypeId[tag] ?: error("Unknown base tag serializer $id")
        val entry = serializersByDescriptor[baseSerializer.descriptor] as Entry<T>
        serializersByKClass[KClassKey(kClass)] = entry
        serializersByDescriptor[serializer.descriptor] = entry
        return serializer
    }

    @OptIn(InternalSerializationApi::class)
    fun <T : Any> register(id: String, kClass: KClass<T>): KSerializer<T> =
        register(id, kClass, kClass.serializer())

    inline fun <reified T : Any> register(id: String): KSerializer<T> {
        return register(id, T::class)
    }

    @OptIn(InternalSerializationApi::class)
    inline fun <reified T : Any> alias(id: String): KSerializer<T> {
        return alias(id, T::class, T::class.serializer())
    }

    data class Entry<T : Any>(val id: VariantTag, val serializer: KSerializer<T>, val kclass: KClass<T>)

    @JvmInline
    private value class KClassKey<T : Any>(val kClass: KClass<T>) : TypedKey<Entry<T>>
}
