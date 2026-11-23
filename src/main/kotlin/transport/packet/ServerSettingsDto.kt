package org.lain.engine.transport.packet

import kotlinx.serialization.Serializable
import org.lain.engine.player.*
import org.lain.engine.server.EngineServer

@Serializable
data class ClientboundServerSettings(
    val synchronizationRadius: Int,
    val playerDesynchronizationThreshold: Int,
    val spectateOnJoin: Boolean,
    val useAdventureMode: Boolean
) {
    companion object {
        fun of(server: EngineServer, player: EnginePlayer): ClientboundServerSettings {
            return ClientboundServerSettings(
                server.globals.playerSynchronizationRadius,
                server.globals.playerDesynchronizationThreshold,
                server.globals.spectateOnJoin,
                server.globals.useAdventureMode
            )
        }
    }
}