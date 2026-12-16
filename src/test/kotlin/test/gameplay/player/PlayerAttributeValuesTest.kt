package org.lain.engine.test.gameplay.player

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lain.cyberia.ecs.setComponent
import org.lain.engine.player.AttributeType
import org.lain.engine.player.Attributes
import org.lain.engine.player.getTyped
import org.lain.engine.player.tickAttributesLastTickSystem
import org.lain.engine.test.support.DummyWorld
import org.lain.engine.test.support.EngineTest

class PlayerAttributeValuesTest : EngineTest() {
    @Test
    fun missingValuesUseAttributeDefaultsWithoutPopulatingMaps() {
        val attributes = Attributes(mutableMapOf(), mutableMapOf())
        for (type in AttributeType.all.values) {
            assertEquals(type.default, attributes.effective.getTyped(type))
            assertEquals(type.default, attributes.lastTick.getTyped(type))
        }
        assertTrue(attributes.effective.isEmpty())
        assertTrue(attributes.lastTick.isEmpty())
    }

    @Test
    fun lastTickKeepsThePreviousFinalValuesUntilTheNextTick() {
        val world = DummyWorld()
        val attributes = Attributes(mutableMapOf(AttributeType.SPEED.id to 1f))
        with(world) { world.addEntity().setComponent(attributes) }

        attributes.effective[AttributeType.SPEED.id] = 2f
        assertEquals(1f, attributes.lastTick.getTyped(AttributeType.SPEED))
        world.tickAttributesLastTickSystem()
        assertEquals(2f, attributes.lastTick.getTyped(AttributeType.SPEED))

        attributes.effective[AttributeType.SPEED.id] = 3f
        assertEquals(2f, attributes.lastTick.getTyped(AttributeType.SPEED))
        assertNotSame(attributes.effective, attributes.lastTick)
    }
}
