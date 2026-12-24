package org.lain.engine.test.script.lua.bindings

import java.util.Locale
import net.minecraft.ChatFormatting
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.lain.engine.data.ObjectRef
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.library.checkColor
import org.lain.engine.script.lua.loadScript
import org.lain.engine.script.lua.toLuaValue
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.util.Color
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue

class LuaColorLibraryTest : LuaScriptEngineTestBase() {
    private lateinit var lua: LuaScriptEngine
    private lateinit var functions: LuaTable

    @BeforeEach
    fun setUp() {
        lua = createLuaEngine("lua/color_library.lua")
        functions = lua.globals.loadScript(lua.entrypoint).call().checktable()
    }

    @Test
    fun exposesChatFormattingColors() {
        val library = lua.engineTable.get("color")

        for (formatting in ChatFormatting.values()) {
            val rgb = formatting.color ?: continue
            val value = library.get(formatting.name.lowercase(Locale.ROOT))
            val expected = Color(rgb, false)

            assertEquals(expected, value.checkColor())
            assertEquals(expected.red, value.get("red").checkint())
            assertEquals(expected.green, value.get("green").checkint())
            assertEquals(expected.blue, value.get("blue").checkint())
            assertEquals(255, value.get("alpha").checkint())
            assertEquals(expected.rgb, value.get("rgb").checkint())
        }

        assertTrue(library.get("bold").isnil())
        assertTrue(library.get("reset").isnil())
    }

    @Test
    fun createsAndAdjustsColorsFromLua() {
        val result = functions.get("create_and_adjust").call().checktable()

        assertEquals(Color(12, 34, 56), result.get(1).checkColor())
        assertEquals(Color(1, 2, 3, 4), result.get(2).checkColor())
        assertEquals(Color(0.1f, 0.5f, 1f, 0.25f), result.get(3).checkColor())
        assertEquals(Color(0, 0, 0), result.get(4).checkColor())
        assertEquals(Color(12, 34, 56, 17), result.get(5).checkColor())
        assertEquals(Color(12, 34, 56, 128), result.get(6).checkColor())
        assertEquals(Color(1, 2, 3, 80), result.get(7).checkColor())
    }

    @Test
    fun rejectsInvalidColorChannels() {
        val rejected = functions.get("rejects_invalid_channels").call()

        assertTrue(rejected.checkboolean())
    }

    @Test
    fun preservesColorUserdataWhenConvertedThroughDynamicValue() = with(lua) {
        val original = functions.get("round_trip_color").call()
        val value = ObjectRef(original.checkuserdata())
        assertEquals(ObjectRef(Color(7, 8, 9, 10)), value)

        val restored = value.toLuaValue()
        assertEquals(7, restored.get("red").checkint())
        assertEquals(10, restored.get("alpha").checkint())
        assertEquals(Color(7, 8, 9, 20), restored.get("with_alpha").call(restored, LuaValue.valueOf(20)).checkColor())
        assertFalse(restored.get("with_alpha").isnil())
    }
}
