package org.lain.engine.data

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialFormat
import kotlinx.serialization.descriptors.PolymorphicKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.encoding.AbstractEncoder
import kotlinx.serialization.encoding.CompositeEncoder
import kotlinx.serialization.modules.EmptySerializersModule
import kotlinx.serialization.modules.SerializersModule
import kotlin.reflect.KClass

object CommonVariantFormat : VariantFormat(EmptySerializersModule())

open class VariantFormat(override val serializersModule: SerializersModule) : SerialFormat

@OptIn(ExperimentalSerializationApi::class)
abstract class AbstractVariantEncoder(private val dynamic: VariantFormat) : AbstractEncoder() {
    override val serializersModule: SerializersModule
        get() = dynamic.serializersModule

    override fun encodeValue(value: Any) {
        val dynamic = when (value) {
            is Int, is Short, is Byte -> IntVariant(value.toLong())
            is Float, is Double -> NumVariant(value.toDouble())
            is Long -> IntVariant(value)
            is String, is Char -> StringVariant(value.toString())
            is Boolean -> BoolVariant(value)
            is Variant -> value
            else -> error("unexpected value type ${value.javaClass.canonicalName}")
        }
        consume(dynamic)
    }

    override fun encodeNull() {
        consume(Nil)
    }

    override fun beginStructure(descriptor: SerialDescriptor): CompositeEncoder {
        return when (descriptor.kind) {
            PolymorphicKind.OPEN, PolymorphicKind.SEALED, StructureKind.CLASS, StructureKind.OBJECT -> {
                val entry = VariantTagSerializerRegistry.getEntry(descriptor)
                VariantRecordEncoder(dynamic, entry.id, ::consume)
            }

            StructureKind.LIST -> VariantListEncoder(dynamic, ::consume)
            StructureKind.MAP -> VariantMapEncoder(dynamic, ::consume)
            else -> error("unsupported structure kind ${descriptor.kind}")
        }
    }

    abstract fun consume(value: Variant)
}

@OptIn(ExperimentalSerializationApi::class)
class VariantListEncoder(
    dynamic: VariantFormat,
    private val nodeConsumer: (Variant) -> Unit
) : AbstractVariantEncoder(dynamic) {
    private var idx = 0
    private val elements = arrayListOf<Variant>()

    override fun encodeElement(descriptor: SerialDescriptor, index: Int): Boolean {
        idx = index
        return super.encodeElement(descriptor, index)
    }

    override fun consume(value: Variant) {
        elements.add(idx, value)
    }

    override fun endStructure(descriptor: SerialDescriptor) {
        nodeConsumer(ListVariant(elements))
    }
}

@OptIn(ExperimentalSerializationApi::class)
class VariantRecordEncoder(
    dynamic: VariantFormat,
    private val id: VariantTag,
    private val nodeConsumer: (Variant) -> Unit
) : AbstractVariantEncoder(dynamic) {
    private var key: StringVariant? = null
    private val entries: MutableMap<Variant, Variant> = mutableMapOf()

    override fun encodeElement(descriptor: SerialDescriptor, index: Int): Boolean {
        val name = descriptor.getElementName(index)
        key = StringVariant(name)
        return super.encodeElement(descriptor, index)
    }

    override fun consume(value: Variant) {
        val key = key ?: error("No key specified")
        entries[key] = value
    }

    override fun endStructure(descriptor: SerialDescriptor) {
        nodeConsumer(TaggedVariant(id, DictionaryVariant(entries)))
    }
}

@OptIn(ExperimentalSerializationApi::class)
class VariantMapEncoder(
    dynamic: VariantFormat,
    private val nodeConsumer: (Variant) -> Unit
) : AbstractVariantEncoder(dynamic) {
    private var key: Variant? = null
    private val entries: MutableMap<Variant, Variant> = mutableMapOf()

    override fun encodeElement(descriptor: SerialDescriptor, index: Int): Boolean {
        if (index % 2 == 0) {
            key = null
        }
        return super.encodeElement(descriptor, index)
    }

    override fun consume(value: Variant) {
        val key = key
        if (key == null) {
            this.key = value
        } else {
            entries[key] = value
        }
    }

    override fun endStructure(descriptor: SerialDescriptor) {
        nodeConsumer(DictionaryVariant(entries))
    }
}

fun <T : Any> VariantFormat.encode(value: T, serializer: KSerializer<T>): Variant {
    var snapshot: Variant? = null
    val encoder = object : AbstractVariantEncoder(this) {
        override fun consume(value: Variant) {
            snapshot = value
        }
    }
    serializer.serialize(encoder, value)
    return checkNotNull(snapshot) { "Variant serializer did not produce a value: $serializer" }
}

fun <T : Any> T.encodeToTaggedVariant(kClass: KClass<T>): TaggedVariant {
    val entry = VariantTagSerializerRegistry.getEntryTyped(kClass)
    val value = CommonVariantFormat.encode(this, entry.serializer)
    return value as? TaggedVariant ?: TaggedVariant(entry.id, value)
}

inline fun <reified T : Any> T.encodeToTaggedVariant(): TaggedVariant {
    return encodeToTaggedVariant(T::class)
}

fun <T : Any> T.encodeToVariant(kClass: KClass<T>): Variant {
    val entry = VariantTagSerializerRegistry.getEntryOrNull(kClass) ?: return ObjectRef(this)
    val value = CommonVariantFormat.encode(this, entry.serializer)
    return value as? TaggedVariant ?: TaggedVariant(entry.id, value)
}

inline fun <reified T : Any> T.encodeToVariant(): Variant {
    return encodeToVariant(T::class)
}
