package org.lain.engine.client.handler

import kotlinx.coroutines.*
import org.lain.engine.client.transport.ClientTransport
import org.lain.engine.client.util.MinecraftClientDispatcher
import org.lain.engine.transport.request.*
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class ClientRequests(
    private val transport: ClientTransport,
    private val dispatcher: CoroutineDispatcher = MinecraftClientDispatcher,
) : AutoCloseable {
    private enum class State { NEW, OPEN, CLOSED }
    private val receivers = CoroutineScope(SupervisorJob() + dispatcher)
    private val pending = mutableMapOf<Long, CompletableDeferred<RequestResponsePacket>>()
    private var sequence = 0L
    private var state = State.NEW

    // Регистрация и закрытие выполняются владельцем соединения на клиентском потоке.
    fun start() {
        check(state == State.NEW) { "Сервис запросов уже запущен или закрыт" }
        transport.registerEndpoint(CLIENTBOUND_REQUEST_RESPONSE_ENDPOINT) { onResponse(this) }
        state = State.OPEN
    }

    internal fun onResponse(packet: RequestResponsePacket) {
        receivers.launch {
            pending[packet.id]?.complete(packet)
        }
    }

    suspend fun <T : Any, R : Any> request(
        type: RequestType<T, R>,
        request: T,
        timeout: Duration = 5.seconds,
    ): R = withContext(dispatcher) {
        check(state == State.OPEN) { "Сервис запросов не запущен или закрыт" }
        withTimeout(timeout) {
            val payload = type.encodeRequest(request)
            val id = Math.incrementExact(sequence).also { sequence = it }
            val response = CompletableDeferred<RequestResponsePacket>()

            pending[id] = response
            var sent = false

            try {
                transport.sendServerboundPacket(SERVERBOUND_REQUEST_ENDPOINT, RequestPacket(id, type.id, payload))
                sent = true
                val packet = response.await()
                packet.errorCode?.let { throw RemoteRequestException(it, packet.errorMessage.orEmpty()) }
                type.decodeResponse(packet.payload)
            } finally {
                pending.remove(id)
                if (sent && !response.isCompleted && state == State.OPEN) {
                    runCatching { transport.sendServerboundPacket(SERVERBOUND_CANCEL_REQUEST_ENDPOINT, CancelRequestPacket(id)) }
                }
                response.cancel()
            }
        }
    }

    override fun close() {
        if (state == State.CLOSED) return
        if (state == State.OPEN) transport.unregisterEndpoint(CLIENTBOUND_REQUEST_RESPONSE_ENDPOINT)
        state = State.CLOSED
        receivers.cancel()
        val requests = pending.values.toList()
        pending.clear()
        requests.forEach { it.cancel(CancellationException("Соединение закрыто")) }
    }
}
