package org.lain.engine.util.property

import org.lain.engine.data.BoolVariant
import org.lain.engine.data.DictionaryVariant
import org.lain.engine.data.ListVariant
import org.lain.engine.data.Nil
import org.lain.engine.data.ObjectRef
import org.lain.engine.data.ScalarVariant
import org.lain.engine.data.StringVariant
import org.lain.engine.data.TaggedVariant
import org.lain.engine.data.Uuid
import org.lain.engine.data.Variant
import org.lain.engine.data.decode
import org.lain.engine.data.requireBool
import org.lain.engine.data.requireDouble
import org.lain.engine.data.requireFloat
import org.lain.engine.data.requireInt
import org.lain.engine.data.requireLong
import org.lain.engine.data.requireString
import org.lain.engine.script.InputType
import org.lain.engine.util.Color
import org.lain.engine.util.collectionTypeArgumentOrNull
import org.lain.engine.util.mapTypeArgumentsOrNull
import org.lain.engine.util.propertyClassifier
import java.util.UUID
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.full.isSubclassOf
import kotlin.reflect.full.primaryConstructor

fun Variant.decodeTyped(expectedType: KType): Any? {
    return when (this) {
        is ScalarVariant -> decodeTyped(expectedType)
        is DictionaryVariant -> decodeTyped(expectedType)
        is ListVariant -> decodeTyped(expectedType)
        is ObjectRef -> value
        is TaggedVariant -> decode()
        Nil -> null
    }
}

fun ScalarVariant.decodeTyped(expectedType: KType): Any {
    val classifier = expectedType.classifier as KClass<*>
    return when {
        classifier == UUID::class -> UUID.fromString(requireString())
        classifier == Uuid::class -> Uuid(UUID.fromString(requireString()))
        classifier == Color::class -> Color(requireInt())
        classifier == Float::class -> requireFloat()
        classifier == Double::class -> requireDouble()
        classifier == String::class -> requireString()
        classifier == Int::class -> requireInt()
        classifier == Long::class -> requireLong()
        classifier == Short::class -> requireLong()
        classifier == Boolean::class -> requireBool()
        classifier == Char::class -> requireString()[0]
        classifier.isSubclassOf(Enum::class) -> decodeEnum(expectedType)
        else -> decode()
    }
}

fun ScalarVariant.decodeEnum(expectedType: KType): Enum<*> {
    val expectedClass = expectedType.propertyClassifier
    require(expectedClass.java.isEnum) { "$expectedClass is not an enum" }
    val value = requireString()
    return expectedClass.java.enumConstants
        .map { it as kotlin.Enum<*> }
        .firstOrNull { it.name == value }
        ?: error("Enum constant $value does not exist in $expectedClass")
}

fun DictionaryVariant.decodeTyped(expectedType: KType): Any {
    val kclass = expectedType.classifier as? KClass<*>
        ?: error("$expectedType is not a concrete class")
    
    return if (kclass.isSubclassOf(Map::class)) {
        val typeArguments = expectedType.mapTypeArgumentsOrNull()
            ?: error("$expectedType is not a map")
        val keyType = typeArguments.first
            ?: error("$expectedType does not have a concrete key type")
        val valueType = typeArguments.second
            ?: error("$expectedType does not have a concrete value type")
        val entriesJvm = entries.map { (key, value) ->
            key.decodeTyped(keyType) to value.decodeTyped(valueType)
        }.toMap()
        when (expectedType.classifier) {
            MutableMap::class -> entriesJvm.toMutableMap()
            Map::class -> entriesJvm.toMap()
            else -> entriesJvm
        }
    } else {
        val constructor = kclass.primaryConstructor
            ?: error("$kclass has no primary constructor")
        constructor.callBy(
            entries.map { (field, value) ->
                val property = constructor.parameters.first { it.name == field.requireString() }
                property to value.decodeTyped(property.type)
            }.toMap()
        )
    }
}

fun ListVariant.decodeTyped(expectedType: KType): Any {
    val elementType = expectedType.collectionTypeArgumentOrNull()
        ?: error("$expectedType is not a collection with a concrete element type")
    val values = values.map { it.decodeTyped(elementType) }
    return when (expectedType.classifier) {
        MutableList::class,
        MutableCollection::class -> values.toMutableList()
        List::class,
        Collection::class -> values.toList()
        else -> values
    }
}
