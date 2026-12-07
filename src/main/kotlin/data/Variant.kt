package org.lain.engine.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.lain.engine.script.EngineId

@Serializable
sealed interface Variant

@Serializable
sealed interface ScalarVariant : Variant

@Serializable
sealed interface CompositeVariant : Variant

@Serializable
@SerialName("number")
data class NumVariant(val value: Double) : ScalarVariant

@Serializable
@SerialName("int")
data class IntVariant(val value: Long) : ScalarVariant {
    constructor(value: Int) : this(value.toLong())
}

@Serializable
@SerialName("string")
data class StringVariant(val value: String) : ScalarVariant

@Serializable
@SerialName("bool")
data class BoolVariant(val value: Boolean) : ScalarVariant

@Serializable
@SerialName("id")
data class IdVariant(val value: String) : ScalarVariant {
    fun toEngineId() = EngineId.parse(value)
}

@Serializable
@SerialName("table")
data class DictionaryVariant(val entries: Map<Variant, Variant>) : CompositeVariant

@Serializable
@SerialName("list")
data class ListVariant(val values: List<Variant>) : CompositeVariant

@Serializable
@SerialName("tagged")
data class TaggedVariant(
    val id: VariantTag,
    val value: Variant
) : Variant

@Serializable
@JvmInline
value class VariantTag(val value: String)

@Serializable
@SerialName("nil")
object Nil : Variant

data class ObjectRef(val value: Any) : Variant