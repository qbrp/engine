package org.lain.engine.test.script.lua.bindings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lain.cyberia.ecs.componentTypeOf
import org.lain.cyberia.ecs.requireComponent
import org.lain.cyberia.ecs.setComponent
import org.lain.engine.data.PersistentIdComponent
import org.lain.engine.data.StringVariant
import org.lain.engine.data.encodeToTaggedVariant
import org.lain.engine.data.persistentId
import org.lain.engine.player.interaction.Interactor
import org.lain.engine.script.CoreScriptComponents
import org.lain.engine.script.inspectionSnapshot
import org.lain.engine.script.lua.library.ecs.pushInteractionComponents
import org.lain.engine.test.support.DummyWorld
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.util.property.PropertyCompound
import org.lain.engine.util.property.PropertyLocation
import org.lain.engine.util.property.PropertyTreeBuilder
import org.lain.engine.util.property.PropertyValue
import org.lain.engine.util.property.inspectScriptValue

class LuaEntityInspectionTest : LuaScriptEngineTestBase() {
    @Test
    fun interactorOwnerIsInspectedAsTaggedEntityId() {
        val world = DummyWorld()
        val owner = world.addEntity()
        val interactor = world.addEntity()
        val ownerId = persistentId("test-owner")
        with(world) {
            owner.setComponent(PersistentIdComponent(ownerId))
            interactor.setComponent(Interactor(owner))
        }
        val lua = createLuaEngine("lua/component_state.lua")
        lua.loadWorld(world)
        with(lua) { world.pushInteractionComponents() }

        val component = with(world) { interactor.requireComponent(CoreScriptComponents.INTERACTOR) }
        val builder = PropertyTreeBuilder(world.componentManager)
        val root = with(builder) { component.inspectionValueNode.inspectScriptValue(PropertyLocation()) }
        val tree = builder.build().tree
        val ownerKey = PropertyValue.Scalar(StringVariant("owner"))
        val table = tree.compounds.getValue((root.value as PropertyValue.Reference).objectId) as PropertyCompound.Table
        val ownerPath = table.entries.single { it.key.value == ownerKey }.value.path

        assertEquals(
            PropertyValue.Tagged(owner.encodeToTaggedVariant()),
            tree.properties.getValue(ownerPath).value,
        )
        assertEquals(1, tree.compounds.size)

        val snapshot = with(world) { interactor.inspectionSnapshot() }
        assertTrue(snapshot.data.components.none { it.type == CoreScriptComponents.INTERACTOR.id })
        assertTrue(snapshot.data.components.any { it.type == componentTypeOf(Interactor::class).id && !it.isScript })
    }
}
