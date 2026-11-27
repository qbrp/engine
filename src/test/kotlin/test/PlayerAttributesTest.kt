package org.lain.engine.test

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lain.engine.player.AttributeType
import org.lain.engine.player.PlayerAttributes
import org.lain.engine.script.EngineId
import org.lain.engine.script.SInt
import org.lain.engine.script.SNumber
import org.lain.engine.script.SString
import org.lain.engine.script.STable
import org.lain.engine.script.SVec2
import org.lain.engine.script.ScriptValue
import org.lain.engine.util.math.ImmutableVec2

class PlayerAttributesTest {
    @Test
    fun overridesTakePrecedenceWithoutChangingBaseValues() {
        val attributes = PlayerAttributes(
            base = mutableMapOf(
                AttributeType.SPEED.id to SNumber(0.1),
                AttributeType.JUMP_STRENGTH.id to SNumber(0.2),
                AttributeType.GRAVITY.id to SNumber(0.3),
                AttributeType.FLYING_SPEED.id to SNumber(0.4),
            ),
            overrides = mutableMapOf(
                AttributeType.SPEED.id to SNumber(1.1),
                AttributeType.JUMP_STRENGTH.id to SNumber(1.2),
                AttributeType.GRAVITY.id to SNumber(1.3),
            ),
            lastTick = mutableMapOf(),
        )
        assertEquals(1.1f, attributes.getEffectiveFloat(AttributeType.SPEED))
        assertEquals(1.2f, attributes.getEffectiveFloat(AttributeType.JUMP_STRENGTH))
        assertEquals(1.3f, attributes.getEffectiveFloat(AttributeType.GRAVITY))
        assertEquals(0.4f, attributes.getEffectiveFloat(AttributeType.FLYING_SPEED))
        assertEquals(SNumber(0.1), attributes.base[AttributeType.SPEED.id])
        attributes.overrides[AttributeType.SPEED.id] = SNumber(0.0)
        assertEquals(0f, attributes.getEffectiveFloat(AttributeType.SPEED))
        attributes.overrides.remove(AttributeType.SPEED.id)
        assertEquals(0.1f, attributes.getEffectiveFloat(AttributeType.SPEED))
    }

    @Test
    fun missingValuesUseAttributeDefaultsWithoutPopulatingMaps() {
        val attributes = PlayerAttributes(mutableMapOf(), mutableMapOf(), mutableMapOf())
        for (type in AttributeType.all) {
            assertEquals(type.default, attributes.getEffective(type))
            assertEquals(type.default, attributes.lastTickOrDefault(type))
        }
        assertTrue(attributes.base.isEmpty())
        assertTrue(attributes.overrides.isEmpty())
        assertTrue(attributes.lastTick.isEmpty())
        attributes.lastTick[AttributeType.SPEED.id] = SNumber(0.2)
        assertEquals(SNumber(0.2), attributes.lastTickOrDefault(AttributeType.SPEED))
    }

    @Test
    fun copiesOwnAllThreeMapsAndNestedValues() {
        val statsId = EngineId("test/stats")
        val nested = mutableMapOf<ScriptValue, ScriptValue>(SString("level") to SInt(7))
        val attributes = PlayerAttributes(
            base = mutableMapOf(AttributeType.HEIGHT.id to SNumber(1.8)),
            overrides = mutableMapOf(AttributeType.BREASTS_OFFSET.id to SVec2(ImmutableVec2(0.1f, 0.2f))),
            lastTick = mutableMapOf(statsId to STable(nested)),
        )
        val copy = attributes.copy()
        assertNotSame(attributes.base, copy.base)
        assertNotSame(attributes.overrides, copy.overrides)
        assertNotSame(attributes.lastTick, copy.lastTick)
        attributes.base[AttributeType.HEIGHT.id] = SNumber(9.0)
        attributes.overrides.clear()
        attributes.lastTick.clear()
        nested[SString("level")] = SInt(99)
        assertEquals(1.8f, copy.getEffectiveFloat(AttributeType.HEIGHT))
        assertEquals(ImmutableVec2(0.1f, 0.2f), copy.getEffectiveVec2(AttributeType.BREASTS_OFFSET))
        assertEquals(STable(mapOf(SString("level") to SInt(7))), copy.lastTick[statsId])
    }

    @Test
    fun mapsAndVectorValuesSurviveSerialization() {
        val json = Json { allowStructuredMapKeys = true }
        val attributes = PlayerAttributes(
            base = mutableMapOf(
                AttributeType.HEIGHT.id to SNumber(2.0),
                AttributeType.BREASTS_OFFSET.id to SVec2(ImmutableVec2(0.2f, -0.1f)),
            ),
            overrides = mutableMapOf(AttributeType.BREAST_SIZE.id to SNumber(0.6)),
            lastTick = mutableMapOf(AttributeType.HEIGHT.id to SNumber(1.9)),
        )
        val restored = json.decodeFromString<PlayerAttributes>(json.encodeToString(attributes))
        assertEquals(attributes, restored)
        assertNotSame(attributes.base, restored.base)
        assertNotSame(attributes.overrides, restored.overrides)
        assertNotSame(attributes.lastTick, restored.lastTick)
    }
}
