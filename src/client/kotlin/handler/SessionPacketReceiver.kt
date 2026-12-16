package org.lain.engine.client.handler

import org.lain.engine.client.GameSession
import org.lain.engine.client.transport.ClientTransport
import org.lain.engine.client.transport.registerClientReceiver
import org.lain.engine.client.transport.unregisterClientReceiver
import org.lain.engine.script.ScriptContext
import org.lain.engine.script.StaticEndpoint
import org.lain.engine.script.compilation.StaticEndpointId
import org.lain.engine.transport.Endpoint
import org.lain.engine.transport.Packet
import kotlin.enums.enumEntries

class SessionPacketReceiver(private val transport: ClientTransport) {
    private val lock = Any()
    private val packets = BufferedTaskQueue()
    @Volatile
    private var session: GameSession? = null
    private var closed = false

    fun <P : Packet> registerGameSessionReceiver(endpoint: Endpoint<P>, executor: P.(GameSession) -> Unit) {
        synchronized(lock) {
            check(!closed) { "Приёмник пакетов сессии закрыт" }
            transport.registerClientReceiver(endpoint) {
                val packet = this
                packets.add(Task(endpoint.identifier) {
                    val session = session ?: return@Task
                    packet.executor(session)
                })
            }
        }
    }

    fun registerStaticEndpoints(endpoints: Map<StaticEndpointId, StaticEndpoint>) = endpoints.forEach { (id, staticEndpoint) ->
        val endpoint = staticEndpoint.endpoint
        endpoint.unregisterClientReceiver()
        endpoint.registerClientReceiver {
            packets.add(
                Task("dynamic " + endpoint.identifier) {
                    staticEndpoint.clientHandler?.execute(
                        ScriptContext.ClientEndpointHandler(value)
                    )
                }
            )
        }
    }

    fun bind(session: GameSession) {
        synchronized(lock) {
            check(!closed) { "Приёмник пакетов сессии закрыт" }
            check(this.session == null) { "Игровая сессия уже привязана" }
            this.session = session
            packets.bind(session.dataPrepareTaskExecutor)
        }
    }

    fun close() {
        synchronized(lock) {
            closed = true
            session = null
            packets.close()
        }
    }
}
