package org.lain.engine.test.script.lua.runtime

import java.util.LinkedList
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.lain.engine.script.lua.toSharedLustList
import org.lain.engine.script.lua.toSharedLuaMutableList
import org.lain.engine.script.lua.toSharedLuaObservableMap
import org.lain.engine.script.lua.toSharedLuaMutableMap
import org.lain.engine.script.lua.toSharedLuaQueue
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.util.ObservableIndexedMap
import org.lain.engine.util.ObservableMap
import org.luaj.vm2.LuaValue

class LuaCollectionsTest : LuaScriptEngineTestBase() {
    @Test
    fun listProvidesOneBasedReadAccess() = with(createLuaEngine("lua/empty.lua")) {
        val value = listOf("one", "two").toSharedLustList(
            valueToLua = LuaValue::valueOf,
        )

        assertEquals(2, value.len().toint())
        assertEquals("one", value[1].tojstring())
        assertEquals("two", value.get("get").call(value, LuaValue.valueOf(2)).tojstring())
        assertTrue(value[3].isnil())
    }

    @Test
    fun mutableListMutationsUpdateBackingList() = with(createLuaEngine("lua/empty.lua")) {
        val values = mutableListOf(1, 2)
        var changes = 0
        val value = values.toSharedLuaMutableList(
            valueToLua = LuaValue::valueOf,
            valueFromLua = LuaValue::checkint,
            onChanged = { changes++ },
        )

        value[1] = LuaValue.valueOf(3)
        value.get("add").call(value, LuaValue.valueOf(4))
        val removed = value.get("remove_at").call(value, LuaValue.valueOf(2))

        assertEquals(listOf(3, 4), values)
        assertEquals(2, removed.toint())
        assertEquals(3, changes)
    }

    @Test
    fun mutableMapSupportsIndexAccessAndNilRemoval() = with(createLuaEngine("lua/empty.lua")) {
        val values = mutableMapOf("first" to 1)
        var changes = 0
        val value = values.toSharedLuaMutableMap(
            keyToLua = LuaValue::valueOf,
            keyFromLua = LuaValue::checkjstring,
            valueToLua = LuaValue::valueOf,
            valueFromLua = LuaValue::checkint,
            onChanged = { changes++ },
        )

        value["second"] = LuaValue.valueOf(2)
        value["first"] = LuaValue.NIL

        assertEquals(mapOf("second" to 2), values)
        assertEquals(2, value["second"].toint())
        assertFalse(value.get("is_empty").toboolean())
        assertEquals(2, changes)
    }

    @Test
    fun observableMapUsesTheSharedMapTypeAndStaysLive() = with(createLuaEngine("lua/empty.lua")) {
        val values = ObservableMap<String, String>()
        var changes = 0
        val subscription = values.subscribe { changes++ }
        val value = values.toSharedLuaObservableMap(
            keyToLua = LuaValue::valueOf,
            keyFromLua = LuaValue::checkjstring,
            valueToLua = LuaValue::valueOf,
            valueFromLua = { key, item -> "$key:${item.checkjstring()}" },
        )

        value["first"] = LuaValue.valueOf("one")
        values["second"] = "two"
        assertEquals("first:one", values["first"])
        assertEquals("two", value["second"].checkjstring())
        value["first"] = LuaValue.NIL
        assertEquals(3, changes)
        assertSame(mutableMapUserdataType.metaTable, value.getmetatable())
        subscription.close()
    }

    @Test
    fun indexedMapUsesTheSharedListTypeAndPreservesKeys() = with(createLuaEngine("lua/empty.lua")) {
        val values = ObservableIndexedMap(mapOf(1 to 1, 2 to 2))
        val value = values.toSharedLuaMutableList(
            keyOf = { it },
            valueToLua = LuaValue::valueOf,
            valueFromLua = LuaValue::checkint,
        )

        value[1] = LuaValue.valueOf(3)
        values[4] = 4
        assertEquals(listOf(3, 2, 4), values.toList())
        assertEquals(3, value.len().toint())
        assertEquals(4, value[3].checkint())
        assertThrows(IllegalArgumentException::class.java) {
            value.get("add").call(value, LuaValue.valueOf(2))
        }
        assertEquals(listOf(3, 2, 4), values.toList())
        value.get("remove_at").call(value, LuaValue.valueOf(2))
        assertEquals(listOf(3, 4), values.toList())
        assertSame(mutableListUserdataType.metaTable, value.getmetatable())
    }

    @Test
    fun queueExposesQueueOperations() = with(createLuaEngine("lua/empty.lua")) {
        val values = LinkedList(listOf("first", "second"))
        var changes = 0
        val value = values.toSharedLuaQueue(
            valueToLua = LuaValue::valueOf,
            valueFromLua = LuaValue::checkjstring,
            onChanged = { changes++ },
        )

        val first = value.get("poll").call(value)
        value.get("add").call(value, LuaValue.valueOf("third"))

        assertEquals("first", first.tojstring())
        assertEquals(listOf("second", "third"), values.toList())
        assertEquals("second", value.get("peek").call(value).tojstring())
        assertEquals(2, changes)
    }

    @Test
    fun collectionMetatablesBelongToTheirCreatingEngine() {
        val first = createLuaEngine("lua/empty.lua")
        val second = createLuaEngine("lua/empty.lua")
        val firstList = with(first) { listOf("first").toSharedLustList(LuaValue::valueOf) }
        val secondList = with(second) { listOf("second").toSharedLustList(LuaValue::valueOf) }

        assertSame(first.listUserdataType.metaTable, firstList.getmetatable())
        assertSame(second.listUserdataType.metaTable, secondList.getmetatable())
        assertNotSame(firstList.getmetatable(), secondList.getmetatable())
    }
}
