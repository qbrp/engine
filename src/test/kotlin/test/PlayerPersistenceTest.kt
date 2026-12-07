package org.lain.engine.test

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.lain.engine.data.PersistentPlayerData
import org.lain.engine.data.PersistentPlayerSnapshot
import org.lain.engine.data.playerData
import org.lain.engine.data.snapshotPersistent
import org.lain.engine.player.AttributeType
import org.lain.engine.player.Attributes
import org.lain.engine.player.getTyped
import org.lain.engine.player.DisplayName
import org.lain.engine.player.EnginePlayer
import org.lain.engine.player.PlayerId
import org.lain.engine.player.PlayerInstantiateSettings
import org.lain.engine.player.Username
import org.lain.engine.player.require
import org.lain.engine.player.serverPlayerInstance
import org.lain.engine.player.character.OwnedCharacterId
import org.lain.engine.player.character.ServerCharacterId
import org.lain.engine.data.ComponentReviveSettings
import org.lain.engine.data.ComponentSnapshot
import org.lain.engine.data.EntityResolver
import org.lain.cyberia.ecs.setComponent
import org.lain.engine.data.decode
import org.lain.engine.data.loadEntity
import org.lain.engine.data.revive
import org.lain.engine.script.lua.LuaScriptComponent
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.castedLuaValue
import org.lain.engine.script.lua.luaNum
import org.lain.engine.script.lua.luaTable
import org.lain.engine.transport.packet.DeveloperModeStatus
import org.lain.engine.util.math.MutableEVec3
import org.lain.engine.world.World
import java.nio.file.Path
import java.util.UUID

class PlayerPersistenceTest : EngineTest() {
    @field:TempDir
    lateinit var tempDir: Path

    @Test
    fun luaOverridesPersistAsAnOrdinaryScriptComponent() = runBlocking {
        val server = setupTestEngineServer(tempDir)
        try {
            val world = server.simulation.defaultWorld
            val player = createPlayer(world)
            val lua = server.simulation.scriptEngine as LuaScriptEngine
            val type = TestComponents.attributeOverrides
            val overrides = with(lua) {
                luaTable {
                    "speed"(0.0)
                    "breasts_offset" {
                        "x"(0.2)
                        "y"(-0.1)
                    }
                }
            }
            val component = LuaScriptComponent(overrides, type, lua)
            with(world) { player.entity.setComponent(component, type) }
            val expected = component.value
            val snapshot = player.snapshotPersistent()
            overrides.set("speed", 99.luaNum())
            overrides["breasts_offset"].set("x", 99.luaNum())
            server.playerPersistence.save(snapshot)

            requireNotNull(server.playerPersistence.loadRecord(player.id))
            val record = requireNotNull(server.database.loadEntity(player.id.asPersistentId()))
                .components.single { it.id.id == type.id }
            val restored = (record.decode() as ComponentSnapshot.Script).revive(
                EntityResolver.EMPTY, ComponentReviveSettings(lua.namespacedStorage, lua), type,
            )
            assertEquals(expected, restored.value)
            val table = restored.castedLuaValue.checktable()
            assertEquals(0.0, table["speed"].checkdouble())
            assertEquals(0.2, table["breasts_offset"]["x"].checkdouble())
            assertNotSame(overrides, table)
        } finally {
            server.playerPersistence.close()
            server.chunkPersistence.close()
            server.characterManager.close()
        }
    }

    @Test
    fun legacyPlayerRecordLoadsWithoutApplyingNativeOverrides() = runBlocking {
        val server = setupTestEngineServer(tempDir)
        try {
            val playerId = PlayerId(UUID.randomUUID())
            tempDir.resolve("world").toFile().playerData.resolve("$playerId.json").writeText(
                """
                {
                  "id": "$playerId",
                  "data": {
                    "custom_name": null,
                    "speed_intention": 0.0,
                    "stamina": 1.0,
                    "custom_attributes_v2": {"core/speed": {"type": "number", "value": 99}},
                    "voiceApparatus": {"inputVolume": 1.0},
                    "voiceLoose": null
                  }
                }
                """.trimIndent()
            )

            val loaded = requireNotNull(server.playerPersistence.loadRecord(playerId))
            val restored = createPlayer(server.simulation.defaultWorld, loaded.data)
            assertEquals(AttributeType.SPEED.default, restored.require<Attributes>().effective.getTyped(AttributeType.SPEED))
        } finally {
            server.playerPersistence.close()
            server.chunkPersistence.close()
            server.characterManager.close()
        }
    }

    @Test
    fun currentUsedCharactersSurviveSaveAndLoad() = runBlocking {
        val server = setupTestEngineServer(tempDir)
        try {
            val playerId = PlayerId(UUID.randomUUID())
            val characterId = OwnedCharacterId.player(playerId, ServerCharacterId("variant"))
            server.playerPersistence.save(
                PersistentPlayerSnapshot(
                    playerId,
                    PersistentPlayerData(
                        customName = null,
                        speedIntention = 0f,
                        stamina = 1f,
                        usedCharacters = setOf(characterId),
                    ),
                    emptyList(),
                )
            )

            val loaded = requireNotNull(server.playerPersistence.loadRecord(playerId))

            assertEquals(setOf(characterId), loaded.data.usedCharacters)
        } finally {
            server.playerPersistence.close()
            server.chunkPersistence.close()
            server.characterManager.close()
        }
    }

    private fun createPlayer(world: World, persistent: PersistentPlayerData? = null): EnginePlayer = with(world) {
        serverPlayerInstance(
            settings = PlayerInstantiateSettings(
                world = world,
                pos = MutableEVec3(),
                displayName = DisplayName(Username("TestPlayer")),
                developerModeStatus = DeveloperModeStatus(),
            ),
            persistent = persistent,
            id = PlayerId(UUID.randomUUID()),
            entity = world.addEntity(),
        )
    }
}
