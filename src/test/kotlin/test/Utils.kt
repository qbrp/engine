package org.lain.engine.test

import org.junit.jupiter.api.BeforeAll
import org.lain.engine.EngineSimulation
import org.lain.engine.chat.acoustic.AcousticSimulator
import org.lain.engine.data.SaveTimers
import org.lain.engine.data.connectDatabase
import org.lain.engine.item.ItemAssets
import org.lain.engine.item.ItemId
import org.lain.engine.item.ItemPrefab
import org.lain.engine.item.ItemProgressionAnimations
import org.lain.engine.player.PlayerStorage
import org.lain.engine.script.EngineId
import org.lain.engine.script.FileScriptSource
import org.lain.engine.script.ResourceScriptSource
import org.lain.engine.script.ModuleManager
import org.lain.engine.script.CompiledNamespaces
import org.lain.engine.script.CompiledContentsAccess
import org.lain.engine.script.ScriptEngine
import org.lain.engine.script.ThreadSafeCompiledContents
import org.lain.engine.script.lua.LuaDataStorage
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.compilation.BuildCompilationSettings
import org.lain.engine.server.EngineServer
import org.lain.engine.server.ServerId
import org.lain.engine.server.ServerPlatform
import org.lain.engine.transport.ServerTransportContext
import org.lain.engine.util.Injector
import org.lain.engine.util.Storage
import org.lain.engine.util.ecs.ComponentWorld
import org.lain.engine.world.World
import org.lain.engine.world.WorldId
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap

fun TestEngineSimulation(
    isClient: Boolean = false,
    tickExtension: EngineSimulation.SimulationTickExtension = EngineSimulation.SimulationTickExtension.DUMMY,
    settings: EngineSimulation.Settings = EngineSimulation.Settings.DUMMY,
    namespacedStorage: CompiledContentsAccess = ThreadSafeCompiledContents(CompiledNamespaces())
) = EngineSimulation(
    isClient,
    tickExtension,
    settings,
    PlayerStorage(),
    namespacedStorage,
    ScriptEngine.Dummy,
    Thread.currentThread(),
    useAdventureMode = false
)

fun TestComponentWorld(
    registerEngineKotlinComponents: Boolean = false
): ComponentWorld {
    return ComponentWorld(
        Thread.currentThread(),
        ConcurrentHashMap(),
        Storage(),
        registerEngineKotlinComponents
    )
}

fun DummyItemPrefab() = ItemPrefab(
    ItemId(EngineId("dummy")),
    1,
    "Dummy Item Name",
    ItemAssets.withDefaultAsset(EngineId("dummy")),
    ItemProgressionAnimations(mapOf()),
    { _ -> }
)

fun setupTestEngineServer(
    tempDir: Path,
    platform: ServerPlatform = ServerPlatform.DUMMY,
): EngineServer {
    val namespacedStorage = ThreadSafeCompiledContents(CompiledNamespaces())
    val scriptsPath = tempDir.resolve("scripts").toFile()
    scriptsPath.mkdirs()
    val entrypoint = scriptsPath.resolve("entrypoint.lua")
    val moduleManager = ModuleManager()
    ResourceScriptSource("lua/empty.lua").open().use { source ->
        entrypoint.outputStream().use { target -> source.copyTo(target) }
    }
    val luaScriptEngine = LuaScriptEngine(
        LuaScriptEngine.Dependencies(
            LuaScriptEngine.globals(),
            namespacedStorage,
            LuaDataStorage(),
            moduleManager,
            scriptsPath.path,
        ),
        FileScriptSource(entrypoint)
    )
    return EngineServer(
        ServerId("test"),
        PlayerStorage(),
        AcousticSimulator.DUMMY,
        platform,
        namespacedStorage,
        moduleManager,
        Thread.currentThread(),
        false,
        tempDir.resolve("world").toFile(),
        connectDatabase(tempDir.toString()),
        luaScriptEngine,
        SaveTimers(
            SaveTimers.Counter(20),
            SaveTimers.Counter(20),
        ),
        BuildCompilationSettings(
            scriptEngine = luaScriptEngine,
            moduleManager = moduleManager,
            compilationManifestFile = tempDir.resolve("compilation-manifest.json").toFile(),
            writeCompilationManifest = false,
        )
    ).also { server ->
        Injector.register<ServerTransportContext>(TestServerTransportContext(server))
        server.simulation.loadWorld(
            World(
                WorldId("test"),
                server.simulation
            )
        )
    }
}

fun DummyWorld() = World(
    WorldId("dummy"),
    EngineSimulation(
        false,
        EngineSimulation.SimulationTickExtension.DUMMY,
        EngineSimulation.Settings.DUMMY,
        PlayerStorage(),
        ThreadSafeCompiledContents(CompiledNamespaces()),
        ScriptEngine.Dummy,
        Thread.currentThread(),
        false
    )
)


abstract class EngineTest {
    companion object {
        @JvmStatic
        @BeforeAll
        fun beforeAll(): Unit {
            TestComponents.register()
        }
    }
}
