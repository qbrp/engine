package org.lain.engine.client.render.ui.property

import org.lain.engine.data.BoolVariant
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
import org.lain.engine.util.property.Property
import org.lain.engine.util.property.PropertyCompound
import org.lain.engine.util.property.PropertyReference
import org.lain.engine.util.property.PropertyTypeDescriptor
import org.lain.engine.util.property.PropertyValue
import org.lain.engine.util.property.ScalarKind
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

context(editor: PropertyEditor)
fun PropertyCompound.formatString(
    ancestors: Set<PropertyReference> = emptySet(),
    depth: Int = 0,
): String? {
    fun threeDots() = "...".takeIf { depth > 1 }

    return when (this) {
        is PropertyCompound.Collection -> "[ " + (threeDots() ?: values.joinToString { it.formatString(ancestors, depth) }) + " ]"
        is PropertyCompound.Table -> {
            "{ " + (threeDots() ?: entries.map { (k, v) -> k.formatString(ancestors) to v }.formatString(ancestors, depth)) + " }"
        }
        is PropertyCompound.Record ->
            "{ " + (threeDots() ?: fields.map { (property, node) -> property to node }.formatString(ancestors, depth)) + " }"
    }
}

context(editor: PropertyEditor)
fun List<Pair<String, Property>>.formatString(ancestors: Set<PropertyReference>, depth: Int = 0): String {
    return joinToString { (key, value) -> "${key}: ${value.formatString(ancestors, depth)}" }
}

context(editor: PropertyEditor)
fun Property.formatString(ancestors: Set<PropertyReference> = emptySet(), depth: Int = 0): String =
    value.formatString(ancestors, depth, editor.resolveType(type))

context(editor: PropertyEditor)
fun PropertyValue?.formatString(
    ancestors: Set<PropertyReference>,
    depth: Int = 0,
    descriptor: PropertyTypeDescriptor = PropertyTypeDescriptor.Unknown,
): String {
    return when (this) {
        null -> "null"
        is PropertyValue.Scalar -> value.formatString(descriptor, depth)
        is PropertyValue.Tagged -> value.formatString(descriptor, depth)
        is PropertyValue.Reference -> {
            if (objectId in ancestors) {
                "ERROR: cyclic reference ${objectId.value}"
            } else {
                val inspectionObject = editor.tree.compounds[objectId]
                inspectionObject?.formatString(ancestors + objectId, depth + 1) ?: "ERROR: data not found"
            }
        }
    }
}

context(editor: PropertyEditor)
fun Variant.formatString(
    descriptor: PropertyTypeDescriptor = PropertyTypeDescriptor.Unknown,
    depth: Int = 0,
): String {
    val type = descriptor.resolveValueType(this)
    if (type is PropertyTypeDescriptor.Enum) {
        textOrNull()?.let { return it }
    }
    if (type is PropertyTypeDescriptor.Scalar) {
        val number = numberOrNull()
        val text = textOrNull()
        val formatted = when (type.kind) {
            ScalarKind.BOOL -> (untagged() as? BoolVariant)?.value?.toString()
            ScalarKind.INT -> number?.toInt()?.toString()
            ScalarKind.FLOAT -> number?.toFloat()?.let {
                if (editor.shortDoubleFormatting.get()) "%.2f".format(it) else it.toString()
            }
            ScalarKind.DOUBLE -> number?.toDouble()?.let {
                if (editor.shortDoubleFormatting.get()) "%.2f".format(it) else it.toString()
            }
            ScalarKind.STRING -> text?.let { '"' + it + '"' }
            ScalarKind.CHAR, ScalarKind.UUID, ScalarKind.ID -> text
            ScalarKind.INSTANT -> text?.let {
                runCatching {
                    LocalDateTime.ofInstant(Instant.parse(it), ZoneId.systemDefault())
                        .format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                }.getOrDefault(it)
            }
            ScalarKind.ENTITY_REF -> {
                val fields = (untagged() as? DictionaryVariant)?.entries
                val index = fields?.get(StringVariant("index")) as? IntVariant
                val generation = fields?.get(StringVariant("generation")) as? IntVariant
                if (index != null && generation != null) "${index.value}-${generation.value}" else null
            }
        }
        if (formatted != null) return formatted
    }

    return when (this) {
        is BoolVariant -> value.toString()
        is IntVariant -> value.toString()
        is NumVariant -> value.toString()
        is StringVariant -> '"' + value + '"'
        is IdVariant -> value
        is TaggedVariant -> "${id.value}(${value.formatString(depth = depth)})"
        is DictionaryVariant -> if (depth > 1) "{ ... }" else entries.entries.joinToString(prefix = "{ ", postfix = " }") {
            "${it.key.formatString(depth = depth + 1)}: ${it.value.formatString(depth = depth + 1)}"
        }
        is ListVariant -> if (depth > 1) "[ ... ]" else values.joinToString(prefix = "[ ", postfix = " ]") {
            it.formatString(depth = depth + 1)
        }
        is ObjectRef -> value.toString()
        Nil -> "null"
    }
}

context(editor: PropertyEditor)
fun PropertyTypeDescriptor.formatString(fullName: Boolean = false): String = when (this) {
    is PropertyTypeDescriptor.Collection ->
        "Collection<${editor.resolveType(elementType).formatString(fullName)}>"

    is PropertyTypeDescriptor.Enum -> if (fullName) name else name.substringAfterLast('.')
    is PropertyTypeDescriptor.Map ->
        "Map<${editor.resolveType(keyType).formatString(fullName)}, ${
            editor.resolveType(valueType).formatString(fullName)
        }>"

    is PropertyTypeDescriptor.Nullable -> "${editor.resolveType(valueTypeId).formatString(fullName)}?"
    is PropertyTypeDescriptor.Record -> if (fullName) name else name.substringAfterLast('.')
    is PropertyTypeDescriptor.Scalar -> when (kind) {
        ScalarKind.STRING -> "String"
        ScalarKind.CHAR -> "Char"
        ScalarKind.INT -> "Int"
        ScalarKind.DOUBLE -> "Double"
        ScalarKind.FLOAT -> "Float"
        ScalarKind.BOOL -> "Boolean"
        ScalarKind.UUID -> "UUID"
        ScalarKind.ID -> "Id"
        ScalarKind.ENTITY_REF -> "Entity"
        ScalarKind.INSTANT -> "Timestamp"
    }

    PropertyTypeDescriptor.Unknown -> "unknown"
}
