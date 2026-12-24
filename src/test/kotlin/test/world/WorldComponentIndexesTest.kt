package org.lain.engine.test.world

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lain.cyberia.ecs.*
import org.lain.engine.data.PersistentIdComponent
import org.lain.engine.data.persistentId
import org.lain.engine.item.Item
import org.lain.engine.item.ItemId
import org.lain.engine.script.EngineId
import org.lain.engine.test.support.DummyWorld
import org.lain.engine.test.support.EngineTest
import org.lain.engine.util.ecs.EntityCommandBuffer

class WorldComponentIndexesTest : EngineTest() {
    @Test
    fun indexesFollowReplacementRemovalAndDestructionThroughComponentManager() {
        val world = DummyWorld()
        val components = world.componentWorld
        val entity = components.addEntity()
        val first = persistentId("first")
        val second = persistentId("second")
        val itemType = ItemId(EngineId("dummy"))

        components.setComponentWithType(entity, PersistentIdComponent(first), componentTypeOf(PersistentIdComponent::class))
        components.setComponentWithType(entity, Item(first, itemType), componentTypeOf(Item::class))
        assertEquals(entity, world.persistentIdToEntity[first])
        assertEquals(entity, world.itemStorage.get(first))

        components.setComponentWithType(entity, PersistentIdComponent(second), componentTypeOf(PersistentIdComponent::class))
        components.setComponentWithType(entity, Item(second, itemType), componentTypeOf(Item::class))
        assertNull(world.persistentIdToEntity[first])
        assertNull(world.itemStorage.get(first))
        assertEquals(entity, world.persistentIdToEntity[second])
        assertEquals(entity, world.itemStorage.get(second))

        components.removeComponent(entity, componentTypeOf(PersistentIdComponent::class))
        components.removeComponent(entity, componentTypeOf(Item::class))
        assertNull(world.persistentIdToEntity[second])
        assertNull(world.itemStorage.get(second))

        components.setComponentWithType(entity, PersistentIdComponent(second), componentTypeOf(PersistentIdComponent::class))
        components.setComponentWithType(entity, Item(second, itemType), componentTypeOf(Item::class))
        components.destroy(entity)
        assertTrue(world.persistentIdToEntity.isEmpty())
        assertTrue(world.itemStorage.values.isEmpty())
    }

    @Test
    fun arrayRegistrationKeepsIndexesWorkingIncludingReusedEntitySlots() = with(DummyWorld()) {
        val id = persistentId("reused")
        val item = Item(id, ItemId(EngineId("dummy")))
        val first = addEntity {
            setComponent(PersistentIdComponent(id))
            setComponent(item)
        }

        registerComponentTypes(simulation.namespacedStorage)
        assertEquals(first, persistentIdToEntity[id])
        assertEquals(first, itemStorage.get(id))
        destroy(first)
        val reused = addEntity {
            setComponent(PersistentIdComponent(id))
            setComponent(item)
        }

        assertEquals(first.index, reused.index)
        assertNotEquals(first, reused)
        assertEquals(reused, persistentIdToEntity[id])
        assertEquals(reused, itemStorage.get(id))
        destroy(reused)
        assertNull(persistentIdToEntity[id])
        assertNull(itemStorage.get(id))
    }

    @Test
    fun bufferedComponentsEnterIndexesOnlyWhenApplied() {
        val world = DummyWorld()
        val buffer = EntityCommandBuffer(world.componentWorld)
        val id = persistentId("buffered")
        val entity = buffer.addEntity {
            setComponent(PersistentIdComponent(id))
            setComponent(Item(id, ItemId(EngineId("dummy"))))
        }

        assertNull(world.persistentIdToEntity[id])
        assertNull(world.itemStorage.get(id))
        buffer.apply()
        assertEquals(entity, world.persistentIdToEntity[id])
        assertEquals(entity, world.itemStorage.get(id))
    }

    @Test
    fun removingPreviousEntityDoesNotRemoveReplacementFromIndexes() = with(DummyWorld()) {
        val id = persistentId("replacement")
        fun create() = addEntity {
            setComponent(PersistentIdComponent(id))
            setComponent(Item(id, ItemId(EngineId("dummy"))))
        }
        val previous = create()
        val replacement = create()

        destroy(previous)

        assertEquals(replacement, persistentIdToEntity[id])
        assertEquals(replacement, itemStorage.get(id))
    }
}
