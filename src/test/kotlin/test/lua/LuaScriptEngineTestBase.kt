package org.lain.engine.test.lua

import org.lain.engine.script.ModuleManager
import org.lain.engine.script.CompiledNamespaces
import org.lain.engine.script.ResourceScriptSource
import org.lain.engine.script.ThreadSafeCompiledContents
import org.lain.engine.script.lua.LuaDataStorage
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.test.EngineTest
import org.junit.jupiter.api.io.TempDir
import org.lain.engine.script.compilation.BuildCompilationSettings
import org.lain.engine.script.compilation.compileBuild
import java.nio.file.Path

abstract class LuaScriptEngineTestBase : EngineTest() {
    @field:TempDir
    lateinit var temporaryDirectory: Path

    protected fun LuaScriptEngine.compileContents() = compileBuild(
        BuildCompilationSettings(
            scriptEngine = this,
            moduleManager = dependencies.moduleManager,
            compilationManifestFile = temporaryDirectory.resolve("compilation-manifest.json").toFile(),
            writeCompilationManifest = false,
        )
    )

    protected fun createLuaEngine(entrypointResource: String): LuaScriptEngine {
        val namespaces = ThreadSafeCompiledContents(CompiledNamespaces(emptyMap()))
        return LuaScriptEngine(
            LuaScriptEngine.Dependencies(
                globals = LuaScriptEngine.globals(),
                namespacesStorage = namespaces,
                dataStorage = LuaDataStorage(),
                moduleManager = ModuleManager(),
                scriptsPath = "lua",
            ),
            ResourceScriptSource(entrypointResource),
        ).also { it.setup() }
    }
}
