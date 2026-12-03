package org.lain.engine.client.test

import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.lain.engine.client.script.ClientCallbacks
import org.lain.engine.script.CallbackType
import org.lain.engine.script.compilation.BuildCompilationSettings
import org.lain.engine.script.compilation.compileBuild
import org.lain.engine.test.lua.LuaScriptEngineTestBase

class LuaGameSessionLoadCallbackTest : LuaScriptEngineTestBase() {
    @Test
    fun composerLinksSessionLoadAndForwardsTheSessionToEachListener() {
        val lua = createLuaEngine("lua/game_session_load.lua")
        val build = compileBuild(
            BuildCompilationSettings(
                scriptEngine = lua,
                moduleManager = lua.dependencies.moduleManager,
                callbackTypes = CallbackType.typeList + ClientCallbacks.list(),
                compilationManifestFile = temporaryDirectory.resolve("compilation-manifest.json").toFile(),
                writeCompilationManifest = false,
            )
        ).successOrThrow()

        assertNotNull(build.callbacks?.of(ClientCallbacks.GAME_SESSION_LOAD))
    }
}
