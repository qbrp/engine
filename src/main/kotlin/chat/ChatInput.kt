package org.lain.engine.chat

import org.lain.cyberia.ecs.Component
import org.lain.cyberia.ecs.iterate
import org.lain.engine.player.EnginePlayer
import org.lain.engine.script.CallbackType
import org.lain.engine.script.SBool
import org.lain.engine.script.ScriptContext
import org.lain.engine.server.EngineServer
import org.lain.engine.util.text.TextNode
import org.lain.engine.util.text.asString
import org.lain.engine.world.World

data class ChatInputEvent(
    val player: EnginePlayer,
    val pipeline: ChatPipeline,
    val text: TextNode
) : Component

fun World.tickChatInputSystem(server: EngineServer) {
    iterate<ChatInputEvent> { _, (player, pipeline, text) ->
        val dispatched = server.callbacks.of(CallbackType.CHAT_INPUT)
            ?.execute(ScriptContext.ChatInput(player, text, pipeline))
            ?.getOrNull()?.value ?: false
        if (!dispatched) {
            val channel = server.chat.getChannel(pipeline.id) ?: return@iterate
            server.chat.processMessage(
                IncomingMessage(
                    text.asString(),
                    channel,
                    MessageSource.getPlayer(player, channel)
                )
            )
        }
    }
}