package org.lain.engine.test.script.lua.bindings

import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lain.engine.script.lua.LuaScriptEngine.RuntimeDependencies
import org.lain.engine.script.lua.library.toLuaUserdata
import org.lain.engine.test.support.DummyWorld
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.test.support.TestEngineSimulation

class WorldTableTest : LuaScriptEngineTestBase() {
    @Test
    fun wrappersAreCachedByWorldInstanceAndReusedDuringRegistration() = with(createLuaEngine("lua/scene_components.lua")) {
        setupGame(RuntimeDependencies(TestEngineSimulation()))
        val worldsL = engineTable.get("worlds").checktable()
        val first = DummyWorld()
        val second = DummyWorld()
        val firstL = first.toLuaUserdata()
        val secondL = second.toLuaUserdata()
        assertSame(firstL, first.toLuaUserdata())
        assertNotSame(firstL, secondL)
        assertTrue(worldsL.get(first.id.value).isnil())

        loadWorld(first)
        assertSame(firstL, worldsL.get(first.id.value))
        loadWorld(first)
        assertSame(firstL, first.toLuaUserdata())
        assertSame(firstL, worldsL.get(first.id.value))
    }

    @Test
    fun removingOldWorldPreservesReplacementWithTheSameId() = with(createLuaEngine("lua/scene_components.lua")) {
        setupGame(RuntimeDependencies(TestEngineSimulation()))
        val worldsL = engineTable.get("worlds").checktable()
        val first = DummyWorld()
        val second = DummyWorld()
        loadWorld(first)
        val firstL = first.toLuaUserdata()
        loadWorld(second)
        val secondL = second.toLuaUserdata()

        removeWorld(first)
        assertSame(secondL, worldsL.get(second.id.value))
        assertSame(secondL, second.toLuaUserdata())
        assertNotSame(firstL, first.toLuaUserdata())

        removeWorld(second)
        assertTrue(worldsL.get(second.id.value).isnil())
        assertNotSame(secondL, second.toLuaUserdata())
    }
}
