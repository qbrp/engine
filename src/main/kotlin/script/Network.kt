package org.lain.engine.script

import kotlinx.serialization.Serializable
import org.lain.cyberia.ecs.Component
import org.lain.cyberia.ecs.iterate
import org.lain.engine.data.Variant
import org.lain.engine.player.EnginePlayer
import org.lain.engine.script.compilation.StaticEndpointId
import org.lain.engine.transport.Endpoint
import org.lain.engine.transport.Packet
import org.lain.engine.util.ecs.componentType
import org.lain.engine.world.World
import java.util.Queue

data class EntityRpcReceiver(val values: Queue<Message>) : Component {
    data class Message(val sender: EnginePlayer, val value: Variant)

    companion object {
        val TYPE = componentType<EntityRpcReceiver>()
    }
}

data class EntityRpcQueue(val values: Queue<Variant>) : Component

fun World.clearEntityRpcMessages() {
    iterate<EntityRpcReceiver>() { entity, channel ->
        channel.values.clear()
    }
}

@Serializable
data class DynamicPacket(val value: Variant) : Packet

data class StaticEndpoint(
    val id: StaticEndpointId,
    val serverHandler: VoidScript<ScriptContext.ServerEndpointHandler>?,
    val clientHandler: VoidScript<ScriptContext.ClientEndpointHandler>?,
) {
    val endpoint = Endpoint<DynamicPacket>("custom/$id")
}