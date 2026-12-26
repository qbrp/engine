@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package org.lain.engine.test.chat

import java.nio.file.Path
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.lain.engine.chat.MessageId
import org.lain.engine.player.EnginePlayer
import org.lain.engine.player.PlayerId
import org.lain.engine.player.randomPlayerId
import org.lain.engine.server.EngineServer
import org.lain.engine.test.support.EngineTest
import org.lain.engine.test.support.TestServerTransportContext
import org.lain.engine.test.support.closeTestServer
import org.lain.engine.test.support.setupTestEngineServer
import org.lain.engine.transport.Endpoint
import org.lain.engine.transport.Packet
import org.lain.engine.transport.ServerPacketContext
import org.lain.engine.transport.ServerConnection
import org.lain.engine.transport.ServerPacketHandler
import org.lain.engine.transport.ServerTransportContext
import org.lain.engine.transport.packet.CLIENTBOUND_DELETE_CHAT_MESSAGE_ENDPOINT
import org.lain.engine.transport.packet.DeleteChatMessagePacket
import org.lain.engine.transport.packet.SERVERBOUND_DELETE_CHAT_MESSAGE_ENDPOINT
import org.lain.engine.util.Injector

class ChatMessageDeletionTest : EngineTest() {
    @field:TempDir
    lateinit var tempDir: Path

    private lateinit var server: EngineServer
    private lateinit var sent: TestServerTransportContext
    private lateinit var transport: DeletionTransport

    @BeforeEach
    fun setup() {
        server = setupTestEngineServer(tempDir)
        sent = TestServerTransportContext(server)
        transport = DeletionTransport(sent)
        Injector.register<ServerTransportContext>(transport)
        server.run()
    }

    @AfterEach
    fun teardown() {
        if (::server.isInitialized) server.closeTestServer()
    }

    @Test
    fun deletionUsesTheAuthenticatedAuthorWithoutServerMessageHistory() {
        val author = addPlayer()
        val recipient = addPlayer()
        val message = MessageId.next()

        transport.receive(DeleteChatMessagePacket(message, recipient.id), author.id)

        val delivered = sent.sentPackets.single()
        assertSame(CLIENTBOUND_DELETE_CHAT_MESSAGE_ENDPOINT, delivered.endpoint)
        assertEquals(DeleteChatMessagePacket(message, author.id), delivered.packet)
    }

    @Test
    fun disconnectedPlayerCannotRequestDeletion() {
        addPlayer()

        transport.receive(DeleteChatMessagePacket(MessageId.next()), randomPlayerId())

        assertTrue(sent.sentPackets.isEmpty())
    }

    @Test
    fun messageIdAndAuthorSurviveBinaryFormats() {
        val message = MessageId.next()
        val packets = listOf(DeleteChatMessagePacket(message), DeleteChatMessagePacket(message, randomPlayerId()))
        for (format in listOf(Cbor, ProtoBuf)) {
            for (packet in packets) {
                val bytes = format.encodeToByteArray(DeleteChatMessagePacket.serializer(), packet)
                assertEquals(packet, format.decodeFromByteArray(DeleteChatMessagePacket.serializer(), bytes))
            }
        }
    }

    private fun addPlayer(): EnginePlayer {
        val world = server.simulation.defaultWorld
        return EnginePlayer(randomPlayerId(), world.addEntity(), world).also(server.playerStorage::add)
    }

    private class DeletionTransport(delegate: TestServerTransportContext) : ServerTransportContext by delegate {
        private var handler: ServerPacketHandler<DeleteChatMessagePacket>? = null

        override fun <P : Packet> registerServerReceiver(endpoint: Endpoint<P>, handler: ServerPacketHandler<P>) {
            if (endpoint === SERVERBOUND_DELETE_CHAT_MESSAGE_ENDPOINT) {
                @Suppress("UNCHECKED_CAST")
                this.handler = handler as ServerPacketHandler<DeleteChatMessagePacket>
            }
        }

        override fun unregisterAll() {
            handler = null
        }

        fun receive(packet: DeleteChatMessagePacket, sender: PlayerId) {
            val connection = object : ServerConnection {
                override val playerId = sender
                override val isOpen = true
            }
            requireNotNull(handler).invoke(packet, ServerPacketContext(connection))
        }
    }
}
