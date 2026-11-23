package org.lain.engine.chat

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import org.lain.engine.mc.displayNameMiniMessage
import org.lain.engine.player.*
import org.lain.engine.util.Color
import org.lain.engine.util.Timestamp
import org.lain.engine.util.math.ImmutableEVec3
import org.lain.engine.util.math.snapshot
import org.lain.engine.world.World
import org.lain.engine.world.WorldId
import org.lain.engine.world.pos
import java.util.*

fun EnginePlayer.messageSource(channel: ServiceChatChannel): MessageSource.Player = with(world) {
    with(entity) {
        MessageSource.Player(
            this@messageSource.id,
            pos().snapshot(),
            isSpectating,
            chatHeadsEnabled,
            displayNameString(),
            displayNameMiniMessage,
            username(),
            isChannelAvailableToRead(channel),
            isChannelAvailableToWrite(channel),
            isChatOperator
        )
    }
}

fun World.messageSource(channel: ServiceChatChannel) = MessageSource.World(id, players.associateBy { it.id }.mapValues { (_, player) -> player.messageSource(channel) })

@Serializable
data class MessageAuthor(
    val name: String,
    val player: MessageSource.Player? = null,
)

@Serializable
data class MessageSource(
    val world: World,
    val author: MessageAuthor,
    val time: Timestamp,
    val position: ImmutableEVec3? = null,
) {
    val player
        get() = author.player
    val speech
        get() = player != null

    @Serializable
    data class World(val id: WorldId, val players: Map<PlayerId, Player>)

    @Serializable
    data class Player(
        val id: PlayerId,
        val pos: ImmutableEVec3,
        val isSpectating: Boolean,
        val chatHeadsEnabled: Boolean,
        val displayName: String,
        val displayNameMiniMessage: String,
        val userName: String,
        val readPermission: Boolean,
        val writePermission: Boolean,
        val chatOperator: Boolean
    )

    companion object {
        fun getSystem(
            world: org.lain.engine.world.World,
            time: Long = System.currentTimeMillis()
        ): MessageSource {
            return getWorld(world, "Система", ServiceChatChannel.SYSTEM, time=time)
        }

        fun getWorld(
            world: org.lain.engine.world.World,
            author: String,
            channel: ServiceChatChannel,
            pos: ImmutableEVec3? = null,
            time: Long = System.currentTimeMillis()
        ): MessageSource {
            return MessageSource(world.messageSource(channel), MessageAuthor(author), Timestamp(time), pos)
        }

        fun getPlayer(
            player: EnginePlayer,
            channel: ServiceChatChannel,
            time: Long = System.currentTimeMillis()
        ): MessageSource = with(player.world) {
            return MessageSource(
                player.world.messageSource(channel),
                MessageAuthor(player.displayNameMiniMessage, player.messageSource(channel)),
                Timestamp(time),
                ImmutableEVec3(player.entity.pos())
            )
        }
    }
}

@JvmInline
@Serializable(with = MessageIdSerializer::class)
value class MessageId(val value: UUID) {
    companion object {
        fun next() = MessageId(UUID.randomUUID())
    }
}

object MessageIdSerializer : KSerializer<MessageId> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("MessageId", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: MessageId) {
        encoder.encodeString(value.value.toString())
    }

    override fun deserialize(decoder: Decoder): MessageId {
        val uuid = UUID.fromString(decoder.decodeString())
        return MessageId(uuid)
    }
}

/**
 * Сообщение, поступающее в чат на обработку.
 * Содержит сырой неформатированный текст и обязательную ссылку на источник.
 */
data class IncomingMessage(
    val content: String,
    val channel: ServiceChatChannel,
    val source: MessageSource
)

@Serializable
data class ProcessedServiceMessage(
    val text: String,
    val source: MessageSource,
    val channel: ChatChannelId,
    val mentioned: Boolean = false,
    val notify: Boolean = false,
    val placeholders: Map<String, String> = mapOf(),
    val spied: Boolean = false,
    val head: Boolean = false,
    val color: Color? = null,
    val id: MessageId
)