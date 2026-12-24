package org.lain.engine.test.script.lua.bindings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.lain.cyberia.ecs.IterationComponentAccess
import org.lain.cyberia.ecs.MutableComponentAccess
import org.lain.engine.script.CoreScriptComponents
import org.lain.engine.script.EngineId
import org.lain.engine.script.lua.library.LuaComponentBindingId
import org.lain.engine.script.lua.library.LuaComponentBindingRegistry
import org.lain.engine.render.scene.RenderSceneAccess
import org.lain.engine.script.lua.library.checkGameplayLuaEntity
import org.lain.engine.script.lua.library.checkLuaEntity
import org.lain.engine.script.lua.library.luaScene
import org.lain.engine.script.lua.library.luaEntity
import org.lain.engine.script.lua.library.luaWorld
import org.lain.engine.script.lua.loadScript
import org.lain.engine.test.support.DummyWorld
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.test.support.TestComponentWorld
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue

class SceneTableTest : LuaScriptEngineTestBase() {
    private fun scene(): RenderSceneAccess {
        val storage = TestComponentWorld(registerEngineKotlinComponents = true)
        return object : RenderSceneAccess,
            MutableComponentAccess by storage,
            IterationComponentAccess by storage {
            override val componentWorld = storage
        }
    }

    @Test
    fun sceneWrappersAndEntitiesKeepTheirOwnScene() = with(createLuaEngine("lua/scene_components.lua")) {
        val first = scene()
        val second = scene()
        val firstL = first.luaScene()
        val secondL = second.luaScene()
        assertSame(firstL, first.luaScene())
        assertSame(secondL, second.luaScene())
        assertNotSame(firstL, secondL)

        val firstEntityL = firstL.get("add_entity").call(firstL)
        val secondEntityL = secondL.get("add_entity").call(secondL)
        assertEquals(firstEntityL.checkLuaEntity(), secondEntityL.checkLuaEntity())
        assertNotSame(firstEntityL, secondEntityL)
        assertSame(firstL, firstEntityL.get("scene"))
        assertSame(secondL, secondEntityL.get("scene"))
        assertSame(firstL, firstEntityL.get("ecs"))
        assertSame(secondL, secondEntityL.get("ecs"))
        with(first) { assertSame(firstEntityL, firstEntityL.checkLuaEntity().luaEntity()) }
        with(second) { assertSame(secondEntityL, secondEntityL.checkLuaEntity().luaEntity()) }
    }

    @Test
    fun removingScenePreservesOtherScenesAndClearReleasesAllWrappers() = with(createLuaEngine("lua/scene_components.lua")) {
        val first = scene()
        val second = scene()
        val firstL = sceneValue(first)
        val secondL = second.luaScene()

        removeScene(first)
        assertSame(secondL, second.luaScene())
        assertNotSame(firstL, first.luaScene())

        clearScenes()
        assertNotSame(secondL, second.luaScene())
    }

    @Test
    fun worldSceneBindingIsIndependentOfLuaCache() = with(createLuaEngine("lua/scene_components.lua")) {
        val world = DummyWorld()
        loadWorld(world)
        val worldL = world.luaWorld()
        val first = scene()
        val second = scene()
        assertTrue(worldL.get("scene").isnil())

        world.renderScene = first
        assertSame(first.luaScene(), worldL.get("scene"))
        removeScene(first)
        assertSame(first, world.renderScene)
        assertSame(first.luaScene(), worldL.get("scene"))

        world.renderScene = second
        assertSame(second.luaScene(), worldL.get("scene"))
        clearScenes()
        assertSame(second, world.renderScene)
        assertSame(second.luaScene(), worldL.get("scene"))

        world.renderScene = null
        assertTrue(worldL.get("scene").isnil())
    }

    @Test
    fun sharedMethodsKeepGameplayAndSceneEntitiesIsolated() = with(createLuaEngine("lua/scene_components.lua")) {
        val world = DummyWorld()
        loadWorld(world)
        val scene = scene()
        // Выравниваем ID следующих сущностей: World уже создал свою state-сущность.
        scene.addEntity()
        val sceneL = scene.luaScene()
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
