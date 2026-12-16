package org.lain.engine.test.script.lua.bindings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.lain.cyberia.ecs.getComponent
import org.lain.cyberia.ecs.setComponent
import org.lain.engine.EngineSimulation
import org.lain.engine.player.MovementStatus
import org.lain.engine.player.PlayerStorage
import org.lain.engine.script.CompiledNamespaces
import org.lain.engine.script.EngineId
import org.lain.engine.script.ModuleManager
import org.lain.engine.script.ResourceScriptSource
import org.lain.engine.script.ScriptContext
import org.lain.engine.script.ScriptSystem
import org.lain.engine.script.ScriptSystemId
import org.lain.engine.script.SystemSide
import org.lain.engine.script.ThreadSafeCompiledContents
import org.lain.engine.script.lua.LuaDataStorage
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.createScript
import org.lain.engine.script.lua.library.LuaComponentAccess
import org.lain.engine.script.lua.library.ecs.MovementStatusBinding
import org.lain.engine.script.lua.loadScript
import org.lain.engine.script.tick
import org.lain.engine.test.support.EngineTest
import org.lain.engine.world.World
import org.lain.engine.world.WorldId

class ScriptSystemBindingTest : EngineTest() {
    @Test
    fun nativeBindingSystemUsesCurrentComponentInstance() {
        val namespaces = ThreadSafeCompiledContents(CompiledNamespaces())
        val lua = LuaScriptEngine(
            LuaScriptEngine.Dependencies(
                globals = LuaScriptEngine.globals(),
                namespacesStorage = namespaces,
                dataStorage = LuaDataStorage(),
                moduleManager = ModuleManager(),
                scriptsPath = "lua",
            ),
            ResourceScriptSource("lua/script_system_binding.lua"),
        )
        val simulation = EngineSimulation(
            isClient = true,
            extension = EngineSimulation.SimulationTickExtension.DUMMY,
            settings = EngineSimulation.Settings.DUMMY,
            players = PlayerStorage(),
            namespacedStorage = namespaces,
            scriptEngine = lua,
            thread = Thread.currentThread(),
            useAdventureMode = false
        )
        val world = World(WorldId("binding-test"), simulation)
        simulation.loadWorld(world)

        val entity = world.componentManager.addEntity()
        val replaced = MovementStatus(stamina = 0.9f)
        val current = MovementStatus(stamina = 0.6f)
        with(world) {
            entity.setComponent(replaced)
            entity.setComponent(current)
        }

        val tickFunction = lua.globals.loadScript(lua.entrypoint).call().checkfunction()
        val system = ScriptSystem(
            id = ScriptSystemId(EngineId("test/native_binding")),
            query = listOf(LuaComponentAccess.Native(MovementStatusBinding())),
            side = SystemSide.BOTH,
            entityHandleScript = lua.createScript<ScriptContext.SystemEntityHandle, Unit>(
                tickFunction,
            ),
        )

        system.tick(world)

        val stored = with(world) { entity.getComponent<MovementStatus>() }
        assertSame(current, stored)
        assertEquals(0.25f, current.stamina)
        assertEquals(0.9f, replaced.stamina)
    }
}
