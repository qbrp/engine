package org.lain.engine.client.chat

import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import org.lain.engine.chat.ChatPipeline
import org.lain.engine.chat.ChatPipelineId
import org.lain.engine.client.GameSession
import org.lain.engine.client.mc.parseMiniMessageClient
import org.lain.engine.client.render.player.getSkin
import org.lain.engine.client.script.ClientCallbacks
import org.lain.engine.client.script.ClientScriptContext
import org.lain.engine.client.script.LookTextureReference
import org.lain.engine.data.ObjectRef
import org.lain.engine.data.Nil
import org.lain.engine.data.StringVariant
import org.lain.engine.data.DictionaryVariant
import org.lain.engine.data.Variant
import org.lain.engine.player.EnginePlayer
import org.lain.engine.player.PlayerId
import org.lain.engine.script.*
import org.slf4j.LoggerFactory

data class TypingIndicatorEntry(
    val text: String,
    val head: LookTextureReference,
)

data class TypingPlayer(
    val id: PlayerId,
    val head: ResourceLocation?,
    val name: Component,
    val pipeline: ChatPipeline
) {
    override fun equals(other: Any?): Boolean {
        return other is TypingPlayer && id == other.id
    }

    override fun hashCode(): Int {
        return id.hashCode()
    }
}

class TypingPlayers(private val gameSession: GameSession) {
    private val chatManager get() = gameSession.chat
    private val onlinePlayers get() = gameSession.onlinePlayers
    private val typing = mutableMapOf<PlayerId, TypingPlayer>()

    fun list(): Collection<TypingPlayer> = typing.values

    fun start(player: PlayerId, pipelineId: ChatPipelineId) {
        typing.remove(player)
        if (player == gameSession.mainPlayer.id && !gameSession.client.developerMode) return

        val pipeline = chatManager.pipelines[pipelineId] ?: return
        val enginePlayer = gameSession.playerStorage.get(player)
        val result = gameSession.simulation.callbacks.of(ClientCallbacks.TYPING_INDICATOR_ENTRY_RESOLVE)
            ?.execute(ClientScriptContext.TypingIndicatorEntryResolving(pipeline, player, enginePlayer))
        val entry = if (result is ExecutionResult.Success) {
            try {
                val resolved = result.value.toTypingIndicatorEntry() ?: return
                TypingPlayer(player, resolved.head.texture, resolved.text.parseMiniMessageClient(), pipeline)
            } catch (e: Exception) {
                LOGGER.warn("Неправильный результат обработчика индикатора набора для игрока $player", e)
                defaultEntry(player, enginePlayer, pipeline)
            }
        } else {
            defaultEntry(player, enginePlayer, pipeline)
        }
        if (entry != null) typing[player] = entry
    }

    private fun defaultEntry(player: PlayerId, enginePlayer: EnginePlayer?, pipeline: ChatPipeline): TypingPlayer? {
        val onlinePlayer = onlinePlayers.get(player) ?: return null
        val texture = enginePlayer?.getSkin()?.texture
        val name = Component.literal(onlinePlayer.username.value)
        return TypingPlayer(player, texture, name, pipeline)
    }

    fun stop(player: PlayerId) {
        typing.remove(player)
    }

    companion object {
        private val LOGGER = LoggerFactory.getLogger("Engine Typing Indicator")
    }
}

internal fun Variant.toTypingIndicatorEntry(): TypingIndicatorEntry? {
    if (this === Nil) return null
    require(this is DictionaryVariant) { "Обработчик индикатора набора должен вернуть таблицу или nil" }
    val text = (entries[StringVariant("text")] as? StringVariant)?.value
    requireNotNull(text) { "Поле text индикатора набора должно быть строкой" }
    val head = (entries[StringVariant("head")] as? ObjectRef)?.value as? LookTextureReference
    requireNotNull(head) { "Поле head индикатора набора должно быть LookTextureReference" }
    return TypingIndicatorEntry(text, head)
}
