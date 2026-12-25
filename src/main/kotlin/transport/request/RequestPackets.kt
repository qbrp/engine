package org.lain.engine.transport.request

import kotlinx.serialization.Serializable
import org.lain.engine.transport.Endpoint
import org.lain.engine.transport.Packet

@Serializable
data class RequestPacket(val id: Long, val type: String, val payload: ByteArray) : Packet {
    override val requireAuthorized: Boolean get() = false
}

@Serializable
data class RequestResponsePacket(
    val id: Long,
    val payload: ByteArray = byteArrayOf(),
    val errorCode: String? = null,
    val errorMessage: String? = null,
) : Packet {
    override val requireAuthorized: Boolean get() = false
}

@Serializable
data class CancelRequestPacket(val id: Long) : Packet {
    override val requireAuthorized: Boolean get() = false
}

val SERVERBOUND_REQUEST_ENDPOINT = Endpoint<RequestPacket>()
val CLIENTBOUND_REQUEST_RESPONSE_ENDPOINT = Endpoint<RequestResponsePacket>()
val SERVERBOUND_CANCEL_REQUEST_ENDPOINT = Endpoint<CancelRequestPacket>()
