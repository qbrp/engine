package org.lain.engine.mc

import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.ChunkPos
import net.minecraft.world.level.GameType
import net.minecraft.world.level.chunk.LevelChunk
import org.lain.engine.player.EnginePlayer
import org.lain.engine.player.canChangeGameMode
import org.lain.engine.server.Notification
import org.lain.engine.util.Injector

object ServerMixin {
    private val server get() = Injector.server
    private val serverHandler get() = server?.engine?.handler
    var vanillaDamageEnabled = false

    fun notifyPlayerGameModeChange(player: ServerPlayer, gameMode: GameType) {
        val enginePlayer = player.getEngineState() ?: return
        serverHandler?.sendNotification(
            enginePlayer,
            when (gameMode) {
                GameType.SURVIVAL -> Notification.SURVIVAL_GAMEMODE
                GameType.CREATIVE -> Notification.CREATIVE_GAMEMODE
                GameType.ADVENTURE -> Notification.ADVENTURE_GAMEMODE
                GameType.SPECTATOR -> Notification.SPECTATOR_GAMEMODE
            },
            false
        )
    }

    fun allowGameModeChangeOrNotify(player: ServerPlayer): Boolean {
        val enginePlayer = player.getEngineState() ?: return false
        val result = enginePlayer.canChangeGameMode()
        if (!result) {
            serverHandler?.sendNotification(enginePlayer, Notification.CHANGE_GAMEMODE_FORBIDDEN, false)
        }
        return result
    }

    fun onChunkDataSent(chunk: LevelChunk, player: ServerPlayer) = server?.let { server ->
        val access = chunk.level.requireEngineAccess()
        val world = access.requireEngineWorld(chunk.level)
        val chunkStorage = world.chunkStorage
        val chunkPos = chunk.pos.engineChunkPos()
        val engineChunk = chunkStorage.requireChunk(chunkPos)
        server.engine.handler.sendOrQueueChunk(player.engineId, engineChunk, chunkPos)
    }

    fun onChunkDropped(pos: ChunkPos, player: ServerPlayer) = server?.let { server ->
        server.engine.handler.onChunkDropped(player.engineId, pos.engineChunkPos())
    }

    // Объявления о входе и выходе игроков формируются серверными модулями.
    fun shouldCancelSendJoinMessage() = true

    fun shouldCancelSendLeaveMessage() = true

    fun shouldCancelDamage() = !vanillaDamageEnabled

    fun getEnginePlayer(player: Player): EnginePlayer? = player.getEngineState()
}
