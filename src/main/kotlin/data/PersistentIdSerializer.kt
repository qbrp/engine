package org.lain.engine.data

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

object PersistentIdSerializer : KSerializer<PersistentId> {
    override val descriptor = PrimitiveSerialDescriptor("org.lain.engine.data.PersistentId", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: PersistentId) = encoder.encodeString(value.value)

    @OptIn(ExperimentalSerializationApi::class)
    override fun deserialize(decoder: Decoder): PersistentId {
        if (decoder is JsonDecoder) {
            val element = decoder.decodeJsonElement()
            return if (element is JsonObject) {
                decoder.json.decodeFromJsonElement(LegacyPersistentIdSerializer, element)
            } else {
                PersistentId(decoder.json.decodeFromJsonElement(String.serializer(), element))
            }
        }
        // Старый CBOR выбирается при повторном чтении исходных байтов, до потребления этого значения.
        val legacy = decoder.serializersModule.getContextual(PersistentId::class)
        return legacy?.deserialize(decoder) ?: PersistentId(decoder.decodeString())
    }
}
