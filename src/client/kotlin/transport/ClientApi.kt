package org.lain.engine.client.transport

import org.lain.engine.client.EngineClient
import org.lain.engine.debugPacket
import org.lain.engine.transport.Endpoint
import org.lain.engine.transport.Packet
import org.lain.engine.transport.PacketContext
import org.lain.engine.transport.PacketHandler
import org.lain.engine.transport.packet.EngineChunkPacket
import org.lain.engine.transport.packet.EntityDebugDataPacket
import org.lain.engine.transport.packet.ReplicationPacket
import org.lain.engine.util.injectValue

typealias ClientPacketHandler<P> = PacketHandler<ClientContext, P>

data class ClientContext(
    val client: EngineClient,
) : PacketContext

interface ClientTransport {
    fun unregisterAll()
    fun <P : Packet> unregisterEndpoint(endpoint: Endpoint<P>)
    fun <P : Packet> registerEndpoint(endpoint: Endpoint<P>, handler: ClientPacketHandler<P>)
    fun <P : Packet> sendServerboundPacket(endpoint: Endpoint<P>, packet: P)
}

fun <P : Packet> Endpoint<P>.registerClientReceiver(handler: ClientPacketHandler<P>) {
    injectValue<ClientTransport>().registerClientReceiver(this, handler)
}

fun <P : Packet> Endpoint<P>.unregisterClientReceiver() {
    injectValue<ClientTransport>().unregisterEndpoint(this)
}

fun <P : Packet> ClientTransport.registerClientReceiver(endpoint: Endpoint<P>, handler: ClientPacketHandler<P>) {
    registerEndpoint(endpoint) {
        handler(this, it)
        if (this !is EntityDebugDataPacket && (this !is ReplicationPacket || !this.frame.isEmpty()) && (this !is EngineChunkPacket || !this.chunk.isEmpty())) {
            debugPacket("[Клиент] Принят пакет $this")
        }
    }
}

fun <P : Packet> Endpoint<P>.sendC2S(packet: P) {
    injectValue<ClientTransport>().sendServerboundPacket(this, packet)
}
