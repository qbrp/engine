package org.lain.engine.test.data.persistence

import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import org.junit.jupiter.api.io.TempDir
import org.lain.engine.server.EngineServer
import org.lain.engine.test.support.EngineTest
import org.lain.engine.test.support.closeTestServer
import org.lain.engine.test.support.pumpUntil
import org.lain.engine.test.support.setupTestEngineServer
import org.lain.engine.world.EngineChunkPos

@Timeout(10)
class ChunkPersistenceTest : EngineTest() {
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
    fun offThreadRequestPublishesTheLoadedChunkOnTheOwnerThread() = runBlocking {
        val world = server.simulation.defaultWorld
        val position = EngineChunkPos(0, 0)
        assertNull(world.chunkStorage.getChunk(position))

        withContext(Dispatchers.Default) { server.chunkPersistence.loadChunkAsync(world, position) }

        assertNull(world.chunkStorage.getChunk(position))
        server.pumpUntil { world.chunkStorage.getChunk(position) != null }
        assertNotNull(world.chunkStorage.getChunk(position))
    }

    @Test
    fun requestsAfterCloseDoNotPublishAChunk() = runBlocking {
        val world = server.simulation.defaultWorld
        val position = EngineChunkPos(0, 0)
        server.chunkPersistence.close()

        withContext(Dispatchers.Default) { server.chunkPersistence.loadChunkAsync(world, position) }
        server.update()
        server.chunkPersistence.close()
        server.update()

        assertNull(world.chunkStorage.getChunk(position))
    }
}
