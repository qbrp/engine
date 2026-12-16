package org.lain.engine.data

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.modules.SerializersModule
import org.lain.engine.world.ImmutableVoxelPos
import org.lain.engine.world.WorldId

@Serializable
@SerialName("org.lain.engine.data.PersistentId")
private sealed interface LegacyPersistentId {
    @Serializable
    @SerialName("org.lain.engine.data.CustomPersistentId")
    data class Custom(val id: String) : LegacyPersistentId

    @Serializable
    @SerialName("org.lain.engine.data.Uuid")
    data class Uuid(val javaUuid: String) : LegacyPersistentId

    @Serializable
    @SerialName("org.lain.engine.data.VoxelPosId")
    data class Voxel(val world: WorldId, val pos: ImmutableVoxelPos) : LegacyPersistentId
}

internal object LegacyPersistentIdSerializer : KSerializer<PersistentId> {
    override val descriptor = LegacyPersistentId.serializer().descriptor

    override fun deserialize(decoder: Decoder): PersistentId = PersistentId(
        when (val value = decoder.decodeSerializableValue(LegacyPersistentId.serializer())) {
            is LegacyPersistentId.Custom -> value.id
            is LegacyPersistentId.Uuid -> value.javaUuid
            is LegacyPersistentId.Voxel -> "${value.world}:${value.pos.toShortString()}"
        }
    )

    override fun serialize(encoder: Encoder, value: PersistentId) = encoder.encodeString(value.value)
}

internal val LEGACY_PERSISTENT_ID_SERIALIZERS = SerializersModule {
    contextual(PersistentId::class, LegacyPersistentIdSerializer)
}
