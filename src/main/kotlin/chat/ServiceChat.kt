package org.lain.engine.chat

import org.lain.engine.player.EnginePlayer
import org.lain.engine.player.PlayerId
import org.lain.engine.script.EngineId
import org.lain.engine.server.EngineServer
import org.lain.engine.util.Color
import org.lain.engine.util.LRUCache
import org.lain.engine.util.Timestamp
import org.lain.engine.util.math.Pos
import org.lain.engine.util.math.roundToInt
import org.lain.engine.world.World
import kotlin.random.Random

data class HistoryChatMessage(val author: PlayerId, val content: String)

class ServiceChat(private val server: EngineServer) {
    private var channelsMap = mapOf<ChatPipelineId, ServiceChatChannel>()
    val settings get() = server.globals.chatSettings
    val history = LRUCache<MessageId, HistoryChatMessage>(200)

    fun onSettingsUpdated(settings: ServiceChatSettings) {
        val playerSynchronizationRadius = server.globals.playerSynchronizationRadius
        settings.channels.map {
            if (it.typeIndicatorRange != null && it.typeIndicatorRange > playerSynchronizationRadius) {
                CHAT_LOGGER.warn(
                    "Радиус распространения набора сообщения канала ${it.id} превышает допустимое значение и был сброшен: ${it.typeIndicatorRange} -> $playerSynchronizationRadius"
                )
                it.copy(typeIndicatorRange = playerSynchronizationRadius)
            } else {
                null
            }
        }
        channelsMap = settings.channels.associateBy { ChatPipelineId(EngineId(it.id.value)) }
    }

    fun getChannel(id: ChatPipelineId): ServiceChatChannel? {
        return channelsMap[id]
    }

    fun processMessage(message: IncomingMessage) {
        val time = Timestamp()
        message.channel.processMessage(message.content, message.source)
        message.log(time.timeElapsed())
    }

    fun processMessage(
        channel: ServiceChatChannel,
        source: MessageSource,
        content: String,
    ) {
        val start = System.currentTimeMillis()
        channel.processMessage(content, source)
        val end = System.currentTimeMillis()
        logMessage(source, content, end - start)
    }

    private fun filterNearestPlayers(
        world: MessageSource.World,
        pos: Pos,
        radius: Int,
        players: List<MessageSource.Player> = world.players.values.toList(),
    ): List<MessageSource.Player> {
        return players.filter { it.pos.squaredDistanceTo(pos) <= radius*radius }
    }

    fun ServiceChatChannel.processMessage(content: String, source: MessageSource) {
        val sourceWorld = source.world
        val sourcePos = source.position

        val id = MessageId.next()

        // Распространяем сообщение
        // Акустики нет - сообщение нельзя обработать
        val acoustic = messagePropagation ?: return
        val recipients = mutableListOf<MessageSource.Player>()

        source.author.player?.let { recipients.add(it) }

        recipients.addAll(
            when (acoustic) {
                is MessagePropagation.Distance ->
                    sourcePos?.let { filterNearestPlayers(source.world, sourcePos, acoustic.radius) }.orEmpty()
                is MessagePropagation.Global -> sourceWorld.players.values
            }
        )

        if (acoustic == MessagePropagation.Global) {
            recipients.addAll(sourceWorld.players.values)
        }

        // Рассылаем сообщение получателям и следящим игрокам, до которых сообщение не дошло
        recipients
            .distinct()
            .filter {
                val isMentioned = mentions && hasMention(it, content)
                isMentioned || (
                    (it == source.player || it.readPermission) &&
                        (!spectator || it.isSpectating)
                )
            }
            .forEach {
                sendMessage(it, content, source, this, id = id)
            }

        source.world.players.values
            .filter { it !in recipients && it.chatOperator && it != source.player && (!spectator || it.isSpectating) }
            .forEach { sendSpyMessage(content, source, this, it, id = id) }

        source.player?.let { history[id] = HistoryChatMessage(it.id, content) }
    }

    private fun sendSpyMessage(
        content: String,
        source: MessageSource,
        originalChannel: ServiceChatChannel,
        recipient: MessageSource.Player,
        id: MessageId
    ) {
        sendMessage(
            recipient,
            content,
            source,
            originalChannel,
            background = originalChannel.background,
            notify = originalChannel.notify,
            isSpy = true,
            id = id,
        )
    }

    fun sendMessage(
        recipient: MessageSource.Player,
        text: String,
        source: MessageSource,
        channel: ServiceChatChannel,
        mention: Boolean = hasMention(recipient, text),
        isSpy: Boolean = false,
        notify: Boolean = channel.notify,
        head: Boolean = showHeads(source.player, channel),
        placeholders: Map<String, String> = getDefaultPlaceholders(recipient, source),
        background: Color? = channel.background,
        id: MessageId = MessageId.next()
    )  {
        server.handler.deliverServiceMessage(
            recipient,
            ProcessedServiceMessage(
                text,
                source,
                channel.id,
                mention,
                notify,
                placeholders,
                isSpy,
                head,
                background,
                id
            )
        )
    }

    private fun hasMention(ofPlayer: MessageSource.Player, text: String): Boolean {
        return text.contains("@${ofPlayer.userName}")
    }

    private fun showHeads(player: MessageSource.Player?, channel: ServiceChatChannel): Boolean {
        return (player?.chatHeadsEnabled ?: true) && channel.heads
    }

    private fun getDefaultPlaceholders(
        recipient: MessageSource.Player,
        source: MessageSource,
    ): Map<String, String> {
        val player = source.player
        val author = source.author
        val placeholders = mutableMapOf(
            "author_username" to (player?.userName ?: ""),
            "author_name" to author.name,
            "author_pos" to (source.position?.let { "${it.x} ${it.y} ${it.z}" } ?: ""),
            "recipient_username" to recipient.userName,
            "recipient_name" to recipient.displayNameMiniMessage,
            "random-100" to roundToInt(Random(source.time.timeMillis).nextFloat() * 100f).toString()
        )

        return placeholders
    }

    private fun IncomingMessage.log(time: Long? = null) {
        logMessage(source, content, time)
    }

    private fun logMessage(source: MessageSource, content: String, time: Long? = null) {
        val author = source.player
            ?.let { player ->
                val builder = StringBuilder()
                val displayName = player.displayName
                val username = player.userName
                builder.append(displayName)
                if (displayName != username) builder.append(" ($username)")
                builder.toString()
            }
            ?: run {
                val builder = StringBuilder()
                builder.append("Source ")
                builder.append(source.world.id)
                source.position?.let { builder.append(it) }
                builder.toString()
            }
        val time = time?.let { " ($it мс.)" } ?: ""
        CHAT_LOGGER.info("[$author] $content$time")
    }

    fun processSystemMessage(content: String, world: World) {
        processMessage(ServiceChatChannel.SYSTEM, MessageSource.getSystem(world), content)
    }
}

fun EnginePlayer.sendSystemMessage(text: String) {
    world.server!!.chat.sendMessage(
        messageSource(ServiceChatChannel.SYSTEM),
        text,
        MessageSource.getSystem(world),
        ServiceChatChannel.SYSTEM,
    )
}
