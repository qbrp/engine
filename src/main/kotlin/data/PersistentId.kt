package org.lain.engine.data

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import org.lain.cyberia.ecs.Component
import org.lain.cyberia.ecs.EntityId
import org.lain.cyberia.ecs.ReadComponentAccess
import org.lain.cyberia.ecs.requireComponent
import org.lain.engine.util.ecs.componentType
import java.util.*

@Serializable
data class PersistentIdComponent(val id: PersistentId) : Component {
    companion object {
        val TYPE = componentType<PersistentIdComponent>()
    }
}

context(read: ReadComponentAccess)
fun EntityId.persistentId() = requireComponent<PersistentIdComponent>().id

/**
 * Уникальный в пределах мира идентификатор сущности, используемый для её индексации с диска и при передачи по сети.
 *  */
@Serializable(with = PersistentIdSerializer::class)
@JvmInline
value class PersistentId(val value: String) {
    override fun toString(): String = value

    companion object {
        fun random(): PersistentId = PersistentId(UUID.randomUUID().toString())
    }
}

@Serializable
class Uuid internal constructor(
    @Serializable(with = JavaUuidSerializer::class) val javaUuid: UUID
) {
    override fun equals(other: Any?): Boolean {
        return other is Uuid && other.javaUuid == javaUuid
    }
    override fun hashCode(): Int {
        return javaUuid.hashCode()
    }

    override fun toString(): String {
        return javaUuid.toString()
    }

    companion object {
        fun next(): Uuid = Uuid(UUID.randomUUID())
        fun from(string: String): Uuid = Uuid(UUID.fromString(string))
    }
}

object JavaUuidSerializer : KSerializer<UUID> {
    override val descriptor = PrimitiveSerialDescriptor("UUID", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): UUID {
        return UUID.fromString(decoder.decodeString())
    }

    override fun serialize(encoder: Encoder, value: UUID) {
        encoder.encodeString(value.toString())
    }
}

fun persistentId(value: String) = PersistentId(value)
