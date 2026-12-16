package org.lain.engine.test.script.lua.runtime

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lain.engine.script.lua.LuaUserdataType
import org.lain.engine.script.lua.luaStr
import org.lain.engine.script.lua.luaTable
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.util.Color
import org.luaj.vm2.LuaValue

class LuaTableDslTest : LuaScriptEngineTestBase() {
    @Test
    fun userdataIndexPreservesMethodsAndDynamicProperties() = with(createLuaEngine("lua/empty.lua")) {
        val type = LuaUserdataType<String> {
            functionSelf("read") { self -> self.luaStr() }
            indexSelf { self, key ->
                when (key.tojstring()) {
                    "length" -> LuaValue.valueOf(self.length)
                    else -> LuaValue.NIL
                }
            }
        }
        val value = type.newInstance("contents")

        assertEquals("contents", value.get("read").call(value).tojstring())
        assertEquals(8, value.get("length").toint())
        assertTrue(value.get("missing").isnil())
    }

    @Test
    fun nestedTablesUseTheirCreatingEnginesUserdataTypes() {
        val first = createLuaEngine("lua/empty.lua")
        val second = createLuaEngine("lua/empty.lua")
        val color = Color(12, 34, 56, 78)
        val firstTable = with(first) {
            luaTable {
                "color"(color)
                "nested" { "color"(color) }
            }
        }
        val secondTable = with(second) { luaTable { "color"(color) } }

        assertSame(first.colorUserdataType.metaTable, firstTable["color"].getmetatable())
        assertSame(first.colorUserdataType.metaTable, firstTable["nested"]["color"].getmetatable())
        assertSame(second.colorUserdataType.metaTable, secondTable["color"].getmetatable())
        assertEquals(color, firstTable["nested"]["color"].checkuserdata())
    }
}
