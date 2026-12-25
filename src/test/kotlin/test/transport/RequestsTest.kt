package org.lain.engine.test.transport

import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import org.junit.jupiter.api.assertThrows
import org.lain.engine.player.PlayerId
import org.lain.engine.player.PlayerStorage
import org.lain.engine.server.ServerRequests
import org.lain.engine.transport.ServerPacketContext
import org.lain.engine.transport.ServerConnection
import org.lain.engine.transport.request.*
import org.lain.engine.client.handler.ClientRequests
import org.lain.engine.client.transport.ClientTransport
import org.lain.engine.client.transport.ClientPacketHandler
import org.lain.engine.transport.Endpoint
import org.lain.engine.transport.Packet
import kotlin.coroutines.ContinuationInterceptor
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlin.time.Duration.Companion.milliseconds

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
@Timeout(10)
class RequestsTest {
    @Serializable
    data class Query(val value: String)

    @Serializable
    data class Answer(val value: String)

    private val type = RequestType("test:echo", Query.serializer(), Answer.serializer(), requireAuthorized = false)

    private fun CoroutineScope.link() = Link(coroutineContext[ContinuationInterceptor] as CoroutineDispatcher)

    private fun requests(
        dispatcher: CoroutineDispatcher,
        send: (RequestPacket) -> Unit,
        cancel: (CancelRequestPacket) -> Unit,
    ): ClientRequests {
        val transport = object : ClientTransport {
            override fun unregisterAll() = Unit
            override fun <P : Packet> unregisterEndpoint(endpoint: Endpoint<P>) = Unit
            override fun <P : Packet> registerEndpoint(endpoint: Endpoint<P>, handler: ClientPacketHandler<P>) = Unit
            override fun <P : Packet> sendServerboundPacket(endpoint: Endpoint<P>, packet: P) {
                when (packet) {
                    is RequestPacket -> send(packet)
                    is CancelRequestPacket -> cancel(packet)
                    else -> error("Unexpected packet")
                }
            }
        }
        return ClientRequests(transport, dispatcher).apply { start() }
    }
    private class TestConnection(
        override val playerId: PlayerId = PlayerId(UUID.randomUUID()),
    ) : ServerConnection {
        override var isOpen = true
    }
    private inner class Link(val dispatcher: CoroutineDispatcher) : AutoCloseable {
        val context = ServerPacketContext(TestConnection())
        val sent = mutableListOf<RequestPacket>()
        val cancellations = mutableListOf<CancelRequestPacket>()
        val server: ServerRequests = ServerRequests(
            dispatcher,
            PlayerStorage(),
            { _, response -> client.onResponse(response) },
        )
        val client: ClientRequests = requests(
            dispatcher,
            { sent += it; server.onRequest(context, it) },
            { cancellations += it; server.onCancel(context, it) },
        )

        override fun close() {
            client.close()
            server.close()
        }
    }

    @Test
    fun immediateResponseUsesTheRegisteredTypedContract() = runBlocking<Unit> {
        link().use { link ->
            link.server.register(type) { _, query -> Answer(query.value) }
            assertEquals(Answer("hello"), link.client.request(type, Query("hello")))
        }
    }

    @Test
    fun parallelRequestsOfTheSameTypeCanCompleteInReverseOrder() = runBlocking<Unit> {
        link().use { link ->
            val first = CompletableDeferred<Answer>()
            val second = CompletableDeferred<Answer>()
            link.server.register(type) { _, query -> if (query.value == "first") first.await() else second.await() }
            val a = async(start = CoroutineStart.UNDISPATCHED) { link.client.request(type, Query("first")) }
            val b = async(start = CoroutineStart.UNDISPATCHED) { link.client.request(type, Query("second")) }

            second.complete(Answer("b"))
            assertEquals(Answer("b"), b.await())
            assertFalse(a.isCompleted)
            first.complete(Answer("a"))
            assertEquals(Answer("a"), a.await())
            assertNotEquals(link.sent[0].id, link.sent[1].id)
        }
    }

    @Test
    fun timeoutCancelsServerWorkAndLateResponseCannotCompleteTheNextCall() = runBlocking<Unit> {
        link().use { link ->
            var cancelled = false
            link.server.register(type) { _, query ->
                if (query.value == "old") {
                    try { awaitCancellation() } finally { cancelled = true }
                }
                Answer(query.value)
            }
            assertThrows<TimeoutCancellationException> {
                link.client.request(type, Query("old"), 20.milliseconds)
            }
            yield()
            assertTrue(cancelled)
            assertEquals(link.sent.single().id, link.cancellations.single().id)
            val old = link.sent.single()
            link.client.onResponse(RequestResponsePacket(old.id, ProtoBuf.encodeToByteArray(Answer.serializer(), Answer("late"))))
            assertEquals(Answer("new"), link.client.request(type, Query("new")))
        }
    }

    @Test
    fun callerCancellationCancelsOnlyItsServerJob() = runBlocking<Unit> {
        link().use { link ->
            var cancelled = false
            link.server.register(type) { _, _ ->
                try { awaitCancellation() } finally { cancelled = true }
            }
            val request = async(start = CoroutineStart.UNDISPATCHED) { link.client.request(type, Query("a")) }
            request.cancelAndJoin()
            yield()
            assertTrue(cancelled)
            assertTrue(currentCoroutineContext().isActive)
        }
    }

    @Test
    fun clientCloseCancelsAllWaitersAndRejectsNewCalls() = runBlocking<Unit> {
        link().use { link ->
            link.server.register(type) { _, _ -> awaitCancellation() }
            val a = async(start = CoroutineStart.UNDISPATCHED) { link.client.request(type, Query("a")) }
            val b = async(start = CoroutineStart.UNDISPATCHED) { link.client.request(type, Query("b")) }
            link.client.close()
            link.client.close()
            a.join()
            b.join()
            assertTrue(a.isCancelled)
            assertTrue(b.isCancelled)
            assertThrows<IllegalStateException> { link.client.request(type, Query("c")) }
            assertTrue(currentCoroutineContext().isActive)
        }
    }

    @Test
    fun errorsAreReportedWithoutLeakingInternalExceptionMessages() = runBlocking<Unit> {
        link().use { link ->
            link.server.register(type) { _, query ->
                if (query.value == "denied") throw RequestRejectedException("FORBIDDEN", "Нет доступа")
                if (query.value == "ok") return@register Answer("ok")
                error("private server detail")
            }
            val denied = assertThrows<RemoteRequestException> { link.client.request(type, Query("denied")) }
            assertEquals("FORBIDDEN", denied.code)
            assertEquals("Нет доступа", denied.message)
            val failed = assertThrows<RemoteRequestException> { link.client.request(type, Query("broken")) }
            assertEquals("INTERNAL_ERROR", failed.code)
            assertFalse(failed.message.orEmpty().contains("private server detail"))
            assertEquals(Answer("ok"), link.client.request(type, Query("ok")))
        }
    }

    @Test
    fun unknownTypesUnauthorizedPlayersAndDuplicateRegistrationAreRejected() = runBlocking<Unit> {
        link().use { link ->
            assertEquals("UNSUPPORTED_REQUEST", assertThrows<RemoteRequestException> {
                link.client.request(type, Query("a"))
            }.code)
            val authorized = RequestType("test:authorized", Query.serializer(), Answer.serializer())
            link.server.register(authorized) { context, query ->
                context.requirePlayer()
                Answer(query.value)
            }
            assertEquals("UNAUTHORIZED", assertThrows<RemoteRequestException> {
                link.client.request(authorized, Query("a"))
            }.code)
            assertThrows<IllegalStateException> { link.server.register(authorized) { _, q -> Answer(q.value) } }
        }
    }

    @Test
    fun disconnectCancelsWorkAndAStaleConnectionReceivesNoResponse() = runBlocking<Unit> {
        link().use { link ->
            var cancelled = false
            val result = CompletableDeferred<Answer>()
            link.server.register(type) { _, _ ->
                try { result.await() } finally { cancelled = true }
            }
            val request = async(start = CoroutineStart.UNDISPATCHED) { link.client.request(type, Query("a")) }
            (link.context.connection as TestConnection).isOpen = false
            result.complete(Answer("stale"))
            assertFalse(request.isCompleted)
            request.cancelAndJoin()
            yield()
            assertTrue(cancelled)
        }
        link().use { link ->
            var cancelled = false
            link.server.register(type) { _, _ ->
                try { awaitCancellation() } finally { cancelled = true }
            }
            val request = async(start = CoroutineStart.UNDISPATCHED) { link.client.request(type, Query("a")) }
            link.server.disconnect(link.context.sender)
            yield()
            assertTrue(cancelled)
            request.cancelAndJoin()
        }
    }

    @Test
    fun serverCloseCancelsActiveHandlersAndIsIdempotent() = runBlocking<Unit> {
        link().use { link ->
            var cancelled = false
            link.server.register(type) { _, _ ->
                try { awaitCancellation() } finally { cancelled = true }
            }
            val request = async(start = CoroutineStart.UNDISPATCHED) { link.client.request(type, Query("a")) }
            link.server.close()
            link.server.close()
            yield()
            assertTrue(cancelled)
            assertTrue(link.server.isTerminated)
            request.cancelAndJoin()
        }
    }

    @Test
    fun failedSendPreservesItsExceptionAndDoesNotPreventTheNextRequest() = runBlocking<Unit> {
        var fail = true
        lateinit var client: ClientRequests
        val failure = IllegalStateException("send failed")
        client = requests(coroutineContext[ContinuationInterceptor] as CoroutineDispatcher, { packet ->
            if (fail) throw failure
            client.onResponse(RequestResponsePacket(packet.id,
                ProtoBuf.encodeToByteArray(Answer.serializer(), Answer("retry"))))
        }, {})
        client.use {
            val reported = assertThrows<IllegalStateException> { client.request(type, Query("a")) }
            assertTrue(generateSequence<Throwable>(reported) { it.cause }.any { it === failure })
            fail = false
            assertEquals(Answer("retry"), client.request(type, Query("b")))
        }
    }

    @Test
    fun unknownAndDuplicateResponsesAreIgnored() = runBlocking<Unit> {
        val sent = mutableListOf<RequestPacket>()
        requests(coroutineContext[ContinuationInterceptor] as CoroutineDispatcher, sent::add, {}).use { client ->
            val request = async(start = CoroutineStart.UNDISPATCHED) { client.request(type, Query("a")) }
            val packet = sent.single()
            client.onResponse(RequestResponsePacket(packet.id + 1))
            assertFalse(request.isCompleted)
            client.onResponse(RequestResponsePacket(packet.id,
                ProtoBuf.encodeToByteArray(Answer.serializer(), Answer("correct"))))
            client.onResponse(RequestResponsePacket(packet.id, errorCode = "DUPLICATE"))
            assertEquals(Answer("correct"), request.await())
        }
    }

    @Test
    fun handlerTimeoutAndMalformedPayloadProduceErrorResponses() = runBlocking<Unit> {
        val responses = mutableListOf<RequestResponsePacket>()
        val context = ServerPacketContext(TestConnection())
        ServerRequests(Dispatchers.Unconfined, PlayerStorage(), { _, r -> responses += r }).use { server ->
            server.register(type) { _, _ -> withTimeout(20.milliseconds) { awaitCancellation() } }
            server.onRequest(context, RequestPacket(1L, type.id, byteArrayOf(0)))
            assertEquals("INVALID_REQUEST", responses.single().errorCode)
            val payload = ProtoBuf.encodeToByteArray(Query.serializer(), Query("a"))
            server.onRequest(context, RequestPacket(2L, type.id, payload))
            withTimeout(1000) { while (responses.size < 2) delay(1) }
            assertEquals("TIMEOUT", responses.last().errorCode)
        }
    }

    @Test
    fun shutdownWaitsForIoCleanupToReturnToTheOwnerDispatcher() = runBlocking<Unit> {
        val queue = ConcurrentLinkedQueue<Runnable>()
        val dispatcher = Executor { queue += it }.asCoroutineDispatcher()
        val started = CompletableDeferred<Unit>()
        val owner = Thread.currentThread()
        var cleanupThread: Thread? = null
        val server = ServerRequests(dispatcher, PlayerStorage(), { _, _ -> fail("Ответ после закрытия") })
        server.register(type) { _, _ ->
            try {
                withContext(Dispatchers.IO) {
                    started.complete(Unit)
                    awaitCancellation()
                }
            } finally {
                withContext(NonCancellable + dispatcher) { cleanupThread = Thread.currentThread() }
            }
        }
        val packet = RequestPacket(1L, type.id,
            ProtoBuf.encodeToByteArray(Query.serializer(), Query("a")))
        server.onRequest(ServerPacketContext(TestConnection()), packet)
        while (queue.isNotEmpty()) queue.poll()?.run()
        started.await()
        server.close()
        withTimeout(1000) {
            while (!server.isTerminated) {
                while (queue.isNotEmpty()) queue.poll()?.run()
                delay(1)
            }
        }
        assertSame(owner, cleanupThread)
        assertTrue(queue.isEmpty())
    }

    @Test
    fun cancellationUsesConnectionIdentityEvenWhenItsStateChanges() = runBlocking<Unit> {
        data class Peer(override val playerId: PlayerId, var state: Int) : ServerConnection {
            override val isOpen = true
        }
        val playerId = PlayerId(UUID.randomUUID())
        val peer = Peer(playerId, 1)
        val context = ServerPacketContext(peer)
        val packet = RequestPacket(1L, type.id,
            ProtoBuf.encodeToByteArray(Query.serializer(), Query("a")))
        var started = 0
        var cancelled = 0
        ServerRequests(Dispatchers.Unconfined, PlayerStorage(), { _, _ -> }).use { server ->
            server.register(type) { _, _ ->
                started++
                try { awaitCancellation() } finally { cancelled++ }
            }
            server.onRequest(context, packet)
            peer.state = 2
            server.onCancel(context.copy(connection = Peer(playerId, 2)), CancelRequestPacket(packet.id))
            assertEquals(0, cancelled)
            server.onCancel(context, CancelRequestPacket(packet.id))
            assertEquals(1, cancelled)
            server.onRequest(context, packet)
            assertEquals(2, started)
        }
        assertEquals(2, cancelled)
    }

    @Test
    fun requestAndResponseEnvelopesRoundTrip() {
        val request = RequestPacket(42L, type.id, byteArrayOf(1, 2, 3))
        val decoded = ProtoBuf.decodeFromByteArray(RequestPacket.serializer(),
            ProtoBuf.encodeToByteArray(RequestPacket.serializer(), request))
        assertEquals(request.id, decoded.id)
        assertEquals(request.type, decoded.type)
        assertArrayEquals(request.payload, decoded.payload)
        val response = RequestResponsePacket(request.id, errorCode = "FORBIDDEN", errorMessage = "Нет доступа")
        val decodedResponse = ProtoBuf.decodeFromByteArray(RequestResponsePacket.serializer(),
            ProtoBuf.encodeToByteArray(RequestResponsePacket.serializer(), response))
        assertEquals(response.id, decodedResponse.id)
        assertEquals(response.errorCode, decodedResponse.errorCode)
        assertEquals(response.errorMessage, decodedResponse.errorMessage)
        assertTrue(decodedResponse.payload.isEmpty())
    }

    @Test
    fun backgroundCallAndNetworkResponseUseTheClientDispatcher() = runBlocking<Unit> {
        Executors.newSingleThreadExecutor().asCoroutineDispatcher().use { dispatcher ->
            lateinit var client: ClientRequests
            val owner = withContext(dispatcher) { Thread.currentThread() }
            withContext(dispatcher) {
                client = requests(dispatcher, { packet ->
                    assertSame(owner, Thread.currentThread())
                    val network = Thread {
                        client.onResponse(RequestResponsePacket(packet.id, type.encodeResponse(Answer("ok"))))
                    }
                    network.start()
                    network.join()
                }, {})
            }
            try {
                val result = withContext(Dispatchers.Default) { client.request(type, Query("a")) }
                assertEquals(Answer("ok"), result)
            } finally {
                withContext(dispatcher) { client.close() }
            }
        }
    }

    @Test
    fun oldReceiverCannotCompleteANewConnectionsRequestWithTheSameId() = runBlocking<Unit> {
        val dispatcher = coroutineContext[ContinuationInterceptor] as CoroutineDispatcher
        val oldPackets = mutableListOf<RequestPacket>()
        val old = requests(dispatcher, oldPackets::add, {})
        val first = async(start = CoroutineStart.UNDISPATCHED) { old.request(type, Query("old")) }
        old.close()
        first.join()
        val packets = mutableListOf<RequestPacket>()
        requests(dispatcher, packets::add, {}).use { client ->
            val next = async(start = CoroutineStart.UNDISPATCHED) { client.request(type, Query("new")) }
            assertEquals(oldPackets.single().id, packets.single().id)
            old.onResponse(RequestResponsePacket(oldPackets.single().id, type.encodeResponse(Answer("old"))))
            yield()
            assertFalse(next.isCompleted)
            client.onResponse(RequestResponsePacket(packets.single().id, type.encodeResponse(Answer("new"))))
            assertEquals(Answer("new"), next.await())
        }
    }

    @Test
    fun closedConnectionCannotStartWorkOrReceiveAResponseAfterReconnect() = runBlocking<Unit> {
        val old = TestConnection()
        val replacement = TestConnection(old.playerId)
        val responses = mutableListOf<ServerConnection>()
        val result = CompletableDeferred<Answer>()
        var handled = 0
        ServerRequests(Dispatchers.Unconfined, PlayerStorage(), { context, _ -> responses += context.connection }).use { server ->
            server.register(type) { _, _ ->
                handled++
                if (handled == 1) result.await() else Answer("new")
            }
            val packet = RequestPacket(1L, type.id, type.encodeRequest(Query("a")))
            server.onRequest(ServerPacketContext(old), packet)
            old.isOpen = false
            server.onRequest(ServerPacketContext(old), packet.copy(id = 2L))
            assertEquals(1, handled)
            server.onRequest(ServerPacketContext(replacement), packet)
            assertEquals(2, handled)
            assertEquals(listOf(replacement), responses)
            result.complete(Answer("old"))
            assertEquals(listOf(replacement), responses)
        }
    }
}
