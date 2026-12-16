package org.lain.engine.data

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PolymorphicKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.encoding.AbstractDecoder
import kotlinx.serialization.encoding.CompositeDecoder
import kotlinx.serialization.modules.SerializersModule
import org.lain.engine.util.toMutableList

fun ScalarVariant.decode() = when(this) {
    is BoolVariant -> value
    is IntVariant -> value
    is NumVariant -> value
    is StringVariant -> value
    is IdVariant -> toEngineId()
}

fun Variant.requireString() = (this as StringVariant).value
fun Variant.requireFloat() = (this as NumVariant).value.toFloat()
fun Variant.requireDouble() = (this as NumVariant).value
fun Variant.requireInt() = (this as IntVariant).value.toInt()
fun Variant.requireLong() = (this as IntVariant).value
fun Variant.requireShort() = (this as IntVariant).value.toShort()
fun Variant.requireBool() = (this as BoolVariant).value

@OptIn(ExperimentalSerializationApi::class)
abstract class AbstractVariantDecoder(private val dynamic: VariantFormat) : AbstractDecoder() {
    protected abstract var value: Variant?

    override val serializersModule: SerializersModule
        get() = dynamic.serializersModule

    override fun beginStructure(descriptor: SerialDescriptor): CompositeDecoder {
        return when (descriptor.kind) {
            PolymorphicKind.OPEN, PolymorphicKind.SEALED, StructureKind.CLASS, StructureKind.OBJECT -> {
                val tagged = requireTagged()
                this.value = tagged.value
                val entry = VariantTagSerializerRegistry.getEntry(descriptor)
                require(tagged.id == entry.id) { "Variant tag ${tagged.id} must equals serializer registry tag ${entry.id}" }
                VariantRecordDecoder(dynamic, requireDictionary())
            }

            StructureKind.MAP -> VariantMapDecoder(dynamic, requireDictionary())
            StructureKind.LIST -> VariantListDecoder(dynamic, requireList())
            else -> error("unsupported structure kind ${descriptor.kind}")
        }
    }

    override fun decodeFloat(): Float = requireValue().requireFloat()
    override fun decodeDouble(): Double = requireValue().requireDouble()

    override fun decodeByte(): Byte {
        val value = decodeLong()
        if (value !in Byte.MIN_VALUE..Byte.MAX_VALUE) {
            throw SerializationException("Value $value is out of Byte range")
        }
        return value.toByte()
    }

    override fun decodeShort(): Short {
        val value = decodeLong()
        if (value !in Short.MIN_VALUE..Short.MAX_VALUE) {
            throw SerializationException("Value $value is out of Short range")
        }
        return value.toShort()
    }

    override fun decodeChar(): Char = requireValue().requireString().first()

    override fun decodeLong(): Long = requireValue().requireLong()

    override fun decodeBoolean(): Boolean = requireValue().requireBool()

    override fun decodeInt(): Int = requireValue().requireInt()

    override fun decodeString(): String = requireValue().requireString()

    override fun decodeNotNullMark(): Boolean {
        return requireValue() != Nil
    }

    private fun requireDictionary(): DictionaryVariant {
        val value = requireValue()
        return value as? DictionaryVariant ?: error("Map elements must be contained in DictionaryVariant, not ${value::class.simpleName}")
    }

    private fun requireList(): ListVariant {
        val value = requireValue()
        return value as? ListVariant ?: error("List elements must be contained in ListVariant, not ${value::class.simpleName}")
    }

    private fun requireTagged(): TaggedVariant {
        val value = requireValue()
        return value as? TaggedVariant ?: error("Class record elemenets must be contained in TaggedVariant, not ${value::class.simpleName}")
    }

    private fun requireValue() = value ?: error("Cursor value must be not null")
}

class VariantRecordDecoder(dynamic: VariantFormat, table: DictionaryVariant) : AbstractVariantDecoder(dynamic) {
    private val entries = table.entries.toMutableList().asReversed()
    override var value: Variant? = null

    override fun decodeElementIndex(descriptor: SerialDescriptor): Int {
        val entry = entries.removeLastOrNull() ?: return CompositeDecoder.DECODE_DONE
        this.value = entry.second
        return descriptor.getElementIndex(entry.first.requireString())
    }
}

class VariantMapDecoder(dynamic: VariantFormat, table: DictionaryVariant) : AbstractVariantDecoder(dynamic) {
    private val entries = table.entries.toList()
    private val size = entries.size * 2
    private var index = -1

    override var value: Variant? = null

    override fun decodeElementIndex(descriptor: SerialDescriptor): Int {
        if (++index >= size) return CompositeDecoder.DECODE_DONE
        val isKey = index % 2 == 0
        val entry = entries[index / 2]
        value = if (isKey) entry.first else entry.second
        return index
    }
}

class VariantListDecoder(dynamic: VariantFormat, list: ListVariant) : AbstractVariantDecoder(dynamic) {
    private val elements = list.values
    private var index = 0
    override var value: Variant? = null

    override fun decodeElementIndex(descriptor: SerialDescriptor): Int {
        if (index >= elements.size) return CompositeDecoder.DECODE_DONE
        value = elements[index]
        return index++
    }
}

class VariantRootDecoder(
    dynamic: VariantFormat,
    override var value: Variant?
) : AbstractVariantDecoder(dynamic) {
    override fun decodeElementIndex(descriptor: SerialDescriptor): Int = CompositeDecoder.DECODE_DONE
}

@OptIn(ExperimentalSerializationApi::class)
fun TaggedVariant.decode(): Any {
    val serializer = VariantTagSerializerRegistry.get(id) ?: error("There is not any serializer that associated with variant tag $id")
    val descriptor = serializer.descriptor
    val input = if (descriptor.isInline) value else when (descriptor.kind) {
        PolymorphicKind.OPEN, PolymorphicKind.SEALED, StructureKind.CLASS, StructureKind.OBJECT -> this
        else -> value
    }
    return serializer.deserialize(
        VariantRootDecoder(CommonVariantFormat, input)
    )
}
