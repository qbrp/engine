package org.lain.engine.client.mc

import com.charleskorn.kaml.YamlException
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import org.lain.engine.mc.server.EngineMinecraftServer
import org.lain.engine.client.EngineClient
import org.lain.engine.client.EngineMinecraftClient
import org.lain.engine.client.transport.ClientTransport
import org.lain.engine.player.character.CharacterData
import org.lain.engine.player.character.ServerboundSelectedCharacter
import org.lain.engine.player.character.EngineBackend
import org.lain.engine.script.*
import org.lain.engine.script.compilation.BuildCompilationSettings
import org.lain.engine.script.compilation.CompilationFailedException
import org.lain.engine.script.compilation.compileBuild
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.writeDefaultLuaEntrypointScript
import org.lain.engine.transport.ServerTransportContext
import org.lain.engine.util.Injector
import org.lain.engine.util.file.FileSystem
import org.lain.engine.util.file.loadOrCreateServerConfig
import org.lain.engine.util.registerMinecraftServer

class IntegratedEngineMinecraftServer(
    dependencies: Dependencies,
    client: EngineClient
) : EngineMinecraftServer(dependencies), EngineBackend {
    override val transportContext: ServerTransportContext = ServerSingleplayerTransport(client, engine)
    override val backend: EngineBackend
        get() = this

    override suspend fun validateCharacter(
        canProvideCharacters: Boolean,
        request: ServerboundSelectedCharacter
    ): CharacterData {
        require(request is ServerboundSelectedCharacter.Provided)
        return request.character
    }

    companion object {
        var serverStartFail: Exception? = null

        fun registerEvent(client: EngineMinecraftClient) {
            ServerLifecycleEvents.SERVER_STARTING.register { server ->
                client.engine.moduleManager.composeModules()
                val dependencies = try {
                    val config = loadOrCreateServerConfig()
                    val entrypoint = FileSystem.compilationEntrypoint
                    if (!entrypoint.exists()) {
                        entrypoint.createNewFile()
                        runCatching {
                            entrypoint.writeDefaultLuaEntrypointScript()
                        }
                            .onFailure { entrypoint.delete() }
                            .getOrThrow()
                    }
                    val namespacedStorage = ThreadSafeCompiledContents(CompiledNamespaces())
                    val scriptsPath = FileSystem.scripts
                    val dependencies = LuaScriptEngine.Dependencies(
                        LuaScriptEngine.globals(),
                        namespacedStorage,
                        client.engine.luaDataStorage,
                        client.engine.moduleManager,
                        scriptsPath = scriptsPath.path
                    )
                    val scriptEngine = LuaScriptEngine(dependencies, FileScriptSource(entrypoint))
                    scriptEngine.setup()
                    val buildCompilationSettings = BuildCompilationSettings(
                        scriptEngine,
                        client.engine.moduleManager,
                        FileSystem.compilationManifestFile(scriptsPath),
                        config.writeCompilationManifest
                    )
                    val build = compileBuild(buildCompilationSettings).successOrThrow()
                    Dependencies(
                        server,
                        scriptEngine,
                        client.engine.moduleManager,
                        buildCompilationSettings,
                        build,
                        config,
                        namespacedStorage
                    )
                } catch (e: Exception) {
                    if (e is CompilationFailedException || e is YamlException) {
                        serverStartFail = e
                        return@register
                    } else {
                        throw e
                    }
                }
                Injector.register<ClientTransport>(ClientSingleplayerTransport(client.engine))

                registerMinecraftServer(
                    IntegratedEngineMinecraftServer(
                        dependencies,
                        client.engine
                    ).also { client.server = it }
                )
            }

            ServerLifecycleEvents.SERVER_STOPPED.register { _ ->
                client.server = null
            }
        }
    }
}
