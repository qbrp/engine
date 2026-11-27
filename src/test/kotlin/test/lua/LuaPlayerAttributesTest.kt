package org.lain.engine.test.lua

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.lain.engine.player.AttributeType
import org.lain.engine.player.PlayerAttributes
import org.lain.engine.script.SNumber
import org.lain.engine.script.SVec2
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.loadScript
import org.lain.engine.script.lua.toLuaValue
import org.lain.engine.util.math.ImmutableVec2
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue

class LuaPlayerAttributesTest : LuaScriptEngineTestBase() {
    private lateinit var lua: LuaScriptEngine
    private lateinit var functions: LuaTable
    private lateinit var attributes: PlayerAttributes
    private lateinit var attributesL: LuaValue

    @BeforeEach
    fun setup() {
        lua = createLuaEngine("lua/player_attributes.lua")
        functions = lua.globals.loadScript(lua.entrypoint).call().checktable()
        attributes = PlayerAttributes(mutableMapOf(), mutableMapOf(), mutableMapOf())
        attributesL = lua.playerAttributesMetaTable.newInstance(attributes)
    }

    @Test
    fun effectiveViewTracksBaseOverridesAndDefaults() {
        functions["projection_and_layers"].call(attributesL)
        assertTrue(attributes.base.isEmpty())
        assertTrue(attributes.overrides.isEmpty())
        assertEquals(AttributeType.SPEED.default, attributes.getEffective(AttributeType.SPEED))
    }

    @Test
    fun allBuiltinAttributeKeysUseTheirDeclaredValueTypes() {
        val defaults = LuaTable()
        with(lua) {
            AttributeType.all.forEach { type -> defaults.set(type.id.local, type.default.toLuaValue()) }
        }
        functions["all_builtin_attributes"].call(attributesL, defaults)
        val expected = AttributeType.all.associate { it.id to it.default }
        assertEquals(expected, attributes.base)
        assertEquals(expected, attributes.overrides)
    }

    @Test
    fun vectorValuesDoNotExposeMutableAttributeOrDefaultStorage() {
        functions["vector_copies"].call(attributesL)
        val expected = SVec2(ImmutableVec2(1f, 2f))
        assertEquals(expected, attributes.base[AttributeType.BREASTS_OFFSET.id])
        assertTrue(attributes.overrides.isEmpty())
        assertEquals(ImmutableVec2(), AttributeType.BREASTS_OFFSET.default.vec2)
        assertEquals(expected, attributes.copy().getEffective(AttributeType.BREASTS_OFFSET))
    }

    @Test
    fun readOnlyViewsUnknownKeysAndInvalidValuesCannotModifyAttributes() {
        functions["invalid_writes"].call(attributesL)
        assertEquals(mapOf(AttributeType.SPEED.id to SNumber(2.0)), attributes.base)
        assertTrue(attributes.overrides.isEmpty())
    }

    @Test
    fun storedProjectionReflectsChangesMadeFromKotlin() {
        val effective = attributesL["effective"]
        attributes.base[AttributeType.SPEED.id] = SNumber(2.0)
        assertEquals(2.0, effective["speed"].checkdouble())
        attributes.overrides[AttributeType.SPEED.id] = SNumber(3.0)
        assertEquals(3.0, effective["speed"].checkdouble())
        attributes.overrides.clear()
        assertEquals(2.0, effective["speed"].checkdouble())
    }
}
