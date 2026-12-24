package org.lain.engine.test.script.lua.bindings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.lain.engine.script.CoreScriptComponents
import org.lain.engine.script.EngineId
import org.lain.engine.script.lua.library.LuaComponentBindingId
import org.lain.engine.script.lua.library.LuaComponentBindingRegistry
import org.lain.engine.script.lua.library.checkGameplayLuaEntity
import org.lain.engine.script.lua.library.checkLuaEntity
import org.lain.engine.script.lua.library.luaScene
import org.lain.engine.script.lua.library.luaWorld
import org.lain.engine.script.lua.loadScript
import org.lain.engine.test.support.DummyWorld
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.test.support.TestComponentWorld
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue

class SceneTableTest : LuaScriptEngineTestBase() {
    @Test
    fun sharedMethodsKeepGameplayAndSceneEntitiesIsolated() = with(createLuaEngine("lua/scene_components.lua")) {
        val world = DummyWorld()
        loadWorld(world)
        val scene = TestComponentWorld(registerEngineKotlinComponents = true)
        // Выравниваем ID следующих сущностей: World уже создал свою state-сущность.
        scene.addEntity()
        val sceneL = scene.luaScene(world.simulation)
        val worldL = world.luaWorld()
        for (meta in listOf(worldMetaTable, sceneMetaTable)) {
            assertTrue(meta.rawget("add_entity").isfunction())
            assertTrue(meta.rawget("iterate").isfunction())
        }
        val script = LuaTable().apply {
            set("access", componentLibrary.scriptComponentAccess(CoreScriptComponents.HAND))
        }
        val native = LuaTable().apply {
            set("access", componentLibrary.bindingComponentAccess(
                LuaComponentBindingRegistry.get(LuaComponentBindingId(EngineId("core/mass")))
            ))
        }

        val result = globals.loadScript(entrypoint).call().invoke(
            LuaValue.varargsOf(arrayOf(worldL, sceneL, script, native))
        )
        val gameplayL = result.arg(1)
        val nodeL = result.arg(2)
        assertEquals(gameplayL.checkLuaEntity(), nodeL.checkLuaEntity())
        assertTrue(world.exists(gameplayL.checkLuaEntity()))
        assertFalse(scene.exists(nodeL.checkLuaEntity()))
        assertThrows<IllegalArgumentException> { nodeL.checkGameplayLuaEntity() }
        Unit
    }
}
