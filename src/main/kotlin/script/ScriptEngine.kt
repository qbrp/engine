package org.lain.engine.script

import org.lain.engine.data.Variant
import org.lain.engine.player.EnginePlayer
import org.lain.engine.script.compilation.BuildDraft
import org.lain.engine.script.compilation.CompilationContext
import org.lain.engine.world.World
import org.slf4j.LoggerFactory

interface ScriptEngine {
    fun createScriptComponent(value: Variant, type: ScriptComponentType): ScriptComponent
    fun reloadScript(moduleName: String)

    fun updateModules(modules: Modules)
    fun onCompiled(contents: CompiledContents)
    context(context: CompilationContext) fun compileBuildDraft(): BuildDraft

    fun tickPush(world: World)
    fun tickPull(world: World)
    fun tickPhase(phase: SystemPhase, world: World)
    fun tickVerbLookup(world: World)
    fun tickEndTick()

    fun setupPlayer(player: EnginePlayer)
    fun removePlayer(player: EnginePlayer) {}

    fun loadWorld(world: World)

    object Dummy : ScriptEngine {
        override fun createScriptComponent(
            value: Variant,
            type: ScriptComponentType
        ): ScriptComponent {
            throw NotImplementedError()
        }

        override fun reloadScript(moduleName: String) {}
        override fun updateModules(modules: Modules) {}
        override fun onCompiled(contents: CompiledContents) {}
        context(context: CompilationContext)
        override fun compileBuildDraft(): BuildDraft { throw NotImplementedError() }

        override fun tickEndTick() {}
        override fun tickPush(world: World) {}
        override fun tickPull(world: World) {}
        override fun tickPhase(phase: SystemPhase, world: World) {}

        override fun tickVerbLookup(world: World) {}

        override fun setupPlayer(player: EnginePlayer) {}
        override fun loadWorld(world: World) {}
    }

    companion object {
        val LOGGER = LoggerFactory.getLogger("Script Engine")
    }
}
