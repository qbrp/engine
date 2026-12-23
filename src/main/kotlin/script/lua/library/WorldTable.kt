package org.lain.engine.script.lua.library

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.lain.engine.script.lua.LuaScriptComponent
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.luaBool
import org.lain.engine.script.lua.luaStr
import org.lain.engine.script.lua.luaUserdataTable
import org.lain.engine.script.lua.luaValue
import org.lain.engine.script.lua.nullable
import org.lain.engine.script.lua.toLuaList
import org.lain.engine.script.lua.toVoxelPos
import org.lain.engine.util.math.snapshot
import org.lain.engine.world.World
import org.lain.engine.world.invokeCommand
import org.lain.engine.world.setDynamicVoxel
import org.luaj.vm2.LuaValue
import org.luaj.vm2.LuaValue.NIL

// World

context(lua: LuaScriptEngine)
fun WorldMetaTable() = luaUserdataTable<World> {
    componentManagerMethods(
        componentManager = World::componentManager,
        simulation = World::simulation,
        gameplayWorld = { it },
    )

    functionSelf2("invoke_command") { world, command ->
        val commandL = command.tojstring()
        world.invokeCommand(commandL)
        NIL
    }

    functionSelfV("add_dynamic_voxel") { world, varargs ->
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
                    entity.luaEntity(),
                    NIL
                )
            }
        }
    }

    functionSelf2("get_dynamic_voxel") { world, pos ->
        val voxelPos = pos.toVoxelPos()
        with(world) {
            chunkStorage.getDynamicVoxel(voxelPos)?.luaEntity() ?: NIL
        }
    }

    functionSelf4("emit") { world, accessL, event, networkedL ->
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
            ).luaEntity()
        }
    }

    val coroutineScope = CoroutineScope(Dispatchers.Default)
    functionSelfV("simulate_acoustic") { world, args ->
        val server = world.server ?: error("Симуляция акустики возможна только на стороне сервера")
        val pos = args.arg(0).checktable().asEngineVec3()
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
            onResult.invoke(
                arrayOf(
                    result.getOrNull()?.let { lua.acousticResultType.newInstance(it) } ?: NIL,
                    result.exceptionOrNull()?.message?.luaStr() ?: NIL,
                )
            )
        }
        NIL
    }

    indexSelf { self, key ->
        when (key.tojstring()) {
            "id" -> self.id.value.luaStr()
            "is_client" -> self.isClient.luaBool()
            "players" -> self.players.toLuaList { it.coerceToLua() }
            "entity" -> with(self) { self.state.luaEntity() }
            "scene" -> lua.sceneFor(self)
            else -> NIL
        }
    }
}

context(lua: LuaScriptEngine)
fun World.luaWorld(): LuaValue {
    return lua.worldsList[id.value.luaStr()]
}

fun LuaValue.asEngineWorld() = this.checkuserdata() as World