package org.lain.engine.util.property

import kotlinx.serialization.Serializable
import org.lain.cyberia.ecs.EntityId
import org.lain.engine.data.Uuid as EngineUuid
import org.lain.engine.player.EnginePlayer
import org.lain.engine.player.PlayerPhysics
import org.lain.engine.script.EngineId
import org.lain.engine.data.BoolVariant
import org.lain.engine.data.IdVariant
import org.lain.engine.data.IntVariant
import org.lain.engine.data.NumVariant
import org.lain.engine.data.StringVariant
import org.lain.engine.util.Color
import org.lain.engine.util.collectionTypeArgumentOrNull
import org.lain.engine.util.constructorProperties
import org.lain.engine.util.mapTypeArgumentsOrNull
import org.lain.engine.util.math.EVec3
import org.lain.engine.util.math.Vec2
import org.lain.engine.util.valueClassProperty
import org.lain.engine.util.property.PropertyTypeDescriptor.Collection
import org.lain.engine.util.property.PropertyTypeDescriptor.Enum
import org.lain.engine.util.property.PropertyTypeDescriptor.Map
import org.lain.engine.util.property.PropertyTypeDescriptor.Nullable
import org.lain.engine.util.property.PropertyTypeDescriptor.Scalar
import java.time.Instant
import java.util.UUID
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.full.isSubclassOf
import kotlin.reflect.full.primaryConstructor
import kotlin.reflect.full.starProjectedType
import kotlin.reflect.full.withNullability

@Serializable
@JvmInline
value class PropertyTypeDescriptorId(val value: Int)

@Serializable
sealed interface PropertyTypeDescriptor {
    @Serializable
    data class Scalar(val kind: ClassKind) : PropertyTypeDescriptor

    @Serializable
    data class Record(
        val name: String,
        val fields: List<Field>,
    ) : PropertyTypeDescriptor {
        @Serializable
        data class Field(
            val name: String,
            val type: PropertyTypeDescriptorId,
            val optional: Boolean,
        )
    }

    @Serializable
    data class Collection(
        val elementType: PropertyTypeDescriptorId,
    ) : PropertyTypeDescriptor

    @Serializable
    data class Map(
        val keyType: PropertyTypeDescriptorId,
        val valueType: PropertyTypeDescriptorId,
    ) : PropertyTypeDescriptor

    @Serializable
    data class Enum(
        val name: String,
        val values: List<String>,
    ) : PropertyTypeDescriptor

    @Serializable
    data class Nullable(
        val valueTypeId: PropertyTypeDescriptorId,
    ) : PropertyTypeDescriptor

    @Serializable
    data object Unknown : PropertyTypeDescriptor
}

context(ctx: PropertyTreeBuilder)
fun KType.registerTypeDescriptor(): PropertyTypeDescriptorId {
    if (isMarkedNullable) {
        return ctx.type(this) { Nullable(withNullability(false).registerTypeDescriptor()) }
    }

    val typeClass = classifier as? KClass<*> ?: return ctx.unknownType()

    return when {
        typeClass.isValue && typeClass != Color::class -> {
            val valueClassPropertyType = typeClass.valueClassProperty().returnType
            valueClassPropertyType.registerTypeDescriptor()
        }

        typeClass.isSubclassOf(kotlin.collections.Map::class) -> {
            val (keyType, valueType) = mapTypeArgumentsOrNull() ?: (null to null)
            ctx.type(this) {
                Map(
                    keyType = keyType?.registerTypeDescriptor() ?: ctx.unknownType(),
                    valueType = valueType?.registerTypeDescriptor() ?: ctx.unknownType(),
                )
            }
        }

        typeClass.isSubclassOf(kotlin.collections.Collection::class) -> {
            val elementType = collectionTypeArgumentOrNull()
            ctx.type(this) {
                Collection(
                    elementType = elementType?.registerTypeDescriptor() ?: ctx.unknownType(),
                )
            }
        }

        typeClass.java.isEnum ->
            ctx.type(this) {
                Enum(
                    typeClass.qualifiedName ?: typeClass.simpleName ?: "<anonymous>",
                    typeClass.java.enumConstants.map { (it as kotlin.Enum<*>).name }
                )
            }

        typeClass == String::class -> ctx.type(this) { Scalar(ClassKind.STRING) }
        typeClass == Char::class -> ctx.type(this) { Scalar(ClassKind.CHAR) }
        typeClass == Boolean::class -> ctx.type(this) { Scalar(ClassKind.BOOL) }
        typeClass == Int::class -> ctx.type(this) { Scalar(ClassKind.INT) }
        typeClass == Double::class -> ctx.type(this) { Scalar(ClassKind.DOUBLE) }
        typeClass == Float::class -> ctx.type(this) { Scalar(ClassKind.FLOAT) }
        typeClass == UUID::class || typeClass == EngineUuid::class -> ctx.type(this) { Scalar(ClassKind.UUID) }
        typeClass == EngineId::class -> ctx.type(this) { Scalar(ClassKind.ID) }
        typeClass == EntityId::class -> ctx.type(this) { Scalar(ClassKind.ENTITY_REF) }
        typeClass == Instant::class -> ctx.type(this) { Scalar(ClassKind.INSTANT) }
        typeClass == Color::class -> ctx.type(this) { Scalar(ClassKind.COLOR) }
        typeClass == EVec3::class -> ctx.type(this) { Scalar(ClassKind.VEC_3) }
        typeClass == Vec2::class -> ctx.type(this) { Scalar(ClassKind.VEC_2) }
        typeClass == EnginePlayer::class || typeClass == PlayerPhysics::class -> ctx.unknownType()

        else -> typeClass.recordDescriptor(this)
    }
}

context(ctx: PropertyTreeBuilder)
private fun KClass<*>.recordDescriptor(type: KType): PropertyTypeDescriptorId {
    val parameters = primaryConstructor
        ?.parameters
        ?.associateBy { it.name }
        .orEmpty()

    return ctx.type(type) {
        PropertyTypeDescriptor.Record(
            name = qualifiedName ?: simpleName ?: "<anonymous>",
            fields = constructorProperties().map { property ->
                val propertyType = property.returnType
                PropertyTypeDescriptor.Record.Field(
                    name = property.name,
                    type = propertyType.registerTypeDescriptor(),
                    optional = parameters[property.name]?.isOptional == true,
                )
            },
        )
    }
}

context(ctx: PropertyTreeBuilder)
fun ScriptValueBinding.inspectionTypeDescriptorId(): PropertyTypeDescriptorId {
    return when (this) {
        is ScriptValueBinding.Table -> {
            val unknownTypeId = ctx.unknownType()
            ctx.type(Map(unknownTypeId, unknownTypeId))
        }

        is ScriptValueBinding.List -> ctx.type(
            Collection(ctx.unknownType())
        )

        is ScriptValueBinding.Primitive -> ctx.type(
            Scalar(
                when (value) {
                    is BoolVariant -> ClassKind.BOOL
                    is IntVariant -> ClassKind.INT
                    is NumVariant -> ClassKind.DOUBLE
                    is StringVariant -> ClassKind.STRING
                    is IdVariant -> ClassKind.ID
                }
            )
        )

        is ScriptValueBinding.Jvm -> value::class.starProjectedType.registerTypeDescriptor()
        else -> ctx.unknownType()
    }
}
