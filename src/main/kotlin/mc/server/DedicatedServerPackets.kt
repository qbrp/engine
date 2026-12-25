package org.lain.engine.mc.server

import kotlinx.serialization.Serializable
import org.lain.engine.transport.Packet
import org.lain.engine.transport.request.RequestType
import org.lain.engine.transport.packet.ServerHelloPacket

@Serializable
data class ClientHelloPacket(
    val mods: List<String>,
    val version: String
) : Packet {
    override val requireAuthorized: Boolean = false
}

val CLIENT_HELLO_REQUEST = RequestType(
    "engine:client_hello_v1",
    ClientHelloPacket.serializer(),
    ServerHelloPacket.serializer(),
    requireAuthorized = false,
)
