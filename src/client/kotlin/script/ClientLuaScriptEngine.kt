package org.lain.engine.client.script

import org.lain.engine.chat.MessageId
import org.lain.engine.client.EngineClient
import org.lain.engine.client.GameSession
import org.lain.engine.client.transport.sendC2S
import org.lain.engine.script.DynamicPacket
import org.lain.engine.script.ScriptSource
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.LuaType
import org.lain.engine.script.lua.NIL
import org.lain.engine.script.lua.library.EndpointUserdataType
import org.lain.engine.script.lua.library.coerceToLua
import org.lain.engine.script.lua.library.luaEntity
import org.lain.engine.script.lua.library.luaWorld
import org.lain.engine.script.lua.library.luaScene
import org.lain.engine.script.lua.luaTable
import org.lain.engine.script.lua.toDynamicSnapshot
import org.lain.engine.transport.Endpoint
import org.lain.engine.world.World
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue

class ClientLuaScriptEngine(
    val client: EngineClient,
    entrypoint: ScriptSource,
    dependencies: Dependencies,
) : LuaScriptEngine(dependencies, entrypoint) {
    init {
        scriptSerialization.registerClientScriptResults()
        scriptSerialization.registerArguments<ClientScriptContext.GameSessionLoad> { context ->
            context.gameSession.luaContext.gameSessionTable
        }
        scriptSerialization.registerArguments<ClientScriptContext.ItemTooltip> { context ->
            with(context.world) {
                luaTable {
                    "game_session"(gameSessionTable)
                    "world"(context.world.luaWorld())
                    "item"(context.item.luaEntity())
                }
            }
        }
        scriptSerialization.registerArguments<ClientScriptContext.TypingIndicatorEntryResolving> { context ->
            luaTable {
                "pipeline"(context.pipeline.coerceToLua())
                "player_id"(context.playerId.toString())
                "player"(context.player?.coerceToLua() ?: NIL)
            }
        }
    }

    val audioLibrary = AudioLibrary(client.audioManager, this)
    val textureLibrary = TextureLibrary()
    val lookTextureReferenceType = LookTextureReferenceType()
    val chatChannelUserdataType = ChatChannelUserdataType()
    val chatMessageUserdataType = ChatMessageUserdataType()
    val voiceBlipUserdataType = VoiceBlipUserdataType()
    val typewriterEffectUserdataType = TypewriterEffectUserdataType()
    val coercedMessages = HashMap<MessageId, LuaValue>()
    lateinit var gameSessionTable: LuaTable
    private var sceneWorld: World? = null
    private var sceneTable: LuaValue = NIL

    override fun sceneFor(world: World): LuaValue =
        if (sceneWorld === world) sceneTable else NIL

    fun clearScene() {
        sceneWorld = null
        sceneTable = NIL
    }

    override fun tickPush(world: World) = with(world) {
        super.tickPush(world)
        applyLuaEntityRpcQueues()
    }

    override fun tickPull(world: World) {
        super.tickPull(world)
        world.tickLuaVoiceBlipComponentPull()
    }

    override fun createEndpointUserdataType(): LuaType<Endpoint<DynamicPacket>, LuaUserdata> = EndpointUserdataType {
        functionSelf2("send_serverbound") { self, value ->
            self.sendC2S(DynamicPacket(value.toDynamicSnapshot()))
            NIL
        }
    }

    fun setupClientGameSession(gameSession: GameSession) {
        val world = gameSession.world
        if (sceneWorld !== world) {
            sceneTable = gameSession.renderScene.componentWorld.luaScene(gameSession.simulation)
            sceneWorld = world
        }
        setupGame(RuntimeDependencies(gameSession.simulation))
        gameSessionTable = GameSessionTable(gameSession)
        engineTable["game_session"] = gameSessionTable
        loadWorld(world)
    }
}
