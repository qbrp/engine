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
import org.lain.engine.script.lua.library.checkGameplayEntityId
import org.lain.engine.script.lua.library.checkEntityId
import org.lain.engine.script.lua.library.toLuaUserdata
import org.lain.engine.script.lua.library.toLuaEntity
import org.lain.engine.script.lua.loadScript
import org.lain.engine.test.support.DummyWorld
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.test.support.TestComponentWorld
import org.lain.engine.test.support.TestEngineSimulation
import org.lain.engine.world.World
import org.lain.engine.world.WorldId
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
        val firstL = first.toLuaUserdata()
        val secondL = second.toLuaUserdata()
        assertSame(firstL, first.toLuaUserdata())
        assertSame(secondL, second.toLuaUserdata())
        assertNotSame(firstL, secondL)

        val firstEntityL = firstL.get("add_entity").call(firstL)
        val secondEntityL = secondL.get("add_entity").call(secondL)
        assertEquals(firstEntityL.checkEntityId(), secondEntityL.checkEntityId())
        assertNotSame(firstEntityL, secondEntityL)
        assertSame(firstL, firstEntityL.get("scene"))
        assertSame(secondL, secondEntityL.get("scene"))
        assertSame(firstL, firstEntityL.get("ecs"))
        assertSame(secondL, secondEntityL.get("ecs"))
        with(first) { assertSame(firstEntityL, firstEntityL.checkEntityId().toLuaEntity()) }
        with(second) { assertSame(secondEntityL, secondEntityL.checkEntityId().toLuaEntity()) }
    }

    @Test
    fun removingScenePreservesOtherScenesAndClearReleasesAllWrappers() = with(createLuaEngine("lua/scene_components.lua")) {
        val first = scene()
        val second = scene()
        val firstL = getOrCreateSceneValue(first)
        val secondL = second.toLuaUserdata()

        removeScene(first)
        assertSame(secondL, second.toLuaUserdata())
        assertNotSame(firstL, first.toLuaUserdata())

        clearScenes()
        assertNotSame(secondL, second.toLuaUserdata())
    }

    @Test
    fun worldSceneBindingIsIndependentOfLuaCache() = with(createLuaEngine("lua/scene_components.lua")) {
        val first = scene()
        val second = scene()
        val simulation = TestEngineSimulation()
        val firstWorld = World(WorldId("first"), simulation, renderScene = first)
        val secondWorld = World(WorldId("second"), simulation, renderScene = second)
        loadWorld(firstWorld)
        loadWorld(secondWorld)
        val firstWorldL = firstWorld.toLuaUserdata()
        val secondWorldL = secondWorld.toLuaUserdata()
        val firstL = first.toLuaUserdata()
        val secondL = second.toLuaUserdata()
        val unboundWorldL = DummyWorld().toLuaUserdata()
        assertTrue(unboundWorldL.get("scene").isnil())
        assertSame(firstL, firstWorldL.get("scene"))
        assertSame(secondL, secondWorldL.get("scene"))

        removeScene(first)
        assertSame(first, firstWorld.renderScene)
        assertNotSame(firstL, firstWorldL.get("scene"))
        assertSame(first.toLuaUserdata(), firstWorldL.get("scene"))
        assertSame(secondL, secondWorldL.get("scene"))

        clearScenes()
        assertSame(first, firstWorld.renderScene)
        assertSame(second, secondWorld.renderScene)
        assertSame(first.toLuaUserdata(), firstWorldL.get("scene"))
        assertNotSame(secondL, secondWorldL.get("scene"))
        assertSame(second.toLuaUserdata(), secondWorldL.get("scene"))
        assertTrue(unboundWorldL.get("scene").isnil())
    }

    @Test
    fun sharedMethodsKeepGameplayAndSceneEntitiesIsolated() = with(createLuaEngine("lua/scene_components.lua")) {
        val world = DummyWorld()
        loadWorld(world)
        val scene = scene()
        // Выравниваем ID следующих сущностей: World уже создал свою state-сущность.
        scene.addEntity()
        val sceneL = scene.toLuaUserdata()
        val worldL = world.toLuaUserdata()
        for (meta in listOf(worldUserdataType.metaTable, sceneUserdataType.metaTable)) {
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
        assertEquals(gameplayL.checkEntityId(), nodeL.checkEntityId())
        assertTrue(world.exists(gameplayL.checkEntityId()))
        assertFalse(scene.exists(nodeL.checkEntityId()))
        assertThrows<IllegalArgumentException> { nodeL.checkGameplayEntityId() }
        Unit
    }
}
