package org.lain.engine.script.lua.library

import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.luaUserdataTable
import org.lain.engine.render.scene.RenderSceneAccess
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue.NIL

context(lua: LuaScriptEngine)
fun ServersideSceneMetaTable() = luaUserdataTable<RenderSceneAccess> {
    componentManagerMethods()
    indexSelf { _, _ -> NIL }
}

context(lua: LuaScriptEngine)
fun RenderSceneAccess.toLuaUserdata(): LuaUserdata =
    lua.getOrCreateSceneValue(this)
