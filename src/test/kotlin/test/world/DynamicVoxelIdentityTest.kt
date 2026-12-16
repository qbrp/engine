@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package org.lain.engine.test.world

import java.util.UUID
import kotlinx.serialization.cbor.Cbor
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import org.lain.cyberia.ecs.requireComponent
import org.lain.engine.data.ChunkPersistent
import org.lain.engine.data.PersistentId
import org.lain.engine.data.persistentId
import org.lain.engine.test.support.DummyWorld
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.world.DynamicVoxel
import org.lain.engine.world.ImmutableVoxelPos
import org.lain.engine.world.setDynamicVoxel

class DynamicVoxelIdentityTest : LuaScriptEngineTestBase() {
    @Test
    fun recreatedVoxelAtTheSamePositionGetsANewUuid() {
        val lua = createLuaEngine("lua/empty.lua")
        val world = world()
        val pos = ImmutableVoxelPos(1, 64, 2)
        val first = with(lua) { world.setDynamicVoxel(pos) }
        val firstId = with(world) { first.persistentId() }

        world.chunkStorage.removeVoxel(pos)

        val second = with(lua) { world.setDynamicVoxel(pos) }
        val secondId = with(world) { second.persistentId() }

        assertEquals(firstId.value, UUID.fromString(firstId.value).toString())
        assertEquals(secondId.value, UUID.fromString(secondId.value).toString())
        assertNotEquals(firstId, secondId)
        assertEquals(second, world.chunkStorage.getDynamicVoxel(pos))
        assertEquals(second, world.persistentIdToEntity[secondId])
    }

    @Test
    fun restoredVoxelPreservesItsStoredKey() {
        val lua = createLuaEngine("lua/empty.lua")
        val pos = ImmutableVoxelPos(1, 64, 2)

        for (savedId in listOf(PersistentId.random(), PersistentId("dummy:1, 64, 2"))) {
            val saved = ChunkPersistent(voxels = mapOf(pos to savedId))
            val bytes = Cbor.encodeToByteArray(ChunkPersistent.serializer(), saved)
            val restored = Cbor.decodeFromByteArray(ChunkPersistent.serializer(), bytes)
            val world = world()
            val entity = world.addEntity()

            context(lua, world) {
                entity.setDynamicVoxel(pos, restored.voxels.getValue(pos))
            }

            assertEquals(savedId, with(world) { entity.persistentId() })
            assertEquals(entity, world.persistentIdToEntity[savedId])
            assertEquals(pos, with(world) { entity.requireComponent<DynamicVoxel>().pos })
        }
    }

    private fun world() = DummyWorld().also { it.simulation.loadWorld(it) }
}
