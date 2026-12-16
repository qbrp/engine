package org.lain.engine.test.gameplay.player

import java.nio.file.Path
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import org.junit.jupiter.api.io.TempDir
import org.lain.engine.mc.literalText
import org.lain.engine.mc.server.EngineMinecraftServer
import org.lain.engine.player.*
import org.lain.engine.server.EngineServer
import org.lain.engine.test.support.EngineTest
import org.lain.engine.test.support.closeTestServer
import org.lain.engine.test.support.pumpUntil
import org.lain.engine.test.support.setupTestEngineServer

@Timeout(10)
class ServerPlayerTest : EngineTest() {
    @field:TempDir
    lateinit var tempDir: Path
    private lateinit var server: EngineServer

    @BeforeEach
    fun setup() {
        server = setupTestEngineServer(tempDir)
    }

    @AfterEach
    fun teardown() {
        if (::server.isInitialized) server.closeTestServer()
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
            server.pumpUntil { loading.isCompleted }
            loading.await()
        }

        val player = requireNotNull(server.playerStorage.get(playerId)) {
            "Player was not instantiated"
        }
        assertSame(server.simulation.defaultWorld, player.world)
        assertTrue(player.has<PlayerComponent>())
    }

}
