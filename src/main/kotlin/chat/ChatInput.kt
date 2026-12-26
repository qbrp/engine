package org.lain.engine.chat

import org.lain.cyberia.ecs.Component
import org.lain.cyberia.ecs.iterate
import org.lain.engine.player.EnginePlayer
import org.lain.engine.script.CallbackType
import org.lain.engine.script.ExecutionResult
import org.lain.engine.script.ScriptContext
import org.lain.engine.server.EngineServer
import org.lain.engine.server.Notification
import org.lain.engine.util.text.SpannedText
import org.lain.engine.util.text.TextNode
import org.lain.engine.world.World

data class ChatInputEvent(
    val player: EnginePlayer,
    val pipeline: ChatPipeline,
    val text: SpannedText
) : Component

fun World.tickChatInputSystem(server: EngineServer) {
    iterate<ChatInputEvent> { _, (player, pipeline, text) ->
        val result = server.callbacks.of(CallbackType.CHAT_INPUT)
            ?.execute(ScriptContext.ChatInput(player, text, pipeline))
        when(result) {
            is ExecutionResult.Failure -> server.handler.sendNotification(player, Notification.CHAT_ERROR)
            else -> {}
        }
    }
}
