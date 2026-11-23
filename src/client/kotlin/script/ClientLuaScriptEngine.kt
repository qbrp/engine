package org.lain.engine.client.script

import org.lain.engine.client.EngineClient
import org.lain.engine.client.GameSession
import org.lain.engine.script.CallbackType
import org.lain.engine.script.ScriptContext
import org.lain.engine.script.ScriptSource
import org.lain.engine.script.ScriptValue
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.NIL
import org.lain.engine.script.lua.library.coerceToLua
import org.lain.engine.script.lua.library.luaEntity
import org.lain.engine.script.lua.library.luaWorld
import org.lain.engine.script.lua.library.toLuaValue
import org.lain.engine.script.lua.luaTable
import org.lain.engine.world.World
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue

class ClientLuaScriptEngine(
    val client: EngineClient,
    entrypoint: ScriptSource,
    dependencies: Dependencies,
) : LuaScriptEngine(dependencies, entrypoint) {
    val audioLibrary = AudioLibrary(client.audioManager)
    val textureLibrary = TextureLibrary()
    lateinit var gameSessionTable: LuaTable

    override fun tickPush(world: World) = with(world) {
        super.tickPush(world)
        applyLuaEntityRpcQueues()
    }

    override fun listCallbackTypes(): List<CallbackType<out ScriptContext, out ScriptValue>> {
        return super.listCallbackTypes() + ClientCallbacks.list()
    }

    override fun mapScriptContext(context: ScriptContext): LuaValue {
        return when(context) {
            is ClientScriptContext.ItemTooltip -> with(context.world) {
                luaTable {
                    "game_session"(gameSessionTable)
                    "world"(context.world.luaWorld())
                    "item"(context.item.luaEntity())
                }
            }
            is ClientScriptContext.TypingIndicatorEntryResolving -> luaTable {
                "pipeline"(context.pipeline.toLuaValue())
                "player_id"(context.playerId.toString())
                "player"(context.player?.coerceToLua() ?: NIL)
            }
            else -> super.mapScriptContext(context)
        }
    }

    fun setupClientGameSession(gameSession: GameSession) {
        val world = gameSession.world
        setupGame(RuntimeDependencies(gameSession.simulation))
        gameSessionTable = GameSessionTable(gameSession)
        engineTable["game_session"] = gameSessionTable
        loadWorld(world)
    }
}
