package org.lain.engine.mc.server

import net.fabricmc.api.DedicatedServerModInitializer
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.minecraft.CrashReport
import net.minecraft.ReportedException
import org.lain.engine.script.*
import org.lain.engine.script.compilation.Build
import org.lain.engine.script.compilation.BuildCompilationSettings
import org.lain.engine.script.compilation.CompilationFailedException
import org.lain.engine.script.compilation.compileBuild
import org.lain.engine.script.lua.*
import org.lain.engine.util.file.FileSystem
import org.lain.engine.util.file.loadOrCreateServerConfig
import org.lain.engine.util.registerMinecraftServer
import java.io.File
import java.util.*

class DedicatedServerEngineMod : DedicatedServerModInitializer {
    private lateinit var luaScriptEngine: LuaScriptEngine
    private lateinit var buildCompilationSettings: BuildCompilationSettings
    private val moduleManager = ModuleManager()
    private var namespacedStorage = ThreadSafeCompiledContents(CompiledNamespaces())

    private fun createLuaContext(entrypointScript: File): LuaScriptEngine {
        moduleManager.composeModules()
        return LuaScriptEngine(
            LuaScriptEngine.Dependencies(
                LuaScriptEngine.globals(),
                namespacedStorage,
                LuaDataStorage(),
                moduleManager,
            ),
            FileScriptSource(entrypointScript),
        )
    }

    private fun createCompilationSettings(writeCompilationManifest: Boolean): BuildCompilationSettings {
        return BuildCompilationSettings(
            luaScriptEngine,
            moduleManager,
            FileSystem.compilationManifestFile(FileSystem.scripts),
            writeCompilationManifest
        )
    }

    override fun onInitializeServer() {
        val config = loadOrCreateServerConfig()
        val entrypointScript = FileSystem.compilationEntrypoint
        if (!entrypointScript.exists()) {
            entrypointScript.createNewFile()
            entrypointScript.writeDefaultLuaEntrypointScript()
        }
        luaScriptEngine = createLuaContext(entrypointScript)
        luaScriptEngine.setup()

        buildCompilationSettings = createCompilationSettings(config.writeCompilationManifest)
        val compilationResult = build(entrypointScript, buildCompilationSettings)

        ServerLifecycleEvents.SERVER_STARTING.register { server ->
            val dependencies = EngineMinecraftServer.Dependencies(
                server,
                luaScriptEngine,
                moduleManager,
                buildCompilationSettings,
                compilationResult,
                config,
                namespacedStorage
            )
            registerMinecraftServer(
                DedicatedEngineMinecraftServer(dependencies)
            )
        }
    }

    fun build(entrypointScript: File, settings: BuildCompilationSettings): Build {
        val scanner = Scanner(System.`in`)
        error@ while (true) {
            try {
                return compileBuild(settings).successOrThrow()
            } catch (e: CompilationFailedException) {
                ScriptEngine.LOGGER.error("Не удалось скомпилировать ресурсы Engine!")
                e.log()
                ScriptEngine.LOGGER.info("Перекомпилировать заново? y - да, n - выключить сервер")
                while (true) {
                    when (scanner.nextLine().lowercase()) {
                        "y" -> {
                            luaScriptEngine = createLuaContext(entrypointScript)
                            luaScriptEngine.setup()
                            buildCompilationSettings = createCompilationSettings(buildCompilationSettings.writeCompilationManifest)
                            continue@error
                        }

                        "n" -> throw ReportedException(CrashReport("Engine compilation", e))
                        else -> ScriptEngine.LOGGER.warn("y - да, n - выключить сервер")
                    }
                }
            }
        }
    }
}
