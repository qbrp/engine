package org.lain.engine.chat

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.util.*

@JvmInline
@Serializable(with = MessageIdSerializer::class)
value class MessageId(val value: String) {
    companion object {
        fun next() = MessageId(UUID.randomUUID().toString())
    }
}

object MessageIdSerializer : KSerializer<MessageId> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("MessageId", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: MessageId) {
        encoder.encodeString(value.value)
    }

    override fun deserialize(decoder: Decoder): MessageId {
        val uuid = decoder.decodeString()
        return MessageId(uuid)
    }
}
