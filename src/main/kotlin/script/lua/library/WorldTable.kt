package org.lain.engine.script.lua.library

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.lain.engine.player.EnginePlayer
import org.lain.engine.script.lua.LuaListProjection
import org.lain.engine.script.lua.LuaScriptComponent
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.checkUserdata
import org.lain.engine.script.lua.luaBool
import org.lain.engine.script.lua.luaStr
import org.lain.engine.script.lua.LuaUserdataType
import org.lain.engine.script.lua.clear
import org.lain.engine.script.lua.library.toLuaUserdata
import org.lain.engine.script.lua.luaNum
import org.lain.engine.script.lua.luaValue
import org.lain.engine.script.lua.nullable
import org.lain.engine.script.lua.toLuaTable
import org.lain.engine.script.lua.toVoxelPos
import org.lain.engine.script.lua.userdataOrNull
import org.lain.engine.util.ListChange
import org.lain.engine.util.ecs.ComponentWorldAccess
import org.lain.engine.util.math.snapshot
import org.lain.engine.world.World
import org.lain.engine.world.invokeCommand
import org.lain.engine.world.setDynamicVoxel
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue
import org.luaj.vm2.LuaValue.NIL

// World

data class LuaWorld(
    val world: World,
    val lua: LuaScriptEngine,
    //TODO: добавить отписку
    val playerListL: LuaListProjection<EnginePlayer> = LuaListProjection(
        world.players,
        {
            context(lua, world) { toLuaUserdata() }
        }
    )
) : ComponentWorldAccess by world

context(lua: LuaScriptEngine)
fun WorldUserdataType() = LuaUserdataType<LuaWorld> {
    componentManagerMethods()

    functionSelf2("invoke_command") { (world), command ->
        val commandL = command.tojstring()
        world.invokeCommand(commandL)
        NIL
    }

    functionSelfV("add_dynamic_voxel") { (world), varargs ->
        val voxelPos = varargs.arg1().toVoxelPos()
        val networked = varargs.arg(2).nullable()?.toboolean() ?: false
        with(world) {
            val chunk = world.chunkStorage.getChunk(voxelPos)
            val existingVoxel = world.chunkStorage.getDynamicVoxel(voxelPos)
            if (chunk == null) {
                LuaValue.varargsOf(
                    NIL,
                    luaValue("chunk_not_loaded")
                )
            } else if (existingVoxel != null) {
                LuaValue.varargsOf(
                    NIL,
                    luaValue("position_occupied")
                )
            } else {
                val entity = setDynamicVoxel(voxelPos, networked)
                debugScript(
                    "voxel",
                    "($entity) created dynamic voxel, networked = $networked"
                )
                LuaValue.varargsOf(
                    entity.toLuaEntity(),
                    NIL
                )
            }
        }
    }

    functionSelf2("get_dynamic_voxel") { (world), pos ->
        val voxelPos = pos.toVoxelPos()
        with(world) {
            chunkStorage.getDynamicVoxel(voxelPos)?.toLuaEntity() ?: NIL
        }
    }

    functionSelf4("emit") { (world), accessL, event, networkedL ->
        val access = accessL.fetchComponentAccess()
        val component = when (access) {
            is LuaComponentAccess.Native -> access.asGeneric().fromLua(world.state, event)
                ?: error("could not create component ${access.componentType} for event as binding")

            is LuaComponentAccess.Script -> LuaScriptComponent(event, access.type, lua)
        }
        val networked = networkedL.toboolean()
        with(world) {
            world.emitEvent(
                component,
                access.componentType,
                networked
            ).toLuaEntity()
        }
    }

    val coroutineScope = CoroutineScope(Dispatchers.Default)
    functionSelfV("simulate_acoustic") { (world), args ->
        val server = world.server ?: error("Симуляция акустики возможна только на стороне сервера")
        val pos = args.arg(0).checktable().checkVec3()
        val volume = args.arg(1).tofloat()
        val maxVolume = args.arg(2).tofloat()
        val attenuation = args.arg(3).tofloat()
        val onResult = args.arg(4).checkfunction()
        coroutineScope.launch {
            val result = runCatching {
                server.acousticSimulator.simulateSingleSource(
                    world.id,
                    pos.snapshot(),
                    volume,
                    maxVolume,
                    attenuation
                )
            }
            server.execute {
                onResult.invoke(
                    arrayOf(
                        result.getOrNull()?.let { lua.acousticResultType.newInstance(it) } ?: NIL,
                        result.exceptionOrNull()?.message?.luaStr() ?: NIL,
                    )
                )
            }
        }
        NIL
    }

    indexSelf { self, key ->
        val world = self.world
        when (key.tojstring()) {
            "id" -> world.id.value.luaStr()
            "is_client" -> world.isClient.luaBool()
            "players" -> self.playerListL.table
            "entity" -> with(world) { world.state.toLuaEntity() }
            "scene" -> world.renderScene?.toLuaUserdata() ?: NIL
            else -> NIL
        }
    }
}

context(lua: LuaScriptEngine)
fun World.toLuaUserdata(): LuaUserdata {
    return lua.getOrCreateWorldValue(this)
}

fun LuaValue.checkWorld() = checkUserdata<LuaWorld>().world
