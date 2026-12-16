package org.lain.engine.test.server

import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.lain.engine.server.ServerId
import org.lain.engine.util.file.ServerConfig
import org.lain.engine.util.file.loadOrCreateServerConfig

class ServerConfigTest {
    @field:TempDir
    lateinit var tempDir: Path

    @Test
    fun defaultConfigPreservesAcousticSimulationSettings() {
        val config = loadConfig("/defaults/server-config.yml")

        assertEquals(24, config.chatLegacy.acoustic.simulation.range)
        assertEquals(0.7f, config.chatLegacy.acoustic.passability.tags.getValue("minecraft:doors"))
        assertFalse(config.player.damage)
    }

    @Test
    fun existingConfigIgnoresRemovedServiceChatSettings() {
        val config = loadConfig("/config/legacy-service-chat.yml")

        assertEquals(ServerId("legacy"), config.server)
        assertEquals(16, config.chatLegacy.acoustic.simulation.range)
        assertEquals(0.02f, config.chatLegacy.acoustic.passability.solid)
        assertEquals(120, config.itemAutosavePeriod)
        assertFalse(config.player.damage)
    }

    private fun loadConfig(resource: String): ServerConfig {
        val file = tempDir.resolve("server-config.yml").toFile()
        requireNotNull(javaClass.getResourceAsStream(resource)).use { source ->
            file.outputStream().use(source::copyTo)
        }
        return loadOrCreateServerConfig(file)
    }
}
