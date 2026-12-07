package org.lain.engine.util.property

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.lain.engine.data.ScalarVariant
import org.lain.engine.data.TaggedVariant

@JvmInline
@Serializable
value class PropertyReference(val value: Int)

@Serializable
sealed class PropertyValue {
    @Serializable
    @SerialName("ref")
    data class Reference(val objectId: PropertyReference) : PropertyValue()

    @Serializable
    @SerialName("scalar")
    data class Scalar(val value: ScalarVariant) : PropertyValue()

    @Serializable
    @SerialName("tagged")
    data class Tagged(val value: TaggedVariant) : PropertyValue()
}
