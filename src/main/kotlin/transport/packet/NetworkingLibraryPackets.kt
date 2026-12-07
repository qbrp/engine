package org.lain.engine.transport.packet

import kotlinx.serialization.Serializable
import org.lain.engine.data.Variant
import org.lain.engine.data.PersistentId
import org.lain.engine.transport.Endpoint
import org.lain.engine.transport.Packet

@Serializable
data class EntityComponentRpcPacket(val entity: PersistentId, val delta: List<Variant>) : Packet

val SERVERBOUND_ENTITY_COMPONENT_RPC_ENDPOINT = Endpoint<EntityComponentRpcPacket>()