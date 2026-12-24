package org.lain.engine.script.lua.library

import org.lain.cyberia.ecs.getComponent
import org.lain.engine.player.EnginePlayer
import org.lain.engine.player.PlayerComponent
import org.lain.engine.script.DynamicPacket
import org.lain.engine.script.StaticEndpoint
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.LuaUserdataType
import org.lain.engine.script.lua.NIL
import org.lain.engine.script.lua.UserdataLuaTableBuilder
import org.lain.engine.script.lua.luaStr
import org.lain.engine.script.lua.toDynamicSnapshot
import org.lain.engine.transport.Endpoint
import org.lain.engine.util.getEntityDebugNameId

context(lua: LuaScriptEngine)
fun EndpointUserdataType(build: UserdataLuaTableBuilder<Endpoint<DynamicPacket>>.() -> Unit) = LuaUserdataType<Endpoint<DynamicPacket>> {
    indexSelf { self, key ->
        when (key.tojstring()) {
            "id" -> self.identifier.luaStr()
            else -> NIL
        }
    }
    build.invoke(this)
}

context(lua: LuaScriptEngine)
fun ServerEndpointUserdataType() = EndpointUserdataType {
    functionSelf3("send_clientbound") { self, player, value ->
        val player = when (val jvmValue = player.checkuserdata()) {
            is EnginePlayer -> jvmValue
            is LuaEntity -> with(requireNotNull(jvmValue.world) { "Expected a gameplay entity" }) {
                val entity = jvmValue.id
                entity.getComponent<PlayerComponent>()?.player ?: run {
                    val debugName = entity.getEntityDebugNameId()
                    error("Entity $debugName is not player")
                }
            }
            else -> error("$jvmValue is not Entity or Player")
        }
        self.sendS2C(
            DynamicPacket(value.toDynamicSnapshot()),
            player.id
        )
        NIL
    }
}

context(lua: LuaScriptEngine)
fun StaticEndpoint.coerceToLua() = lua.endpointUserdataType.newInstance(endpoint)
