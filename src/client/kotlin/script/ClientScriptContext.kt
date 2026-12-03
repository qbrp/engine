package org.lain.engine.client.script

import org.lain.engine.chat.ChatPipeline
import org.lain.engine.client.GameSession
import org.lain.engine.item.EngineItem
import org.lain.engine.player.EnginePlayer
import org.lain.engine.player.PlayerId
import org.lain.engine.script.ScriptContext
import org.lain.engine.world.World

object ClientScriptContext {
    data class GameSessionLoad(val gameSession: GameSession) : ScriptContext
    data class ItemTooltip(val world: World, val item: EngineItem) : ScriptContext
    data class TypingIndicatorEntryResolving(
        val pipeline: ChatPipeline,
        val playerId: PlayerId,
        val player: EnginePlayer?,
    ) : ScriptContext
}
