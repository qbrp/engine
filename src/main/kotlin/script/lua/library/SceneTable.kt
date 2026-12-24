package org.lain.engine.script.lua.library

import org.lain.engine.EngineSimulation
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.luaUserdataTable
import org.lain.engine.util.ecs.ComponentWorld
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue.NIL

internal class LuaScene(
    val storage: ComponentWorld,
    val simulation: EngineSimulation,
)

context(lua: LuaScriptEngine)
fun SceneMetaTable() = luaUserdataTable<LuaScene> {
    componentManagerMethods(
        componentManager = LuaScene::storage,
        simulation = LuaScene::simulation,
    )
    indexSelf { _, _ -> NIL }
}

context(lua: LuaScriptEngine)
fun ComponentWorld.luaScene(simulation: EngineSimulation): LuaUserdata =
    LuaUserdata(LuaScene(this, simulation)).apply { setmetatable(lua.sceneMetaTable) }
