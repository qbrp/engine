package org.lain.engine.client.render.ui.property

import org.lain.cyberia.ecs.EntityId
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
import org.lain.engine.util.Color
import org.lain.engine.util.math.EVec3
import org.lain.engine.util.math.Vec2
import org.lain.engine.util.property.Property
import org.lain.engine.util.property.PropertyCompound
import org.lain.engine.util.property.PropertyReference
import org.lain.engine.util.property.PropertyTypeDescriptor
import org.lain.engine.util.property.PropertyValue
import org.lain.engine.util.property.ClassKind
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
        val decoded = decoded()
        val color = decoded as? Color
        val entityId = decoded as? EntityId
        val vec3 = decoded as? EVec3
        val vec2 = decoded as? Vec2
        val formatted = when (type.kind) {
            ClassKind.BOOL -> (untagged() as? BoolVariant)?.value?.toString()
            ClassKind.INT -> number?.toLong()?.toString()
            ClassKind.FLOAT -> number?.toFloat()?.let {
                if (editor.shortDoubleFormatting.get()) "%.2f".format(it) else it.toString()
            }
            ClassKind.DOUBLE -> number?.toDouble()?.let {
                if (editor.shortDoubleFormatting.get()) "%.2f".format(it) else it.toString()
            }
            ClassKind.STRING -> text?.let { '"' + it + '"' }
            ClassKind.CHAR, ClassKind.UUID, ClassKind.ID -> text
            ClassKind.COLOR -> (color ?: (untagged() as? IntVariant)?.let { Color(it.value.toInt()) })
                ?.let { "#%08x".format(it.integer) }
            ClassKind.INSTANT -> text?.let {
                runCatching {
                    LocalDateTime.ofInstant(Instant.parse(it), ZoneId.systemDefault())
                        .format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                }.getOrDefault(it)
            }
            ClassKind.ENTITY_REF -> entityId?.let { "${it.index}-${it.generation}" }
            ClassKind.VEC_3 -> vec3?.let { "[x: ${it.x}, y: ${it.y}, z: ${it.z}]" }
            ClassKind.VEC_2 -> vec2?.let { "[x: ${it.x}, y: ${it.y}]" }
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
        ClassKind.STRING -> "String"
        ClassKind.CHAR -> "Char"
        ClassKind.INT -> "Int"
        ClassKind.DOUBLE -> "Double"
        ClassKind.FLOAT -> "Float"
        ClassKind.BOOL -> "Boolean"
        ClassKind.UUID -> "UUID"
        ClassKind.ID -> "Id"
        ClassKind.ENTITY_REF -> "Entity"
        ClassKind.INSTANT -> "Timestamp"
        ClassKind.COLOR -> "Color"
        ClassKind.VEC_3 -> "Vec3"
        ClassKind.VEC_2 -> "Vec2"
    }

    PropertyTypeDescriptor.Unknown -> "unknown"
}
