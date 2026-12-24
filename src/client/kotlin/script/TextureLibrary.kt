package org.lain.engine.client.script

import net.minecraft.resources.ResourceLocation
import org.lain.engine.client.account.LookTextureManager
import org.lain.engine.player.character.Look
import org.lain.engine.script.lua.LuaUserdataType
import org.lain.engine.script.lua.NIL
import org.lain.engine.script.lua.library.toLook
import org.lain.engine.script.lua.luaStr
import org.lain.engine.script.lua.luaTable
import org.luaj.vm2.LuaTable

class LookTextureReference internal constructor(
    private val lookTextureManager: LookTextureManager,
    val look: Look,
) {
    val texture: ResourceLocation? get() = lookTextureManager.getOrDownloadTextureNullable(look)
}

context(lua: ClientLuaScriptEngine)
fun LookTextureReferenceType() = LuaUserdataType<LookTextureReference>() {
    indexSelf { self, key ->
        if (key.tojstring() == "id") self.texture?.toString()?.luaStr() ?: NIL else NIL
    }
}

context(lua: ClientLuaScriptEngine)
fun TextureLibrary(): LuaTable {
    return luaTable {
        function1("look") { value ->
            val look = value.checktable().toLook()
            LookTextureReference(lua.client.lookTextureManager, look).toLuaUserdata()
        }
    }
}

context(lua: ClientLuaScriptEngine)
fun LookTextureReference.toLuaUserdata() = lua.lookTextureReferenceType.newInstance(this)
