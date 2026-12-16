package org.lain.engine.client.render.ui.property

import org.lain.engine.data.*
import org.lain.engine.util.property.PropertyTypeDescriptor
import org.lain.engine.util.property.PropertyValue
import org.lain.engine.util.property.ClassKind
import org.lain.engine.util.Color
import org.lain.engine.util.math.Vec2
import org.lain.engine.util.math.Vec3
import org.lain.engine.util.property.PropertyCompound
import org.lain.engine.util.property.PropertyPathDto
import org.lain.engine.util.property.PropertyTypeDescriptorId
import org.lain.engine.util.property.PropertyValue.*

context(editor: PropertyEditor)
// Variant описывает представление значения; смысл общих представлений задаёт дескриптор.
internal fun PropertyTypeDescriptor.resolveValueType(value: Variant?): PropertyTypeDescriptor = when (this) {
    is PropertyTypeDescriptor.Nullable -> editor.resolveType(valueTypeId).resolveValueType(value)
    PropertyTypeDescriptor.Unknown -> {
        val kind = when (value) {
            is BoolVariant -> ClassKind.BOOL
            is IntVariant -> ClassKind.INT
            is NumVariant -> ClassKind.DOUBLE
            is StringVariant -> ClassKind.STRING
            is IdVariant -> ClassKind.ID
            is TaggedVariant -> when (value.id.value) {
                "id" -> ClassKind.ID
                "entity_id" -> ClassKind.ENTITY_REF
                "instant" -> ClassKind.INSTANT
                "color" -> ClassKind.COLOR
                else -> null
            }

            else -> null
        }
        kind?.let { PropertyTypeDescriptor.Scalar(it) } ?: PropertyTypeDescriptor.Unknown
    }

    else -> this
}

internal fun PropertyValue?.variantOrNull(): Variant? = when (this) {
    is PropertyValue.Scalar -> value
    is PropertyValue.Tagged -> value
    else -> null
}

internal fun Variant.untagged(): Variant = when (this) {
    is TaggedVariant -> value.untagged()
    else -> this
}

internal fun Variant.numberOrNull(): Number? = when (val value = untagged()) {
    is IntVariant -> value.value
    is NumVariant -> value.value
    else -> null
}

internal fun Variant.textOrNull(): String? = when (val value = untagged()) {
    is StringVariant -> value.value
    is IdVariant -> value.value
    else -> null
}

internal fun Variant.decoded() = runCatching { if (this is TaggedVariant) decode() else null }.getOrNull()

context(editor: PropertyEditor)
fun PropertyTypeDescriptor.emptyValue(id: PropertyTypeDescriptorId, path: PropertyPathDto): PropertyValue? =
    when (this) {
        is PropertyTypeDescriptor.Scalar -> when (kind) {
            ClassKind.STRING -> Scalar(StringVariant(""))
            ClassKind.CHAR -> Scalar(StringVariant(""))
            ClassKind.INT -> Scalar(IntVariant(0))
            ClassKind.DOUBLE -> Scalar(NumVariant(0.0))
            ClassKind.FLOAT -> Scalar(NumVariant(0.0))
            ClassKind.BOOL -> Scalar(BoolVariant(false))
            ClassKind.ID -> Scalar(IdVariant("namespace/local"))
            ClassKind.COLOR -> Tagged(Color.WHITE.encodeToTaggedVariant())
            ClassKind.ENTITY_REF -> null
            ClassKind.INSTANT -> null
            ClassKind.UUID -> null
            ClassKind.VEC_3 -> Tagged(Vec3(0f).encodeToTaggedVariant())
            ClassKind.VEC_2 -> Tagged(Vec2(0f).encodeToTaggedVariant())
        }

        is PropertyTypeDescriptor.Enum -> values.firstOrNull()?.let { Scalar(StringVariant(it)) }
        is PropertyTypeDescriptor.Record -> {
            Reference(
                editor.addCompound(
                    PropertyCompound.Record(
                        fields.associate {
                            val type = editor.tree.types[it.type] ?: PropertyTypeDescriptor.Unknown
                            val fieldPath = path.withSegment(PropertyPathDto.Segment.Field(it.name))
                            it.name to editor.addProperty(type.emptyValue(it.type, fieldPath), fieldPath, it.type)
                        }
                    ),
                    id
                )
            )
        }

        else -> null
    }
