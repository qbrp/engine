package org.lain.engine.test

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.lain.engine.mc.literalText
import org.lain.engine.mc.server.EngineMinecraftServer
import org.lain.engine.player.*
import org.lain.engine.server.EngineServer
import org.lain.engine.world.EngineChunkPos
import java.nio.file.Path
import java.util.UUID

class ServerPlayerTest : EngineTest() {
    @field:TempDir
    lateinit var tempDir: Path
    private lateinit var server: EngineServer

    @BeforeEach
    fun setup() {
        server = setupTestEngineServer(tempDir)
    }

    @Test
    fun testServerPlayerInstantiation() {
        val playerId = PlayerId(UUID.randomUUID())
        runBlocking {
            val loading = async {
                server.playerLoader.loadPreparing(
                    EngineMinecraftServer.serverPlayerLoadSettings(
                        server,
                        playerId,
                        literalText("Test Player"),
                        server.simulation.defaultWorld.id
                    ),
                    PlayerLoadSettings.Account(null)
                )
            }
            while (!loading.isCompleted) {
                server.update()
                delay(1)
            }
            loading.await()
        }

        val player = requireNotNull(server.playerStorage.get(playerId)) {
            "Player was not instantiated"
        }
        assertSame(server.simulation.defaultWorld, player.world)
        assertTrue(player.has<PlayerComponent>())
    }

    @Test
    fun asyncChunkLoadCanBeRequestedOffThread() {
        var failure: Throwable? = null
        val thread = Thread {
            runCatching {
                server.chunkPersistence.loadChunkAsync(
                    server.simulation.defaultWorld,
                    EngineChunkPos(0, 0),
                )
            }.onFailure { failure = it }
        }

        thread.start()
        thread.join()

        assertNull(failure)
    }

    @Test
    fun asyncChunkLoadIsIgnoredAfterPersistenceIsClosed() = runBlocking {
        server.chunkPersistence.close()

        var failure: Throwable? = null
        val thread = Thread {
            runCatching {
                server.chunkPersistence.loadChunkAsync(
                    server.simulation.defaultWorld,
                    EngineChunkPos(0, 0),
                )
            }.onFailure { failure = it }
        }

        thread.start()
        thread.join()

        assertNull(failure)
    }
}
