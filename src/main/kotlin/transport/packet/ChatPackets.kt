package org.lain.engine.transport.packet

import kotlinx.serialization.Serializable
import org.lain.engine.chat.*
import org.lain.engine.player.EnginePlayer
import org.lain.engine.player.PlayerId
import org.lain.engine.transport.Endpoint
import org.lain.engine.transport.Packet
import org.lain.engine.util.text.TextNode

@Serializable
data class OutcomingChatMessagePacket(val message: ProcessedServiceMessage) : Packet

val CLIENTBOUND_CHAT_MESSAGE_ENDPOINT = Endpoint<OutcomingChatMessagePacket>()

@Serializable
data class ChatInputPacket(
    val text: TextNode,
    val pipeline: ChatPipelineId
) : Packet

val SERVERBOUND_CHAT_INPUT_ENDPOINT = Endpoint<ChatInputPacket>()

@Serializable
data class DeleteChatMessagePacket(val message: MessageId) : Packet

val SERVERBOUND_DELETE_CHAT_MESSAGE_ENDPOINT = Endpoint<DeleteChatMessagePacket>()

val CLIENTBOUND_DELETE_CHAT_MESSAGE_ENDPOINT = Endpoint<DeleteChatMessagePacket>()

@Serializable
data class ChatTypingStartPacket(val pipeline: ChatPipelineId) : Packet

val SERVERBOUND_CHAT_TYPING_START_ENDPOINT = Endpoint<ChatTypingStartPacket>()

@Serializable
object ChatTypingEndPacket : Packet

val SERVERBOUND_CHAT_TYPING_END_ENDPOINT = Endpoint<ChatTypingEndPacket>()

@Serializable
data class PlayerChatTypingStartPacket(val player: PlayerId, val pipelineId: ChatPipelineId) : Packet

val CLIENTBOUND_CHAT_TYPING_PLAYER_START_ENDPOINT = Endpoint<PlayerChatTypingStartPacket>("chat-typing-player-start")

@Serializable
data class PlayerChatTypingEndPacket(val player: PlayerId) : Packet

val CLIENTBOUND_CHAT_TYPING_PLAYER_END_ENDPOINT = Endpoint<PlayerChatTypingEndPacket>("chat-typing-player-end")