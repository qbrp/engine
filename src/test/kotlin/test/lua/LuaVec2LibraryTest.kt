package org.lain.engine.test.lua

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.lain.engine.script.SVec2
import org.lain.engine.script.SVec3
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.library.asEngineVec2
import org.lain.engine.script.lua.library.coerceToLua
import org.lain.engine.script.lua.library.text.coerceToLua
import org.lain.engine.script.lua.loadScript
import org.lain.engine.script.lua.toLuaValue
import org.lain.engine.script.lua.toScriptValue
import org.lain.engine.util.math.MutableVec2
import org.lain.engine.util.math.ImmutableVec2
import org.lain.engine.util.math.ImmutableEVec3
import org.lain.engine.util.math.MutableEVec3
import org.lain.engine.util.math.Vec2
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue

class LuaVec2LibraryTest : LuaScriptEngineTestBase() {
    private lateinit var lua: LuaScriptEngine
    private lateinit var functions: LuaTable

    @BeforeEach
    fun setup() {
        lua = createLuaEngine("lua/vec2_library.lua")
        functions = lua.globals.loadScript(lua.entrypoint).call().checktable()
    }

    @Test
    fun exposesConstructionAndMutableFields() {
        functions["construction_and_fields"].call()
    }

    @Test
    fun operatorsAllocateIndependentResults() {
        functions["operators_preserve_operands"].call()
    }

    @Test
    fun mutatingMethodsAndCopiesHaveSeparateOwnership() {
        functions["mutation_and_copy"].call()
    }

    @Test
    fun normalizationAndDistancesHandleZeroAndTinyVectors() {
        functions["geometry_and_normalization"].call()
    }

    @Test
    fun interpolationSupportsMutationCopyingAndExtrapolation() {
        functions["interpolation"].call()
    }

    @Test
    fun invalidArgumentsProduceLuaErrors() {
        functions["invalid_arguments"].call()
        assertThrows(LuaError::class.java) {
            lua.engineTable["vec3"]["new"].call().asEngineVec2()
        }
    }

    @Test
    fun scriptValueRoundTripSnapshotsMutableVector() = with(lua) {
        val vector = MutableVec2(2f, 3f)
        val value = vector.coerceToLua()
        assertSame(vector, value.asEngineVec2())
        val scriptValue = value.toScriptValue()
        assertEquals(SVec2(ImmutableVec2(vector)), scriptValue)
        val restored = scriptValue.toLuaValue()
        assertNotSame(vector, restored.asEngineVec2())
        restored["add"].call(restored, vec2Library.library["new"].call(
            LuaValue.valueOf(1), LuaValue.valueOf(2),
        ))
        assertEquals(Vec2(3f, 5f), restored.asEngineVec2())
        assertEquals(Vec2(2f, 3f), vector)
    }

    @Test
    fun vec3ScriptValuesAlsoPreserveImmutableSnapshots() = with(lua) {
        val vector = MutableEVec3(1f, 2f, 3f)
        val scriptValue = vector.coerceToLua().toScriptValue()
        assertEquals(SVec3(ImmutableEVec3(vector)), scriptValue)
        val restored = scriptValue.toLuaValue()
        restored.set("x", LuaValue.valueOf(9))
        assertEquals(1f, vector.x)
        assertEquals(SVec3(ImmutableEVec3(1f, 2f, 3f)), scriptValue)
    }

    @Test
    fun readOnlyKotlinVectorIsCopiedBeforeLuaCanMutateIt() = with(lua) {
        val vector = ImmutableVec2(2f, 3f)
        val value = vector.coerceToLua()
        value.set("x", LuaValue.valueOf(9))
        assertEquals(2f, vector.x)
        assertEquals(Vec2(9f, 3f), value.asEngineVec2())
    }
}
