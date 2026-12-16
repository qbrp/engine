package org.lain.engine.test.support

import java.nio.file.Path
import org.lain.engine.chat.acoustic.AcousticSimulator
import org.lain.engine.data.SaveTimers
import org.lain.engine.test.support.connectTestDatabase
import org.lain.engine.player.PlayerStorage
import org.lain.engine.script.CompiledNamespaces
import org.lain.engine.script.FileScriptSource
import org.lain.engine.script.ModuleManager
import org.lain.engine.script.ResourceScriptSource
import org.lain.engine.script.ThreadSafeCompiledContents
import org.lain.engine.script.compilation.BuildCompilationSettings
import org.lain.engine.script.lua.LuaDataStorage
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.server.EngineServer
import org.lain.engine.server.ServerId
import org.lain.engine.server.ServerPlatform
import org.lain.engine.transport.ServerTransportContext
import org.lain.engine.util.Injector
import org.lain.engine.world.World
import org.lain.engine.world.WorldId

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
            scriptsPath = scriptsPath.path,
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
        connectTestDatabase(),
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
