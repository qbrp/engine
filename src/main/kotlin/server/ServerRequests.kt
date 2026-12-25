package org.lain.engine.server

import kotlinx.coroutines.*
import org.lain.engine.player.EnginePlayer
import org.lain.engine.player.PlayerId
import org.lain.engine.player.PlayerStorage
import org.lain.engine.transport.ServerPacketContext
import org.lain.engine.transport.ServerConnection
import org.lain.engine.transport.request.*
import org.slf4j.LoggerFactory

class RequestContext internal constructor(
    private val connection: ServerConnection,
    private val players: PlayerStorage,
) {
    val sender: PlayerId get() = connection.playerId

    fun requirePlayer(): EnginePlayer = (if (connection.isOpen) players.get(sender) else null)
        ?: throw RequestRejectedException("UNAUTHORIZED", "Игрок не авторизован")
}

class ServerRequests(
    dispatcher: CoroutineDispatcher,
    private val players: PlayerStorage,
    private val respond: (ServerPacketContext, RequestResponsePacket) -> Unit,
) : AutoCloseable {
    private class Key(val connection: ServerConnection, val id: Long) {
        // Состояние соединения может меняться при входе; его hashCode не является идентичностью.
        override fun equals(other: Any?): Boolean =
            other is Key && connection === other.connection && id == other.id

        override fun hashCode(): Int = 31 * System.identityHashCode(connection) + id.hashCode()
    }

    private class Active(val sender: PlayerId, val job: Job)
    private val supervisor = SupervisorJob()
    private val scope = CoroutineScope(supervisor + dispatcher)
    private val handlers = mutableMapOf<String, suspend (RequestContext, ByteArray) -> ByteArray>()
    private val active = mutableMapOf<Key, Active>()
    private var closed = false

    val isTerminated: Boolean get() = supervisor.isCompleted

    // Все методы сервиса вызываются на потоке владельца сервера.
    fun <T : Any, R : Any> register(
        type: RequestType<T, R>,
        handler: suspend (RequestContext, T) -> R,
    ) {
        check(!closed) { "Сервис запросов закрыт" }
        check(type.id !in handlers) { "Тип запроса ${type.id} уже зарегистрирован" }
        handlers[type.id] = { context, bytes ->
            if (type.requireAuthorized) context.requirePlayer()
            val request = try {
                type.decodeRequest(bytes)
            } catch (e: Exception) {
                throw RequestRejectedException("INVALID_REQUEST", "Некорректное тело запроса")
            }
            type.encodeResponse(handler(context, request))
        }
    }

    fun onRequest(context: ServerPacketContext, packet: RequestPacket) {
        if (closed || !context.connection.isOpen) return
        val key = Key(context.connection, packet.id)
        if (active.containsKey(key)) return
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            active[key] = Active(context.sender, currentCoroutineContext().job)
            try {
                val response = try {
                    val handler = handlers[packet.type]
                        ?: throw RequestRejectedException("UNSUPPORTED_REQUEST", "Неизвестный тип запроса")
                    val result = handler(RequestContext(context.connection, players), packet.payload)
                    RequestResponsePacket(packet.id, result)
                } catch (e: TimeoutCancellationException) {
                    RequestResponsePacket(packet.id, errorCode = "TIMEOUT", errorMessage = "Время обработки истекло")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: RequestRejectedException) {
                    RequestResponsePacket(packet.id, errorCode = e.code, errorMessage = e.message)
                } catch (e: Exception) {
                    LOGGER.error("Ошибка обработки запроса {} ({}) от {}", packet.type, packet.id, context.sender, e)
                    RequestResponsePacket(packet.id, errorCode = "INTERNAL_ERROR", errorMessage = "Ошибка обработки запроса")
                }
                if (!closed && context.connection.isOpen) {
                    try {
                        respond(context, response)
                    } catch (e: Exception) {
                        LOGGER.error("Не удалось отправить ответ на запрос {} ({}) игроку {}", packet.type, packet.id, context.sender, e)
                    }
                }
            } finally {
                active.remove(key)
            }
        }
    }

    fun onCancel(context: ServerPacketContext, packet: CancelRequestPacket) {
        if (!closed && context.connection.isOpen) active[Key(context.connection, packet.id)]?.job?.cancel()
    }

    fun disconnect(player: PlayerId) {
        val jobs = active.filterValues { it.sender == player }.values.map { it.job }
        jobs.forEach { it.cancel() }
    }

    override fun close() {
        if (closed) return
        closed = true
        scope.cancel()
        active.clear()
        handlers.clear()
    }

    companion object {
        private val LOGGER = LoggerFactory.getLogger(ServerRequests::class.java)
    }
}
