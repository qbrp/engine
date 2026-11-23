package org.lain.engine.script.lua.library

import org.lain.engine.chat.acoustic.AcousticSimulationResult
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.LuaUserdataType
import org.lain.engine.script.lua.NIL
import org.lain.engine.script.lua.luaNum

context(lua: LuaScriptEngine)
fun AcousticResultType() = LuaUserdataType<AcousticSimulationResult> {
    functionSelf2("volume_at") { self, pos ->
        self.getVolume(pos.asEngineVec3())?.toDouble()?.luaNum() ?: NIL
    }
    functionSelf("dispose") { self ->
        self.dispose()
        NIL
    }
}