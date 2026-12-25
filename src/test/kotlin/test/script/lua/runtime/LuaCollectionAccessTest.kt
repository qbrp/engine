package org.lain.engine.test.script.lua.runtime

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lain.engine.script.lua.LuaListAccess
import org.lain.engine.script.lua.LuaMutableMapAccess
import org.lain.engine.script.lua.luaTable
import org.lain.engine.script.lua.toLuaTable
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue

class LuaCollectionAccessTest : LuaScriptEngineTestBase() {
    @Test
    fun customListIsExposedThroughTheTableDsl() = with(createLuaEngine("lua/empty.lua")) {
        val items = listOf(LuaValue.valueOf("one"), LuaValue.valueOf("two"))
        val custom = object : LuaListAccess {
            override val size get() = items.size
            override fun get(key: LuaValue) = items.getOrNull(key.checkint() - 1) ?: LuaValue.NIL
            override fun toTable() = items.toLuaTable { it }
        }
        val value = luaTable { "items"(custom) }["items"]

        assertSame(custom, value.checkuserdata())
        assertSame(listUserdataType.metaTable, value.getmetatable())
        assertEquals(2, value.len().toint())
        assertEquals("one", value[1].checkjstring())
        assertEquals("two", value.get("get").call(value, LuaValue.valueOf(2)).checkjstring())
        assertEquals("two", value.get("to_table").call(value)[2].checkjstring())
    }

    @Test
    fun customMapSupportsMutationsThroughTheSharedMetatable() = with(createLuaEngine("lua/empty.lua")) {
        val items = LuaTable()
        val custom = object : LuaMutableMapAccess {
            override val size get() = items.keyCount()
            override fun get(key: LuaValue) = items[key]
            override fun containsKey(key: LuaValue) = !items[key].isnil()
            override fun set(key: LuaValue, value: LuaValue) { items[key] = value }
            override fun remove(key: LuaValue) = items[key].also { items[key] = LuaValue.NIL }
            override fun clear() { items.keys().forEach { items[it] = LuaValue.NIL } }
            override fun toTable() = items
        }
        val value = luaTable { "items"(custom) }["items"]

        assertSame(custom, value.checkuserdata())
        assertSame(mutableMapUserdataType.metaTable, value.getmetatable())
        value["first"] = LuaValue.valueOf(7)
        assertEquals(7, items["first"].checkint())
        assertTrue(value.get("contains_key").call(value, LuaValue.valueOf("first")).checkboolean())
        assertEquals(7, value.get("remove").call(value, LuaValue.valueOf("first")).checkint())
        assertTrue(value.get("is_empty").checkboolean())
    }
}
