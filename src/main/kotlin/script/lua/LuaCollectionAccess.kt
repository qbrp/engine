package org.lain.engine.script.lua

import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue

interface LuaCollectionAccess {
    val size: Int
    fun get(key: LuaValue): LuaValue
    fun toTable(): LuaTable

    context(lua: LuaScriptEngine)
    fun toLuaValue(): LuaUserdata
}

interface LuaMutableMapAccess : LuaCollectionAccess {
    fun containsKey(key: LuaValue): Boolean
    fun set(key: LuaValue, value: LuaValue)
    fun remove(key: LuaValue): LuaValue
    fun clear()

    context(lua: LuaScriptEngine)
    override fun toLuaValue(): LuaUserdata = lua.mutableMapUserdataType.newInstance(this)
}

interface LuaListAccess : LuaCollectionAccess {
    context(lua: LuaScriptEngine)
    override fun toLuaValue(): LuaUserdata = lua.listUserdataType.newInstance(this)
}

interface LuaMutableListAccess : LuaListAccess {
    fun set(index: LuaValue, value: LuaValue)
    fun add(value: LuaValue)
    fun removeAt(index: LuaValue): LuaValue
    fun clear()

    context(lua: LuaScriptEngine)
    override fun toLuaValue(): LuaUserdata = lua.mutableListUserdataType.newInstance(this)
}

interface LuaQueueAccess : LuaListAccess {
    fun peek(): LuaValue
    fun poll(): LuaValue
    fun add(value: LuaValue)
    fun clear()

    context(lua: LuaScriptEngine)
    override fun toLuaValue(): LuaUserdata = lua.queueUserdataType.newInstance(this)
}

context(lua: LuaScriptEngine)
internal fun LuaMutableMapUserdataType() = LuaUserdataType<LuaMutableMapAccess> {
    indexSelf { self, key ->
        when (key.tojstring()) {
            "size" -> luaValue(self.size)
            "is_empty" -> luaValue(self.size == 0)
            else -> self.get(key)
        }
    }
    newIndexSelf(LuaMutableMapAccess::set)
    functionSelf2("get", LuaMutableMapAccess::get)
    functionSelf2("contains_key") { self, key -> luaValue(self.containsKey(key)) }
    functionSelf2("remove", LuaMutableMapAccess::remove)
    functionSelf("clear") { self -> self.clear(); LuaValue.NIL }
    functionSelf("to_table", LuaMutableMapAccess::toTable)
    lengthSelf(LuaMutableMapAccess::size)
}

context(lua: LuaScriptEngine)
internal fun LuaListUserdataType() = LuaUserdataType<LuaListAccess> {
    indexSelf { self, key ->
        when (key.tojstring()) {
            "size" -> luaValue(self.size)
            "is_empty" -> luaValue(self.size == 0)
            else -> self.get(key)
        }
    }
    functionSelf2("get", LuaListAccess::get)
    functionSelf("to_table", LuaListAccess::toTable)
    lengthSelf(LuaListAccess::size)
}

context(lua: LuaScriptEngine)
internal fun LuaMutableListUserdataType() = LuaUserdataType<LuaMutableListAccess> {
    indexSelf { self, key ->
        when (key.tojstring()) {
            "size" -> luaValue(self.size)
            "is_empty" -> luaValue(self.size == 0)
            else -> self.get(key)
        }
    }
    newIndexSelf(LuaMutableListAccess::set)
    functionSelf2("get", LuaMutableListAccess::get)
    functionSelf3("set") { self, index, value -> self.set(index, value); LuaValue.NIL }
    functionSelf2("add") { self, value -> self.add(value); LuaValue.NIL }
    functionSelf2("remove_at", LuaMutableListAccess::removeAt)
    functionSelf("clear") { self -> self.clear(); LuaValue.NIL }
    functionSelf("to_table", LuaMutableListAccess::toTable)
    lengthSelf(LuaMutableListAccess::size)
}

context(lua: LuaScriptEngine)
internal fun LuaQueueUserdataType() = LuaUserdataType<LuaQueueAccess> {
    indexSelf { self, key ->
        when (key.tojstring()) {
            "size" -> luaValue(self.size)
            "is_empty" -> luaValue(self.size == 0)
            else -> self.get(key)
        }
    }
    functionSelf("peek", LuaQueueAccess::peek)
    functionSelf("poll", LuaQueueAccess::poll)
    functionSelf2("add") { self, value -> self.add(value); LuaValue.NIL }
    functionSelf("clear") { self -> self.clear(); LuaValue.NIL }
    functionSelf("to_table", LuaQueueAccess::toTable)
    lengthSelf(LuaQueueAccess::size)
}

