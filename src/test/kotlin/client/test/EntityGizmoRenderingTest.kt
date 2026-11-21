package org.lain.engine.client.test

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.lain.cyberia.ecs.*
import org.lain.engine.client.render.scene.RenderScene
import org.lain.engine.client.render.world.EntityGizmo
import org.lain.engine.client.render.world.extractEntityGizmos
import org.lain.engine.client.util.registerSceneComponents
import org.lain.engine.data.CustomPersistentId
import org.lain.engine.data.PersistentIdComponent
import org.lain.engine.test.EngineTest
import org.lain.engine.test.TestEngineSimulation
import org.lain.engine.util.ecs.ComponentTypeRegistry
import org.lain.engine.util.math.ImmutableEVec3
import org.lain.engine.util.math.MutableEVec3
import org.lain.engine.world.Location
import org.lain.engine.world.World
import org.lain.engine.world.WorldId
import java.awt.Color

class EntityGizmoRenderingTest : EngineTest() {
    @Test
    fun extractionKeepsPreviousTickAndCopiesLivePositions() {
        val world = world()
        val scene = RenderScene(world.simulation.namespacedStorage)
        val position = MutableEVec3(1f, 2f, 3f)
        val source = world.source(position)

        world.extractEntityGizmos(scene)
        val first = scene.gizmos().single()
        assertEquals(source, first.sourceEntity)
        assertEquals(ImmutableEVec3(1f, 2f, 3f), first.position)
        assertEquals(first.position, first.previousPosition)

        position.set(10f, 20f, 30f)
        world.extractEntityGizmos(scene)
        val second = scene.gizmos().single()
        assertEquals(ImmutableEVec3(1f, 2f, 3f), second.previousPosition)
        assertEquals(ImmutableEVec3(10f, 20f, 30f), second.position)

        position.set(100f, 200f, 300f)
        assertEquals(ImmutableEVec3(10f, 20f, 30f), second.position)
        world.extractEntityGizmos(scene)
        val third = scene.gizmos().single()
        assertEquals(second.position, third.previousPosition)
        assertEquals(ImmutableEVec3(100f, 200f, 300f), third.position)
    }

    @Test
    fun colorComesFromSourceWorldWhenSceneHasTheSameEntityId() {
        val world = world()
        val scene = RenderScene(world.simulation.namespacedStorage)
        val source = world.source(MutableEVec3(), "world-entity")
        with(scene) {
            repeat(source.index + 1) { index ->
                addEntity { setComponent(PersistentIdComponent(CustomPersistentId("scene-$index"))) }
            }
        }
        val expected = color("world-entity")
        assertNotEquals(expected, color("scene-${source.index}"))

        world.extractEntityGizmos(scene)

        assertEquals(expected, scene.gizmos().single().color)
    }

    @Test
    fun destroyedEntitiesAndRemovedLocationsDoNotLeaveGizmos() {
        val world = world()
        val scene = RenderScene(world.simulation.namespacedStorage)
        val first = world.source(MutableEVec3(), "first")
        val second = world.source(MutableEVec3(10f), "second")
        val unrelated = scene.addEntity()
        world.extractEntityGizmos(scene)
        assertEquals(2, scene.gizmos().size)

        with(world) {
            first.destroy()
            second.removeComponent<Location>()
        }
        world.extractEntityGizmos(scene)

        assertTrue(scene.gizmos().isEmpty())
        assertTrue(scene.exists(unrelated))
    }

    @Test
    fun reusedEntitySlotDoesNotInheritPreviousOccupantsPosition() {
        val world = world()
        val scene = RenderScene(world.simulation.namespacedStorage)
        val first = world.source(MutableEVec3(-100f, 0f, 0f), "first")
        world.extractEntityGizmos(scene)
        with(world) { first.destroy() }
        val replacement = world.source(MutableEVec3(50f, 0f, 0f), "replacement")
        assertEquals(first.index, replacement.index)
        assertNotEquals(first, replacement)

        world.extractEntityGizmos(scene)

        val gizmo = scene.gizmos().single()
        assertEquals(replacement, gizmo.sourceEntity)
        assertEquals(ImmutableEVec3(50f, 0f, 0f), gizmo.position)
        assertEquals(gizmo.position, gizmo.previousPosition)
    }

    private fun world() = World(WorldId("gizmo-test"), TestEngineSimulation(isClient = true))

    private fun World.source(position: MutableEVec3, id: String = "source"): EntityId = addEntity {
        setComponent(Location(position))
        setComponent(PersistentIdComponent(CustomPersistentId(id)))
    }

    private fun RenderScene.gizmos(): List<EntityGizmo> = buildList {
        iterate<EntityGizmo> { _, gizmo -> add(gizmo) }
    }

    private fun color(id: String): Color =
        Color.getHSBColor((id.hashCode().toUInt().toLong() % 360).toFloat() / 360f, 0.65f, 0.9f)

    companion object {
        @JvmStatic
        @BeforeAll
        fun registerRenderComponents() {
            if (!ComponentTypeRegistry.isRegistered(EntityGizmo::class)) {
                ComponentTypeRegistry.registerSceneComponents()
            }
        }
    }
}
