package org.lain.engine.client.render.ui.property

import org.lain.engine.data.*
import org.lain.engine.util.property.PropertyTypeDescriptor
import org.lain.engine.util.property.PropertyValue
import org.lain.engine.util.property.ScalarKind

context(editor: PropertyEditor)
// Variant описывает представление значения; смысл общих представлений задаёт дескриптор.
internal fun PropertyTypeDescriptor.resolveValueType(value: Variant?): PropertyTypeDescriptor = when (this) {
    is PropertyTypeDescriptor.Nullable -> editor.resolveType(valueTypeId).resolveValueType(value)
    PropertyTypeDescriptor.Unknown -> {
        val kind = when (value) {
            is BoolVariant -> ScalarKind.BOOL
            is IntVariant -> ScalarKind.INT
            is NumVariant -> ScalarKind.DOUBLE
            is StringVariant -> ScalarKind.STRING
            is IdVariant -> ScalarKind.ID
            is TaggedVariant -> when (value.id.value) {
                "id" -> ScalarKind.ID
                "entity_id" -> ScalarKind.ENTITY_REF
                "instant" -> ScalarKind.INSTANT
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

fun PropertyTypeDescriptor.emptyValue(): PropertyValue? = when(this) {
    is PropertyTypeDescriptor.Scalar -> when(kind) {
        ScalarKind.STRING -> PropertyValue.Scalar(StringVariant(""))
        ScalarKind.CHAR -> PropertyValue.Scalar(StringVariant(""))
        ScalarKind.INT -> PropertyValue.Scalar(IntVariant(0))
        ScalarKind.DOUBLE -> PropertyValue.Scalar(NumVariant(0.0))
        ScalarKind.FLOAT -> PropertyValue.Scalar(NumVariant(0.0))
        ScalarKind.BOOL -> PropertyValue.Scalar(BoolVariant(false))
        ScalarKind.ID -> PropertyValue.Scalar(IdVariant("namespace/local"))
        ScalarKind.ENTITY_REF -> null
        ScalarKind.INSTANT -> null
        ScalarKind.UUID -> null
    }
    is PropertyTypeDescriptor.Enum -> values.firstOrNull()?.let { PropertyValue.Scalar(StringVariant(it)) }
    else -> null
}
