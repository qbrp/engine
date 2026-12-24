package org.lain.engine.script.lua

import org.lain.engine.util.ListChange
import org.lain.engine.util.ObservableList
import org.luaj.vm2.LuaValue

class LuaListProjection<T>(
    val list: ObservableList<T>,
    private val toLua: T.() -> LuaValue
) {
    val table = list.toLuaTable { it.toLua() }
    private val subscription = list.subscribe {
        when(it) {
            ListChange.Clear -> table.clear()
            is ListChange.Insert<T> -> table.insert(it.index, it.item.toLua())
            is ListChange.Remove<T> -> table.remove(it.index)
            is ListChange.Replace<T> -> table.set(it.index, it.new.toLua())
        }
    }

    fun close() = subscription.close()
}