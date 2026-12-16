package org.lain.engine.test.script.lua.bindings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.lain.engine.data.DictionaryVariant
import org.lain.engine.data.NumVariant
import org.lain.engine.data.StringVariant
import org.lain.engine.data.TaggedVariant
import org.lain.engine.data.VariantTag
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.library.asVec2
import org.lain.engine.script.lua.library.coerceToLua
import org.lain.engine.script.lua.loadScript
import org.lain.engine.script.lua.toDynamicSnapshot
import org.lain.engine.script.lua.toLua
import org.lain.engine.script.lua.toLuaValue
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.util.math.ImmutableVec2
import org.lain.engine.util.math.MutableEVec3
import org.lain.engine.util.math.MutableVec2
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
            lua.engineTable["vec3"]["new"].call().asVec2()
        }
    }

    @Test
    fun scriptValueRoundTripSnapshotsMutableVector() = with(lua) {
        val vector = MutableVec2(2f, 3f)
        val value = vector.coerceToLua()
        assertSame(vector, value.asVec2())
        val scriptValue = value.toDynamicSnapshot()
        assertEquals(TaggedVariant(VariantTag("vec2"), DictionaryVariant(mapOf(
            StringVariant("x") to NumVariant(2.0), StringVariant("y") to NumVariant(3.0),
        ))), scriptValue)
        val restored = scriptValue.toLuaValue()
        assertNotSame(vector, restored.asVec2())
        restored["add"].call(restored, vec2Library.library["new"].call(
            LuaValue.valueOf(1), LuaValue.valueOf(2),
        ))
        assertEquals(Vec2(3f, 5f), restored.asVec2())
        assertEquals(Vec2(2f, 3f), vector)
    }

    @Test
    fun vec3ScriptValuesAlsoPreserveImmutableSnapshots() = with(lua) {
        val vector = MutableEVec3(1f, 2f, 3f)
        val scriptValue = vector.coerceToLua().toDynamicSnapshot()
        val expected = TaggedVariant(VariantTag("vec3"), DictionaryVariant(mapOf(
            StringVariant("x") to NumVariant(1.0), StringVariant("y") to NumVariant(2.0),
            StringVariant("z") to NumVariant(3.0),
        )))
        assertEquals(expected, scriptValue)
        val restored = scriptValue.toLuaValue()
        restored.set("x", LuaValue.valueOf(9))
        assertEquals(1f, vector.x)
        assertEquals(expected, scriptValue)
    }

    @Test
    fun readOnlyKotlinVectorIsCopiedBeforeLuaCanMutateIt() = with(lua) {
        val vector = ImmutableVec2(2f, 3f)
        val value = vector.toLua()
        value.set("x", LuaValue.valueOf(9))
        assertEquals(2f, vector.x)
        assertEquals(Vec2(9f, 3f), value.asVec2())
    }
}
