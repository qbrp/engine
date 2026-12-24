package org.lain.engine.script.lua.library

import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.luaUserdataTable
import org.lain.engine.util.ecs.ComponentWorld
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue.NIL

internal class LuaScene(
    val storage: ComponentWorld,
)

context(lua: LuaScriptEngine)
fun SceneMetaTable() = luaUserdataTable<LuaScene> {
    componentManagerMethods(
        componentManager = LuaScene::storage,
    )
    indexSelf { _, _ -> NIL }
}

context(lua: LuaScriptEngine)
fun ComponentWorld.luaScene(): LuaUserdata =
    LuaUserdata(LuaScene(this)).apply { setmetatable(lua.sceneMetaTable) }
