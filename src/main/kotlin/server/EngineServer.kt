package org.lain.engine.server

import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.lain.engine.transport.request.CLIENTBOUND_REQUEST_RESPONSE_ENDPOINT
import org.lain.engine.transport.request.SERVERBOUND_REQUEST_ENDPOINT
import org.lain.engine.transport.request.SERVERBOUND_CANCEL_REQUEST_ENDPOINT
import org.jetbrains.exposed.v1.jdbc.Database
import org.lain.engine.EngineSimulation
import org.lain.engine.chat.acoustic.AcousticSimulator
import org.lain.engine.chat.tickChatInputSystem
import org.lain.engine.data.*
import org.lain.engine.player.*
import org.lain.engine.player.character.CharacterManager
import org.lain.engine.player.interaction.tickTestAction
import org.lain.engine.script.ModuleManager
import org.lain.engine.script.CompiledContentsAccess
import org.lain.engine.script.ScriptContext
import org.lain.engine.script.compilation.Build
import org.lain.engine.script.compilation.BuildCompilationSettings
import org.lain.engine.script.compilation.CompilationFailedException
import org.lain.engine.script.compilation.compileBuild
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.tickEntityInspection
import org.lain.engine.server.replication.tickReplicationSystem
import org.lain.engine.util.*
import org.lain.engine.world.World
import org.lain.engine.world.WorldId
import org.lain.engine.world.updateVoxelEvents
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executor

class EngineServer(
    id: ServerId,
    val playerStorage: PlayerStorage,
    val acousticSimulator: AcousticSimulator,
    val platform: ServerPlatform,
    val namespacedStorage: CompiledContentsAccess,
    val moduleManager: ModuleManager,
    val thread: Thread,
    val isReplay: Boolean,
    savePath: File,
    val database: Database,
    val luaScriptEngine: LuaScriptEngine,
    val saveTimers: SaveTimers,
    val buildCompilationSettings: BuildCompilationSettings
) : Executor, EngineSimulation.SimulationTickExtension, EngineSimulation.Settings {
    private val taskQueue = ConcurrentLinkedQueue<Runnable>()

    val handler = ServerHandler(this)
    val dataPrepareDispatcher = this.asCoroutineDispatcher()

    val requests = ServerRequests(
        dataPrepareDispatcher,
        playerStorage,
        { context, packet -> CLIENTBOUND_REQUEST_RESPONSE_ENDPOINT.sendS2C(packet, context.sender) },
    )

    @Volatile
    var globals: ServerGlobals = ServerGlobals(id, savePath = savePath)
        private set

    var stopped = false
    val tickTimes = FixedSizeList<Int>(20)
    val itemLoader = ItemLoader(this, database)
    val playerPersistence = PlayerPersistence(this)
    val characterManager = CharacterManager(this, platform.backend)
    val playerLoader = PlayerLoader(this, itemLoader, characterManager)
    val chunkPersistence = ChunkPersistence(this, database)
    val entityCoordinator = EntityCoordinator()
    val simulation = EngineSimulation(
        false,
        this,
        this,
        playerStorage,
        namespacedStorage,
        luaScriptEngine,
        thread,
        globals.useAdventureMode
    )
    val callbacks get() = simulation.callbacks

    fun run() {
        handler.run()
        SERVERBOUND_REQUEST_ENDPOINT.registerReceiver { context ->
            if (!stopped) execute { requests.onRequest(context, this) }
        }
        SERVERBOUND_CANCEL_REQUEST_ENDPOINT.registerReceiver { context ->
            if (!stopped) execute { requests.onCancel(context, this) }
        }
    }

    fun stop() {
        assert(isOnThread())
        if (stopped) return
        stopped = true
        handler.invalidate()
        requests.close()
    }

    fun recompileBuild(player: EnginePlayer?) {
        val build = try {
            moduleManager.composeModules(luaScriptEngine)
            compileBuild(buildCompilationSettings).successOrThrow()
        } catch (e: CompilationFailedException) {
            if (player != null) {
                e.log()
                handler.sendNotification(
                    player, Notification.COMPILATION_ERROR, false
                )
            }
            return
        }
        loadBuild(build)
    }

    fun loadBuild(build: Build) {
        simulation.loadBuild(build)
        handler.onBuildRecompiled()
        platform.onCompiled(namespacedStorage.get())
        build.namespaces.endpoints.forEach { (id, staticEndpoint) ->
            val endpoint = staticEndpoint.endpoint
            endpoint.unregisterReceiver()
            endpoint.registerReceiver { ctx ->
                val player = playerStorage.get(ctx.sender) ?: return@registerReceiver
                staticEndpoint.serverHandler?.execute(
                    ScriptContext.ServerEndpointHandler(player, value)
                )
            }
        }
        build.log()
    }

    override fun World.tickDataPreparation() = with(platform) {
        handler.processHandlerTasks()
        taskQueue.flush { it.run() }
        tickDataPreparation()
    }

    override fun World.afterInteractions() {
        tickTestAction()
        tickEntityInspection(handler) // Отсылаем слепок данных игроку
    }

    override fun World.afterOperations() = with(platform) {
        // Обработка взаимодействий с вокселями
        tickDataApply()
        updateVoxelEvents(handler)
        tickChatInputSystem(this@EngineServer)
    }

    override fun World.beforeEventCleanup() = with(platform) {
        cleanupDisconnectedPlayers(this@EngineServer)
        tickReplicationSystem(this@EngineServer)
        tickUnloadSystem(entityCoordinator, saveTimers)
        tickSaveSystem()
    }

    fun update(): Unit = with(namespacedStorage) {
        if (stopped) return@with
        val start = Timestamp()
        simulation.tick()

        saveTimers.items.tick()
        saveTimers.containers.tick()

        tickTimes.add(start.timeElapsed().toInt())
    }

    // dataPrepare
    fun updateGlobals(update: (ServerGlobals) -> ServerGlobals) = execute {
        globals = update(globals)
        handler.onServerSettingsUpdate()
        simulation.useAdventureMode = globals.useAdventureMode
    }

    fun instantiatePlayer(player: EnginePlayer) =
        with(player.world) {
            simulation.instantiatePlayer(player)

            if (!globals.spectateOnJoin) {
                player.stopSpectating()
            }

            handler.onPlayerInstantiation(player)
        }

    override fun execute(r: Runnable) {
        taskQueue += r
    }

    fun isOnThread() = Thread.currentThread() == thread

    fun getWorld(id: WorldId): World {
        return simulation.worlds[id] ?: throw IllegalArgumentException("World with id $id not found")
    }

    fun allWorlds() = simulation.worlds.values

    fun hasPermission(player: EnginePlayer, permission: String) = platform.hasPermission(player, permission)

    fun logInMainThread(loggerGetter: EngineServer.(tick: Long) -> Log) {
        val tick = simulation.ticks
        execute {
            EngineLogger.log(loggerGetter(tick))
        }
    }

    fun logInMainThread(world: World, loggerGetter: context(World) EngineServer.(tick: Long) -> Log) {
        val tick = simulation.ticks
        execute {
            with(world) {
                EngineLogger.log(loggerGetter(tick))
            }
        }
    }
}
