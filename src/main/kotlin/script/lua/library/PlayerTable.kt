package org.lain.engine.script.lua.library

import org.lain.engine.player.hasPermission
import org.lain.engine.player.EnginePlayer
import org.lain.engine.player.displayNameString
import org.lain.engine.player.narration
import org.lain.engine.player.username
import org.lain.engine.script.lua.*
import org.lain.engine.world.invokeCommand
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue
import org.luaj.vm2.LuaValue.NIL

context(lua: LuaScriptEngine)
fun PlayerMetaTable() = luaUserdataTable<EnginePlayer> {
    functionSelf2("has_permission") { player, permission ->
        player.hasPermission(permission.tojstring()).luaBool()
    }
    functionSelf2("narration") { player, narration ->
        if (!player.world.isClient) return@functionSelf2 NIL
        player.narration(
            narration.get("message").tojstring(),
            narration.get("time").toint(),
            narration.get("kick").nullable()?.toboolean() ?: false,
        )
        NIL
    }
    functionSelf3("invoke_command") { player, command, root ->
        val commandStr = command.tojstring()
        val rootBl = root.nullable()?.toboolean() ?: false
        player.invokeCommand(commandStr, rootBl)
        NIL
    }

    indexSelf { player, key ->
        when (key.tojstring()) {
            "uuid" -> player.id.value.toString().luaStr()
            "id" -> player.entity.toLuaEntityRef()
            "entity" -> with(player.world) { player.entity.toLuaEntity() }
            "world" -> player.world.toLuaUserdata()
            "display_name" -> player.displayNameString.luaStr()
            "user_name" -> player.username.luaStr()
            else -> with(player.world) {
                val entity = player.entity.toLuaEntity()
                val method = entity.get(key)

                if (!method.isfunction()) {
                    method
                } else {
                    varargsFunction { args ->
                        method.invoke(
                            LuaValue.varargsOf(entity, args.subargs(2))
                        )
                    }
                }
            }
        }
    }
}

fun LuaValue.checkPlayer() = this.checkuserdata() as EnginePlayer

context(context: LuaScriptEngine)
fun EnginePlayer.toLuaUserdata(): LuaUserdata {
    val userdata = LuaUserdata(this)
    userdata.setmetatable(context.playerMetaTable)
    return userdata
}
